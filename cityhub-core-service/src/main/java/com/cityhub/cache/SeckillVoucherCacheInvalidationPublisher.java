package com.cityhub.cache;

import com.cityhub.kafka.producer.SeckillVoucherInvalidationProducer;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * @program:CityHub-Life重构版
 * @description: 事务提交后清理当前实例和共享缓存，再广播失效消息
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillVoucherCacheInvalidationPublisher {
    private final SeckillVoucherLocalCache localCache;
    private final RedisCache redisCache;
    private final SeckillVoucherInvalidationProducer invalidationProducer;

    public void publishInvalidate(Long voucherId, String reason) {
        try {
            delCache(voucherId);
        } catch (RuntimeException ex) {
            log.error("本机清理失败，交由失效广播补偿 voucherId={}", voucherId, ex);
        }
        invalidationProducer.sendPayload(voucherId, reason);
    }

    /** 创建、调整库存已在写锁内同步共享数据，只通知各实例淘汰本地快照。 */
    public void publishLocalInvalidation(Long voucherId, String reason) {
        invalidateLocal(voucherId);
        invalidationProducer.sendPayload(voucherId, reason);
    }

    public void invalidateLocal(Long voucherId) {
        localCache.invalidate(RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_VOUCHER_TAG_KEY, voucherId).getRelKey());
        localCache.invalidate(RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_VOUCHER_NULL_TAG_KEY, voucherId).getRelKey());
    }

    /** 发送端和消费端都在券写锁内执行；重复消费只删除缓存，不再广播。 */
    public void delCache(Long voucherId) {
        RedisKeyBuild detail = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_VOUCHER_TAG_KEY, voucherId);
        RedisKeyBuild missing = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_VOUCHER_NULL_TAG_KEY, voucherId);
        RedisKeyBuild stock = RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_STOCK_TAG_KEY, voucherId);
        localCache.invalidate(detail.getRelKey());
        localCache.invalidate(missing.getRelKey());
        redisCache.del(detail, missing, stock);
    }
}
