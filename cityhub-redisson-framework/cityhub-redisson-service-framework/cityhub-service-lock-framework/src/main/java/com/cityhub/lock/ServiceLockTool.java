package com.cityhub.lock;

import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lockinfo.LockInfoHandle;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 构造指定业务资源的 Redisson 锁，统一等待上限和事务解锁时机
 * @author:FengXiyan
 */
public class ServiceLockTool {
    private final RedissonClient redisson;
    private final LockInfoHandle lockNames;

    public ServiceLockTool(RedissonClient redisson, LockInfoHandle lockNames) {
        this.redisson = redisson;
        this.lockNames = lockNames;
    }

    public RLock getLock(LockType type, String name, long id) {
        String key = lockNames.simpleGetLockName(name, Long.toString(id));
        return switch (type) {
            case Reentrant -> redisson.getLock(key);
            case Read -> redisson.getReadWriteLock(key).readLock();
            case Write -> redisson.getReadWriteLock(key).writeLock();
        };
    }

    public void acquire(RLock lock) {
        try {
            // 仅限制等待时间，持锁期间由 Redisson 续期。超时不能直接绕过锁查库。
            if (!lock.tryLock(2, TimeUnit.SECONDS)) {
                throw new CityHubFrameException("请求繁忙，请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CityHubFrameException("等待缓存锁时中断", e);
        }
    }

    public void lockForTransaction(RLock lock) {
        lockForTransaction(lock, () -> {});
    }

    /** 业务方法返回时事务尚未提交。持锁直到提交后的失效动作结束，回滚时只解锁。 */
    public void lockForTransaction(RLock lock, Runnable afterCommit) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("缓存关联写入必须在事务内执行");
        }
        acquire(lock);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                afterCommit.run();
            }

            @Override
            public void afterCompletion(int status) {
                lock.unlock();
            }
        });
    }
}
