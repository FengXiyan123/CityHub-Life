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
 * @description: 在 Redis 内原子签发或核销秒杀访问令牌
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class SeckillAccessTokenOperate {
    private static final DefaultRedisScript<String> ISSUE = new DefaultRedisScript<>();
    private static final DefaultRedisScript<Long> CONSUME = new DefaultRedisScript<>();
    static {
        ISSUE.setLocation(new ClassPathResource("lua/issueAccessToken.lua"));
        ISSUE.setResultType(String.class);
        CONSUME.setLocation(new ClassPathResource("lua/validateAndConsume.lua"));
        CONSUME.setResultType(Long.class);
    }

    private final RedisCache redisCache;

    public String issue(RedisKeyBuild key, String candidate, long ttlSeconds) {
        return redisCache.execute(ISSUE, List.of(key), candidate, Long.toString(ttlSeconds));
    }

    public boolean validateAndConsume(RedisKeyBuild key, String token) {
        return Long.valueOf(1).equals(redisCache.execute(CONSUME, List.of(key), token));
    }
}
