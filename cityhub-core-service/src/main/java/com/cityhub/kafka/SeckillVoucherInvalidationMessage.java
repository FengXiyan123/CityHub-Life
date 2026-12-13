package com.cityhub.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import static com.cityhub.constant.Constant.SECKILL_VOUCHER_CACHE_INVALIDATION_TOPIC;
import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 失效广播和死信共用的消息体，重试时保留原始消息 ID
 * @author:FengXiyan
 */
public record SeckillVoucherInvalidationMessage(String uuid, Long voucherId, String reason,
                                                 int retries, String lastError) {
    public static final String TOPIC = SPRING_INJECT_PREFIX_DISTINCTION_NAME + "-"
            + SECKILL_VOUCHER_CACHE_INVALIDATION_TOPIC;
    public static final String DLQ = ".DLQ";
    private static final ObjectMapper JSON = new ObjectMapper();

    public static SeckillVoucherInvalidationMessage parse(String raw) {
        try {
            var message = JSON.readValue(raw, SeckillVoucherInvalidationMessage.class);
            if (message != null && message.voucherId() != null && message.voucherId() > 0) {
                return message;
            }
        } catch (JsonProcessingException | IllegalArgumentException ignored) {
            // 格式错误及券 ID 缺失都属于不可重试消息，交给消费入口计数。
        }
        return null;
    }
}
