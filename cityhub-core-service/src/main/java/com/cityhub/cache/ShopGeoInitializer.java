package com.cityhub.cache;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cityhub.entity.Shop;
import com.cityhub.entity.ShopType;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.ShopMapper;
import com.cityhub.mapper.ShopTypeMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

import static com.cityhub.utils.RedisConstants.SHOP_GEO_KEY;

/**
 * @program:CityHub-Life重构版
 * @description: 启动时按分类重建附近商铺索引；运行中丢失的索引按需恢复
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShopGeoInitializer implements ApplicationRunner {
    private final ShopTypeMapper types;
    private final ShopMapper shops;
    private final StringRedisTemplate redis;
    private final ServiceLockTool locks;

    @Override
    public void run(ApplicationArguments args) {
        for (ShopType type : types.selectList(Wrappers.<ShopType>lambdaQuery().select(ShopType::getId))) {
            try {
                rebuild(type.getId(), false);
            } catch (RuntimeException ex) {
                log.error("商铺 GEO 索引重建失败，typeId={}", type.getId(), ex);
            }
        }
    }

    public boolean restoreIfMissing(long typeId) {
        if (Boolean.TRUE.equals(redis.hasKey(SHOP_GEO_KEY + typeId))) {
            return false;
        }
        return rebuild(typeId, true);
    }

    private boolean rebuild(long typeId, boolean onlyIfMissing) {
        String key = SHOP_GEO_KEY + typeId;
        RLock lock = locks.getLock(LockType.Reentrant, "lock:shop:geo", typeId);
        locks.acquire(lock);
        try {
            if (onlyIfMissing && Boolean.TRUE.equals(redis.hasKey(key))) {
                return true;
            }
            List<GeoLocation<String>> locations = shops.selectList(Wrappers.<Shop>lambdaQuery()
                            .select(Shop::getId, Shop::getX, Shop::getY).eq(Shop::getTypeId, typeId))
                    .stream().filter(shop -> validCoordinates(shop.getX(), shop.getY()))
                    .map(shop -> new GeoLocation<>(shop.getId().toString(), new Point(shop.getX(), shop.getY())))
                    .toList();
            if (locations.isEmpty()) {
                redis.delete(key);
                return false;
            }

            // 先写同槽临时键再原子替换，清除已迁出或删除的商铺，读请求不会看到半成品。
            String staging = "{" + key + "}:rebuild:" + UUID.randomUUID();
            try {
                redis.opsForGeo().add(staging, locations);
                redis.rename(staging, key);
            } finally {
                redis.delete(staging);
            }
            return true;
        } finally {
            lock.unlock();
        }
    }

    public static boolean validCoordinates(Double x, Double y) {
        // Redis GEO 使用 Web Mercator，纬度可编码范围小于 ±90°。
        return x != null && y != null && Math.abs(x) <= 180 && Math.abs(y) <= 85.05112878;
    }
}
