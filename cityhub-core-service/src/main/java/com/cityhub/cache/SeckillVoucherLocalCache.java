package com.cityhub.cache;

import com.cityhub.model.SeckillVoucherFullModel;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀券本地快照和空值标记，按活动结束时间过期，读操作不续期
 * @author:FengXiyan
 */
@Component
public class SeckillVoucherLocalCache {
    // 漏收失效广播时，单个实例最多再保留 60 秒旧快照。
    private static final Duration MAX_TTL = Duration.ofSeconds(60);
    private final Cache<String, SeckillVoucherFullModel> cache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfter(new VoucherExpiry())
            .build();

    public SeckillVoucherFullModel get(String key) {
        SeckillVoucherFullModel value = cache.getIfPresent(key);
        return value == null ? null : copy(value);
    }

    public void put(String key, SeckillVoucherFullModel value) {
        cache.put(key, copy(value));
    }

    public void invalidate(String key) {
        cache.invalidate(key);
    }

    // 调用方可能修改返回模型，读和写两侧都不能共享可变对象。
    private static SeckillVoucherFullModel copy(SeckillVoucherFullModel value) {
        SeckillVoucherFullModel snapshot = new SeckillVoucherFullModel();
        BeanUtils.copyProperties(value, snapshot);
        return snapshot;
    }

    private static class VoucherExpiry implements Expiry<String, SeckillVoucherFullModel> {
        @Override
        public long expireAfterCreate(String key, SeckillVoucherFullModel value, long now) {
            if (value.getEndTime() == null) {
                return MAX_TTL.toNanos();
            }
            Duration remaining = Duration.between(LocalDateTime.now(), value.getEndTime());
            if (remaining.isNegative() || remaining.isZero()) {
                return Duration.ofSeconds(1).toNanos();
            }
            return remaining.compareTo(MAX_TTL) < 0 ? remaining.toNanos() : MAX_TTL.toNanos();
        }

        @Override
        public long expireAfterUpdate(String key, SeckillVoucherFullModel value, long now, long ttl) {
            return Math.min(ttl, expireAfterCreate(key, value, now));
        }

        @Override
        public long expireAfterRead(String key, SeckillVoucherFullModel value, long now, long ttl) {
            return ttl;
        }
    }
}
