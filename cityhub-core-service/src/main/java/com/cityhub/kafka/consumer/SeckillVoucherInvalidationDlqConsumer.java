package com.cityhub.kafka.consumer;

import com.cityhub.kafka.InvalidationMetrics;
import com.cityhub.kafka.SeckillVoucherInvalidationMessage;
import com.cityhub.mq.MessageExtend;
import com.cityhub.mq.consumer.AbstractConsumerHandler;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

import static com.cityhub.kafka.SeckillVoucherInvalidationMessage.DLQ;
import static com.cityhub.kafka.SeckillVoucherInvalidationMessage.TOPIC;

/**
 * @program:CityHub-Life重构版
 * @description: 死信仅审计和计数，不能重新触发失效广播
 * @author:FengXiyan
 */
@Component
public class SeckillVoucherInvalidationDlqConsumer extends AbstractConsumerHandler<SeckillVoucherInvalidationMessage> {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private final InvalidationMetrics metrics;

    public SeckillVoucherInvalidationDlqConsumer(InvalidationMetrics metrics) {
        super(SeckillVoucherInvalidationMessage.class);
        this.metrics = metrics;
    }

    @KafkaListener(topics = TOPIC + DLQ, groupId = TOPIC + "-audit",
            properties = {"auto.offset.reset=earliest", "enable.auto.commit=false"})
    public void onMessage(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        try {
            consume(convert(record));
        } catch (IllegalArgumentException ex) {
            metrics.count("dlq_replay_skipped", "reason", "invalid_payload");
            AUDIT.warn("无法解析失效死信 partition={} offset={}", record.partition(), record.offset());
        }
        acknowledgment.acknowledge();
    }

    @Override
    protected boolean doConsume(MessageExtend<SeckillVoucherInvalidationMessage> message) {
        String origin = message.getHeaders().get("originalRecord");
        metrics.count("dlq", "reason", origin == null ? "send_exhausted" : "consume_exhausted");
        AUDIT.error("SECKILL_INVALIDATION_DLQ origin={} event={}", origin, message.getMessageBody());
        return true;
    }
}
