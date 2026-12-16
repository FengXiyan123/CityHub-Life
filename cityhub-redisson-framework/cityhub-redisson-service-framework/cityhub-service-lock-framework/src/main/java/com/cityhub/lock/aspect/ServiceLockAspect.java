package com.cityhub.lock.aspect;

import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.lock.annotation.ServiceLock;
import com.cityhub.lock.factory.ServiceLockFactory;
import com.cityhub.lockinfo.LockInfoHandle;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.springframework.core.annotation.Order;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * @program:CityHub-Life重构版
 * @description: 先加锁再进入事务，提交、回滚及其同步回调结束后解锁
 * @author:FengXiyan
 */
@Aspect
@Order(-10)
@RequiredArgsConstructor
public class ServiceLockAspect {
    private final LockInfoHandle names;
    private final ServiceLockFactory factory;
    private final ServiceLockTool locks;

    @Around(value = "@annotation(serviceLock)", argNames = "point,serviceLock")
    public Object around(ProceedingJoinPoint point, ServiceLock serviceLock) throws Throwable {
        String key = names.getLockName(point, serviceLock.name(), serviceLock.keys());
        RLock lock = factory.getLock(serviceLock.lockType(), key);
        if (!locks.tryAcquire(lock, serviceLock.waitTime(), serviceLock.timeUnit())) {
            return onTimeout(point, serviceLock.customLockTimeoutStrategy());
        }
        try {
            return point.proceed();
        } finally {
            locks.releaseAfterTransaction(lock);
        }
    }

    private Object onTimeout(ProceedingJoinPoint point, String handler) throws Throwable {
        if (handler.isBlank()) {
            throw new CityHubFrameException("请求繁忙，请稍后重试");
        }
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method fallback = ReflectionUtils.findMethod(point.getTarget().getClass(), handler, signature.getParameterTypes());
        if (fallback == null || handler.equals(signature.getName()) || fallback.getReturnType() != signature.getReturnType()) {
            throw new IllegalStateException("锁超时处理方法配置错误：" + handler);
        }
        ReflectionUtils.makeAccessible(fallback);
        try {
            return fallback.invoke(point.getTarget(), point.getArgs());
        } catch (InvocationTargetException ex) {
            throw ex.getCause();
        }
    }
}
