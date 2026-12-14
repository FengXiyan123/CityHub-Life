package com.cityhub.cache;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.cityhub.entity.RollbackFailureLog;
import com.cityhub.entity.VoucherOrder;
import com.cityhub.enums.BusinessType;
import com.cityhub.enums.LogType;
import com.cityhub.enums.OrderStatus;
import com.cityhub.enums.SeckillVoucherOrderOperate;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.VoucherMapper;
import com.cityhub.mapper.VoucherOrderMapper;
import com.cityhub.model.RedisTraceLogModel;
import com.cityhub.mq.MessageExtend;
import com.cityhub.operate.SeckillVoucherRollBackOperate;
import com.cityhub.operate.ShopBuyerCountOperate;
import com.cityhub.operate.VoucherSubscribeOperate;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.IAutoIssueNotifyService;
import com.cityhub.service.IRollbackAlertService;
import com.cityhub.service.IRollbackFailureLogService;
import com.cityhub.service.IVoucherReconcileLogService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;
import static com.cityhub.constant.RepeatExecuteLimitConstants.SECKILL_VOUCHER_ORDER;
import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.*;

/**
 * @program:CityHub-Life重构版
 * @description: 统一处理预扣确认、超时撤销、消息发送失败和消费失败补偿
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisVoucherData {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DefaultRedisScript<Long> CANCEL = new DefaultRedisScript<>();
    static {
        CANCEL.setLocation(new ClassPathResource("lua/cancelVoucherOrder.lua"));
        CANCEL.setResultType(Long.class);
    }
    // 提交后未确认的预扣可能已被库存重建重复计入。清标记与删库存必须同时完成。
    private static final DefaultRedisScript<Long> RECOVER_COMMIT = new DefaultRedisScript<>("""
            if redis.call('zrem', KEYS[1], ARGV[1]) == 1 then
                return redis.call('del', KEYS[2])
            end
            return 0
            """, Long.class);
    private static final DefaultRedisScript<Long> RECOVER_CANCEL = new DefaultRedisScript<>("""
            redis.call('ZREM', KEYS[1], ARGV[1])
            if redis.call('HGET', KEYS[2], ARGV[2]) == ARGV[3] then
                redis.call('HDEL', KEYS[2], ARGV[2])
                redis.call('SREM', KEYS[3], ARGV[2])
            end
            return redis.call('DEL', KEYS[4])
            """, Long.class);
    private final RedisCache redisCache;
    private final StringRedisTemplate redis;
    private final ServiceLockTool serviceLockTool;
    private final VoucherOrderMapper orderMapper;
    private final SeckillVoucherRollBackOperate rollback;
    private final IVoucherReconcileLogService reconcileLogs;
    private final IRollbackFailureLogService failureLogs;
    private final IRollbackAlertService alerts;
    private final MeterRegistry metrics;
    private final VoucherSubscribeOperate subscriptions;
    private final IAutoIssueNotifyService notifications;
    private final ShopBuyerCountOperate buyerCount;
    private final SeckillVoucherMapper saleMapper;
    private final VoucherMapper voucherMapper;
    private final ThreadPoolTaskExecutor voucherExecutor;

    @Value("${seckill.rollback.max-attempts:3}")
    private int maxAttempts;
    @Value("${seckill.rollback.initial-backoff-ms:200}")
    private long initialDelay;
    @Value("${seckill.rollback.max-backoff-ms:1000}")
    private long maxDelay;

    public RLock orderLock(SeckillVoucherMessage body) {
        return serviceLockTool.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + body.voucherId(),
                body.userId());
    }

    private String key(RedisKeyManage type, long voucherId) {
        return redisCache.fullKey(createRedisKey(type, voucherId));
    }

    public RedisTraceLogModel trace(long voucherId, String traceId) {
        String raw = redis.<String, String>opsForHash().get(key(SECKILL_TRACE_LOG_TAG_KEY, voucherId), traceId);
        if (raw == null) {
            throw new IllegalStateException("预扣流水不存在：" + traceId);
        }
        try {
            return JSON.readValue(raw, RedisTraceLogModel.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("预扣流水格式异常：" + traceId, ex);
        }
    }

    /** 必须在用户券锁内检查。已提交、已补偿或与原始消息不匹配的投递不能再次落单。 */
    public boolean isPending(MessageExtend<SeckillVoucherMessage> message) {
        var body = message.getMessageBody();
        String traceId = body.traceId().toString();
        if (redis.opsForZSet().score(key(SECKILL_PENDING_TAG_KEY, body.voucherId()), traceId) == null) {
            return false;
        }
        var original = trace(body.voucherId(), traceId);
        return body.autoIssue() == original.isAutoIssue()
                && message.getUuid().equals(original.getUuid()) && body.orderId().toString().equals(original.getOrderId())
                && body.userId().toString().equals(original.getUserId())
                && body.voucherId().toString().equals(original.getVoucherId())
                && body.beforeQty() == original.getBeforeQty() && body.changeQty() == original.getChangeQty()
                && body.afterQty() == original.getAfterQty();
    }

    public void confirm(SeckillVoucherMessage body, boolean newlyCreated) {
        // 提交后、移除 pending 前完成队列确认。中途退出时，重放或巡检可安全补做。
        var sale = saleMapper.findByVoucherId(body.voucherId());
        if (sale != null) {
            subscriptions.purchased(body.voucherId(), body.userId(), sale.getEndTime());
        }
        if (body.autoIssue()) {
            notifications.sendAutoIssueNotify(body.voucherId(), body.userId(), body.orderId());
        }
        updateBuyerCount(body.voucherId(), body.userId(), body.orderId(), null, false);
        if (!newlyCreated) {
            redisCache.execute(RECOVER_COMMIT, List.of(createRedisKey(SECKILL_PENDING_TAG_KEY, body.voucherId()),
                    createRedisKey(SECKILL_STOCK_TAG_KEY, body.voucherId())), body.traceId().toString());
            return;
        }
        redis.opsForZSet().remove(key(SECKILL_PENDING_TAG_KEY, body.voucherId()), body.traceId().toString());
    }

    /** 已取消的订单有自己的恢复流水。旧消息只需清理悬挂标记，不再扣库存或重复记账。 */
    public boolean discardCancelled(SeckillVoucherMessage body) {
        Long id = body.voucherId();
        if (orderMapper.countWithStatus(body.orderId(), body.userId(), id, OrderStatus.CANCEL.getCode()) == 0) {
            return false;
        }
        redisCache.execute(RECOVER_CANCEL, List.of(createRedisKey(SECKILL_PENDING_TAG_KEY, id),
                        createRedisKey(SECKILL_CLAIM_OWNER_TAG_KEY, id), createRedisKey(SECKILL_USER_TAG_KEY, id),
                        createRedisKey(SECKILL_STOCK_TAG_KEY, id)),
                body.traceId().toString(), body.userId().toString(), body.orderId().toString());
        return true;
    }

    public void cancelCommitted(VoucherOrder order, long traceId, int beforeQty) {
        long id = order.getVoucherId();
        redisCache.del(createRedisKey(DB_SECKILL_ORDER_KEY, order.getId()));
        redisCache.execute(CANCEL, List.of(createRedisKey(SECKILL_STOCK_TAG_KEY, id),
                        createRedisKey(SECKILL_USER_TAG_KEY, id), createRedisKey(SECKILL_SUBSCRIBE_USER_TAG_KEY, id),
                        createRedisKey(SECKILL_SUBSCRIBE_ZSET_TAG_KEY, id), createRedisKey(SECKILL_SUBSCRIBE_STATUS_TAG_KEY, id),
                        createRedisKey(SECKILL_TRACE_LOG_TAG_KEY, id), createRedisKey(SECKILL_CLAIM_OWNER_TAG_KEY, id)),
                order.getUserId().toString(), Long.toString(traceId), order.getId().toString(), Long.toString(id),
                Integer.toString(beforeQty));
        updateBuyerCount(id, order.getUserId(), order.getId(), order.getCreateTime(), true);
    }

    private void updateBuyerCount(long voucherId, Long userId, Long orderId, LocalDateTime created, boolean cancel) {
        voucherExecutor.execute(() -> {
            try {
                var voucher = voucherMapper.selectById(voucherId);
                if (voucher == null) {
                    return;
                }
                LocalDateTime orderTime = created;
                if (!cancel) {
                    var order = orderMapper.findNormal(userId, voucherId, OrderStatus.NORMAL.getCode());
                    if (order == null || !orderId.equals(order.getId())) {
                        return;
                    }
                    orderTime = order.getCreateTime();
                }
                buyerCount.update(voucher.getShopId(), userId, orderId, orderTime, cancel);
            } catch (RuntimeException ex) {
                log.warn("店铺每日买家排行更新失败 orderId={}", orderId, ex);
            }
        });
    }

    /** 发送失败或巡检时尚未持锁，必须和消费线程按相同顺序获取锁。 */
    public void compensate(MessageExtend<SeckillVoucherMessage> message, BusinessType reason, String detail) {
        var body = message.getMessageBody();
        RLock lock = orderLock(body);
        serviceLockTool.acquire(lock);
        try {
            if (!isPending(message)) {
                return;
            }
            // 与正常消费保持相同的锁顺序：用户券锁 → 库存读锁。库存冷加载持写锁。
            RLock stockLock = serviceLockTool.getLock(LockType.Read, UPDATE_SECKILL_VOUCHER_STOCK_LOCK,
                    body.voucherId());
            serviceLockTool.acquire(stockLock);
            try {
                if (!discardCancelled(body)) {
                    compensateUnderLock(message, reason, detail);
                }
            } finally {
                stockLock.unlock();
            }
        } finally {
            lock.unlock();
        }
    }

    /** 调用方已核实预扣归属并持有用户券锁和库存读锁，避免在异常路径重复竞争锁。 */
    public void compensateUnderLock(MessageExtend<SeckillVoucherMessage> message, BusinessType reason, String detail) {
        var body = message.getMessageBody();
        VoucherOrder existing = orderMapper.findNormal(body.userId(), body.voucherId(), OrderStatus.NORMAL.getCode());
        if (existing != null && body.orderId().equals(existing.getId())) {
            confirm(body, false);
            return;
        }
        var removeUser = existing == null ? SeckillVoucherOrderOperate.YES : SeckillVoucherOrderOperate.NO;
        long restoreTraceId = IdWorker.getId();
        if (!rollbackRedisVoucherData(body, removeUser, restoreTraceId)) {
            throw new IllegalStateException("秒杀预扣补偿未完成，保留待处理流水：" + body.traceId());
        }
        try {
            reconcileLogs.saveReconcileLog(LogType.RESTORE, reason, detail, restoreTraceId, message);
        } catch (RuntimeException ex) {
            // Redis 已回滚，日志写入失败不能重做扣减。保留两侧流水号供排查。
            count("seckill_restore_log_failure");
            log.error("恢复流水落库失败 orderId={} deductTraceId={} restoreTraceId={}",
                    body.orderId(), body.traceId(), restoreTraceId, ex);
        }
        // 已释放的库存交回候补队列，不能在 Kafka 的失败回调里同步递归发送。
        subscriptions.retryLater(body.voucherId());
    }

    private boolean rollbackRedisVoucherData(SeckillVoucherMessage body, SeckillVoucherOrderOperate removeUser,
                                             long restoreTraceId) {
        long voucherId = body.voucherId();
        List<RedisKeyBuild> keys = List.of(createRedisKey(SECKILL_STOCK_TAG_KEY, voucherId),
                createRedisKey(SECKILL_USER_TAG_KEY, voucherId), createRedisKey(SECKILL_TRACE_LOG_TAG_KEY, voucherId),
                createRedisKey(SECKILL_PENDING_TAG_KEY, voucherId), createRedisKey(SECKILL_CLAIM_OWNER_TAG_KEY, voucherId));
        // 同一次回滚的所有重试共用恢复 traceId；最后一个参数始终指向原扣减流水。
        String[] args = {body.voucherId().toString(), body.userId().toString(), body.orderId().toString(),
                removeUser.getCode().toString(), Long.toString(restoreTraceId), LogType.RESTORE.getCode().toString(),
                Integer.toString(body.afterQty()), Integer.toString(body.changeQty()), Integer.toString(body.beforeQty()),
                body.traceId().toString()};
        long delay = Math.max(1, initialDelay);
        int code = -1;
        int attempts = 0;
        while (attempts < maxAttempts) {
            attempts++;
            try {
                code = rollback.execute(keys, args);
                if (code == 0) {
                    count("seckill_rollback_retry_success");
                    return true;
                }
            } catch (RuntimeException ex) {
                code = -1;
                log.warn("预扣回滚异常 orderId={} attempt={}", body.orderId(), attempts, ex);
            }
            if (attempts < maxAttempts) {
                try {
                    long jitter = (long) (delay * ThreadLocalRandom.current().nextDouble(0.15));
                    TimeUnit.MILLISECONDS.sleep(Math.min(maxDelay, delay + jitter));
                    delay = Math.min(maxDelay, delay * 2);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        count("seckill_rollback_retry_give_up");
        count("seckill_rollback_failure");
        var failure = new RollbackFailureLog().setId(IdWorker.getId()).setVoucherId(voucherId)
                .setUserId(body.userId()).setOrderId(body.orderId()).setTraceId(restoreTraceId)
                .setSource("redis_voucher_data").setResultCode(code).setRetryAttempts(attempts)
                .setDetail("预扣回滚失败，原 traceId=" + body.traceId()).setCreateTime(LocalDateTime.now());
        try {
            if (!failureLogs.save(failure)) {
                throw new IllegalStateException("回滚失败日志未写入");
            }
        } finally {
            alerts.sendRollbackAlert(failure);
        }
        return false;
    }

    private void count(String name) {
        try {
            metrics.counter(name, "component", "redis_voucher_data").increment();
        } catch (RuntimeException ex) {
            log.warn("回滚指标上报失败 metric={}", name, ex);
        }
    }
}
