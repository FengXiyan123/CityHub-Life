package com.cityhub.operate;

import com.cityhub.enums.SubscribeStatus;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.*;

/**
 * @program:CityHub-Life重构版
 * @description: 原子维护同一张券的订阅集合、排队顺序和用户状态
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class VoucherSubscribeOperate {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("lua/voucherSubscription.lua"));
        SCRIPT.setResultType(Long.class);
    }

    private final RedisCache redisCache;
    private final StringRedisTemplate redis;

    @Value("${seckill.subscription.retry-delay-ms:5000}")
    private long retryDelay;

    /** 同券只登记一次，持续失败时每个延迟周期至多触发一轮分配。 */
    public void retryLater(long voucherId) {
        String queue = redisCache.fullKey(createRedisKey(SECKILL_SUBSCRIBE_ZSET_TAG_KEY, voucherId));
        if (Boolean.TRUE.equals(redis.hasKey(queue))) {
            redis.opsForZSet().addIfAbsent(retryKey(), Long.toString(voucherId),
                    System.currentTimeMillis() + Math.max(500, retryDelay));
        }
    }

    public String retryKey() {
        return redisCache.fullKey(createRedisKey(SECKILL_ALLOCATION_RETRY, 0));
    }

    public int subscribe(long voucherId, long userId, LocalDateTime endTime) {
        return change("subscribe", voucherId, userId, endTime);
    }

    public void unsubscribe(long voucherId, long userId) {
        change("unsubscribe", voucherId, userId, null);
    }

    public void purchased(long voucherId, long userId, LocalDateTime endTime) {
        change("success", voucherId, userId, endTime);
    }

    public int status(long voucherId, long userId) {
        String key = redisCache.fullKey(createRedisKey(SECKILL_SUBSCRIBE_STATUS_TAG_KEY, voucherId));
        String value = redis.<String, String>opsForHash().get(key, Long.toString(userId));
        return value == null ? SubscribeStatus.UNSUBSCRIBED.getCode() : Integer.parseInt(value);
    }

    private int change(String action, long voucherId, long userId, LocalDateTime endTime) {
        List<RedisKeyBuild> keys = List.of(createRedisKey(SECKILL_SUBSCRIBE_USER_TAG_KEY, voucherId),
                createRedisKey(SECKILL_SUBSCRIBE_ZSET_TAG_KEY, voucherId),
                createRedisKey(SECKILL_SUBSCRIBE_STATUS_TAG_KEY, voucherId),
                createRedisKey(SECKILL_STOCK_TAG_KEY, voucherId),
                createRedisKey(SECKILL_SUBSCRIBE_SEQUENCE_TAG_KEY, voucherId));
        long deadline = endTime == null ? 0 : endTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return Math.toIntExact(redisCache.execute(SCRIPT, keys, action, Long.toString(userId), Long.toString(deadline)));
    }
}
