package com.cityhub.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @program:CityHub-Life重构版
 * @description: 仅在显式配置时覆盖 Redisson 自带的线程数
 * @author:FengXiyan
 */
@ConfigurationProperties("spring.redis.redisson")
public record RedissonBaseProperties(Integer threads, Integer nettyThreads) {
    public RedissonBaseProperties {
        if ((threads != null && threads < 0) || (nettyThreads != null && nettyThreads < 0)) {
            throw new IllegalArgumentException("Redisson 线程数不能为负数");
        }
    }
}
