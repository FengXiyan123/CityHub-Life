package com.cityhub.kafka.consumer;

import com.cityhub.kafka.InvalidationMetrics;
import com.cityhub.kafka.SeckillVoucherInvalidationMessage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import static com.cityhub.kafka.SeckillVoucherInvalidationMessage.DLQ;
import static com.cityhub.kafka.SeckillVoucherInvalidationMessage.TOPIC;

/**
 * @program:CityHub-Life重构版
 * @description: 死信仅审计和计数，不能重新触发失效广播
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class SeckillVoucherInvalidationDlqConsumer {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private final InvalidationMetrics metrics;

    @KafkaListener(topics = TOPIC + DLQ, groupId = TOPIC + "-audit",
            properties = {"auto.offset.reset=earliest", "enable.auto.commit=false"})
    public void onMessage(String raw) {
        var message = SeckillVoucherInvalidationMessage.parse(raw);
        if (message == null) {
            metrics.count("invalid_payload");
            AUDIT.warn("忽略无效的秒杀券失效死信");
            return;
        }
        metrics.count("dlq");
        AUDIT.error("SECKILL_INVALIDATION_DLQ event={}", message);
    }
}
