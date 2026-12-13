package com.cityhub.kafka.producer;

import com.cityhub.cache.RedisVoucherData;
import com.cityhub.enums.BusinessType;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.mq.MessageExtend;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import static com.cityhub.constant.Constant.SECKILL_VOUCHER_TOPIC;
import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 投递抢购请求；发送异常时通过预扣流水判断是否仍需补偿
 * @author:FengXiyan
 */
@Slf4j
@Component
public class SeckillVoucherProducer {
    private final KafkaTemplate<String, Object> kafka;
    private final RedisVoucherData redisVoucherData;
    private final String topic;

    public SeckillVoucherProducer(KafkaTemplate<String, Object> kafka, RedisVoucherData redisVoucherData,
                                   @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        this.kafka = kafka;
        this.redisVoucherData = redisVoucherData;
        this.topic = prefix + "-" + SECKILL_VOUCHER_TOPIC;
    }

    public void sendPayload(MessageExtend<SeckillVoucherMessage> message) {
        try {
            // 不在 Kafka 网络线程里执行阻塞式数据库查询或 Redis 重试。
            kafka.send(topic, message.getKey(), message).whenCompleteAsync((result, error) -> {
                if (error != null) {
                    afterSendFailure(message, error);
                }
            });
        } catch (RuntimeException ex) {
            afterSendFailure(message, ex);
            throw new CityHubFrameException("抢购消息发送失败，请稍后重试", ex);
        }
    }

    private void afterSendFailure(MessageExtend<SeckillVoucherMessage> message, Throwable error) {
        log.error("抢购消息发送失败 uuid={} orderId={}", message.getUuid(), message.getKey(), error);
        try {
            redisVoucherData.compensate(message, BusinessType.FAIL, "Kafka send failed");
        } catch (RuntimeException ex) {
            log.error("发送失败补偿未完成，保留待处理流水 orderId={}", message.getKey(), ex);
        }
    }
}
