package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.Result;
import com.cityhub.entity.UserInfo;
import com.cityhub.enums.BaseCode;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.UserInfoMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.IUserInfoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static com.cityhub.constant.DistributedLockConstants.UPDATE_USER_INFO_LOCK;
import static com.cityhub.redis.RedisKeyBuild.createRedisKey;

/**
 * @program:CityHub-Life重构版
 * @description: 用户信息 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
@RequiredArgsConstructor
public class UserInfoServiceImpl extends ServiceImpl<UserInfoMapper, UserInfo> implements IUserInfoService {
    private final ServiceLockTool locks;
    private final RedisCache cache;
    private final StringRedisTemplate redis;
    
    @Override
    public UserInfo getByUserId(Long userId) {
        var lock = locks.getLock(LockType.Read, UPDATE_USER_INFO_LOCK, userId);
        locks.acquire(lock);
        try {
            return lambdaQuery().eq(UserInfo::getUserId, userId).one();
        } finally {
            lock.unlock();
        }
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> updateUserLevel(Long userId, Integer newLevel) {
        if (userId == null || userId <= 0 || newLevel == null || newLevel < 0 || newLevel > 9) {
            return Result.fail("用户 ID 或会员等级无效");
        }
        locks.lockForTransaction(locks.getLock(LockType.Write, UPDATE_USER_INFO_LOCK, userId));
        UserInfo previous = lambdaQuery().eq(UserInfo::getUserId, userId).one();
        if (previous == null) {
            return Result.fail(BaseCode.USER_NOT_EXIST);
        }
        if (!newLevel.equals(previous.getLevel()) && !update(Wrappers.<UserInfo>lambdaUpdate()
                .eq(UserInfo::getUserId, userId).set(UserInfo::getLevel, newLevel))) {
            return Result.fail("更新会员等级失败");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                maintainLevelSetMembership(userId, previous.getLevel(), newLevel);
            }
        });
        return Result.ok();
    }

    @Override
    public void refreshLevelMembership(Long userId) {
        var lock = locks.getLock(LockType.Read, UPDATE_USER_INFO_LOCK, userId);
        locks.acquire(lock);
        try {
            UserInfo info = lambdaQuery().eq(UserInfo::getUserId, userId).one();
            if (info != null) {
                maintainLevelSetMembership(userId, null, info.getLevel());
            }
        } finally {
            lock.unlock();
        }
    }

    private void maintainLevelSetMembership(Long id, Integer oldLevel, Integer level) {
        try {
            if (oldLevel != null && oldLevel > 0 && !oldLevel.equals(level)) {
                redis.opsForSet().remove(levelKey(oldLevel), id.toString());
            }
            if (level != null && level > 0) {
                redis.opsForSet().add(levelKey(level), id.toString());
            }
        } catch (RuntimeException ex) {
            log.warn("更新会员索引失败，下次登录补齐 userId={}", id, ex);
        }
    }

    private String levelKey(int level) {
        return cache.fullKey(createRedisKey(RedisKeyManage.SECKILL_USER_LEVEL_MEMBERS_TAG_KEY, level));
    }
}
