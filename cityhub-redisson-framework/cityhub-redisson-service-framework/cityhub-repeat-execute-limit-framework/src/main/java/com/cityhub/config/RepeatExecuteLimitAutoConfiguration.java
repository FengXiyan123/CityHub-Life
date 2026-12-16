package com.cityhub.config;

import com.cityhub.handle.RedissonDataHandle;
import com.cityhub.locallock.LocalLockCache;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.lock.factory.ServiceLockFactory;
import com.cityhub.lockinfo.LockInfoHandle;
import com.cityhub.repeatexecutelimit.aspect.RepeatExecuteLimitAspect;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * @program:CityHub-Life重构版
 * @description: 复用已有的本地锁、分布式锁与字符串读写组件
 * @author:FengXiyan
 */
@AutoConfiguration(after = ServiceLockAutoConfiguration.class)
@ConditionalOnBean({ServiceLockTool.class, RedissonDataHandle.class})
public class RepeatExecuteLimitAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    RepeatExecuteLimitAspect repeatExecuteLimitAspect(LockInfoHandle names, LocalLockCache localLocks,
            ServiceLockFactory factory, ServiceLockTool locks, RedissonDataHandle redis) {
        return new RepeatExecuteLimitAspect(names, localLocks, factory, locks, redis);
    }
}
