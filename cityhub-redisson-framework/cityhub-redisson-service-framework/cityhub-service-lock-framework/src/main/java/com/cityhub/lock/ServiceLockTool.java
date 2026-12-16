package com.cityhub.lock;

import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.factory.ServiceLockFactory;
import com.cityhub.lockinfo.LockInfoHandle;
import org.redisson.api.RLock;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Lock;
import java.util.function.Supplier;

/**
 * @program:CityHub-Life重构版
 * @description: 构造指定业务资源的 Redisson 锁，统一等待上限和事务解锁时机
 * @author:FengXiyan
 */
public class ServiceLockTool {
    private final ServiceLockFactory factory;
    private final LockInfoHandle lockNames;

    public ServiceLockTool(ServiceLockFactory factory, LockInfoHandle lockNames) {
        this.factory = factory;
        this.lockNames = lockNames;
    }

    public RLock getLock(LockType type, String name, long id) {
        String key = lockNames.simpleGetLockName(name, Long.toString(id));
        return factory.getLock(type, key);
    }

    public void acquire(RLock lock) {
        if (!tryAcquire(lock, 2, TimeUnit.SECONDS)) {
            throw new CityHubFrameException("请求繁忙，请稍后重试");
        }
    }

    public boolean tryAcquire(RLock lock, long waitTime, TimeUnit unit) {
        if (waitTime < 0) {
            throw new IllegalArgumentException("等待锁的时间不能为负数");
        }
        try {
            // 不显式指定租期，业务运行期间由 Redisson 看门狗续期。
            return lock.tryLock(waitTime, unit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CityHubFrameException("等待业务锁时中断", e);
        }
    }

    public <T> T execute(LockType type, String name, long id, Supplier<T> action) {
        RLock lock = getLock(type, name, id);
        acquire(lock);
        try {
            return action.get();
        } finally {
            releaseAfterTransaction(lock);
        }
    }

    /** 代理方法加入外层事务时，该方法返回不代表事务已结束。 */
    public void releaseAfterTransaction(Lock lock) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            registerUnlock(lock, () -> {});
        } else {
            lock.unlock();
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
        registerUnlock(lock, afterCommit);
    }

    private void registerUnlock(Lock lock, Runnable afterCommit) {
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
