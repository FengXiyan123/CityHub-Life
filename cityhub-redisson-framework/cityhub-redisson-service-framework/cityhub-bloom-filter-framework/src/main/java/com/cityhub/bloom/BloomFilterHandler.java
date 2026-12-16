package com.cityhub.bloom;

import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;

import java.util.List;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/**
 * @program:CityHub-Life重构版
 * @description: 分批加载正整数 ID，预热未完成或位图丢失时放行到下一层
 * @author:FengXiyan
 */
public final class BloomFilterHandler {
    private static final String LOADED = "warmup-complete";
    private final RBloomFilter<String> filter;
    private final long capacity;
    private final double probability;
    private volatile boolean ready;

    public BloomFilterHandler(RedissonClient redis, String name, long capacity, double probability) {
        this.filter = redis.getBloomFilter(name, StringCodec.INSTANCE);
        this.capacity = capacity;
        this.probability = probability;
    }

    /** 每页只取大于游标的 ID；即使重启也补入离线期间新增的数据。 */
    public void warmup(LongFunction<List<Long>> nextPage) {
        warmup(nextPage, Long::longValue, Long::longValue);
    }

    public synchronized <T> void warmup(LongFunction<List<T>> nextPage, ToLongFunction<T> cursor, ToLongFunction<T> id) {
        ready = false;
        filter.tryInit(capacity, probability);
        long last = 0;
        while (true) {
            List<T> ids = nextPage.apply(last);
            if (ids.isEmpty()) {
                break;
            }
            long next = cursor.applyAsLong(ids.get(ids.size() - 1));
            if (next <= last) {
                throw new IllegalStateException("布隆过滤器预热游标未前进：" + last);
            }
            filter.add(ids.stream().map(row -> Long.toString(id.applyAsLong(row))).toList());
            last = next;
        }
        filter.add(LOADED);
        ready = true;
    }

    public boolean contains(long id) {
        // 标记随位图一起丢失，防止 Redis 清空后仅加入少量新 ID 就误拦所有旧数据。
        return !ready || filter.contains(Long.toString(id)) || !filter.contains(LOADED);
    }

    public void add(long id) {
        filter.add(Long.toString(id));
    }
}
