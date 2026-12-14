package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.bloom.BloomFilterHandlerFactory;
import com.cityhub.cache.SeckillVoucherLocalCache;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.entity.Voucher;
import com.cityhub.enums.BaseCode;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.VoucherMapper;
import com.cityhub.model.SeckillVoucherFullModel;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.ISeckillVoucherService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_VOUCHER;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_LOCK;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;
import static com.cityhub.utils.RedisConstants.CACHE_NULL_TTL;
import static com.cityhub.utils.RedisConstants.LOCK_SECKILL_VOUCHER_KEY;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀优惠券 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@RequiredArgsConstructor
@Service
public class SeckillVoucherServiceImpl extends ServiceImpl<SeckillVoucherMapper, SeckillVoucher> implements ISeckillVoucherService {
    private final SeckillVoucherLocalCache seckillVoucherLocalCache;
    private final RedisCache redisCache;
    private final BloomFilterHandlerFactory bloomFilterHandlerFactory;
    private final ServiceLockTool serviceLockTool;
    private final VoucherMapper voucherMapper;
    private final StringRedisTemplate stringRedisTemplate;
    
    @Override
    public SeckillVoucherFullModel queryByVoucherId(Long voucherId) {
        if (voucherId == null || voucherId <= 0) {
            throw new CityHubFrameException("优惠券 ID 无效");
        }
        RedisKeyBuild voucherKey = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_VOUCHER_TAG_KEY, voucherId);
        RedisKeyBuild nullKey = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_VOUCHER_NULL_TAG_KEY, voucherId);

        RLock readLock = serviceLockTool.getLock(LockType.Read, UPDATE_SECKILL_VOUCHER_LOCK, voucherId);
        serviceLockTool.acquire(readLock);
        try {
            // 1. 本地命中无需读取远端快照；读锁与修改和广播失效共用锁名。
            SeckillVoucherFullModel details = seckillVoucherLocalCache.get(voucherKey.getRelKey());
            if (details != null) {
                return details;
            }
            if (seckillVoucherLocalCache.get(nullKey.getRelKey()) != null) {
                throw new CityHubFrameException("秒杀优惠券不存在");
            }

            // 2. Redis 命中时同步回填当前实例。
            details = redisCache.get(voucherKey, SeckillVoucherFullModel.class);
            if (details != null) {
                seckillVoucherLocalCache.put(voucherKey.getRelKey(), details);
                return details;
            }
            log.debug("秒杀券详情两级缓存未命中，voucherId={}", voucherId);

            // 3. 过滤器拒绝的 ID 不写负缓存。只有查库确认不存在才设置空值标记。
            if (!bloomFilterHandlerFactory.get(BLOOM_FILTER_HANDLER_VOUCHER).contains(voucherId)) {
                throw new CityHubFrameException("秒杀优惠券不存在");
            }
            if (redisCache.hasKey(nullKey)) {
                throw new CityHubFrameException("秒杀优惠券不存在");
            }

            // 4. 读锁允许多个请求并行；互斥锁保证同一张券只有一个请求负责回源。
            RLock lock = serviceLockTool.getLock(LockType.Reentrant, LOCK_SECKILL_VOUCHER_KEY, voucherId);
            serviceLockTool.acquire(lock);
            try {
                details = seckillVoucherLocalCache.get(voucherKey.getRelKey());
                if (details != null) {
                    return details;
                }
                details = redisCache.get(voucherKey, SeckillVoucherFullModel.class);
                if (details != null) {
                    seckillVoucherLocalCache.put(voucherKey.getRelKey(), details);
                    return details;
                }
                if (seckillVoucherLocalCache.get(nullKey.getRelKey()) != null || redisCache.hasKey(nullKey)) {
                    throw new CityHubFrameException("秒杀优惠券不存在");
                }

                // 5. 两张表分别按 voucher_id 和 id 路由，避免使用秒杀表主键查询错分片。
                SeckillVoucher sale = baseMapper.findByVoucherId(voucherId);
                Voucher voucher = sale == null ? null : voucherMapper.selectById(voucherId);
                if (voucher == null) {
                    redisCache.set(nullKey, true, CACHE_NULL_TTL, TimeUnit.MINUTES);
                    seckillVoucherLocalCache.put(nullKey.getRelKey(), new SeckillVoucherFullModel()
                            .setEndTime(LocalDateTime.now().plusMinutes(CACHE_NULL_TTL)));
                    throw new CityHubFrameException("秒杀优惠券不存在");
                }

                // 6. 库存单独维护，不能让详情快照参与实时扣减。
                details = new SeckillVoucherFullModel();
                BeanUtils.copyProperties(sale, details, "stock");
                details.setShopId(voucher.getShopId());
                details.setStatus(voucher.getStatus());

                // 7. 以活动结束时间决定 Redis TTL，先写共享缓存，再写本机缓存。
                long ttlSeconds = sale.getEndTime() == null ? 60L
                        : Math.max(1L, Duration.between(LocalDateTime.now(), sale.getEndTime()).getSeconds());
                redisCache.set(voucherKey, details, ttlSeconds, TimeUnit.SECONDS);
                seckillVoucherLocalCache.put(voucherKey.getRelKey(), details);
                return details;
            } finally {
                lock.unlock();
            }
        } finally {
            readLock.unlock();
        }
    }
    
    @Override
    public void loadVoucherStock(Long voucherId) {
        availableStock(voucherId);
    }

    @Override
    public int availableStock(Long voucherId) {
        RedisKeyBuild stockKey = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_STOCK_TAG_KEY, voucherId);
        RLock read = serviceLockTool.getLock(LockType.Read, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId);
        serviceLockTool.acquire(read);
        try {
            Integer stock = redisCache.get(stockKey, Integer.class);
            if (stock != null) {
                return stock;
            }
        } finally {
            // 不能在持读锁时升级为写锁，释放后再做双重检测。
            read.unlock();
        }
        if (!bloomFilterHandlerFactory.get(BLOOM_FILTER_HANDLER_VOUCHER).contains(voucherId)) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_NOT_EXIST);
        }

        // 只有冷加载需要独占库存锁；消费端持同名读锁直到数据库提交且待处理标记移除。
        RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId);
        serviceLockTool.acquire(lock);
        try {
            Integer cached = redisCache.get(stockKey, Integer.class);
            if (cached != null) {
                return cached;
            }
            SeckillVoucher sale = baseMapper.findByVoucherId(voucherId);
            if (sale == null) {
                throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_NOT_EXIST);
            }
            // 库存失效时可能仍有排队中的抢购，不能把这些额度重新发放。
            RedisKeyBuild pending = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_PENDING_TAG_KEY, voucherId);
            Long reserved = stringRedisTemplate.opsForZSet().zCard(redisCache.fullKey(pending));
            long available = Math.max(0L, sale.getStock() - reserved);
            long seconds = Math.max(1L, Duration.between(LocalDateTime.now(), sale.getEndTime()).getSeconds());
            redisCache.setIfAbsent(stockKey, Long.toString(available), seconds, TimeUnit.SECONDS);
            return Math.toIntExact(available);
        } finally {
            lock.unlock();
        }
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean rollbackStock(final Long voucherId) {
        return baseMapper.rollbackStock(voucherId) == 1;
    }
}
