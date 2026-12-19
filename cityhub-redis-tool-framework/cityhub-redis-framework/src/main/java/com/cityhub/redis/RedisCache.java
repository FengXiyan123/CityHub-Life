package com.cityhub.redis;

import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoRadiusCommandArgs;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.ZSetOperations.TypedTuple;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.data.redis.domain.geo.GeoReference;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 对象以 JSON 存储，集合成员、Hash 字段和 Lua 参数均为原始字符串
 * @author:FengXiyan
 */
public interface RedisCache {
    String fullKey(RedisKeyBuild key);
    boolean hasKey(RedisKeyBuild key);
    void del(RedisKeyBuild... keys);
    boolean expire(RedisKeyBuild key, long ttl, TimeUnit unit);

    /** 未命中和历史空字符串返回 null，业务空值使用独立标记键。 */
    <T> T get(RedisKeyBuild key, Class<T> type);
    void set(RedisKeyBuild key, Object value);
    void set(RedisKeyBuild key, Object value, long ttl, TimeUnit unit);
    /** 计数器和占位标记使用原始字符串，供 Lua 直接读写。 */
    boolean setIfAbsent(RedisKeyBuild key, String value, long ttl, TimeUnit unit);
    <T> T execute(RedisScript<T> script, List<RedisKeyBuild> keys, String... args);

    Map<String, String> hashEntries(RedisKeyBuild key);
    String getForHash(RedisKeyBuild key, String field);
    void setBit(RedisKeyBuild key, long offset, boolean value);
    long unsignedBits(RedisKeyBuild key, int width);

    void addForSet(RedisKeyBuild key, String... members);
    void removeForSet(RedisKeyBuild key, String member);
    Set<String> intersectForSet(RedisKeyBuild key, RedisKeyBuild other);

    void addForZSet(RedisKeyBuild key, String member, double score);
    void removeForZSet(RedisKeyBuild key, String member);
    Double scoreForZSet(RedisKeyBuild key, String member);
    List<Boolean> membershipForZSets(List<RedisKeyBuild> keys, String member);
    long sizeForZSet(RedisKeyBuild key);
    Set<String> rangeForZSet(RedisKeyBuild key, long start, long end);
    Set<TypedTuple<String>> reverseRangeByScoreWithScores(RedisKeyBuild key, double min, double max,
                                                         long offset, long count);

    void geoAdd(RedisKeyBuild key, Point point, String member);
    void geoRemove(RedisKeyBuild key, String member);
    void geoReplace(RedisKeyBuild key, List<GeoLocation<String>> locations);
    GeoResults<GeoLocation<String>> geoRadius(RedisKeyBuild key, Circle area, GeoRadiusCommandArgs args);
    GeoResults<GeoLocation<String>> geoSearch(RedisKeyBuild key, GeoReference<String> center,
                                             Distance distance, GeoSearchCommandArgs args);
}
