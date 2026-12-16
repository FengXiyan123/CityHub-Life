package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.LoginFormDTO;
import com.cityhub.dto.Result;
import com.cityhub.entity.User;
import com.cityhub.entity.UserInfo;
import com.cityhub.entity.UserPhone;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.UserMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.service.IUserInfoService;
import com.cityhub.service.IUserPhoneService;
import com.cityhub.service.IUserService;
import com.cityhub.service.LoginCodeSender;
import com.cityhub.toolkit.SnowflakeIdGenerator;
import com.cityhub.utils.RegexUtils;
import com.cityhub.utils.SystemConstants;
import com.cityhub.utils.UserHolder;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.LOGIN_CODE_KEY;
import static com.cityhub.redis.RedisKeyManage.LOGIN_COOLDOWN_KEY;
import static com.cityhub.redis.RedisKeyManage.LOGIN_USER_KEY;
import static com.cityhub.redis.RedisKeyManage.USER_SIGN_KEY;
import static com.cityhub.utils.RedisConstants.LOGIN_CODE_TTL;
import static com.cityhub.utils.RedisConstants.LOGIN_USER_TTL;

/**
 * @program:CityHub-Life重构版
 * @description: 用户 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final ZoneId SIGN_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SIGN_MONTH = DateTimeFormatter.ofPattern("yyyyMM");
    private static final DefaultRedisScript<Long> VERIFY = new DefaultRedisScript<>("""
            local code = redis.call('HGET', KEYS[1], 'value')
            if not code then return 0 end
            if code == ARGV[1] then return redis.call('DEL', KEYS[1]) end
            if redis.call('HINCRBY', KEYS[1], 'errors', 1) >= 5 then redis.call('DEL', KEYS[1]) end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> ISSUE = new DefaultRedisScript<>("""
            redis.call('DEL', KEYS[1])
            redis.call('HSET', KEYS[1], 'value', ARGV[1], 'errors', 0)
            return redis.call('EXPIRE', KEYS[1], ARGV[2])
            """, Long.class);
    private static final DefaultRedisScript<Long> SESSION = new DefaultRedisScript<>("""
            redis.call('HSET', KEYS[1], 'id', ARGV[1], 'nickName', ARGV[2], 'icon', ARGV[3])
            return redis.call('EXPIRE', KEYS[1], ARGV[4])
            """, Long.class);

    private final SnowflakeIdGenerator idGenerator;
    private final IUserInfoService userInfoService;
    private final IUserPhoneService userPhoneService;
    private final ServiceLockTool locks;
    private final RedisCache redis;
    private final ObjectProvider<LoginCodeSender> senders;

    @Override
    public Result<String> sendCode(String phone, HttpSession session) {
        if (RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("手机号格式错误");
        }
        LoginCodeSender sender = senders.getIfAvailable();
        if (sender == null) {
            return Result.fail("短信通道尚未配置");
        }
        if (!redis.setIfAbsent(createRedisKey(LOGIN_COOLDOWN_KEY, phone), "1", 60, TimeUnit.SECONDS)) {
            return Result.fail("请稍后再获取验证码");
        }
        String code = Integer.toString(100000 + RANDOM.nextInt(900000));
        RedisKeyBuild key = createRedisKey(LOGIN_CODE_KEY, phone);
        redis.execute(ISSUE, List.of(key), code, Long.toString(TimeUnit.MINUTES.toSeconds(LOGIN_CODE_TTL)));
        try {
            sender.send(phone, code);
        } catch (RuntimeException failure) {
            redis.execute(VERIFY, List.of(key), code);
            return Result.fail("短信发送失败，请稍后重试");
        }
        return Result.ok();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<String> login(LoginFormDTO loginForm, HttpSession session) {
        String phone = loginForm.getPhone();
        if (RegexUtils.isPhoneInvalid(phone)) {
            return Result.fail("手机号格式错误");
        }
        String code = loginForm.getCode();
        if (RegexUtils.isCodeInvalid(code)
                || !Long.valueOf(1).equals(redis.execute(VERIFY, List.of(createRedisKey(LOGIN_CODE_KEY, phone)), code))) {
            return Result.fail("验证码错误或已过期");
        }
        // 手机号与用户主表按不同字段分片。先查路由，再按用户主键精确查询。
        locks.lockForTransaction(locks.getLock(LockType.Reentrant, "login:register", Long.parseLong(phone)));
        UserPhone mapping = userPhoneService.lambdaQuery().eq(UserPhone::getPhone, phone).one();
        User user = mapping == null ? createUserWithPhone(phone) : getById(mapping.getUserId());
        if (user == null || !phone.equals(user.getPhone())) {
            throw new CityHubFrameException("用户信息与手机号映射不一致");
        }
        String token = UUID.randomUUID().toString().replace("-", "");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                // 注册回滚时不产生会话。用户等级属于派生索引，故障不能影响登录。
                redis.execute(SESSION, List.of(createRedisKey(LOGIN_USER_KEY, token)), user.getId().toString(),
                        Objects.toString(user.getNickName(), ""), Objects.toString(user.getIcon(), ""),
                        Long.toString(TimeUnit.MINUTES.toSeconds(LOGIN_USER_TTL)));
                try {
                    userInfoService.refreshLevelMembership(user.getId());
                } catch (RuntimeException ex) {
                    log.warn("登录后补齐会员索引失败 userId={}", user.getId());
                }
            }
        });
        return Result.ok(token);
    }

    private User createUserWithPhone(String phone) {
        long userId = idGenerator.nextId();
        User user = new User().setId(userId).setPhone(phone)
                .setNickName(SystemConstants.USER_NICK_NAME_PREFIX + userId);
        if (!save(user) || !userInfoService.save(new UserInfo().setId(idGenerator.nextId()).setUserId(userId).setLevel(0))
                || !userPhoneService.save(new UserPhone().setId(idGenerator.nextId()).setUserId(userId).setPhone(phone))) {
            throw new CityHubFrameException("创建用户失败");
        }
        return user;
    }

    @Override
    public Result<Void> logout(String token) {
        if (token != null && !token.isBlank()) {
            redis.del(createRedisKey(LOGIN_USER_KEY, token));
        }
        UserHolder.removeUser();
        return Result.ok();
    }

    @Override
    public Result<Void> sign() {
        LocalDate today = LocalDate.now(SIGN_ZONE);
        // 每月 1 日对应第 0 位，同一天重复设置不会累计次数。
        redis.setBit(signKey(today), today.getDayOfMonth() - 1, true);
        return Result.ok();
    }

    @Override
    public Result<Integer> signCount() {
        LocalDate today = LocalDate.now(SIGN_ZONE);
        // 只取月初至今天的位，最低位即今天。遇到断签或月初就停止。
        long bits = redis.unsignedBits(signKey(today), today.getDayOfMonth());
        int count = 0;
        while ((bits & 1L) != 0) {
            count++;
            bits >>>= 1;
        }
        return Result.ok(count);
    }

    private RedisKeyBuild signKey(LocalDate today) {
        return createRedisKey(USER_SIGN_KEY, UserHolder.getUser().getId(), today.format(SIGN_MONTH));
    }
}
