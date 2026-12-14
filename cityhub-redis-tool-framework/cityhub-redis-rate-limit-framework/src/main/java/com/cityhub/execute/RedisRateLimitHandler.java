package com.cityhub.execute;

import com.cityhub.config.SeckillRateLimitConfigProperties;
import com.cityhub.config.SeckillRateLimitConfigProperties.EndpointLimit;
import com.cityhub.enums.BaseCode;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.operate.SlidingRateLimitOperate;
import com.cityhub.operate.TokenBucketRateLimitOperate;
import com.cityhub.ratelimit.extension.RateLimitContext;
import com.cityhub.ratelimit.extension.RateLimitEventListener;
import com.cityhub.ratelimit.extension.RateLimitPenaltyPolicy;
import com.cityhub.ratelimit.extension.RateLimitScene;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.ArrayList;
import java.util.List;

import static com.cityhub.enums.BaseCode.SECKILL_RATE_LIMIT_IP_EXCEEDED;
import static com.cityhub.enums.BaseCode.SECKILL_RATE_LIMIT_USER_EXCEEDED;
import static com.cityhub.redis.RedisKeyBuild.createRedisKey;

/**
 * @program:CityHub-Life重构版
 * @description: 按券和入口场景执行 IP、用户两级限流，统一处理封禁与指标
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
@EnableConfigurationProperties(SeckillRateLimitConfigProperties.class)
public class RedisRateLimitHandler implements RateLimitHandler {
    private final RedisCache redisCache;
    private final SeckillRateLimitConfigProperties properties;
    private final RateLimitEventListener events;
    private final RateLimitPenaltyPolicy penaltyPolicy;
    private final TokenBucketRateLimitOperate tokenBucketRateLimitOperate;
    private final SlidingRateLimitOperate slidingRateLimitOperate;

    @Override
    public void execute(Long voucherId, Long userId, RateLimitScene scene) {
        if (voucherId == null || voucherId <= 0) {
            throw new CityHubFrameException("优惠券 ID 无效");
        }
        if (userId == null || userId <= 0) {
            throw new CityHubFrameException(BaseCode.USER_NOT_EXIST);
        }
        String ip = resolveClientIp();
        if (properties.getUserWhitelist().contains(userId)
                || (ip != null && properties.getIpWhitelist().contains(ip))) {
            return;
        }

        EndpointLimit limit = switch (scene) {
            case ISSUE_TOKEN -> properties.getIssue();
            case SECKILL_ORDER -> properties.getSeckill();
        };
        RateLimitContext context = new RateLimitContext(voucherId, userId, ip, scene,
                properties.isEnableSlidingWindow(), limit);
        events.onBeforeExecute(context);
        checkBans(context);

        // 每个入口只执行一次脚本。无 Web 上下文时仅传用户键，仍按用户阈值判断。
        List<RedisKeyBuild> keys = buildRateLimitKeys(context);
        String[] args = {limit.getIpWindowMillis().toString(), limit.getIpMaxAttempts().toString(),
                limit.getUserWindowMillis().toString(), limit.getUserMaxAttempts().toString()};
        Long result = context.sliding() ? slidingRateLimitOperate.execute(keys, args)
                : tokenBucketRateLimitOperate.execute(keys, args);
        if (result == null) {
            throw new CityHubFrameException("限流服务暂不可用");
        }
        BaseCode code = BaseCode.getRc(result.intValue());
        if (code == BaseCode.SUCCESS) {
            events.onAllowed(context);
            return;
        }
        if (code == SECKILL_RATE_LIMIT_IP_EXCEEDED || code == SECKILL_RATE_LIMIT_USER_EXCEEDED) {
            events.onBlocked(context, code);
            penaltyPolicy.apply(context, code);
            throw new CityHubFrameException(code);
        }
        throw new CityHubFrameException("限流服务返回未知状态");
    }

    private String resolveClientIp() {
        // 由容器处理可信代理链，业务层不直接信任客户端提供的转发头。
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            String address = attrs.getRequest().getRemoteAddr();
            return address == null || address.isBlank() ? null : address;
        }
        return null;
    }

    private void checkBans(RateLimitContext context) {
        if (context.clientIp() != null && redisCache.hasKey(createRedisKey(
                RedisKeyManage.SECKILL_BLOCK_IP_TAG_KEY, context.voucherId(), context.clientIp()))) {
            events.onBlocked(context, SECKILL_RATE_LIMIT_IP_EXCEEDED);
            throw new CityHubFrameException(SECKILL_RATE_LIMIT_IP_EXCEEDED);
        }
        if (redisCache.hasKey(createRedisKey(RedisKeyManage.SECKILL_BLOCK_USER_TAG_KEY,
                context.voucherId(), context.userId()))) {
            events.onBlocked(context, SECKILL_RATE_LIMIT_USER_EXCEEDED);
            throw new CityHubFrameException(SECKILL_RATE_LIMIT_USER_EXCEEDED);
        }
    }

    private List<RedisKeyBuild> buildRateLimitKeys(RateLimitContext context) {
        List<RedisKeyBuild> keys = new ArrayList<>(2);
        if (context.clientIp() != null) {
            RedisKeyManage ipKey = context.sliding() ? RedisKeyManage.SECKILL_LIMIT_IP_SW_TAG_KEY
                    : RedisKeyManage.SECKILL_LIMIT_IP_TB_TAG_KEY;
            keys.add(createRedisKey(ipKey, context.voucherId(), context.scene(), context.clientIp()));
        }
        RedisKeyManage userKey = context.sliding() ? RedisKeyManage.SECKILL_LIMIT_USER_SW_TAG_KEY
                : RedisKeyManage.SECKILL_LIMIT_USER_TB_TAG_KEY;
        keys.add(createRedisKey(userKey, context.voucherId(), context.scene(), context.userId()));
        return keys;
    }
}
