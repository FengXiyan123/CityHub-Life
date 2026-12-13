package com.cityhub.redis;

import com.cityhub.exception.CityHubFrameException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 统一 Redis 键前缀和序列化格式，不参与查询、加锁或回源决策
 * @author:FengXiyan
 */
@Component
public class RedisCache {
    // 独立于 Web 序列化配置，保留数值和时间类型，兼容历史详情快照。
    private static final JsonMapper JSON = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private final StringRedisTemplate redis;
    private final String prefix;

    public RedisCache(StringRedisTemplate redis, @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        this.redis = redis;
        this.prefix = prefix + ":";
    }

    public <T> T get(RedisKeyBuild key, Class<T> type) {
        String value = redis.opsForValue().get(fullKey(key));
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return JSON.readValue(value, type);
        } catch (JsonProcessingException e) {
            throw new CityHubFrameException("缓存反序列化失败：" + key.getRelKey(), e);
        }
    }

    public void set(RedisKeyBuild key, Object value, long ttl, TimeUnit unit) {
        try {
            redis.opsForValue().set(fullKey(key), JSON.writeValueAsString(value), ttl, unit);
        } catch (JsonProcessingException e) {
            throw new CityHubFrameException("缓存序列化失败：" + key.getRelKey(), e);
        }
    }

    public boolean hasKey(RedisKeyBuild key) {
        return Boolean.TRUE.equals(redis.hasKey(fullKey(key)));
    }

    public void del(RedisKeyBuild... keys) {
        redis.delete(Arrays.stream(keys).map(this::fullKey).toList());
    }

    public boolean setIfAbsent(RedisKeyBuild key, String value, long ttl, TimeUnit unit) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(fullKey(key), value, ttl, unit));
    }

    /** 脚本和普通读写必须共用前缀，所有参数按字符串传递，避免长整型 ID 丢失精度。 */
    public <T> T execute(RedisScript<T> script, List<RedisKeyBuild> keys, String... args) {
        return redis.execute(script, keys.stream().map(this::fullKey).toList(), (Object[]) args);
    }

    public String fullKey(RedisKeyBuild key) {
        return prefix + key.getRelKey();
    }
}
