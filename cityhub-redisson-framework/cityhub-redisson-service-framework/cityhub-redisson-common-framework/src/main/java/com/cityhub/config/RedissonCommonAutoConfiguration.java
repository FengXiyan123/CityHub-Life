package com.cityhub.config;

import com.cityhub.handle.RedissonDataHandle;
import com.cityhub.locallock.LocalLockCache;
import com.cityhub.lockinfo.LockInfoHandle;
import org.redisson.api.RedissonClient;
import org.redisson.spring.starter.RedissonAutoConfigurationCustomizer;
import org.redisson.spring.starter.RedissonAutoConfigurationV2;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 复用 Starter 创建的客户端，避免重复连接或覆盖原有 Redis 拓扑配置
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedissonAutoConfigurationV2.class)
@EnableConfigurationProperties(RedissonBaseProperties.class)
public class RedissonCommonAutoConfiguration {
    @Bean
    RedissonAutoConfigurationCustomizer cityHubRedissonCustomizer(RedissonBaseProperties properties) {
        return config -> {
            if (properties.threads() != null) {
                config.setThreads(properties.threads());
            }
            if (properties.nettyThreads() != null) {
                config.setNettyThreads(properties.nettyThreads());
            }
        };
    }

    @Bean
    @ConditionalOnBean(RedissonClient.class)
    @ConditionalOnMissingBean
    RedissonDataHandle redissonDataHandle(RedissonClient client) {
        return new RedissonDataHandle(client);
    }

    @Bean
    @ConditionalOnMissingBean
    LocalLockCache localLockCache() {
        return new LocalLockCache();
    }

    @Bean
    @ConditionalOnMissingBean
    LockInfoHandle lockInfoHandle(@Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        return new LockInfoHandle(prefix);
    }
}
