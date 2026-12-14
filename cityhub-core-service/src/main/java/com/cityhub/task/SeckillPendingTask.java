package com.cityhub.task;

import com.cityhub.cache.RedisVoucherData;
import com.cityhub.enums.BusinessType;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.mq.MessageExtend;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 处理预扣完成后进程退出、消息未送达或提交后未确认的悬挂订单
 * @author:FengXiyan
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class SeckillPendingTask {
    private final RedissonClient redisson;
    private final StringRedisTemplate redis;
    private final RedisVoucherData redisVoucherData;

    @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME)
    private String prefix;
    @Value("${seckill.message-delay-ms:10000}")
    private long timeoutMillis;

    @Scheduled(fixedDelayString = "${seckill.pending-scan-ms:30000}",
            initialDelayString = "${seckill.pending-scan-ms:30000}")
    public void recoverExpiredReservations() {
        var lock = redisson.getLock(prefix + ":lock:seckill:pending-scan");
        if (!lock.tryLock()) {
            return;
        }
        try {
            // 分批 SCAN，不使用 KEYS；每张券只取已超时的最早 100 条。
            long cutoff = System.currentTimeMillis() - timeoutMillis;
            for (String key : redisson.getKeys().getKeysByPattern(prefix + ":seckill:pending:{*}", 256)) {
                long voucherId;
                try {
                    voucherId = Long.parseLong(key.substring(key.lastIndexOf('{') + 1, key.length() - 1));
                } catch (NumberFormatException ex) {
                    log.warn("忽略无效的待处理券键：{}", key);
                    continue;
                }
                for (String traceId : redis.opsForZSet().rangeByScore(key, 0, cutoff, 0, 100)) {
                    try {
                        var trace = redisVoucherData.trace(voucherId, traceId);
                        var body = new SeckillVoucherMessage(Long.valueOf(trace.getUserId()), voucherId,
                                Long.valueOf(trace.getOrderId()), Long.valueOf(traceId), trace.getBeforeQty(),
                                trace.getChangeQty(), trace.getAfterQty(), trace.isAutoIssue());
                        var message = new MessageExtend<>(trace.getUuid(), trace.getOrderId(), trace.getTs(), body);
                        redisVoucherData.compensate(message, BusinessType.TIMEOUT, "pending reservation expired");
                    } catch (RuntimeException ex) {
                        log.error("超时抢购巡检失败 voucherId={} traceId={}", voucherId, traceId, ex);
                    }
                }
            }
        } finally {
            lock.unlock();
        }
    }
}
