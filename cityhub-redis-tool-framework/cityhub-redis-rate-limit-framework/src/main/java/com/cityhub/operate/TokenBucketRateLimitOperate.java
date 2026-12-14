package com.cityhub.operate;

import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 按 Redis 时间补充并扣减令牌桶配额
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class TokenBucketRateLimitOperate {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("lua/tokenBucket.lua"));
        SCRIPT.setResultType(Long.class);
    }
    private final RedisCache redisCache;

    public Long execute(List<RedisKeyBuild> keys, String[] args) {
        return redisCache.execute(SCRIPT, keys, args);
    }
}
