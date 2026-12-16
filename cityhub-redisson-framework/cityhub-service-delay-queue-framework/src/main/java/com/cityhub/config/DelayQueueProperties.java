package com.cityhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @program:CityHub-Life重构版
 * @description: 同一主题的所有实例必须使用相同分片数，消费线程数可独立调整
 * @author:FengXiyan
 */
@ConfigurationProperties("delay.queue")
public record DelayQueueProperties(@DefaultValue("5") int isolationRegionCount,
                                   @DefaultValue("2") int workersPerTopic,
                                   @DefaultValue("50") int batchSize,
                                   @DefaultValue("60000") long visibilityMs,
                                   @DefaultValue("5000") long retryMs) {
    public DelayQueueProperties {
        if (isolationRegionCount < 1 || workersPerTopic < 1 || batchSize < 1 || visibilityMs < 1 || retryMs < 1) {
            throw new IllegalArgumentException("延迟队列分片、线程、批量大小及超时配置必须为正数");
        }
    }
}
