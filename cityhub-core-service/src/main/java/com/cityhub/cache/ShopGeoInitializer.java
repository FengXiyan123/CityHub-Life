package com.cityhub.cache;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cityhub.entity.Shop;
import com.cityhub.entity.ShopType;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.ShopMapper;
import com.cityhub.mapper.ShopTypeMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.stereotype.Component;

import java.util.List;

import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.SHOP_GEO_KEY;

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
    private final RedisCache redis;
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
        if (redis.hasKey(createRedisKey(SHOP_GEO_KEY, typeId))) {
            return false;
        }
        return rebuild(typeId, true);
    }

    /** 与整类重建串行，避免刚写入的坐标被旧快照覆盖。每次仅持有一个分类锁。 */
    public void refresh(Shop shop, Long previousType) {
        if (previousType != null && !previousType.equals(shop.getTypeId())) {
            changeLocation(previousType, shop, true);
        }
        changeLocation(shop.getTypeId(), shop, false);
    }

    private void changeLocation(long typeId, Shop shop, boolean remove) {
        RedisKeyBuild key = createRedisKey(SHOP_GEO_KEY, typeId);
        RLock lock = locks.getLock(LockType.Reentrant, "lock:shop:geo", typeId);
        locks.acquire(lock);
        try {
            if (remove) {
                redis.geoRemove(key, shop.getId().toString());
            } else if (!redis.hasKey(key)) {
                // 整个分类被淘汰时只写一家会让其他商铺一直查不到。
                rebuild(typeId, true);
            } else {
                redis.geoAdd(key, new Point(shop.getX(), shop.getY()), shop.getId().toString());
            }
        } catch (RuntimeException ex) {
            log.error("商铺已提交，清理待重建的 GEO 索引 typeId={}", typeId, ex);
            redis.del(key);
        } finally {
            lock.unlock();
        }
    }

    private boolean rebuild(long typeId, boolean onlyIfMissing) {
        RedisKeyBuild key = createRedisKey(SHOP_GEO_KEY, typeId);
        RLock lock = locks.getLock(LockType.Reentrant, "lock:shop:geo", typeId);
        locks.acquire(lock);
        try {
            if (onlyIfMissing && redis.hasKey(key)) {
                return true;
            }
            List<GeoLocation<String>> locations = shops.selectList(Wrappers.<Shop>lambdaQuery()
                            .select(Shop::getId, Shop::getX, Shop::getY).eq(Shop::getTypeId, typeId))
                    .stream().filter(shop -> validCoordinates(shop.getX(), shop.getY()))
                    .map(shop -> new GeoLocation<>(shop.getId().toString(), new Point(shop.getX(), shop.getY())))
                    .toList();
            redis.geoReplace(key, locations);
            return !locations.isEmpty();
        } finally {
            lock.unlock();
        }
    }

    public static boolean validCoordinates(Double x, Double y) {
        // Redis GEO 使用 Web Mercator，纬度可编码范围小于 ±90°。
        return x != null && y != null && Math.abs(x) <= 180 && Math.abs(y) <= 85.05112878;
    }
}
