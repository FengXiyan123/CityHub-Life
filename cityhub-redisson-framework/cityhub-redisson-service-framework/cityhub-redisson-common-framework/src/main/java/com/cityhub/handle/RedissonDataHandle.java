package com.cityhub.handle;

import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 使用完整键和字符串编码，保证 Redisson 与 StringRedisTemplate 可互读
 * @author:FengXiyan
 */
public class RedissonDataHandle {
    private final RedissonClient client;

    public RedissonDataHandle(RedissonClient client) {
        this.client = client;
    }

    public String get(String key) {
        return client.<String>getBucket(key, StringCodec.INSTANCE).get();
    }

    public void set(String key, String value, long ttl, TimeUnit unit) {
        client.<String>getBucket(key, StringCodec.INSTANCE).set(value, duration(ttl, unit));
    }

    public boolean setIfAbsent(String key, String value, long ttl, TimeUnit unit) {
        return client.<String>getBucket(key, StringCodec.INSTANCE).setIfAbsent(value, duration(ttl, unit));
    }

    private Duration duration(long ttl, TimeUnit unit) {
        long millis = unit.toMillis(ttl);
        if (millis <= 0) {
            throw new IllegalArgumentException("有效期不能短于 1 毫秒");
        }
        return Duration.ofMillis(millis);
    }
}
