package com.cityhub.redis.config;

import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisCacheImpl;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 使用应用的字符串模板装配缓存，允许业务替换默认实现
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedisAutoConfiguration.class)
@ConditionalOnBean(StringRedisTemplate.class)
public class RedisCacheAutoConfig {
    @Bean
    @ConditionalOnMissingBean(RedisCache.class)
    RedisCacheImpl redisCache(StringRedisTemplate redis, @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        return new RedisCacheImpl(redis, prefix);
    }
}
