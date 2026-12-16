package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.cache.RedisVoucherData;
import com.cityhub.dto.CancelVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderByVoucherIdDto;
import com.cityhub.dto.GetVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderRouterDto;
import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.dto.VoucherReconcileLogDto;
import com.cityhub.entity.UserInfo;
import com.cityhub.entity.VoucherOrder;
import com.cityhub.entity.VoucherOrderRouter;
import com.cityhub.enums.BaseCode;
import com.cityhub.enums.BusinessType;
import com.cityhub.enums.LogType;
import com.cityhub.enums.OrderStatus;
import com.cityhub.enums.ReconciliationStatus;
import com.cityhub.enums.VoucherStatus;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.kafka.producer.SeckillVoucherProducer;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.VoucherOrderMapper;
import com.cityhub.model.SeckillVoucherDomain;
import com.cityhub.model.SeckillVoucherFullModel;
import com.cityhub.mq.MessageExtend;
import com.cityhub.operate.SeckillVoucherOperate;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.repeatexecutelimit.annotation.RepeatExecuteLimit;
import com.cityhub.service.ISeckillVoucherService;
import com.cityhub.service.IUserInfoService;
import com.cityhub.service.IVoucherOrderRouterService;
import com.cityhub.service.IVoucherOrderService;
import com.cityhub.service.IVoucherReconcileLogService;
import com.cityhub.task.VoucherAllocationTask.StockReleased;
import com.cityhub.toolkit.SnowflakeIdGenerator;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;
import static com.cityhub.constant.RepeatExecuteLimitConstants.SECKILL_VOUCHER_ORDER;
import static com.cityhub.redis.RedisKeyBuild.createRedisKey;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
@RequiredArgsConstructor
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {
    private final SnowflakeIdGenerator idGenerator;
    private final ISeckillVoucherService seckillVoucherService;
    private final IUserInfoService userInfoService;
    private final SeckillVoucherMapper seckillVoucherMapper;
    private final IVoucherOrderRouterService voucherOrderRouterService;
    private final IVoucherReconcileLogService voucherReconcileLogService;
    private final SeckillVoucherOperate seckillVoucherOperate;
    private final SeckillVoucherProducer seckillVoucherProducer;
    private final RedisCache redisCache;
    private final StringRedisTemplate redis;
    private final ServiceLockTool serviceLockTool;
    private final RedisVoucherData redisVoucherData;
    private final ApplicationEventPublisher events;

    @Override
    public Result<Long> seckillVoucher(Long voucherId) {
        return doSeckillVoucherV2(voucherId);
    }

    public Result<Long> doSeckillVoucherV2(Long voucherId) {
        Long userId = currentUserId();
        SeckillVoucherFullModel sale = seckillVoucherService.queryByVoucherId(voucherId);
        verifyUserLevel(sale, userId);
        seckillVoucherService.loadVoucherStock(voucherId);
        return Result.ok(reserveAndSend(sale, userId, null));
    }

    /** 手动抢购与候补共用同一条预扣和投递链路，只有候补携带原始排队分值。 */
    private long reserveAndSend(SeckillVoucherFullModel sale, Long userId, Long queueScore) {
        Long voucherId = sale.getVoucherId();
        // 订单号用于客户端轮询，traceId 关联两端流水，UUID 标识同一次消息投递。
        long orderId = idGenerator.nextId();
        long traceId = idGenerator.nextId();
        String uuid = UUID.randomUUID().toString();
        long producedAt = System.currentTimeMillis();
        ZoneId zone = ZoneId.systemDefault();
        long begin = sale.getBeginTime().atZone(zone).toInstant().toEpochMilli();
        long end = sale.getEndTime().atZone(zone).toInstant().toEpochMilli();
        long traceTtl = Math.max(1, (end - producedAt) / 1000 + Duration.ofDays(1).toSeconds());

        // 同一券的所有键使用相同的 Hash Tag，由 Redis 时间决定活动窗口。
        List<RedisKeyBuild> keys = List.of(
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_STOCK_TAG_KEY, voucherId),
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_USER_TAG_KEY, voucherId),
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_TRACE_LOG_TAG_KEY, voucherId),
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_PENDING_TAG_KEY, voucherId),
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_SUBSCRIBE_ZSET_TAG_KEY, voucherId),
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_CLAIM_OWNER_TAG_KEY, voucherId));
        // 库存调整持写锁，预扣只在脚本执行期间持读锁，不能跨 Kafka 网络调用。
        RLock stockLock = serviceLockTool.getLock(LockType.Read, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId);
        serviceLockTool.acquire(stockLock);
        SeckillVoucherDomain result;
        try {
            result = seckillVoucherOperate.execute(keys, voucherId.toString(), userId.toString(),
                    Long.toString(begin), Long.toString(end), sale.getStatus().toString(), Long.toString(orderId),
                    Long.toString(traceId), LogType.DEDUCT.getCode().toString(), Long.toString(traceTtl), uuid,
                    queueScore == null ? "" : queueScore.toString());
        } finally {
            stockLock.unlock();
        }
        if (result.code() != BaseCode.SUCCESS.getCode()) {
            BaseCode code = BaseCode.getRc(result.code());
            throw code == null ? new CityHubFrameException("秒杀预扣失败") : new CityHubFrameException(code);
        }

        // 预扣成功只表示已受理。数据库事务由 Kafka 消费线程独立开启。
        var body = new SeckillVoucherMessage(userId, voucherId, orderId, traceId,
                result.beforeQty(), result.deductQty(), result.afterQty(), queueScore != null);
        seckillVoucherProducer.sendPayload(new MessageExtend<>(uuid, Long.toString(orderId), producedAt, body));
        return orderId;
    }

    private Long currentUserId() {
        UserDTO user = UserHolder.getUser();
        if (user == null || user.getId() == null) {
            throw new CityHubFrameException(BaseCode.USER_NOT_EXIST);
        }
        return user.getId();
    }

    private void verifyUserLevel(SeckillVoucherFullModel sale, Long userId) {
        String levels = sale.getAllowedLevels();
        boolean hasList = levels != null && !levels.isBlank();
        if (!hasList && sale.getMinLevel() == null) {
            return;
        }
        UserInfo info = userInfoService.getByUserId(userId);
        if (info == null) {
            throw new CityHubFrameException(BaseCode.USER_NOT_EXIST);
        }
        Integer level = info.getLevel();
        if (level == null || (sale.getMinLevel() != null && level < sale.getMinLevel())
                || (hasList && Arrays.stream(levels.split(",")).map(String::trim).noneMatch(level.toString()::equals))) {
            throw new CityHubFrameException("当前会员级别不满足参与条件");
        }
    }

    @Override
    @RepeatExecuteLimit(name = SECKILL_VOUCHER_ORDER, keys = "#message.uuid")
    @Transactional(rollbackFor = Exception.class)
    public boolean createVoucherOrderV2(MessageExtend<SeckillVoucherMessage> message) {
        SeckillVoucherMessage body = message.getMessageBody();
        // 同单重放直接确认；不同订单号的重复购买则需要撤销第二次预扣。
        VoucherOrder existing = baseMapper.findNormal(body.userId(), body.voucherId(), OrderStatus.NORMAL.getCode());
        if (existing != null) {
            if (existing.getId().equals(body.orderId())) {
                return false;
            }
            throw new CityHubFrameException(BaseCode.VOUCHER_ORDER_EXIST);
        }
        if (body.autoIssue()) {
            // 消费和退订在同一把用户券锁内执行。已退订的旧消息交给现有补偿链路。
            RedisKeyBuild queue = createRedisKey(RedisKeyManage.SECKILL_SUBSCRIBE_ZSET_TAG_KEY, body.voucherId());
            Double score = redisCache.scoreForZSet(queue, body.userId().toString());
            var trace = redisVoucherData.trace(body.voucherId(), body.traceId().toString());
            if (score == null || !Long.toString(score.longValue()).equals(trace.getQueueScore())) {
                throw new CityHubFrameException(BaseCode.VOUCHER_SUBSCRIPTION_CHANGED);
            }
        }
        if (seckillVoucherMapper.deductStock(body.voucherId()) != 1) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_STOCK_INSUFFICIENT);
        }

        LocalDateTime now = LocalDateTime.now();
        VoucherOrder order = new VoucherOrder().setId(body.orderId()).setUserId(body.userId())
                .setReconciliationStatus(ReconciliationStatus.PENDING.getCode())
                .setVoucherId(body.voucherId()).setStatus(OrderStatus.NORMAL.getCode()).setCreateTime(now);
        VoucherOrderRouter route = new VoucherOrderRouter().setId(idGenerator.nextId()).setOrderId(order.getId())
                .setUserId(order.getUserId()).setVoucherId(order.getVoucherId()).setCreateTime(now).setUpdateTime(now);
        if (!save(order) || !voucherOrderRouterService.save(route)) {
            throw new CityHubFrameException("保存订单或路由失败");
        }
        voucherReconcileLogService.saveReconcileLog(LogType.DEDUCT, BusinessType.SUCCESS,
                "order created", body.traceId(), message);

        // 轮询不能读到未提交的订单；提交后的缓存故障也不能触发业务回滚。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redisCache.set(RedisKeyBuild.createRedisKey(RedisKeyManage.DB_SECKILL_ORDER_KEY, order.getId()),
                            order, 60, TimeUnit.SECONDS);
                } catch (RuntimeException ex) {
                    log.warn("订单缓存写入失败，轮询将使用路由表 orderId={}", order.getId(), ex);
                }
            }
        });
        return true;
    }
    
    @Override
    public Long getSeckillVoucherOrder(GetVoucherOrderDto dto) {
        Long userId = currentUserId();
        Long orderId = dto.getOrderId();
        try {
            VoucherOrder cached = redisCache.get(RedisKeyBuild.createRedisKey(RedisKeyManage.DB_SECKILL_ORDER_KEY,
                    orderId), VoucherOrder.class);
            if (cached != null) {
                return userId.equals(cached.getUserId()) && OrderStatus.NORMAL.getCode().equals(cached.getStatus())
                        ? cached.getId() : null;
            }
        } catch (RuntimeException ex) {
            log.warn("读取订单缓存失败 orderId={}", orderId, ex);
        }
        VoucherOrderRouter route = voucherOrderRouterService.findByOrderId(orderId);
        if (route == null || !userId.equals(route.getUserId())) {
            return null;
        }
        VoucherOrder order = baseMapper.findNormal(userId, route.getVoucherId(), OrderStatus.NORMAL.getCode());
        return order != null && orderId.equals(order.getId()) ? orderId : null;
    }
    
    @Override
    public Long getSeckillVoucherOrderIdByVoucherId(GetVoucherOrderByVoucherIdDto dto) {
        GetVoucherOrderRouterDto query = new GetVoucherOrderRouterDto();
        query.setVoucherId(dto.getVoucherId());
        return voucherOrderRouterService.get(query);
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean cancel(CancelVoucherOrderDto dto) {
        Long voucherId = dto.getVoucherId();
        Long userId = currentUserId();
        // 与消费者保持相同锁顺序，避免发券确认和取消互相覆盖。
        RLock orderLock = serviceLockTool.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + voucherId, userId);
        serviceLockTool.lockForTransaction(orderLock);
        VoucherOrder order = baseMapper.findNormal(userId, voucherId, OrderStatus.NORMAL.getCode());
        if (order == null) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_ORDER_NOT_EXIST);
        }
        long traceId = idGenerator.nextId();
        RLock stockLock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, voucherId);
        serviceLockTool.lockForTransaction(stockLock);
        var sale = seckillVoucherMapper.findByVoucherId(voucherId);
        if (sale == null) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_NOT_EXIST);
        }
        boolean cancelled = update(Wrappers.<VoucherOrder>lambdaUpdate()
                .eq(VoucherOrder::getUserId, userId).eq(VoucherOrder::getVoucherId, voucherId)
                .eq(VoucherOrder::getId, order.getId()).eq(VoucherOrder::getStatus, OrderStatus.NORMAL.getCode())
                .set(VoucherOrder::getStatus, OrderStatus.CANCEL.getCode())
                .set(VoucherOrder::getReconciliationStatus, ReconciliationStatus.PENDING.getCode())
                .set(VoucherOrder::getUpdateTime, LocalDateTime.now()));
        VoucherReconcileLogDto logEntry = new VoucherReconcileLogDto()
                .setOrderId(order.getId()).setUserId(userId).setVoucherId(voucherId)
                .setTraceId(traceId).setLogType(LogType.RESTORE.getCode()).setBusinessType(BusinessType.CANCEL.getCode())
                .setBeforeQty(sale.getStock()).setChangeQty(1).setAfterQty(sale.getStock() + 1)
                .setDetail("cancel voucher order");
        if (!cancelled || !seckillVoucherService.rollbackStock(voucherId)
                || !voucherReconcileLogService.saveReconcileLog(logEntry)) {
            throw new CityHubFrameException("取消领取失败");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                redisVoucherData.cancelCommitted(order, traceId, sale.getStock());
            }
        });
        events.publishEvent(new StockReleased(voucherId, userId, 1));
        return true;
    }
    
    @Override
    public boolean autoIssueVoucherToEarliestSubscriber(final Long voucherId, final Long excludeUserId) {
        RLock lock = serviceLockTool.getLock(LockType.Reentrant, "seckill:auto-issue", voucherId);
        serviceLockTool.acquire(lock);
        try {
            SeckillVoucherFullModel sale = seckillVoucherService.queryByVoucherId(voucherId);
            LocalDateTime now = LocalDateTime.now();
            if (!VoucherStatus.AVAILABLE.getCode().equals(sale.getStatus()) || sale.getBeginTime() == null
                    || sale.getEndTime() == null || now.isBefore(sale.getBeginTime()) || !now.isBefore(sale.getEndTime())) {
                return false;
            }
            seckillVoucherService.loadVoucherStock(voucherId);
            return findEarliestCandidateAndIssue(sale, excludeUserId);
        } finally {
            lock.unlock();
        }
    }

    private boolean findEarliestCandidateAndIssue(SeckillVoucherFullModel sale, Long excludeUserId) {
        Long voucherId = sale.getVoucherId();
        String queue = redisCache.fullKey(createRedisKey(RedisKeyManage.SECKILL_SUBSCRIBE_ZSET_TAG_KEY, voucherId));
        String purchased = redisCache.fullKey(createRedisKey(RedisKeyManage.SECKILL_USER_TAG_KEY, voucherId));
        // 按分值游标翻页，前一页有成员出队时不会跳过下一位。筛选期间绝不提前出队。
        double nextScore = 0;
        while (true) {
            Set<ZSetOperations.TypedTuple<String>> page = redis.opsForZSet()
                    .rangeByScoreWithScores(queue, nextScore, Double.POSITIVE_INFINITY, 0, 50);
            if (page == null || page.isEmpty()) {
                return false;
            }
            for (var candidate : page) {
                long score = candidate.getScore().longValue();
                nextScore = score + 1;
                String member = candidate.getValue();
                Long userId;
                try {
                    userId = Long.valueOf(member);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                if (userId <= 0 || userId.equals(excludeUserId)
                        || Boolean.TRUE.equals(redis.opsForSet().isMember(purchased, member))) {
                    continue;
                }
                try {
                    if (issueToCandidate(sale, userId, score)) {
                        return true;
                    }
                } catch (CityHubFrameException ex) {
                    // 筛选后对方自己下了单或取消了订阅，继续尝试下一位。
                    if (BaseCode.SECKILL_VOUCHER_CLAIM.getCode().equals(ex.getCode())
                            || BaseCode.VOUCHER_SUBSCRIPTION_CHANGED.getCode().equals(ex.getCode())) {
                        continue;
                    }
                    if (BaseCode.SECKILL_VOUCHER_STOCK_INSUFFICIENT.getCode().equals(ex.getCode())) {
                        return false;
                    }
                    throw ex;
                }
            }
        }
    }

    private boolean issueToCandidate(SeckillVoucherFullModel sale, Long userId, long score) {
        try {
            verifyUserLevel(sale, userId);
        } catch (CityHubFrameException ineligible) {
            // 保留原顺位，用户等级变化后下次补库存仍可参与。
            return false;
        }
        reserveAndSend(sale, userId, score);
        return true;
    }
}
