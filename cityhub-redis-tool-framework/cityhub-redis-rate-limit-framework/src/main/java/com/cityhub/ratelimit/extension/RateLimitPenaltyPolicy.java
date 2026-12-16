package com.cityhub.ratelimit.extension;

import com.cityhub.enums.BaseCode;

/**
 * @program:CityHub-Life重构版
 * @description: 对实际超限的身份执行附加处罚
 * @author:FengXiyan
 */
@FunctionalInterface
public interface RateLimitPenaltyPolicy {
    void apply(RateLimitContext context, BaseCode code);
}
