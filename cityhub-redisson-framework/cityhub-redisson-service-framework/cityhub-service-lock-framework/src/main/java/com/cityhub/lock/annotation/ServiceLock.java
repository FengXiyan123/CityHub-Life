package com.cityhub.lock.annotation;

import com.cityhub.lock.LockType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 按业务名和方法参数加锁，等待时间不限制持锁时长
 * @author:FengXiyan
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ServiceLock {
    LockType lockType() default LockType.Reentrant;
    String name();
    String[] keys();
    long waitTime() default 2;
    TimeUnit timeUnit() default TimeUnit.SECONDS;
    /** 留空时拒绝执行；自定义方法必须与目标方法参数、返回类型一致。 */
    String customLockTimeoutStrategy() default "";
}
