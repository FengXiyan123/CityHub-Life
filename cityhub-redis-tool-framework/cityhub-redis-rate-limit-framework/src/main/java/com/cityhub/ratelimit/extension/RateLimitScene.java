package com.cityhub.ratelimit.extension;

/**
 * @program:CityHub-Life重构版
 * @description: 限流入口场景，令牌签发和下单使用独立配额
 * @author:FengXiyan
 */
public enum RateLimitScene {
    ISSUE_TOKEN,
    SECKILL_ORDER
}
