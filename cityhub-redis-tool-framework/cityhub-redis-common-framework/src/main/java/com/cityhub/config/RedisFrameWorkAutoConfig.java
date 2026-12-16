package com.cityhub.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * @program:CityHub-Life重构版
 * @description: 复用已有连接工厂和字符串模板，普通读写与 Lua 统一采用 UTF-8
 * @author:FengXiyan
 */
@AutoConfiguration(before = RedisAutoConfiguration.class,
        afterName = "org.redisson.spring.starter.RedissonAutoConfigurationV2")
public class RedisFrameWorkAutoConfig {
    @Bean({"stringRedisTemplate", "redisToolStringRedisTemplate"})
    @ConditionalOnMissingBean(StringRedisTemplate.class)
    StringRedisTemplate stringRedisTemplate(RedisConnectionFactory factory) {
        return new StringRedisTemplate(factory);
    }
}
