package com.cityhub.redis;

/**
 * @program:CityHub-Life重构版
 * @description: 详情、空值和库存的 Redis 键模板，不含环境前缀
 * @author:FengXiyan
 */
public enum RedisKeyManage {
    CACHE_SHOP_KEY("cache:shop:%s"),
    CACHE_SHOP_KEY_NULL("cache:shop_null:%s"),

    // 同一券的三个键使用相同的 Hash Tag，支持在 Redis Cluster 中一次删除。
    SECKILL_VOUCHER_TAG_KEY("seckill:voucher:{%s}"),
    SECKILL_VOUCHER_NULL_TAG_KEY("seckill:voucher_null:{%s}"),
    SECKILL_STOCK_TAG_KEY("seckill:stock:{%s}");

    private final String template;

    RedisKeyManage(String template) {
        this.template = template;
    }

    String format(long id) {
        return template.replace("%s", Long.toString(id));
    }
}
