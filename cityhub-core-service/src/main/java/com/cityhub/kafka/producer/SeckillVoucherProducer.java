package com.cityhub.kafka.producer;

import com.cityhub.cache.RedisVoucherData;
import com.cityhub.enums.BusinessType;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.mq.MessageExtend;
import com.cityhub.mq.producer.AbstractProducerHandler;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ForkJoinPool;

import static com.cityhub.constant.Constant.SECKILL_VOUCHER_TOPIC;
import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 投递抢购请求；发送异常时通过预扣流水判断是否仍需补偿
 * @author:FengXiyan
 */
@Slf4j
@Component
public class SeckillVoucherProducer extends AbstractProducerHandler<SeckillVoucherMessage> {
    private final RedisVoucherData redisVoucherData;
    private final String topic;
    @Value("${cityhub.mq.order.legacy:false}")
    private boolean legacy;

    public SeckillVoucherProducer(KafkaTemplate<String, Object> kafka, RedisVoucherData redisVoucherData,
                                   @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        super(kafka, ForkJoinPool.commonPool());
        this.redisVoucherData = redisVoucherData;
        this.topic = prefix + "-" + SECKILL_VOUCHER_TOPIC;
    }

    public void sendPayload(MessageExtend<SeckillVoucherMessage> message) {
        try {
            if (legacy) {
                kafka.send(topic, message.getKey(), message).whenCompleteAsync((result, error) -> {
                    if (error != null) {
                        afterSendFailure(topic, message, error);
                    }
                });
            } else {
                sendRecord(topic, message);
            }
        } catch (RuntimeException ex) {
            // 模板已处理同步异常，旧入口才需要在这里补偿。
            if (legacy) {
                afterSendFailure(topic, message, ex);
            }
            throw new CityHubFrameException("抢购消息发送失败，请稍后重试", ex);
        }
    }

    @Override
    protected void afterSendFailure(String target, MessageExtend<SeckillVoucherMessage> message, Throwable error) {
        if (!topic.equals(target)) {
            super.afterSendFailure(target, message, error);
            return;
        }
        log.error("抢购消息发送失败 uuid={} orderId={}", message.getUuid(), message.getKey(), error);
        try {
            redisVoucherData.compensate(message, BusinessType.FAIL, "Kafka send failed");
        } catch (RuntimeException ex) {
            log.error("发送失败补偿未完成，保留待处理流水 orderId={}", message.getKey(), ex);
        }
    }
}
