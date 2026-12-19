package com.cityhub.redis;

import com.cityhub.exception.CityHubFrameException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoRadiusCommandArgs;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.domain.geo.GeoReference;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 统一 Redis 键前缀和序列化格式，不参与查询、加锁或回源决策
 * @author:FengXiyan
 */
public class RedisCacheImpl implements RedisCache {
    // 独立于 Web 序列化配置，保留数值和时间类型，兼容历史详情快照。
    private static final JsonMapper JSON = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private final StringRedisTemplate redis;
    private final String prefix;

    public RedisCacheImpl(StringRedisTemplate redis, String prefix) {
        this.redis = redis;
        this.prefix = prefix;
    }

    @Override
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

    private String serialize(RedisKeyBuild key, Object value) {
        try {
            return JSON.writeValueAsString(Objects.requireNonNull(value, "请使用独立空值标记键"));
        } catch (JsonProcessingException e) {
            throw new CityHubFrameException("缓存序列化失败：" + key.getRelKey(), e);
        }
    }

    @Override
    public void set(RedisKeyBuild key, Object value) {
        redis.opsForValue().set(fullKey(key), serialize(key, value));
    }

    @Override
    public void set(RedisKeyBuild key, Object value, long ttl, TimeUnit unit) {
        redis.opsForValue().set(fullKey(key), serialize(key, value), ttl, unit);
    }

    @Override
    public boolean expire(RedisKeyBuild key, long ttl, TimeUnit unit) {
        return Boolean.TRUE.equals(redis.expire(fullKey(key), ttl, unit));
    }

    @Override
    public boolean hasKey(RedisKeyBuild key) {
        return Boolean.TRUE.equals(redis.hasKey(fullKey(key)));
    }

    @Override
    public void del(RedisKeyBuild... keys) {
        if (keys.length > 0) {
            redis.delete(Arrays.stream(keys).map(this::fullKey).toList());
        }
    }

    @Override
    public boolean setIfAbsent(RedisKeyBuild key, String value, long ttl, TimeUnit unit) {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(fullKey(key), value, ttl, unit));
    }

    @Override
    public <T> T execute(RedisScript<T> script, List<RedisKeyBuild> keys, String... args) {
        return redis.execute(script, keys.stream().map(this::fullKey).toList(), (Object[]) args);
    }

    @Override
    public String fullKey(RedisKeyBuild key) {
        return key.fullKey(prefix);
    }

    @Override
    public Map<String, String> hashEntries(RedisKeyBuild key) {
        return redis.<String, String>opsForHash().entries(fullKey(key));
    }

    @Override
    public String getForHash(RedisKeyBuild key, String field) {
        return redis.<String, String>opsForHash().get(fullKey(key), field);
    }

    @Override
    public void setBit(RedisKeyBuild key, long offset, boolean value) {
        redis.opsForValue().setBit(fullKey(key), offset, value);
    }

    @Override
    public long unsignedBits(RedisKeyBuild key, int width) {
        List<Long> values = redis.opsForValue().bitField(fullKey(key), BitFieldSubCommands.create()
                .get(BitFieldSubCommands.BitFieldType.unsigned(width)).valueAt(0));
        return values == null || values.isEmpty() || values.get(0) == null ? 0 : values.get(0);
    }

    @Override
    public void addForSet(RedisKeyBuild key, String... members) {
        if (members.length > 0) {
            redis.opsForSet().add(fullKey(key), members);
        }
    }

    @Override
    public void removeForSet(RedisKeyBuild key, String member) {
        redis.opsForSet().remove(fullKey(key), member);
    }

    @Override
    public Set<String> intersectForSet(RedisKeyBuild key, RedisKeyBuild other) {
        return Objects.requireNonNullElse(redis.opsForSet().intersect(fullKey(key), fullKey(other)), Set.of());
    }

    @Override
    public void addForZSet(RedisKeyBuild key, String member, double score) {
        redis.opsForZSet().add(fullKey(key), member, score);
    }

    @Override
    public void removeForZSet(RedisKeyBuild key, String member) {
        redis.opsForZSet().remove(fullKey(key), member);
    }

    @Override
    public Double scoreForZSet(RedisKeyBuild key, String member) {
        return redis.opsForZSet().score(fullKey(key), member);
    }

    @Override
    public List<Boolean> membershipForZSets(List<RedisKeyBuild> keys, String member) {
        if (keys.isEmpty()) {
            return List.of();
        }
        var serializer = redis.getStringSerializer();
        byte[] value = serializer.serialize(member);
        // 每篇笔记一个独立 ZSet。管道保留请求顺序，未命中也要占据原来的位置。
        List<Object> scores = redis.executePipelined((RedisCallback<Object>) connection -> {
            for (RedisKeyBuild key : keys) {
                connection.zSetCommands().zScore(serializer.serialize(fullKey(key)), value);
            }
            return null;
        });
        return scores.stream().map(Objects::nonNull).toList();
    }

    @Override
    public long sizeForZSet(RedisKeyBuild key) {
        return redis.opsForZSet().zCard(fullKey(key));
    }

    @Override
    public Set<String> rangeForZSet(RedisKeyBuild key, long start, long end) {
        return Objects.requireNonNullElse(redis.opsForZSet().range(fullKey(key), start, end), Set.of());
    }

    @Override
    public Set<TypedTuple<String>> reverseRangeByScoreWithScores(RedisKeyBuild key, double min, double max,
                                                                long offset, long count) {
        return Objects.requireNonNullElse(redis.opsForZSet().reverseRangeByScoreWithScores(
                fullKey(key), min, max, offset, count), Set.of());
    }

    @Override
    public void geoAdd(RedisKeyBuild key, Point point, String member) {
        redis.opsForGeo().add(fullKey(key), point, member);
    }

    @Override
    public void geoRemove(RedisKeyBuild key, String member) {
        redis.opsForGeo().remove(fullKey(key), member);
    }

    @Override
    public void geoReplace(RedisKeyBuild key, List<GeoLocation<String>> locations) {
        if (locations.isEmpty()) {
            del(key);
            return;
        }
        // GEO 历史键不含花括号，临时键以完整目标键为 Hash Tag，保证 RENAME 同槽。
        String target = fullKey(key);
        String staging = "{" + target + "}:rebuild:" + UUID.randomUUID();
        try {
            redis.opsForGeo().add(staging, locations);
            redis.rename(staging, target);
        } finally {
            redis.delete(staging);
        }
    }

    @Override
    public GeoResults<GeoLocation<String>> geoRadius(RedisKeyBuild key, Circle area, GeoRadiusCommandArgs args) {
        return redis.opsForGeo().radius(fullKey(key), area, args);
    }

    @Override
    public GeoResults<GeoLocation<String>> geoSearch(RedisKeyBuild key, GeoReference<String> center,
                                                    Distance distance, GeoSearchCommandArgs args) {
        return redis.opsForGeo().search(fullKey(key), center, distance, args);
    }
}
