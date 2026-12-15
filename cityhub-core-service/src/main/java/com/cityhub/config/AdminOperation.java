package com.cityhub.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @program:CityHub-Life重构版
 * @description: 仅允许配置中的管理员调用的业务入口
 * @author:FengXiyan
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminOperation {
    /** 建券、建店和手动任务额外拦截短时间内的相同请求。 */
    boolean preventRepeat() default false;
}
