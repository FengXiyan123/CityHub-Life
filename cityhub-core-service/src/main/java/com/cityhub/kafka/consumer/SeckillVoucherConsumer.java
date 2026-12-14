package com.cityhub.kafka.consumer;

import com.cityhub.cache.RedisVoucherData;
import com.cityhub.enums.BusinessType;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mq.MessageExtend;
import com.cityhub.service.IVoucherOrderService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import static com.cityhub.constant.Constant.SECKILL_VOUCHER_TOPIC;
import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;

/**
 * @program:CityHub-Life重构版
 * @description: 按用户和券串行确认抢购，区分已提交、延迟和失败三种处理结果
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillVoucherConsumer {
    private static final ObjectMapper JSON = new ObjectMapper();
    private final IVoucherOrderService voucherOrderService;
    private final RedisVoucherData redisVoucherData;
    private final ServiceLockTool serviceLockTool;

    @Value("${seckill.message-delay-ms:10000}")
    private long messageDelayMillis;

    // 下单使用固定组分摊分区，不使用缓存广播的随机组。首次启动也要接收此前积压的请求。
    @KafkaListener(topics = SPRING_INJECT_PREFIX_DISTINCTION_NAME + "-" + SECKILL_VOUCHER_TOPIC,
            groupId = SPRING_INJECT_PREFIX_DISTINCTION_NAME + "-create_voucher_order",
            properties = {"enable.auto.commit=false", "auto.offset.reset=earliest"})
    public void onMessage(String raw, Acknowledgment acknowledgment) throws JsonProcessingException {
        // 事务提交、幂等跳过或补偿完成后才提交这一条的位点，异常交给容器重试。
        consumeRaw(raw);
        acknowledgment.acknowledge();
    }

    private void consumeRaw(String raw) throws JsonProcessingException {
        MessageExtend<SeckillVoucherMessage> message = JSON.readValue(raw, new TypeReference<>() {});
        SeckillVoucherMessage body = message == null ? null : message.getMessageBody();
        if (body == null || body.orderId() == null || body.voucherId() == null || body.userId() == null
                || body.traceId() == null || message.getUuid() == null || message.getProducerTime() <= 0) {
            throw new IllegalArgumentException("抢购消息缺少订单信息");
        }
        RLock orderLock = redisVoucherData.orderLock(body);
        serviceLockTool.acquire(orderLock);
        try {
            if (!redisVoucherData.isPending(message)) {
                return;
            }
            RLock stockLock = serviceLockTool.getLock(LockType.Read, UPDATE_SECKILL_VOUCHER_STOCK_LOCK,
                    body.voucherId());
            serviceLockTool.acquire(stockLock);
            try {
                if (redisVoucherData.discardCancelled(body) || !beforeConsume(message)) {
                    return;
                }
                boolean created;
                try {
                    created = doConsume(message);
                } catch (RuntimeException ex) {
                    // 调用已离开事务代理，补偿前重新核对数据库，避免误退实际已提交的订单。
                    afterConsumeFailure(message, ex);
                    return;
                }
                afterConsumeSuccess(message, created);
            } finally {
                stockLock.unlock();
            }
        } finally {
            orderLock.unlock();
        }
    }

    private boolean beforeConsume(MessageExtend<SeckillVoucherMessage> message) {
        long delay = System.currentTimeMillis() - message.getProducerTime();
        if (delay > messageDelayMillis) {
            redisVoucherData.compensateUnderLock(message, BusinessType.TIMEOUT, "message delayed " + delay + "ms");
            return false;
        }
        return true;
    }

    private boolean doConsume(MessageExtend<SeckillVoucherMessage> message) {
        return voucherOrderService.createVoucherOrderV2(message);
    }

    private void afterConsumeFailure(MessageExtend<SeckillVoucherMessage> message, RuntimeException error) {
        log.error("订单事务失败 uuid={} orderId={}", message.getUuid(), message.getKey(), error);
        redisVoucherData.compensateUnderLock(message, BusinessType.FAIL,
                "consume failed: " + error.getClass().getSimpleName());
    }

    private void afterConsumeSuccess(MessageExtend<SeckillVoucherMessage> message, boolean created) {
        // 提交后统一确认：移除候补位置、去重通知并异步计数。重放和超时巡检复用同一路径。
        redisVoucherData.confirm(message.getMessageBody(), created);
        if (created) {
            log.info("秒杀订单已提交 uuid={} orderId={}", message.getUuid(), message.getKey());
        }
    }
}
