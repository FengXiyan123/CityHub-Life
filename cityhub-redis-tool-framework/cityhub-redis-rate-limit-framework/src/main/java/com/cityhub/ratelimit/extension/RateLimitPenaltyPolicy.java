package com.cityhub.ratelimit.extension;

import com.cityhub.config.SeckillRateLimitConfigProperties;
import com.cityhub.enums.BaseCode;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 同一张券的签发和下单共享临时封禁，仅统计实际超限的维度
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class RateLimitPenaltyPolicy {
    private static final DefaultRedisScript<Long> PENALTY = new DefaultRedisScript<>();
    static {
        PENALTY.setLocation(new ClassPathResource("lua/rateLimitPenalty.lua"));
        PENALTY.setResultType(Long.class);
    }

    private final RedisCache redisCache;
    private final SeckillRateLimitConfigProperties properties;

    public void apply(RateLimitContext context, BaseCode code) {
        if (!properties.isEnablePenalty()) {
            return;
        }
        boolean ip = code == BaseCode.SECKILL_RATE_LIMIT_IP_EXCEEDED;
        String subject = ip ? context.clientIp() : Long.toString(context.userId());
        RedisKeyBuild violations = RedisKeyBuild.createRedisKey(ip ? RedisKeyManage.SECKILL_VIOLATION_IP_TAG_KEY
                : RedisKeyManage.SECKILL_VIOLATION_USER_TAG_KEY, context.voucherId(), subject);
        RedisKeyBuild ban = RedisKeyBuild.createRedisKey(ip ? RedisKeyManage.SECKILL_BLOCK_IP_TAG_KEY
                : RedisKeyManage.SECKILL_BLOCK_USER_TAG_KEY, context.voucherId(), subject);
        redisCache.execute(PENALTY, List.of(violations, ban), Integer.toString(properties.getViolationWindowSeconds()),
                Integer.toString(ip ? properties.getIpBlockThreshold() : properties.getUserBlockThreshold()),
                Integer.toString(ip ? properties.getIpBlockTtlSeconds() : properties.getUserBlockTtlSeconds()));
    }
}
