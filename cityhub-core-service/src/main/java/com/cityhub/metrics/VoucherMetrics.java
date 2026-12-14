package com.cityhub.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @program:CityHub-Life重构版
 * @description: 券务计数器只使用固定结果标签，监控故障不影响业务
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VoucherMetrics {
    private final MeterRegistry registry;

    public void count(String operation, String result) {
        try {
            registry.counter("seckill_" + operation, "result", result).increment();
        } catch (RuntimeException ex) {
            log.warn("券务指标记录失败 operation={}", operation, ex);
        }
    }
}
