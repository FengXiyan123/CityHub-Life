package com.cityhub;

import com.cityhub.execute.RateLimitHandler;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.ratelimit.extension.RateLimitScene;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertThrows;

@EnableAutoConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE,
        classes = RedisRateLimitHandlerTest.class,
        properties = {"prefix.distinction.name=rate-test-${random.uuid}", "rate-limit.user-max-attempts=1"})
class RedisRateLimitHandlerTest {
    
    @Resource
    private RateLimitHandler rateLimitHandler;

    @Test
    void shouldLimitOrdersIndependentlyFromTokenRequests() {
        long userId = 1987041610793484289L;
        rateLimitHandler.execute(1L, userId, RateLimitScene.SECKILL_ORDER);
        assertThrows(CityHubFrameException.class,
                () -> rateLimitHandler.execute(1L, userId, RateLimitScene.SECKILL_ORDER));
        rateLimitHandler.execute(1L, userId, RateLimitScene.ISSUE_TOKEN);
    }
   
}
