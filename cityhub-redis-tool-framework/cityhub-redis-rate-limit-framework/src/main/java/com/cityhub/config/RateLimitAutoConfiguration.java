package com.cityhub.config;

import com.cityhub.execute.RateLimitHandler;
import com.cityhub.execute.RedisRateLimitHandler;
import com.cityhub.operate.SlidingRateLimitOperate;
import com.cityhub.operate.TokenBucketRateLimitOperate;
import com.cityhub.ratelimit.extension.MetricsRateLimitEventListener;
import com.cityhub.ratelimit.extension.RateLimitEventListener;
import com.cityhub.ratelimit.extension.RateLimitPenaltyPolicy;
import com.cityhub.ratelimit.extension.ThresholdPenaltyPolicy;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.config.RedisCacheAutoConfig;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * @program:CityHub-Life重构版
 * @description: 装配入口限流、指标和可选处罚策略，访问令牌的签发与核销留在券务服务
 * @author:FengXiyan
 */
@AutoConfiguration(after = RedisCacheAutoConfig.class)
@ConditionalOnBean(RedisCache.class)
@EnableConfigurationProperties(SeckillRateLimitConfigProperties.class)
public class RateLimitAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    SlidingRateLimitOperate slidingRateLimitOperate(RedisCache cache) {
        return new SlidingRateLimitOperate(cache);
    }

    @Bean
    @ConditionalOnMissingBean
    TokenBucketRateLimitOperate tokenBucketRateLimitOperate(RedisCache cache) {
        return new TokenBucketRateLimitOperate(cache);
    }

    @Bean
    @ConditionalOnMissingBean
    RateLimitEventListener rateLimitEventListener(ObjectProvider<MeterRegistry> registries) {
        MeterRegistry registry = registries.getIfAvailable();
        return registry == null ? new RateLimitEventListener() {} : new MetricsRateLimitEventListener(registry);
    }

    @Bean
    @ConditionalOnMissingBean
    RateLimitPenaltyPolicy rateLimitPenaltyPolicy(RedisCache cache, SeckillRateLimitConfigProperties properties) {
        return properties.isEnablePenalty() ? new ThresholdPenaltyPolicy(cache, properties) : (context, code) -> {};
    }

    @Bean
    @ConditionalOnMissingBean(RateLimitHandler.class)
    RedisRateLimitHandler redisRateLimitHandler(RedisCache cache, SeckillRateLimitConfigProperties properties,
            RateLimitEventListener listener, RateLimitPenaltyPolicy policy,
            TokenBucketRateLimitOperate bucket, SlidingRateLimitOperate sliding) {
        return new RedisRateLimitHandler(cache, properties, listener, policy, bucket, sliding);
    }
}
