package com.cityhub.config;

import com.cityhub.delay.DelayQueueContext;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * @program:CityHub-Life重构版
 * @description: 复用现有字符串模板提供 Redis 延迟队列
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedisAutoConfiguration.class)
@ConditionalOnBean(StringRedisTemplate.class)
public class DelayQueueAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    DelayQueueContext delayQueueContext(StringRedisTemplate redis) {
        return new DelayQueueContext(redis);
    }
}
