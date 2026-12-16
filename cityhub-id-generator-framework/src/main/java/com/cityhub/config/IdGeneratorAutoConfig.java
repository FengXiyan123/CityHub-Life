package com.cityhub.config;

import com.cityhub.toolkit.SnowflakeIdGenerator;
import com.cityhub.toolkit.WorkAndDataCenterIdHandler;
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
 * @description: 每个应用上下文共用一个节点分配器和雪花序列
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedisAutoConfiguration.class)
@ConditionalOnBean(StringRedisTemplate.class)
public class IdGeneratorAutoConfig {
    @Bean
    @ConditionalOnMissingBean
    WorkAndDataCenterIdHandler workAndDataCenterIdHandler(StringRedisTemplate redis,
            @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        return new WorkAndDataCenterIdHandler(redis, prefix);
    }

    @Bean
    @ConditionalOnMissingBean
    SnowflakeIdGenerator snowflakeIdGenerator(WorkAndDataCenterIdHandler nodes) {
        return new SnowflakeIdGenerator(nodes);
    }
}
