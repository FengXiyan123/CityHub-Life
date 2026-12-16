package com.cityhub.config;

import com.cityhub.delay.ConsumerTask;
import com.cityhub.delay.DelayQueueContext;
import com.cityhub.delay.DelayQueueInitHandler;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 复用现有字符串模板提供 Redis 延迟队列
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedisAutoConfiguration.class)
@ConditionalOnBean(StringRedisTemplate.class)
@EnableConfigurationProperties(DelayQueueProperties.class)
public class DelayQueueAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    DelayQueueContext delayQueueContext(StringRedisTemplate redis, DelayQueueProperties properties) {
        return new DelayQueueContext(redis, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    DelayQueueInitHandler delayQueueInitHandler(List<ConsumerTask> tasks, DelayQueueContext queue,
            DelayQueueProperties properties, ObjectProvider<MeterRegistry> meters) {
        return new DelayQueueInitHandler(tasks, queue, properties, meters.getIfAvailable());
    }
}
