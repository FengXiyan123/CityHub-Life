package com.cityhub.redis;

/**
 * @program:CityHub-Life重构版
 * @description: 业务 Redis 键模板，不含环境前缀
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
    SECKILL_CLAIM_OWNER_TAG_KEY("seckill:owner:{%s}"),
    SECKILL_USER_LEVEL_MEMBERS_TAG_KEY("seckill:user:level:{%s}:members"),
    SECKILL_SHOP_TOP_BUYERS_UNION_TAG_KEY("seckill:shop:topbuyers:union:{%s}"),
    SECKILL_REMINDER_NOTIFY_DEDUP_KEY("seckill:reminder:notify:dedup:{%s}"),
    SECKILL_TRACE_LOG_TAG_KEY("seckill:trace:log:{%s}"),
    SECKILL_PENDING_TAG_KEY("seckill:pending:{%s}"),
    SECKILL_SUBSCRIBE_USER_TAG_KEY("seckill:subscribe:user:{%s}"),
    SECKILL_SUBSCRIBE_ZSET_TAG_KEY("seckill:subscribe:zset:{%s}"),
    SECKILL_SUBSCRIBE_STATUS_TAG_KEY("seckill:subscribe:status:{%s}"),
    SECKILL_SUBSCRIBE_SEQUENCE_TAG_KEY("seckill:subscribe:sequence:{%s}"),
    SECKILL_SHOP_TOP_BUYERS_DAILY_TAG_KEY("seckill:shop:topbuyers:daily:{%s}"),
    SECKILL_SHOP_BUYER_ORDER_TAG_KEY("seckill:shop:buyer:order:{%s}"),
    SECKILL_AUTO_ISSUE_INBOX("seckill:notify:{%s}"),
    SECKILL_ALLOCATION_RETRY("seckill:allocation:retry"),
    SECKILL_ROLLBACK_ALERT_DEDUP_KEY("seckill:rollback:alert:%s"),
    SECKILL_ACCESS_TOKEN_TAG_KEY("seckill:access:{%s}"),
    SECKILL_LIMIT_IP_TB_TAG_KEY("seckill:limit:tb:ip:{%s}"),
    SECKILL_LIMIT_USER_TB_TAG_KEY("seckill:limit:tb:user:{%s}"),
    SECKILL_LIMIT_IP_SW_TAG_KEY("seckill:limit:sw:ip:{%s}"),
    SECKILL_LIMIT_USER_SW_TAG_KEY("seckill:limit:sw:user:{%s}"),
    SECKILL_BLOCK_IP_TAG_KEY("seckill:block:ip:{%s}"),
    SECKILL_BLOCK_USER_TAG_KEY("seckill:block:user:{%s}"),
    SECKILL_VIOLATION_IP_TAG_KEY("seckill:violation:ip:{%s}"),
    SECKILL_VIOLATION_USER_TAG_KEY("seckill:violation:user:{%s}"),
    DB_SECKILL_ORDER_KEY("seckill:order:%s");

    private final String template;

    RedisKeyManage(String template) {
        this.template = template;
    }

    String format(long id) {
        return template.replace("%s", Long.toString(id));
    }
}
