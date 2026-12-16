package com.cityhub.lock.factory;

import com.cityhub.lock.LockType;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;

/**
 * @program:CityHub-Life重构版
 * @description: 按锁类型创建 Redisson 代理，读锁和写锁共享同一资源名
 * @author:FengXiyan
 */
public class ServiceLockFactory {
    private final RedissonClient redisson;

    public ServiceLockFactory(RedissonClient redisson) {
        this.redisson = redisson;
    }

    public RLock getLock(LockType type, String key) {
        return switch (type) {
            case Reentrant -> redisson.getLock(key);
            case Fair -> redisson.getFairLock(key);
            case Read -> redisson.getReadWriteLock(key).readLock();
            case Write -> redisson.getReadWriteLock(key).writeLock();
        };
    }
}
