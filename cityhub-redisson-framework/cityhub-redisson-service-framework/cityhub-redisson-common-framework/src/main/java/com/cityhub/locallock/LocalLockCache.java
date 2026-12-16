package com.cityhub.locallock;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import java.util.concurrent.locks.ReentrantLock;

/**
 * @program:CityHub-Life重构版
 * @description: 进程内按资源名复用互斥锁
 * @author:FengXiyan
 */
public class LocalLockCache {
    // 持有或等待锁的线程保留强引用；避免定时淘汰让同一资源出现两把活跃的锁。
    private final Cache<String, ReentrantLock> locks = Caffeine.newBuilder().weakValues().build();

    public ReentrantLock getLock(String key, boolean fair) {
        return locks.get(key, ignored -> new ReentrantLock(fair));
    }
}
