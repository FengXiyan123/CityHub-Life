package com.cityhub.service.impl;

import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.IAutoIssueNotifyService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 自动发券成功后的用户通知服务接口实现
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
@Service
public class AutoIssueNotifyServiceImpl implements IAutoIssueNotifyService {
    private final RedisCache redisCache;
    private final StringRedisTemplate redis;
    @Value("${seckill.reminder.dedup-seconds:1800}")
    private long dedupSeconds;

    // 收件箱和去重键按用户同槽，写入消息与去重不可分割。
    private static final DefaultRedisScript<Long> REMIND = new DefaultRedisScript<>("""
            if redis.call('EXISTS', KEYS[2]) == 1 then return 0 end
            redis.call('ZADD', KEYS[1], ARGV[1], ARGV[2])
            redis.call('ZREMRANGEBYRANK', KEYS[1], 0, -101)
            redis.call('EXPIRE', KEYS[1], 2592000)
            redis.call('SET', KEYS[2], '1', 'EX', ARGV[3])
            return 1
            """, Long.class);
    // 以订单号和券号作为唯一成员，重放不改变原通知顺序。每位用户最多保留最近 100 条。
    private static final DefaultRedisScript<Long> NOTIFY = new DefaultRedisScript<>("""
            local added = redis.call('ZADD', KEYS[1], 'NX', ARGV[1], ARGV[2])
            if added == 1 then
                redis.call('ZREMRANGEBYRANK', KEYS[1], 0, -101)
                redis.call('EXPIRE', KEYS[1], 2592000)
            end
            return added
            """, Long.class);

    @Override
    public void sendAutoIssueNotify(Long voucherId, Long userId, Long orderId) {
        var inbox = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_AUTO_ISSUE_INBOX, userId);
        redisCache.execute(NOTIFY, List.of(inbox), Long.toString(System.currentTimeMillis()), orderId + ":" + voucherId);
    }

    @Override
    public boolean sendReminder(Long voucherId, Long userId, LocalDateTime beginTime) {
        var inbox = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_AUTO_ISSUE_INBOX, userId);
        var dedup = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_REMINDER_NOTIFY_DEDUP_KEY, userId,
                voucherId, beginTime);
        // 任务重投可能晚于默认去重窗口。至少保留到本场开抢，避免重复提醒或刷新收件时间。
        long now = System.currentTimeMillis();
        long untilStart = beginTime.atZone(ZoneId.systemDefault()).toEpochSecond() - now / 1000 + 1;
        return Long.valueOf(1).equals(redisCache.execute(REMIND, List.of(inbox, dedup),
                Long.toString(now), "start:" + voucherId + ":" + beginTime,
                Long.toString(Math.max(Math.max(1, dedupSeconds), untilStart))));
    }

    @Override
    public List<Notice> listNotices(Long userId) {
        var inbox = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_AUTO_ISSUE_INBOX, userId);
        return redis.opsForZSet().reverseRange(redisCache.fullKey(inbox), 0, 99).stream()
                .map(member -> member.split(":", 3))
                .map(ids -> "start".equals(ids[0])
                        ? new Notice(ids[1], null, "秒杀优惠券即将开抢，开始时间：" + ids[2].replace('T', ' '))
                        : new Notice(ids[1], ids[0], "您订阅的优惠券已自动领取成功"))
                .toList();
    }
}
