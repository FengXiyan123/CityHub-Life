package com.cityhub.execute;

import com.cityhub.ratelimit.extension.RateLimitScene;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀入口限流契约，拒绝请求时抛出对应的业务异常
 * @author:FengXiyan
 */
public interface RateLimitHandler {
    void execute(Long voucherId, Long userId, RateLimitScene scene);
}
