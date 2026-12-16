package com.cityhub.kafka;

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
}
