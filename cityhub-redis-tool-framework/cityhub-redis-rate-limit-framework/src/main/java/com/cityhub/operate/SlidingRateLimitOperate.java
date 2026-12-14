package com.cityhub.operate;

import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * @program:CityHub-Life重构版
 * @description: 为滑动窗口分配独立请求标识，避免同毫秒并发写入互相覆盖
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class SlidingRateLimitOperate {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("lua/rateLimitSliding.lua"));
        SCRIPT.setResultType(Long.class);
    }
    private final RedisCache redisCache;

    public Long execute(List<RedisKeyBuild> keys, String[] args) {
        String[] parameters = Arrays.copyOf(args, args.length + 1);
        parameters[args.length] = UUID.randomUUID().toString();
        return redisCache.execute(SCRIPT, keys, parameters);
    }
}
