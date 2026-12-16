package com.cityhub.redis;

/**
 * @program:CityHub-Life重构版
 * @description: 生成本地缓存与 Redis 共用的业务键，保留各模板的前缀约定
 * @author:FengXiyan
 */
public final class RedisKeyBuild {
    private final String relKey;
    private final boolean prefixed;

    private RedisKeyBuild(RedisKeyManage type, String relKey) {
        this.relKey = relKey;
        this.prefixed = type.prefixed();
    }

    public static RedisKeyBuild createRedisKey(RedisKeyManage type, String value) {
        return new RedisKeyBuild(type, type.format(value));
    }

    /** 附加场景和身份维度，不改变券 ID 所在的 Hash Tag。 */
    public static RedisKeyBuild createRedisKey(RedisKeyManage type, long id, Object... dimensions) {
        StringBuilder key = new StringBuilder(type.format(Long.toString(id)));
        for (Object dimension : dimensions) {
            key.append(':').append(java.util.Objects.requireNonNull(dimension));
        }
        return new RedisKeyBuild(type, key.toString());
    }

    public String fullKey(String prefix) {
        return prefixed ? prefix + ":" + relKey : relKey;
    }

    public String getRelKey() {
        return relKey;
    }
}
