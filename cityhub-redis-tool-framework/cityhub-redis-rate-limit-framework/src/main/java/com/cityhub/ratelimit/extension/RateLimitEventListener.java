package com.cityhub.ratelimit.extension;

import com.cityhub.enums.BaseCode;

/**
 * @program:CityHub-Life重构版
 * @description: 限流事件扩展点，无监控组件时无需上报
 * @author:FengXiyan
 */
public interface RateLimitEventListener {
    default void onBeforeExecute(RateLimitContext context) {}
    default void onAllowed(RateLimitContext context) {}
    default void onBlocked(RateLimitContext context, BaseCode code) {}
}
