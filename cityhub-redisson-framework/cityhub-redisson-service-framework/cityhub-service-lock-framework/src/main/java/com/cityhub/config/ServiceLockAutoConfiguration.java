package com.cityhub.config;

import com.cityhub.lock.ServiceLockTool;
import com.cityhub.lock.aspect.ServiceLockAspect;
import com.cityhub.lock.factory.ServiceLockFactory;
import com.cityhub.lockinfo.LockInfoHandle;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * @program:CityHub-Life重构版
 * @description: 将业务锁工具接入公共锁名解析器
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedissonCommonAutoConfiguration.class)
@ConditionalOnBean(RedissonClient.class)
public class ServiceLockAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    ServiceLockFactory serviceLockFactory(RedissonClient client) {
        return new ServiceLockFactory(client);
    }

    @Bean
    @ConditionalOnMissingBean
    ServiceLockTool serviceLockTool(ServiceLockFactory factory, LockInfoHandle names) {
        return new ServiceLockTool(factory, names);
    }

    @Bean
    @ConditionalOnMissingBean
    ServiceLockAspect serviceLockAspect(LockInfoHandle names, ServiceLockFactory factory, ServiceLockTool locks) {
        return new ServiceLockAspect(names, factory, locks);
    }
}
