package com.cityhub.ratelimit.extension;

import com.cityhub.config.SeckillRateLimitConfigProperties.EndpointLimit;

/**
 * @program:CityHub-Life重构版
 * @description: 本次入口判定使用的身份、场景与配额
 * @author:FengXiyan
 */
public record RateLimitContext(long voucherId, long userId, String clientIp, RateLimitScene scene,
                               boolean sliding, EndpointLimit limit) {
}
