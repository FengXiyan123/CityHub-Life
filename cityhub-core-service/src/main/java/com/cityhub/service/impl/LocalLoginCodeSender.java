package com.cityhub.service.impl;

import com.cityhub.service.LoginCodeSender;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

import static com.cityhub.utils.RedisConstants.LOGIN_CODE_TTL;

/**
 * @program:CityHub-Life重构版
 * @description: 本地模拟短信收件箱，每个演示手机号只保留最近一条短信
 * @author:FengXiyan
 */
@Component
@Profile({"default", "local"})
@RequiredArgsConstructor
public class LocalLoginCodeSender implements LoginCodeSender {
    private final StringRedisTemplate redis;

    @Override
    public void send(String phone, String code) {
        // 收件箱只模拟投递，登录仍由原验证码脚本校验，不从此处取值。
        redis.opsForValue().set("local:sms:inbox:" + phone, code, LOGIN_CODE_TTL, TimeUnit.MINUTES);
    }
}
