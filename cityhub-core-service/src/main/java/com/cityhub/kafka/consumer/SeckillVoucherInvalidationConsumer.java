package com.cityhub.kafka.consumer;

import com.cityhub.cache.SeckillVoucherCacheInvalidationPublisher;
import com.cityhub.kafka.InvalidationMetrics;
import com.cityhub.kafka.SeckillVoucherInvalidationMessage;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_LOCK;
import static com.cityhub.kafka.SeckillVoucherInvalidationMessage.TOPIC;

/**
 * @program:CityHub-Life重构版
 * @description: 每个实例使用独立消费组接收广播，在券写锁内幂等清理缓存
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SeckillVoucherInvalidationConsumer {
    private final ServiceLockTool serviceLockTool;
    private final SeckillVoucherCacheInvalidationPublisher publisher;
    private final InvalidationMetrics metrics;

    @KafkaListener(topics = TOPIC, groupId = TOPIC + "-${random.uuid}",
            properties = "enable.auto.commit=false")
    public void onMessage(String raw) {
        var message = SeckillVoucherInvalidationMessage.parse(raw);
        if (message == null) {
            metrics.count("invalid_payload");
            log.warn("忽略无效的秒杀券失效广播");
            return;
        }
        try {
            RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, message.voucherId());
            serviceLockTool.acquire(lock);
            try {
                publisher.delCache(message.voucherId());
            } finally {
                lock.unlock();
            }
        } catch (RuntimeException ex) {
            metrics.count("consume_failures");
            log.error("失效广播消费失败 uuid={} voucherId={}", message.uuid(), message.voucherId(), ex);
            throw ex;
        }
    }
}
