package com.cityhub.ratelimit.extension;

import com.cityhub.enums.BaseCode;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * @program:CityHub-Life重构版
 * @description: 限流事件指标。仅使用固定标签，避免用户、IP 或券 ID 造成高基数
 * @author:FengXiyan
 */
@Slf4j
@RequiredArgsConstructor
public class MetricsRateLimitEventListener implements RateLimitEventListener {
    private final MeterRegistry registry;

    @Override
    public void onBeforeExecute(RateLimitContext context) {
        record(context, "attempt");
    }

    @Override
    public void onAllowed(RateLimitContext context) {
        record(context, "allowed");
    }

    @Override
    public void onBlocked(RateLimitContext context, BaseCode code) {
        record(context, code == BaseCode.SECKILL_RATE_LIMIT_IP_EXCEEDED ? "ip_blocked" : "user_blocked");
    }

    private void record(RateLimitContext context, String outcome) {
        try {
            registry.counter("seckill_rate_limit", "scene", context.scene().name(),
                    "algorithm", context.sliding() ? "sliding" : "bucket", "outcome", outcome).increment();
        } catch (RuntimeException ex) {
            log.warn("限流指标上报失败，scene={}", context.scene(), ex);
        }
    }
}
