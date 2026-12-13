package com.cityhub.redis;

/**
 * @program:CityHub-Life重构版
 * @description: 详情、空值和库存的 Redis 键模板，不含环境前缀
 * @author:FengXiyan
 */
public enum RedisKeyManage {
    CACHE_SHOP_KEY("cache:shop:%s"),
    CACHE_SHOP_KEY_NULL("cache:shop_null:%s"),

    // 同一券的所有抢购键使用相同的 Hash Tag，Lua 才能在同一 Redis Cluster 槽内执行。
    SECKILL_VOUCHER_TAG_KEY("seckill:voucher:{%s}"),
    SECKILL_VOUCHER_NULL_TAG_KEY("seckill:voucher_null:{%s}"),
    SECKILL_STOCK_TAG_KEY("seckill:stock:{%s}"),
    SECKILL_USER_TAG_KEY("seckill:user:{%s}"),
    SECKILL_TRACE_LOG_TAG_KEY("seckill:trace:log:{%s}"),
    SECKILL_PENDING_TAG_KEY("seckill:pending:{%s}"),
    SECKILL_ROLLBACK_ALERT_DEDUP_KEY("seckill:rollback:alert:%s"),
    DB_SECKILL_ORDER_KEY("seckill:order:%s");

    private final String template;

    RedisKeyManage(String template) {
        this.template = template;
    }

    String format(long id) {
        return template.replace("%s", Long.toString(id));
    }
}
