package com.cityhub.repeatexecutelimit.aspect;

import com.cityhub.handle.RedissonDataHandle;
import com.cityhub.locallock.LocalLockCache;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.lock.factory.ServiceLockFactory;
import com.cityhub.lockinfo.LockInfoHandle;
import com.cityhub.repeatexecutelimit.RepeatExecutionException;
import com.cityhub.repeatexecutelimit.annotation.RepeatExecuteLimit;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.redisson.api.RLock;
import org.springframework.core.annotation.Order;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * @program:CityHub-Life重构版
 * @description: 本地先拒绝并发，再用 Redis 公平锁跨实例互斥；成功标记只在提交后写入
 * @author:FengXiyan
 */
@Aspect
@Order(-11)
@RequiredArgsConstructor
public class RepeatExecuteLimitAspect {
    private final LockInfoHandle names;
    private final LocalLockCache localLocks;
    private final ServiceLockFactory factory;
    private final ServiceLockTool locks;
    private final RedissonDataHandle redis;

    @Around(value = "@annotation(limit)", argNames = "point,limit")
    public Object around(ProceedingJoinPoint point, RepeatExecuteLimit limit) throws Throwable {
        if (limit.durationTime() < 0) {
            throw new IllegalArgumentException("防重有效期不能为负数");
        }
        String key = names.getLockName(point, "repeat:" + limit.name(), limit.keys());
        String marker = "success:" + key;
        checkSuccess(marker, limit);
        ReentrantLock local = localLocks.getLock(key, true);
        if (local.isHeldByCurrentThread() || !local.tryLock()) {
            throw new RepeatExecutionException(limit.message());
        }
        try {
            RLock lock = factory.getLock(LockType.Fair, key);
            if (!locks.tryAcquire(lock, 0, TimeUnit.SECONDS)) {
                throw new RepeatExecutionException(limit.message());
            }
            try {
                checkSuccess(marker, limit);
                Object result = point.proceed();
                if (limit.durationTime() > 0) {
                    markSuccess(marker, limit.durationTime());
                }
                return result;
            } finally {
                locks.releaseAfterTransaction(lock);
            }
        } finally {
            // 公平锁本身可重入。外层事务尚未结束时，同一线程的第二次调用也必须被拦截。
            locks.releaseAfterTransaction(local);
        }
    }

    private void checkSuccess(String marker, RepeatExecuteLimit limit) {
        if (limit.durationTime() > 0 && redis.get(marker) != null) {
            throw new RepeatExecutionException(limit.message());
        }
    }

    private void markSuccess(String marker, long seconds) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    redis.set(marker, "1", seconds, TimeUnit.SECONDS);
                }
            });
        } else {
            redis.set(marker, "1", seconds, TimeUnit.SECONDS);
        }
    }
}
