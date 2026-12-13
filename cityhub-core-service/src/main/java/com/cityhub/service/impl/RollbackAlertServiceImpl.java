package com.cityhub.service.impl;

import com.cityhub.entity.RollbackFailureLog;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.IRollbackAlertService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 回滚失败通知服务：用于发送短信/邮件告警（可插拔实现）。
 * @author:FengXiyan
 **/
@Slf4j
@Service
@RequiredArgsConstructor
public class RollbackAlertServiceImpl implements IRollbackAlertService {
    private final RedisCache redisCache;

    @Value("${seckill.rollback.alert.sms.enabled:false}")
    private boolean smsEnabled;

    @Value("${seckill.rollback.alert.email.enabled:false}")
    private boolean emailEnabled;

    @Value("${seckill.rollback.alert.sms.to:}")
    private String smsTo;

    @Value("${seckill.rollback.alert.email.to:}")
    private String emailTo;

    @Value("${seckill.rollback.alert.dedup.window.seconds:300}")
    private long dedupWindowSeconds;



    @Override
    public void sendRollbackAlert(RollbackFailureLog failure) {
        try {
            var key = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_ROLLBACK_ALERT_DEDUP_KEY,
                    failure.getVoucherId());
            if (!redisCache.setIfAbsent(key, "1", dedupWindowSeconds, TimeUnit.SECONDS)) {
                return;
            }
        } catch (RuntimeException ex) {
            // Redis 本身可能就是故障源，此时不能同时压掉告警。
            log.warn("告警去重不可用，直接记录告警");
        }
        log.error("秒杀回滚失败 voucherId={} orderId={} traceId={} attempts={} code={}",
                failure.getVoucherId(), failure.getOrderId(), failure.getTraceId(),
                failure.getRetryAttempts(), failure.getResultCode());
        // 留给短信、邮件服务适配器。当前仅记录通道事件，不输出收件人信息。
        if (smsEnabled && !smsTo.isBlank()) {
            log.warn("[ROLLBACK_SMS] traceId={}", failure.getTraceId());
        }
        if (emailEnabled && !emailTo.isBlank()) {
            log.warn("[ROLLBACK_EMAIL] traceId={}", failure.getTraceId());
        }
    }
}
