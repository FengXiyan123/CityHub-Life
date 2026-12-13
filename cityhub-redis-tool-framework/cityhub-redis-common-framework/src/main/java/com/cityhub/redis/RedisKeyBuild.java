package com.cityhub.redis;

/**
 * @program:CityHub-Life重构版
 * @description: 生成本地缓存与 Redis 共用的业务键，环境前缀由 RedisCache 添加
 * @author:FengXiyan
 */
public final class RedisKeyBuild {
    private final String relKey;

    private RedisKeyBuild(RedisKeyManage type, long id) {
        this.relKey = type.format(id);
    }

    public static RedisKeyBuild createRedisKey(RedisKeyManage type, long id) {
        return new RedisKeyBuild(type, id);
    }

    public String getRelKey() {
        return relKey;
    }
}
