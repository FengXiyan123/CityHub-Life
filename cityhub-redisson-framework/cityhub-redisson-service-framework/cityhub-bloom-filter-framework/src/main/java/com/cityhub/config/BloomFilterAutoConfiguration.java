package com.cityhub.config;

import com.cityhub.bloom.BloomFilterHandler;
import com.cityhub.bloom.BloomFilterHandlerFactory;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.Map;

/**
 * @program:CityHub-Life重构版
 * @description: 按配置注册布隆过滤器，由各业务模块提供预热数据
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedissonCommonAutoConfiguration.class)
@ConditionalOnBean(RedissonClient.class)
@Import(BloomFilterHandlerRegistrar.class)
public class BloomFilterAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    BloomFilterHandlerFactory bloomFilterHandlerFactory(Map<String, BloomFilterHandler> handlers) {
        return new BloomFilterHandlerFactory(handlers);
    }
}
