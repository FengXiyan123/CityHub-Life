package com.cityhub.config;

import com.cityhub.dto.Result;
import com.cityhub.handle.RedissonDataHandle;
import com.cityhub.lockinfo.LockInfoHandle;
import com.cityhub.utils.UserHolder;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 记录管理操作结果，防止重复建店、建券和重复触发任务
 * @author:FengXiyan
 */
@Aspect
@Component
@RequiredArgsConstructor
public class AdminOperationAspect {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private static final JsonMapper JSON = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private final HttpServletRequest request;
    private final RedissonDataHandle redis;
    private final LockInfoHandle lockNames;

    @Around(value = "@annotation(operation)", argNames = "point,operation")
    public Object execute(ProceedingJoinPoint point, AdminOperation operation) throws Throwable {
        Long operator = UserHolder.getUser().getId();
        String action = point.getSignature().toShortString();
        String requestId = request.getHeader("Idempotency-Key");
        boolean explicit = StringUtils.hasText(requestId);
        String outcome = "failed";
        try {
            if (explicit || operation.preventRepeat()) {
                // 使用绑定后的入参，避免 JSON 字段顺序不同造成重复创建。
                byte[] payload = explicit ? requestId.getBytes(StandardCharsets.UTF_8)
                        : JSON.writeValueAsBytes(point.getArgs());
                String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
                String key = lockNames.simpleGetLockName("admin", operator.toString(), action, digest);
                if (!redis.setIfAbsent(key, "1", explicit ? 86400 : 10, TimeUnit.SECONDS)) {
                    outcome = "duplicate";
                    return Result.fail("管理操作已提交，请勿重复提交");
                }
            }
            Result<?> result = (Result<?>) point.proceed();
            outcome = Boolean.TRUE.equals(result.getSuccess()) ? "success" : "rejected";
            return result;
        } finally {
            AUDIT.info("管理操作 operator={} action={} result={}", operator, action, outcome);
        }
    }
}
