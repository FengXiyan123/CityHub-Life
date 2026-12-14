package com.cityhub.service.impl;

import com.cityhub.exception.CityHubFrameException;
import com.cityhub.operate.SeckillAccessTokenOperate;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.ISeckillAccessTokenService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * @program:CityHub-Life重构版
 * @description: 同一用户在同一张券上只有一枚有效通行证，重复领取不续期
 * @author:FengXiyan
 */
@Slf4j
@Service
public class SeckillAccessTokenServiceImpl implements ISeckillAccessTokenService {
    private final SeckillAccessTokenOperate operate;
    private final MeterRegistry metrics;
    private final boolean enabled;
    private final long ttlSeconds;

    public SeckillAccessTokenServiceImpl(SeckillAccessTokenOperate operate, MeterRegistry metrics,
                                         @Value("${seckill.access-token.enabled:true}") boolean enabled,
                                         @Value("${seckill.access-token.ttl-seconds:60}") long ttlSeconds) {
        if (ttlSeconds <= 0) {
            throw new IllegalArgumentException("秒杀访问令牌有效期必须为正数");
        }
        this.operate = operate;
        this.metrics = metrics;
        this.enabled = enabled;
        this.ttlSeconds = ttlSeconds;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String issueAccessToken(Long voucherId, Long userId) {
        RedisKeyBuild key = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_ACCESS_TOKEN_TAG_KEY, voucherId, userId);
        String candidate = UUID.randomUUID().toString().replace("-", "");
        String issued = operate.issue(key, candidate, ttlSeconds);
        if (issued == null || issued.isBlank()) {
            throw new CityHubFrameException("令牌签发失败，请稍后重试");
        }
        count(candidate.equals(issued) ? "issue_success" : "issue_conflict");
        return issued;
    }

    @Override
    public boolean validateAndConsume(Long voucherId, Long userId, String token) {
        RedisKeyBuild key = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_ACCESS_TOKEN_TAG_KEY, voucherId, userId);
        boolean consumed = token != null && token.length() == 32 && operate.validateAndConsume(key, token);
        count(consumed ? "consume_success" : "consume_fail");
        return consumed;
    }

    private void count(String event) {
        try {
            metrics.counter("seckill_access_token_" + event, "component", "service_impl").increment();
        } catch (RuntimeException ex) {
            log.warn("秒杀访问令牌指标上报失败，event={}", event, ex);
        }
    }
}
