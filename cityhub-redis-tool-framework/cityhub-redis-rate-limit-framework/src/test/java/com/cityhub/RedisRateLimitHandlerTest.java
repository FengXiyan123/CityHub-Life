package com.cityhub;

import jakarta.annotation.Resource;
import com.cityhub.execute.RateLimitHandler;
import com.cityhub.execute.RedisRateLimitHandler;
import com.cityhub.operate.SlidingRateLimitOperate;
import com.cityhub.operate.TokenBucketRateLimitOperate;
import com.cityhub.ratelimit.extension.RateLimitEventListener;
import com.cityhub.ratelimit.extension.RateLimitPenaltyPolicy;
import com.cityhub.ratelimit.extension.RateLimitScene;
import com.cityhub.redis.RedisCache;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@EnableAutoConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        classes = {RedisRateLimitHandlerTest.class, RedisCache.class, RedisRateLimitHandler.class,
                TokenBucketRateLimitOperate.class, SlidingRateLimitOperate.class,
                RateLimitEventListener.class, RateLimitPenaltyPolicy.class},
        properties = "prefix.distinction.name=rate-test-${random.uuid}")
class RedisRateLimitHandlerTest {
    
    @Resource
    private RateLimitHandler rateLimitHandler;

    @Test
    void test1() throws InterruptedException {
        rateLimitHandler.execute(1L, 1987041610793484289L, RateLimitScene.SECKILL_ORDER);
    }
   
}
