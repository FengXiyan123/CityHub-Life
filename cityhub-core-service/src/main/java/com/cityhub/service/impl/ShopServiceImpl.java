package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.bloom.BloomFilterHandlerFactory;
import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.ShopMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.IShopService;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_SHOP;
import static com.cityhub.utils.RedisConstants.CACHE_NULL_TTL;
import static com.cityhub.utils.RedisConstants.CACHE_SHOP_TTL;
import static com.cityhub.utils.RedisConstants.LOCK_SHOP_KEY;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺 接口实现
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {
    private final RedisCache redisCache;
    private final BloomFilterHandlerFactory bloomFilterHandlerFactory;
    private final ServiceLockTool serviceLockTool;

    @Override
    @Transactional
    public Result<Long> saveShop(final Shop shop) {
        if (shop.getId() == null) {
            shop.setId(IdWorker.getId());
        }
        lockForShopWrite(shop.getId());
        // 提交前加入过滤器。即使事务回滚，误判也会由数据库和空值缓存兜底。
        bloomFilterHandlerFactory.get(BLOOM_FILTER_HANDLER_SHOP).add(shop.getId());
        if (!save(shop)) {
            throw new CityHubFrameException("保存商铺失败");
        }
        return Result.ok(shop.getId());
    }
    
    @Override
    public Result<Shop> queryById(Long id) {
        if (id == null || id <= 0) {
            return Result.fail("商铺 ID 无效");
        }
        Shop shop = queryByIdV4(id);
        return shop == null ? Result.fail("商铺不存在") : Result.ok(shop);
    }
    
    public Shop queryByIdV4(Long id) {
        RedisKeyBuild shopKey = RedisKeyBuild.createRedisKey(RedisKeyManage.CACHE_SHOP_KEY, id);
        RedisKeyBuild nullKey = RedisKeyBuild.createRedisKey(RedisKeyManage.CACHE_SHOP_KEY_NULL, id);

        // 1. 热点命中时无需竞争锁，也不需要访问过滤器。
        Shop shop = redisCache.get(shopKey, Shop.class);
        if (shop != null) {
            return shop;
        }

        // 2. 未通过过滤器的随机 ID 不写空值，避免大量无效键挤占 Redis。
        if (!bloomFilterHandlerFactory.get(BLOOM_FILTER_HANDLER_SHOP).contains(id)) {
            return null;
        }
        if (redisCache.hasKey(nullKey)) {
            return null;
        }

        // 3. 按商铺 ID 串行重建。等待期间其他请求可能已缓存了商铺或空值。
        RLock lock = serviceLockTool.getLock(LockType.Reentrant, LOCK_SHOP_KEY, id);
        serviceLockTool.acquire(lock);
        try {
            shop = redisCache.get(shopKey, Shop.class);
            if (shop != null) {
                return shop;
            }
            if (redisCache.hasKey(nullKey)) {
                return null;
            }

            // 4. 只有数据库确认不存在时才缓存短期空值；正常商铺的过期时间加随机抖动。
            shop = getById(id);
            if (shop == null) {
                redisCache.set(nullKey, true, CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            long ttl = TimeUnit.MINUTES.toSeconds(CACHE_SHOP_TTL) + ThreadLocalRandom.current().nextInt(60);
            redisCache.set(shopKey, shop, ttl, TimeUnit.SECONDS);
            return shop;
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional
    public Result<Void> update(Shop shop) {
        if (shop.getId() == null || shop.getId() <= 0) {
            return Result.fail("商铺 ID 无效");
        }
        lockForShopWrite(shop.getId());
        if (!updateById(shop)) {
            throw new CityHubFrameException("商铺不存在");
        }
        return Result.ok();
    }

    private void lockForShopWrite(Long id) {
        RLock lock = serviceLockTool.getLock(LockType.Reentrant, LOCK_SHOP_KEY, id);
        serviceLockTool.lockForTransaction(lock, () -> {
            redisCache.del(RedisKeyBuild.createRedisKey(RedisKeyManage.CACHE_SHOP_KEY, id));
            redisCache.del(RedisKeyBuild.createRedisKey(RedisKeyManage.CACHE_SHOP_KEY_NULL, id));
        });
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        return null;
    }
}
