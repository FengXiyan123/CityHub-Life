package com.cityhub.operate;

import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyManage;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;

/**
 * @program:CityHub-Life重构版
 * @description: 按原下单日期维护店铺每日买家排行，重复确认或取消不重复计数
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class ShopBuyerCountOperate {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("lua/shopBuyerCount.lua"));
        SCRIPT.setResultType(Long.class);
    }
    private final RedisCache redisCache;

    public void update(Long shopId, Long userId, Long orderId, LocalDateTime created, boolean cancel) {
        if (shopId == null || created == null) {
            return;
        }
        String day = created.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE);
        var ranking = createRedisKey(RedisKeyManage.SECKILL_SHOP_TOP_BUYERS_DAILY_TAG_KEY, shopId, day);
        var marker = createRedisKey(RedisKeyManage.SECKILL_SHOP_BUYER_ORDER_TAG_KEY, shopId, orderId);
        redisCache.execute(SCRIPT, List.of(ranking, marker), userId.toString(),
                cancel ? "cancel" : "purchase", Long.toString(TimeUnit.DAYS.toSeconds(90)));
    }
}
