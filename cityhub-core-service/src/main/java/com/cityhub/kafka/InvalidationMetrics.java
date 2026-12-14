package com.cityhub.kafka;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @program:CityHub-Life重构版
 * @description: 隔离监控故障，避免指标上报打断消息重试和消费
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InvalidationMetrics {
    private final MeterRegistry registry;

    public void count(String name, String... tags) {
        try {
            registry.counter("seckill_invalidation_" + name, tags).increment();
        } catch (RuntimeException ex) {
            log.warn("记录失效指标失败 name={}", name, ex);
        }
    }
}
