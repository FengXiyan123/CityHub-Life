package com.cityhub.kafka.consumer;

import com.cityhub.cache.SeckillVoucherCacheInvalidationPublisher;
import com.cityhub.kafka.InvalidationMetrics;
import com.cityhub.kafka.SeckillVoucherInvalidationMessage;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mq.MessageExtend;
import com.cityhub.mq.consumer.AbstractConsumerHandler;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_LOCK;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;
import static com.cityhub.kafka.SeckillVoucherInvalidationMessage.TOPIC;

/**
 * @program:CityHub-Life重构版
 * @description: 每个实例使用独立消费组接收广播，在券写锁内幂等清理缓存
 * @author:FengXiyan
 */
@Slf4j
@Component
public class SeckillVoucherInvalidationConsumer extends AbstractConsumerHandler<SeckillVoucherInvalidationMessage> {
    private final ServiceLockTool serviceLockTool;
    private final SeckillVoucherCacheInvalidationPublisher publisher;
    private final InvalidationMetrics metrics;

    public SeckillVoucherInvalidationConsumer(ServiceLockTool serviceLockTool,
            SeckillVoucherCacheInvalidationPublisher publisher, InvalidationMetrics metrics) {
        super(SeckillVoucherInvalidationMessage.class);
        this.serviceLockTool = serviceLockTool;
        this.publisher = publisher;
        this.metrics = metrics;
    }

    @KafkaListener(topics = TOPIC, groupId = TOPIC + "-${random.uuid}",
            properties = "enable.auto.commit=false")
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        consumeRaw(record, acknowledgment);
    }

    @Override
    protected boolean beforeConsume(MessageExtend<SeckillVoucherInvalidationMessage> envelope) {
        var message = envelope.getMessageBody();
        if (message == null || message.voucherId() == null || message.voucherId() <= 0) {
            metrics.count("invalid_payload");
            throw new IllegalArgumentException("无效的秒杀券失效广播");
        }
        return true;
    }

    @Override
    protected boolean doConsume(MessageExtend<SeckillVoucherInvalidationMessage> envelope) {
        var message = envelope.getMessageBody();
        long voucherId = message.voucherId();
        return serviceLockTool.execute(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, voucherId, () -> {
            // 迟到的创建、补库存广播不能删除写入节点已同步的可售库存。
            if ("create".equals(message.reason()) || "stock".equals(message.reason())) {
                publisher.invalidateLocal(voucherId);
                return true;
            }
            return serviceLockTool.execute(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId, () -> {
                publisher.delCache(voucherId);
                return true;
            });
        });
    }

    @Override
    protected boolean afterConsumeFailure(MessageExtend<SeckillVoucherInvalidationMessage> message, RuntimeException ex) {
        metrics.count("consume_failures", "error", ex.getClass().getSimpleName());
        log.error("失效广播消费失败 uuid={} voucherId={}", message.getUuid(), message.getMessageBody().voucherId(), ex);
        return false;
    }
}
