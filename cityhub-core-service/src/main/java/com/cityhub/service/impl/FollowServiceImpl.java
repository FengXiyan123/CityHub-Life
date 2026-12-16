package com.cityhub.service.impl;

import cn.hutool.core.bean.BeanUtil;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.entity.Follow;
import com.cityhub.entity.User;
import com.cityhub.entity.UserInfo;
import com.cityhub.enums.BaseCode;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.FollowMapper;
import com.cityhub.mapper.UserInfoMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.service.IFollowService;
import com.cityhub.service.IUserService;
import com.cityhub.toolkit.SnowflakeIdGenerator;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Set;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.FOLLOW_KEY;

/**
 * @program:CityHub-Life重构版
 * @description: 关注接口实现
 * @author:FengXiyan
 **/
@Service
@Slf4j
@RequiredArgsConstructor
public class FollowServiceImpl extends ServiceImpl<FollowMapper, Follow> implements IFollowService {
    private static final String FOLLOW_LOCK = "lock:follow";
    private final SnowflakeIdGenerator idGenerator;
    private final RedisCache redis;
    private final IUserService users;
    private final UserInfoMapper profiles;
    private final ServiceLockTool locks;
    private final TransactionTemplate transaction;

    @Override
    public Result<Void> follow(Long followUserId, Boolean isFollow) {
        Long userId = UserHolder.getUser().getId();
        if (followUserId == null || followUserId <= 0 || isFollow == null) {
            return Result.fail("关注参数无效");
        }
        if (userId.equals(followUserId)) {
            return Result.fail("不能关注自己");
        }
        if (isFollow && users.getById(followUserId) == null) {
            throw new CityHubFrameException(BaseCode.USER_NOT_EXIST);
        }
        // 关注表没有关系唯一键，同一用户的写入和集合重建使用同一把锁。
        var lock = locks.getLock(LockType.Reentrant, FOLLOW_LOCK, userId);
        locks.acquire(lock);
        try {
            transaction.executeWithoutResult(status -> changeRelation(userId, followUserId, isFollow));
            syncFollowSet(userId, followUserId, isFollow);
        } finally {
            lock.unlock();
        }
        return Result.ok();
    }

    private void changeRelation(long userId, long target, boolean following) {
        var relation = Wrappers.<Follow>lambdaQuery().eq(Follow::getUserId, userId)
                .eq(Follow::getFollowUserId, target);
        if (following) {
            if (exists(relation)) {
                return;
            }
            if (!save(new Follow().setId(idGenerator.nextId()).setUserId(userId).setFollowUserId(target))) {
                throw new CityHubFrameException("关注失败");
            }
        } else if (!remove(relation)) {
            return;
        }
        // 只在关系实际变化时更新计数；双方互相关注时始终按 ID 顺序更新资料行。
        long first = Math.min(userId, target);
        long second = Math.max(userId, target);
        updateCount(first, first == target, following);
        updateCount(second, second == target, following);
    }

    private void updateCount(long userId, boolean fans, boolean increase) {
        String column = fans ? "fans" : "followee";
        String expression = increase ? "COALESCE(" + column + ", 0) + 1"
                : "CASE WHEN " + column + " > 0 THEN " + column + " - 1 ELSE 0 END";
        profiles.update(null, Wrappers.<UserInfo>lambdaUpdate().eq(UserInfo::getUserId, userId)
                .setSql(column + " = " + expression));
    }

    @Override
    public Result<Boolean> isFollow(Long followUserId) {
        return Result.ok(lambdaQuery().eq(Follow::getUserId, UserHolder.getUser().getId())
                .eq(Follow::getFollowUserId, followUserId).exists());
    }

    @Override
    public Result<List<UserDTO>> followCommons(Long id) {
        Long userId = UserHolder.getUser().getId();
        if (id == null || id <= 0 || users.getById(id) == null) {
            return Result.fail(BaseCode.USER_NOT_EXIST);
        }
        ensureFollowSet(userId);
        ensureFollowSet(id);
        Set<String> common = redis.intersectForSet(createRedisKey(FOLLOW_KEY, userId), createRedisKey(FOLLOW_KEY, id));
        if (common.isEmpty()) {
            return Result.ok(List.of());
        }
        List<Long> ids = common.stream().map(Long::valueOf).toList();
        return Result.ok(users.lambdaQuery().select(User::getId, User::getIcon, User::getNickName)
                .in(User::getId, ids).orderByAsc(User::getId).list().stream()
                .map(user -> BeanUtil.copyProperties(user, UserDTO.class)).toList());
    }

    private void syncFollowSet(long userId, long target, boolean following) {
        RedisKeyBuild key = createRedisKey(FOLLOW_KEY, userId);
        try {
            if (!redis.hasKey(key)) {
                // 丢失整个集合时不能只写入这次变更的成员。
                rebuildFollowSet(userId);
            } else if (following) {
                redis.addForSet(key, Long.toString(target));
            } else {
                redis.removeForSet(key, Long.toString(target));
            }
        } catch (RuntimeException ex) {
            log.warn("关注关系已提交，清理异常索引 userId={}", userId, ex);
            redis.del(key);
        }
    }

    private void ensureFollowSet(long userId) {
        RedisKeyBuild key = createRedisKey(FOLLOW_KEY, userId);
        if (redis.hasKey(key)) {
            return;
        }
        var lock = locks.getLock(LockType.Reentrant, FOLLOW_LOCK, userId);
        locks.acquire(lock);
        try {
            if (!redis.hasKey(key)) {
                rebuildFollowSet(userId);
            }
        } finally {
            lock.unlock();
        }
    }

    private void rebuildFollowSet(long userId) {
        String[] ids = lambdaQuery().select(Follow::getFollowUserId).eq(Follow::getUserId, userId)
                .list().stream().map(follow -> follow.getFollowUserId().toString()).toArray(String[]::new);
        redis.addForSet(createRedisKey(FOLLOW_KEY, userId), ids);
    }
}
