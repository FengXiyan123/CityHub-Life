package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.bloom.BloomFilterHandlerFactory;
import com.cityhub.cache.ShopGeoInitializer;
import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.ShopMapper;
import com.cityhub.mapper.ShopTypeMapper;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.IShopService;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_SHOP;
import static com.cityhub.utils.RedisConstants.CACHE_NULL_TTL;
import static com.cityhub.utils.RedisConstants.CACHE_SHOP_TTL;
import static com.cityhub.utils.RedisConstants.LOCK_SHOP_KEY;
import static com.cityhub.utils.RedisConstants.SHOP_GEO_KEY;
import static com.cityhub.utils.SystemConstants.DEFAULT_PAGE_SIZE;
import static com.cityhub.utils.SystemConstants.MAX_PAGE_SIZE;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺 接口实现
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {
    private static final Distance NEARBY_RADIUS = new Distance(5000);
    private final RedisCache redisCache;
    private final BloomFilterHandlerFactory bloomFilterHandlerFactory;
    private final ServiceLockTool serviceLockTool;
    private final StringRedisTemplate redis;
    private final ShopGeoInitializer geoIndex;
    private final ShopTypeMapper shopTypes;

    @Override
    @Transactional
    public Result<Long> saveShop(final Shop shop) {
        validateShop(shop, true);
        shop.setId(IdWorker.getId()).setCreateTime(null).setUpdateTime(null);
        if (shop.getSold() == null) shop.setSold(0);
        if (shop.getComments() == null) shop.setComments(0);
        if (shop.getScore() == null) shop.setScore(0);
        lockForShopWrite(shop.getId());
        // 提交前加入过滤器。即使事务回滚，误判也会由数据库和空值缓存兜底。
        bloomFilterHandlerFactory.get(BLOOM_FILTER_HANDLER_SHOP).add(shop.getId());
        if (!save(shop)) {
            throw new CityHubFrameException("保存商铺失败");
        }
        refreshAfterCommit(shop, null);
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
        Shop previous = getById(shop.getId());
        if (previous == null) {
            return Result.fail("商铺不存在");
        }
        validateShop(shop, false);
        shop.setCreateTime(null).setUpdateTime(LocalDateTime.now());
        if (!updateById(shop)) {
            throw new CityHubFrameException("商铺不存在");
        }
        // 部分更新时按数据库最终值维护坐标，不把未传入的字段当作空值。
        refreshAfterCommit(getById(shop.getId()), previous.getTypeId());
        return Result.ok();
    }

    private void validateShop(Shop shop, boolean creating) {
        if ((creating || shop.getName() != null) && !StringUtils.hasText(shop.getName())
                || (creating || shop.getAddress() != null) && !StringUtils.hasText(shop.getAddress())
                || (creating || shop.getImages() != null) && !StringUtils.hasText(shop.getImages())) {
            throw new CityHubFrameException("商铺名称、地址和图片不能为空");
        }
        if ((creating || shop.getTypeId() != null)
                && (shop.getTypeId() == null || shopTypes.selectById(shop.getTypeId()) == null)) {
            throw new CityHubFrameException("商铺分类不存在");
        }
        if ((creating || shop.getX() != null || shop.getY() != null)
                && (!ShopGeoInitializer.validCoordinates(shop.getX(), shop.getY())
                || shop.getX() < 0 || shop.getY() < 0)) {
            throw new CityHubFrameException("请同时提供有效的经纬度，当前商铺表仅支持非负坐标");
        }
        if (shop.getAvgPrice() != null && shop.getAvgPrice() < 0
                || shop.getSold() != null && shop.getSold() < 0
                || shop.getComments() != null && shop.getComments() < 0
                || shop.getScore() != null && (shop.getScore() < 0 || shop.getScore() > 50)) {
            throw new CityHubFrameException("商铺价格、销量、评论数或评分无效");
        }
    }

    private void lockForShopWrite(Long id) {
        RLock lock = serviceLockTool.getLock(LockType.Reentrant, LOCK_SHOP_KEY, id);
        serviceLockTool.lockForTransaction(lock);
    }

    private void refreshAfterCommit(Shop shop, Long oldTypeId) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                redisCache.del(RedisKeyBuild.createRedisKey(RedisKeyManage.CACHE_SHOP_KEY, shop.getId()));
                redisCache.del(RedisKeyBuild.createRedisKey(RedisKeyManage.CACHE_SHOP_KEY_NULL, shop.getId()));
                geoIndex.refresh(shop, oldTypeId);
            }
        });
    }

    @Override
    public Result<List<Shop>> queryShopByName(String name, Integer current) {
        if (current == null || current < 1) {
            return Result.fail("页码必须大于 0");
        }
        String keyword = name == null ? "" : name.strip();
        Page<Shop> page = lambdaQuery().like(!keyword.isEmpty(), Shop::getName, keyword)
                .orderByAsc(Shop::getId).page(new Page<>(current, MAX_PAGE_SIZE, false));
        return Result.ok(page.getRecords());
    }

    @Override
    public Result<List<Shop>> queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        if (typeId == null || typeId < 1 || current == null || current < 1) {
            return Result.fail("商铺分类和页码必须大于 0");
        }
        if (x == null || y == null) {
            Page<Shop> page = lambdaQuery().eq(Shop::getTypeId, typeId).orderByAsc(Shop::getId)
                    .page(new Page<>(current, DEFAULT_PAGE_SIZE, false));
            return Result.ok(page.getRecords());
        }
        if (!ShopGeoInitializer.validCoordinates(x, y)) {
            return Result.fail("经纬度超出有效范围");
        }

        long end = (long) current * DEFAULT_PAGE_SIZE;
        long from = end - DEFAULT_PAGE_SIZE;
        String key = SHOP_GEO_KEY + typeId;
        GeoReference<String> center = GeoReference.fromCoordinate(x, y);
        GeoSearchCommandArgs args = GeoSearchCommandArgs.newGeoSearchArgs()
                .includeDistance().sortAscending().limit(end + 1);
        GeoResults<GeoLocation<String>> results = redis.opsForGeo().search(key, center, NEARBY_RADIUS, args);
        if ((results == null || results.getContent().isEmpty()) && geoIndex.restoreIfMissing(typeId)) {
            results = redis.opsForGeo().search(key, center, NEARBY_RADIUS, args);
        }
        if (results == null || results.getContent().size() <= from) {
            return Result.ok(List.of());
        }

        // 多取一条判断分页边界。同距商铺跨页时，避免 Redis COUNT 截断后无法按 ID 稳定排序。
        List<GeoResult<GeoLocation<String>>> hits = results.getContent();
        if (hits.size() > end && hits.get((int) end - 1).getDistance().equals(hits.get((int) end).getDistance())) {
            results = redis.opsForGeo().search(key, center, NEARBY_RADIUS,
                    GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().sortAscending());
            hits = results == null ? List.of() : results.getContent();
        }
        var nearby = hits.stream().map(hit -> new NearbyShop(
                        Long.parseLong(hit.getContent().getName()), hit.getDistance().getValue()))
                .sorted(Comparator.comparingDouble(NearbyShop::meters).thenComparingLong(NearbyShop::id))
                .skip(from).limit(DEFAULT_PAGE_SIZE).toList();
        if (nearby.isEmpty()) {
            return Result.ok(List.of());
        }

        // IN 查询不保证顺序。按 GEO 结果组装当前页，忽略已删除或已变更分类的记录。
        List<Long> ids = nearby.stream().map(NearbyShop::id).toList();
        Map<Long, Shop> shops = lambdaQuery().eq(Shop::getTypeId, typeId).in(Shop::getId, ids)
                .list().stream().collect(Collectors.toMap(Shop::getId, Function.identity()));
        List<Shop> page = nearby.stream().filter(hit -> shops.containsKey(hit.id()))
                .map(hit -> shops.get(hit.id()).setDistance(hit.meters())).toList();
        return Result.ok(page);
    }

    private record NearbyShop(long id, double meters) {}
}
