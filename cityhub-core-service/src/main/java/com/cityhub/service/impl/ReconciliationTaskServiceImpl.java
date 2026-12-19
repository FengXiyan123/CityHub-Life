package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.entity.VoucherOrder;
import com.cityhub.entity.VoucherReconcileLog;
import com.cityhub.enums.BusinessType;
import com.cityhub.enums.LogType;
import com.cityhub.enums.OrderStatus;
import com.cityhub.enums.ReconciliationStatus;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.VoucherOrderMapper;
import com.cityhub.mapper.VoucherReconcileLogMapper;
import com.cityhub.metrics.VoucherMetrics;
import com.cityhub.model.RedisTraceLogModel;
import com.cityhub.operate.VoucherSubscribeOperate;
import com.cityhub.redis.RedisCache;
import com.cityhub.service.IReconciliationTaskService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;
import static com.cityhub.constant.RepeatExecuteLimitConstants.SECKILL_VOUCHER_ORDER;
import static com.cityhub.redis.RedisKeyBuild.createRedisKey;
import static com.cityhub.redis.RedisKeyManage.*;

/**
 * @program:CityHub-Life重构版
 * @description: 核对订单、数据库流水、Redis 扣减记录和可售库存
 * @author:FengXiyan
 **/
@Slf4j
@Service
@RequiredArgsConstructor
public class ReconciliationTaskServiceImpl implements IReconciliationTaskService {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DefaultRedisScript<Long> REMOVE_ORPHAN = new DefaultRedisScript<>();
    private static final DefaultRedisScript<Long> BACKFILL = new DefaultRedisScript<>("""
            local added = redis.call('HSETNX', KEYS[1], ARGV[1], ARGV[2])
            if redis.call('TTL', KEYS[1]) < 0 then redis.call('EXPIRE', KEYS[1], ARGV[3]) end
            if added == 1 then redis.call('DEL', KEYS[2]) end
            return added
            """, Long.class);
    static {
        REMOVE_ORPHAN.setLocation(new ClassPathResource("lua/reconcileOrphan.lua"));
        REMOVE_ORPHAN.setResultType(Long.class);
    }

    private final SeckillVoucherMapper sales;
    private final VoucherOrderMapper orders;
    private final VoucherReconcileLogMapper logs;
    private final RedisCache cache;
    private final StringRedisTemplate redis;
    private final ServiceLockTool locks;
    private final TransactionTemplate transaction;
    private final VoucherSubscribeOperate subscriptions;
    private final VoucherMetrics metrics;

    @Value("${seckill.reconciliation.order-age-seconds:120}")
    private long orderAgeSeconds;
    @Value("${seckill.message-delay-ms:10000}")
    private long messageDelayMillis;

    @Override
    @Scheduled(fixedDelayString = "${seckill.reconciliation.interval-ms:10000}",
            initialDelayString = "${seckill.reconciliation.interval-ms:10000}")
    public boolean reconciliationTaskExecute() {
        RLock task = locks.getLock(LockType.Reentrant, "seckill:reconciliation", 0);
        if (!task.tryLock()) {
            return false;
        }
        try {
            long cursor = 0;
            int failures = 0;
            while (true) {
                List<SeckillVoucher> page = sales.idsAfter(cursor);
                if (page.isEmpty()) {
                    break;
                }
                for (SeckillVoucher sale : page) {
                    try {
                        reconciliationTaskExecute(sale.getVoucherId());
                    } catch (RuntimeException ex) {
                        metrics.count("reconciliation", "error");
                        log.error("券对账失败 voucherId={}", sale.getVoucherId(), ex);
                        failures++;
                    }
                }
                cursor = page.get(page.size() - 1).getId();
            }
            failures += reconcileCompensations();
            if (failures > 0) {
                throw new CityHubFrameException("本轮有 " + failures + " 项对账失败，请查看日志");
            }
            return true;
        } finally {
            task.unlock();
        }
    }

    /**
     * 超时或事务失败的预扣可能从未生成订单，不能只由订单表驱动对账。
     * 每轮跨分片取一批恢复流水，避免对每张券都扫描全部日志分表。
     */
    private int reconcileCompensations() {
        List<VoucherReconcileLog> pending = logs.selectList(Wrappers.<VoucherReconcileLog>lambdaQuery()
                .eq(VoucherReconcileLog::getReconciliationStatus, ReconciliationStatus.PENDING.getCode())
                .eq(VoucherReconcileLog::getLogType, LogType.RESTORE.getCode())
                .in(VoucherReconcileLog::getBusinessType, BusinessType.TIMEOUT.getCode(), BusinessType.FAIL.getCode())
                .lt(VoucherReconcileLog::getCreateTime, LocalDateTime.now().minusSeconds(orderAgeSeconds))
                .orderByAsc(VoucherReconcileLog::getCreateTime, VoucherReconcileLog::getId).last("LIMIT 200"));
        int failures = 0;
        for (VoucherReconcileLog entry : pending) {
            RLock lock = locks.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + entry.getVoucherId(),
                    entry.getUserId());
            if (!lock.tryLock()) {
                continue;
            }
            try {
                ReconciliationStatus status = checkCompensation(entry);
                int updated = logs.update(null, Wrappers.<VoucherReconcileLog>lambdaUpdate()
                        .eq(VoucherReconcileLog::getOrderId, entry.getOrderId())
                        .eq(VoucherReconcileLog::getId, entry.getId())
                        .eq(VoucherReconcileLog::getReconciliationStatus, ReconciliationStatus.PENDING.getCode())
                        .set(VoucherReconcileLog::getReconciliationStatus, status.getCode()));
                if (updated == 1) {
                    metrics.count("reconciliation", status.name().toLowerCase(java.util.Locale.ROOT));
                }
            } catch (RuntimeException ex) {
                failures++;
                metrics.count("reconciliation", "error");
                log.error("补偿流水核对失败，保留待处理状态 orderId={} traceId={}",
                        entry.getOrderId(), entry.getTraceId(), ex);
            } finally {
                lock.unlock();
            }
        }
        return failures;
    }

    private ReconciliationStatus checkCompensation(VoucherReconcileLog entry) {
        if (entry.getTraceId() == null || entry.getBeforeQty() == null || entry.getAfterQty() == null
                || !Integer.valueOf(1).equals(entry.getChangeQty()) || entry.getBeforeQty() + 1 != entry.getAfterQty()
                || orders.exists(Wrappers.<VoucherOrder>lambdaQuery()
                .eq(VoucherOrder::getId, entry.getOrderId()).eq(VoucherOrder::getUserId, entry.getUserId())
                .eq(VoucherOrder::getVoucherId, entry.getVoucherId()))) {
            return ReconciliationStatus.ABNORMAL;
        }
        // 重新抢购可能已经占用同一用户券，不能仅凭用户在已购集合中就认定旧补偿失败。
        String owner = cache.getForHash(createRedisKey(SECKILL_CLAIM_OWNER_TAG_KEY, entry.getVoucherId()),
                entry.getUserId().toString());
        String raw = cache.getForHash(createRedisKey(SECKILL_TRACE_LOG_TAG_KEY, entry.getVoucherId()),
                entry.getTraceId().toString());
        if (entry.getOrderId().toString().equals(owner) || raw == null) {
            return ReconciliationStatus.INCONSISTENT;
        }
        return compareTrace(entry, raw);
    }

    @Override
    public void reconciliationTaskExecute(Long voucherId) {
        String traceKey = cache.fullKey(createRedisKey(SECKILL_TRACE_LOG_TAG_KEY, voucherId));
        redisDeductTraceWithoutDbOrder(voucherId, traceKey);
        checkAvailableStock(voucherId);

        // 每轮只取最早的一批，已处理记录会离开 PENDING 集合，无需 OFFSET 翻页。
        List<VoucherOrder> pending = orders.selectList(Wrappers.<VoucherOrder>lambdaQuery()
                .eq(VoucherOrder::getVoucherId, voucherId)
                .eq(VoucherOrder::getReconciliationStatus, ReconciliationStatus.PENDING.getCode())
                .lt(VoucherOrder::getCreateTime, LocalDateTime.now().minusSeconds(orderAgeSeconds))
                .orderByAsc(VoucherOrder::getCreateTime, VoucherOrder::getId).last("LIMIT 200"));
        if (pending.isEmpty()) {
            return;
        }
        SeckillVoucher sale = sales.findByVoucherId(voucherId);
        long ttl = sale == null || sale.getEndTime() == null ? 3600
                : Math.max(3600, Duration.between(LocalDateTime.now(), sale.getEndTime().plusDays(1)).getSeconds());
        for (VoucherOrder order : pending) {
            RLock lock = locks.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + voucherId, order.getUserId());
            if (!lock.tryLock()) {
                continue;
            }
            try {
                var entries = logs.selectList(Wrappers.<VoucherReconcileLog>lambdaQuery()
                        .eq(VoucherReconcileLog::getOrderId, order.getId()).orderByAsc(VoucherReconcileLog::getCreateTime));
                ReconciliationStatus status = compareAndRepair(order, entries, traceKey, ttl);
                markOrderStatus(order, status);
                metrics.count("reconciliation", status.name().toLowerCase(java.util.Locale.ROOT));
            } catch (RuntimeException ex) {
                metrics.count("reconciliation", "error");
                log.error("订单对账异常，保留待处理状态 orderId={}", order.getId(), ex);
            } finally {
                lock.unlock();
            }
        }
    }

    private ReconciliationStatus compareAndRepair(VoucherOrder order, List<VoucherReconcileLog> entries,
                                                    String traceKey, long ttl) {
        boolean cancelled = OrderStatus.CANCEL.getCode().equals(order.getStatus());
        // 已取消订单应有一扣一还；无有效来源的记录不做推测性补写。
        if (entries.size() != (cancelled ? 2 : 1)
                || entries.stream().filter(e -> LogType.DEDUCT.getCode().equals(e.getLogType())
                && BusinessType.SUCCESS.getCode().equals(e.getBusinessType())).count() != 1
                || (cancelled && entries.stream().noneMatch(e -> LogType.RESTORE.getCode().equals(e.getLogType())
                && BusinessType.CANCEL.getCode().equals(e.getBusinessType())))) {
            return ReconciliationStatus.ABNORMAL;
        }
        for (VoucherReconcileLog entry : entries) {
            if (entry.getTraceId() == null || !order.getVoucherId().equals(entry.getVoucherId())
                    || !order.getUserId().equals(entry.getUserId()) || entry.getBeforeQty() == null
                    || entry.getAfterQty() == null || !Integer.valueOf(1).equals(entry.getChangeQty())
                    || entry.getBeforeQty() + entry.getLogType() != entry.getAfterQty()) {
                return ReconciliationStatus.ABNORMAL;
            }
            String field = entry.getTraceId().toString();
            String raw = redis.<String, String>opsForHash().get(traceKey, field);
            if (raw == null) {
                backfillMissingTraceLog(entry, ttl);
                raw = redis.<String, String>opsForHash().get(traceKey, field);
            }
            if (raw == null) {
                throw new IllegalStateException("补写后无法读取 Redis 流水");
            }
            ReconciliationStatus status = compareTrace(entry, raw);
            if (status != ReconciliationStatus.CONSISTENT) {
                return status;
            }
        }
        return ReconciliationStatus.CONSISTENT;
    }

    private ReconciliationStatus compareTrace(VoucherReconcileLog entry, String raw) {
        try {
            RedisTraceLogModel model = JSON.readValue(raw, RedisTraceLogModel.class);
            boolean matches = model != null && entry.getTraceId().toString().equals(model.getTraceId())
                    && entry.getOrderId().toString().equals(model.getOrderId())
                    && entry.getUserId().toString().equals(model.getUserId())
                    && entry.getVoucherId().toString().equals(model.getVoucherId())
                    && entry.getLogType().toString().equals(model.getLogType())
                    && Objects.equals(entry.getBeforeQty(), model.getBeforeQty())
                    && Objects.equals(entry.getAfterQty(), model.getAfterQty())
                    && Objects.equals(entry.getChangeQty(), model.getChangeQty());
            return matches ? ReconciliationStatus.CONSISTENT : ReconciliationStatus.INCONSISTENT;
        } catch (JsonProcessingException ex) {
            return ReconciliationStatus.INCONSISTENT;
        }
    }

    private void checkAvailableStock(Long voucherId) {
        var stockKey = createRedisKey(SECKILL_STOCK_TAG_KEY, voucherId);
        if (!cache.hasKey(stockKey)) {
            return;
        }
        // 预扣、消费均持库存读锁；拿不到写锁时留给下一轮，避免拖慢抢购。
        RLock stock = locks.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId);
        if (!stock.tryLock()) {
            return;
        }
        try {
            String value = redis.opsForValue().get(cache.fullKey(stockKey));
            if (value == null) {
                return;
            }
            SeckillVoucher sale = sales.findByVoucherId(voucherId);
            String pendingKey = cache.fullKey(createRedisKey(SECKILL_PENDING_TAG_KEY, voucherId));
            long pendingCount = redis.opsForZSet().zCard(pendingKey);
            if (sale == null || !Long.toString(Math.max(0L, sale.getStock() - pendingCount)).equals(value)) {
                cache.del(stockKey);
                metrics.count("reconciliation", "stock_drift");
            }
        } finally {
            stock.unlock();
        }
    }

    private void backfillMissingTraceLog(VoucherReconcileLog entry, long ttl) {
        Long id = entry.getVoucherId();
        RedisTraceLogModel trace = new RedisTraceLogModel();
        trace.setTraceId(entry.getTraceId().toString());
        trace.setOrderId(entry.getOrderId().toString());
        trace.setVoucherId(id.toString());
        trace.setUserId(entry.getUserId().toString());
        trace.setUuid(entry.getMessageId());
        trace.setLogType(entry.getLogType().toString());
        trace.setBeforeQty(entry.getBeforeQty());
        trace.setAfterQty(entry.getAfterQty());
        trace.setChangeQty(entry.getChangeQty());
        LocalDateTime created = entry.getCreateTime() == null ? LocalDateTime.now() : entry.getCreateTime();
        trace.setTs(created.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        RLock stock = locks.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, id);
        locks.acquire(stock);
        try {
            Long added = cache.execute(BACKFILL, List.of(createRedisKey(SECKILL_TRACE_LOG_TAG_KEY, id),
                            createRedisKey(SECKILL_STOCK_TAG_KEY, id)),
                    trace.getTraceId(), JSON.writeValueAsString(trace), Long.toString(ttl));
            if (Long.valueOf(1).equals(added)) {
                metrics.count("reconciliation", "backfill");
            }
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("对账流水序列化失败", ex);
        } finally {
            stock.unlock();
        }
    }

    private void markOrderStatus(VoucherOrder order, ReconciliationStatus status) {
        transaction.executeWithoutResult(tx -> {
            // 取消可能发生在初次扫描与获得用户券锁之间，只更新扫描时仍匹配的订单。
            int changed = orders.update(null, Wrappers.<VoucherOrder>lambdaUpdate()
                    .eq(VoucherOrder::getId, order.getId()).eq(VoucherOrder::getUserId, order.getUserId())
                    .eq(VoucherOrder::getVoucherId, order.getVoucherId()).eq(VoucherOrder::getStatus, order.getStatus())
                    .eq(VoucherOrder::getReconciliationStatus, ReconciliationStatus.PENDING.getCode())
                    .set(VoucherOrder::getReconciliationStatus, status.getCode()));
            if (changed == 1) {
                logs.update(null, Wrappers.<VoucherReconcileLog>lambdaUpdate()
                        .eq(VoucherReconcileLog::getOrderId, order.getId())
                        .set(VoucherReconcileLog::getReconciliationStatus, status.getCode()));
            }
        });
    }

    /** 分批读 Redis，再按订单号批量查库，避免给每一笔正常流水都发一条 SQL。 */
    private void redisDeductTraceWithoutDbOrder(Long id, String key) {
        long cutoff = System.currentTimeMillis() - messageDelayMillis - 2000;
        List<Deduction> page = new ArrayList<>(200);
        try (var cursor = redis.<String, String>opsForHash().scan(key, ScanOptions.scanOptions().count(200).build())) {
            while (cursor.hasNext()) {
                Map.Entry<String, String> item = cursor.next();
                try {
                    RedisTraceLogModel trace = JSON.readValue(item.getValue(), RedisTraceLogModel.class);
                    if (trace == null || !LogType.DEDUCT.getCode().toString().equals(trace.getLogType())
                            || trace.getTs() == null || trace.getTs() > cutoff
                            || !id.toString().equals(trace.getVoucherId()) || !item.getKey().equals(trace.getTraceId())) {
                        continue;
                    }
                    page.add(new Deduction(Long.parseLong(trace.getOrderId()), Long.parseLong(trace.getUserId()),
                            Long.parseLong(item.getKey()), item.getValue()));
                } catch (JsonProcessingException | NumberFormatException ex) {
                    metrics.count("reconciliation", "invalid_trace");
                    continue;
                }
                if (page.size() == 200) {
                    checkDeductPage(id, page);
                    page.clear();
                }
            }
        }
        if (!page.isEmpty()) {
            checkDeductPage(id, page);
        }
    }

    private record Deduction(long orderId, long userId, long traceId, String raw) {}

    private void checkDeductPage(Long id, List<Deduction> page) {
        Set<String> known = logs.selectList(Wrappers.<VoucherReconcileLog>lambdaQuery()
                        .select(VoucherReconcileLog::getOrderId, VoucherReconcileLog::getTraceId)
                        .in(VoucherReconcileLog::getOrderId, page.stream().map(Deduction::orderId).toList())
                        .eq(VoucherReconcileLog::getVoucherId, id).eq(VoucherReconcileLog::getLogType, LogType.DEDUCT.getCode()))
                .stream().map(row -> row.getOrderId() + ":" + row.getTraceId()).collect(Collectors.toSet());
        for (Deduction deduction : page) {
            if (!known.contains(deduction.orderId() + ":" + deduction.traceId())) {
                removeOrphan(id, deduction);
            }
        }
    }

    private void removeOrphan(Long id, Deduction deduction) {
        RLock user = locks.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + id, deduction.userId());
        if (!user.tryLock()) {
            return;
        }
        try {
            // 二次检查：订单存在但数据库流水缺失属于人工核查项，不可删除已售资格。
            VoucherOrder existing = orders.findNormal(deduction.userId(), id, OrderStatus.NORMAL.getCode());
            if ((existing != null && existing.getId().equals(deduction.orderId()))
                    || orders.exists(Wrappers.<VoucherOrder>lambdaQuery().eq(VoucherOrder::getId, deduction.orderId())
                    .eq(VoucherOrder::getVoucherId, id).eq(VoucherOrder::getUserId, deduction.userId()))) {
                return;
            }
            RLock stock = locks.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, id);
            locks.acquire(stock);
            try {
                Long removed = cache.execute(REMOVE_ORPHAN, List.of(createRedisKey(SECKILL_TRACE_LOG_TAG_KEY, id),
                                createRedisKey(SECKILL_PENDING_TAG_KEY, id), createRedisKey(SECKILL_USER_TAG_KEY, id),
                                createRedisKey(SECKILL_STOCK_TAG_KEY, id), createRedisKey(SECKILL_CLAIM_OWNER_TAG_KEY, id)),
                        Long.toString(deduction.traceId()), Long.toString(deduction.userId()),
                        Long.toString(deduction.orderId()), deduction.raw(), existing == null ? "release" : "keep");
                if (Long.valueOf(1).equals(removed)) {
                    metrics.count("reconciliation", "orphan");
                    subscriptions.retryLater(id);
                }
            } finally {
                stock.unlock();
            }
        } finally {
            user.unlock();
        }
    }

    @Override
    public void delRedisStock(Long voucherId) {
        RLock lock = locks.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId);
        locks.acquire(lock);
        try {
            cache.del(createRedisKey(SECKILL_STOCK_TAG_KEY, voucherId));
        } finally {
            lock.unlock();
        }
    }
}
