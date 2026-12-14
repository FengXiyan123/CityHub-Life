package com.cityhub.redis;

/**
 * @program:CityHub-Life重构版
 * @description: 生成本地缓存与 Redis 共用的业务键，环境前缀由 RedisCache 添加
 * @author:FengXiyan
 */
public final class RedisKeyBuild {
    private final String relKey;

    private RedisKeyBuild(String relKey) {
        this.relKey = relKey;
    }

    public static RedisKeyBuild createRedisKey(RedisKeyManage type, long id) {
        return new RedisKeyBuild(type.format(id));
    }

    /** 附加场景和身份维度，不改变券 ID 所在的 Hash Tag。 */
    public static RedisKeyBuild createRedisKey(RedisKeyManage type, long id, Object... dimensions) {
        StringBuilder key = new StringBuilder(type.format(id));
        for (Object dimension : dimensions) {
            key.append(':').append(java.util.Objects.requireNonNull(dimension));
        }
        return new RedisKeyBuild(key.toString());
    }

    public String getRelKey() {
        return relKey;
    }
}
