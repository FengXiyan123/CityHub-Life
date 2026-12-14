package com.cityhub.reminder;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.entity.UserInfo;
import com.cityhub.enums.VoucherStatus;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.UserInfoMapper;
import com.cityhub.mapper.VoucherMapper;
import com.cityhub.metrics.VoucherMetrics;
import com.cityhub.redis.RedisCache;
import com.cityhub.service.IAutoIssueNotifyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.*;

/**
 * @program:CityHub-Life重构版
 * @description: 消费开抢提醒，按当前会员规则和店铺活跃度筛选收件人
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ConsumerDelayedVoucherReminder {
    private final SeckillVoucherMapper sales;
    private final VoucherMapper vouchers;
    private final UserInfoMapper users;
    private final IAutoIssueNotifyService notifications;
    private final RedisCache cache;
    private final StringRedisTemplate redis;
    private final VoucherMetrics metrics;

    @Value("${seckill.reminder.max-users:1000}")
    private int maxUsers;
    @Value("${seckill.reminder.default-min-level:1}")
    private int defaultMinLevel;
    @Value("${seckill.reminder.top-buyers-enabled:true}")
    private boolean topBuyersEnabled;
    @Value("${seckill.reminder.top-buyers-days:30}")
    private int topDays;
    @Value("${seckill.reminder.top-buyers-count:200}")
    private int topCount;

    public void execute(DelayedVoucherReminderMessage message) {
        // 不能用可能尚未收到失效广播的本地快照判定已改期、下架的活动。
        Long id = message.voucherId();
        var voucher = vouchers.selectById(id);
        SeckillVoucher sale = sales.findByVoucherId(id);
        if (voucher == null || !VoucherStatus.AVAILABLE.getCode().equals(voucher.getStatus())
                || sale == null || sale.getBeginTime() == null || sale.getEndTime() == null
                || !sale.getBeginTime().withNano(0).equals(message.beginTime())
                || !sale.getBeginTime().isAfter(LocalDateTime.now()) || !sale.getEndTime().isAfter(sale.getBeginTime())) {
            metrics.count("reminder", "skipped");
            return;
        }
        for (Long userId : buildAudienceUserIds(sale, voucher.getShopId())) {
            if (!sale.getBeginTime().isAfter(LocalDateTime.now())) {
                break;
            }
            boolean sent = notifications.sendReminder(id, userId, message.beginTime());
            metrics.count("reminder", sent ? "sent" : "duplicate");
        }
    }

    private Set<Long> buildAudienceUserIds(SeckillVoucher sale, Long shopId) {
        boolean restricted = StringUtils.hasText(sale.getAllowedLevels()) || sale.getMinLevel() != null;
        int minimum = sale.getMinLevel() == null ? (restricted ? 0 : defaultMinLevel) : sale.getMinLevel();
        List<String> allowed = StringUtils.hasText(sale.getAllowedLevels())
                ? java.util.Arrays.stream(sale.getAllowedLevels().split(",")).map(String::trim).toList() : List.of();
        List<Integer> levels = IntStream.rangeClosed(Math.max(0, minimum), 9)
                .filter(level -> allowed.isEmpty() || allowed.contains(Integer.toString(level))).boxed().toList();
        if (levels.isEmpty() || maxUsers <= 0) {
            return Set.of();
        }

        Set<Long> candidates = new LinkedHashSet<>();
        if (topBuyersEnabled && shopId != null && topCount > 0) {
            readTopBuyersFromRedis(shopId).forEach(user -> candidates.add(Long.valueOf(user)));
        }
        // Redis Cluster 各等级位于不同槽，在应用侧去重，不跨槽 SUNIONSTORE。
        for (Integer level : levels) {
            if (level == 0 || candidates.size() >= maxUsers) {
                continue;
            }
            String key = cache.fullKey(createRedisKey(SECKILL_USER_LEVEL_MEMBERS_TAG_KEY, level));
            redis.opsForSet().distinctRandomMembers(key, maxUsers - candidates.size())
                    .forEach(user -> candidates.add(Long.valueOf(user)));
        }

        // 等级索引是派生数据。批量复核当前等级，防止降级用户或热门买家绕过活动条件。
        Set<Long> audience = new LinkedHashSet<>();
        if (!candidates.isEmpty()) {
            var query = Wrappers.<UserInfo>lambdaQuery().select(UserInfo::getUserId)
                    .in(UserInfo::getUserId, candidates);
            if (restricted) {
                query.in(UserInfo::getLevel, levels);
            }
            users.selectList(query).forEach(user -> audience.add(user.getUserId()));
        }
        if (audience.size() < maxUsers) {
            var fallback = Wrappers.<UserInfo>lambdaQuery().select(UserInfo::getUserId)
                    .in(UserInfo::getLevel, levels).orderByAsc(UserInfo::getUserId).last("LIMIT " + maxUsers);
            for (UserInfo user : users.selectList(fallback)) {
                audience.add(user.getUserId());
                if (audience.size() >= maxUsers) {
                    break;
                }
            }
        }
        return audience;
    }

    private Set<String> readTopBuyersFromRedis(Long shopId) {
        LocalDate today = LocalDate.now();
        List<String> daily = new ArrayList<>();
        for (int i = 0; i < Math.max(1, Math.min(90, topDays)); i++) {
            String day = today.minusDays(i).format(DateTimeFormatter.BASIC_ISO_DATE);
            daily.add(cache.fullKey(createRedisKey(SECKILL_SHOP_TOP_BUYERS_DAILY_TAG_KEY, shopId, day)));
        }
        String key = daily.get(0);
        try {
            if (daily.size() > 1) {
                String union = cache.fullKey(createRedisKey(SECKILL_SHOP_TOP_BUYERS_UNION_TAG_KEY, shopId, today, topDays));
                redis.opsForZSet().unionAndStore(key, daily.subList(1, daily.size()), union);
                redis.expire(union, 60, TimeUnit.SECONDS);
                key = union;
            }
            return redis.opsForZSet().reverseRange(key, 0, Math.min(topCount, maxUsers) - 1);
        } catch (RuntimeException ex) {
            log.warn("读取店铺活跃买家失败，继续按等级筛选 shopId={}", shopId, ex);
            return Set.of();
        }
    }
}
