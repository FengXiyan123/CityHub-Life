package com.cityhub.repeatexecutelimit.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @program:CityHub-Life重构版
 * @description: 拦截同一业务键的并发提交，方法抛出异常或事务回滚时允许重试
 * @author:FengXiyan
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RepeatExecuteLimit {
    String name();
    String[] keys();
    /** 正常返回视为成功，成功标记保留秒数为 0 时只拦截执行中的请求。 */
    long durationTime() default 0;
    String message() default "提交频繁，请稍后重试";
}
