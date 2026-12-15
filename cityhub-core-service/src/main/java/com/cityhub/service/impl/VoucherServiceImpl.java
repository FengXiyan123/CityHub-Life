package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.bloom.BloomFilterHandlerFactory;
import com.cityhub.cache.SeckillVoucherCacheInvalidationPublisher;
import com.cityhub.dto.DelayVoucherReminderDto;
import com.cityhub.dto.Result;
import com.cityhub.dto.SeckillVoucherDto;
import com.cityhub.dto.UpdateSeckillVoucherDto;
import com.cityhub.dto.UpdateSeckillVoucherStockDto;
import com.cityhub.dto.VoucherDto;
import com.cityhub.dto.VoucherSubscribeBatchDto;
import com.cityhub.dto.VoucherSubscribeDto;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.entity.Voucher;
import com.cityhub.enums.BaseCode;
import com.cityhub.enums.OrderStatus;
import com.cityhub.enums.SubscribeStatus;
import com.cityhub.enums.VoucherStatus;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.ShopMapper;
import com.cityhub.mapper.VoucherMapper;
import com.cityhub.mapper.VoucherOrderMapper;
import com.cityhub.model.SeckillVoucherFullModel;
import com.cityhub.operate.VoucherSubscribeOperate;
import com.cityhub.reminder.VoucherReminderQueue;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.ISeckillVoucherService;
import com.cityhub.service.IVoucherService;
import com.cityhub.task.VoucherAllocationTask.StockReleased;
import com.cityhub.utils.UserHolder;
import com.cityhub.vo.GetSubscribeStatusVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_VOUCHER;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_LOCK;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_STOCK_LOCK;
import static com.cityhub.constant.RepeatExecuteLimitConstants.SECKILL_VOUCHER_ORDER;
import static com.cityhub.redis.RedisKeyBuild.createRedisKey;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券 接口实现
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
@Slf4j
@Service
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {
    private final SeckillVoucherMapper seckillMapper;
    private final ShopMapper shops;
    private final ServiceLockTool serviceLockTool;
    private final BloomFilterHandlerFactory bloomFilterHandlerFactory;
    private final SeckillVoucherCacheInvalidationPublisher invalidationPublisher;
    private final ISeckillVoucherService seckillVoucherService;
    private final VoucherOrderMapper orderMapper;
    private final VoucherSubscribeOperate subscriptions;
    private final ApplicationEventPublisher events;
    private final RedisCache redisCache;
    private final StringRedisTemplate redis;

    private final VoucherReminderQueue reminderQueue;
    
    @Override
    public Long addVoucher(VoucherDto voucherDto) {
        checkNewVoucher(voucherDto.getShopId(), voucherDto.getType(), 0, voucherDto.getStatus(),
                voucherDto.getPayValue(), voucherDto.getActualValue());
        Voucher voucher = new Voucher();
        BeanUtils.copyProperties(voucherDto, voucher);
        voucher.setId(IdWorker.getId()).setType(0);
        if (!save(voucher)) {
            throw new CityHubFrameException("保存普通优惠券失败");
        }
        return voucher.getId();
    }
    
    @Override
    public Result<List<Voucher>> queryVoucherOfShop(Long shopId) {
        List<Voucher> vouchers = baseMapper.queryVoucherOfShop(shopId);
        for (Voucher voucher : vouchers) {
            if (voucher.getStock() != null) {
                voucher.setStock(seckillVoucherService.availableStock(voucher.getId()));
            }
        }
        return Result.ok(vouchers);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addSeckillVoucher(SeckillVoucherDto dto) {
        checkNewVoucher(dto.getShopId(), dto.getType(), 1, dto.getStatus(), dto.getPayValue(), dto.getActualValue());
        checkLevels(dto.getAllowedLevels(), dto.getMinLevel());
        checkPeriod(dto.getBeginTime(), dto.getEndTime());
        if (dto.getStock() == null || dto.getStock() < 0) {
            throw new CityHubFrameException("库存不能为负或为空");
        }
        long id = IdWorker.getId();
        RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, id);
        serviceLockTool.lockForTransaction(lock);
        serviceLockTool.lockForTransaction(serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, id));
        // 提交前将新券加入共享过滤器，避免首次请求被误拦。
        bloomFilterHandlerFactory.get(BLOOM_FILTER_HANDLER_VOUCHER).add(id);
        Voucher voucher = new Voucher().setId(id).setShopId(dto.getShopId()).setType(1)
                .setTitle(dto.getTitle()).setSubTitle(dto.getSubTitle()).setRules(dto.getRules())
                .setPayValue(dto.getPayValue()).setActualValue(dto.getActualValue()).setStatus(dto.getStatus());
        SeckillVoucher sale = new SeckillVoucher().setId(IdWorker.getId()).setVoucherId(id)
                .setInitStock(dto.getStock()).setStock(dto.getStock())
                .setBeginTime(dto.getBeginTime()).setEndTime(dto.getEndTime())
                .setAllowedLevels(dto.getAllowedLevels()).setMinLevel(dto.getMinLevel());
        if (!save(voucher) || seckillMapper.insert(sale) != 1) {
            throw new CityHubFrameException("保存秒杀优惠券失败");
        }
        // 只在提交后预热，回滚时既不发布可售库存，也不产生提醒。
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    warmVoucherCache(voucher, sale);
                } catch (RuntimeException ex) {
                    log.error("新券预热失败，回退到按需加载 voucherId={}", id, ex);
                    invalidationPublisher.publishInvalidate(id, "update");
                }
                if (VoucherStatus.AVAILABLE.getCode().equals(voucher.getStatus())) {
                    sendDelayedVoucherReminder(sale);
                }
            }
        });
        return id;
    }

    private void warmVoucherCache(Voucher voucher, SeckillVoucher sale) {
        Long id = sale.getVoucherId();
        long ttl = Math.max(1, Duration.between(LocalDateTime.now(), sale.getEndTime()).getSeconds());
        var details = new SeckillVoucherFullModel();
        BeanUtils.copyProperties(sale, details, "stock");
        details.setShopId(voucher.getShopId()).setStatus(voucher.getStatus());
        redisCache.del(createRedisKey(RedisKeyManage.SECKILL_VOUCHER_NULL_TAG_KEY, id));
        redisCache.set(createRedisKey(RedisKeyManage.SECKILL_STOCK_TAG_KEY, id), sale.getStock(), ttl, TimeUnit.SECONDS);
        redisCache.set(createRedisKey(RedisKeyManage.SECKILL_VOUCHER_TAG_KEY, id), details, ttl, TimeUnit.SECONDS);
        invalidationPublisher.publishLocalInvalidation(id, "create");
    }

    public void sendDelayedVoucherReminder(SeckillVoucher sale) {
        reminderQueue.schedule(sale.getVoucherId(), sale.getBeginTime());
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeckillVoucher(UpdateSeckillVoucherDto dto) {
        Long id = dto.getVoucherId();
        if (id == null || id <= 0) {
            throw new CityHubFrameException("优惠券 ID 无效");
        }
        if (dto.getBeginTime() != null && dto.getEndTime() != null) {
            checkPeriod(dto.getBeginTime(), dto.getEndTime());
        }
        boolean changeBase = dto.getTitle() != null || dto.getSubTitle() != null || dto.getRules() != null
                || dto.getPayValue() != null || dto.getActualValue() != null
                || dto.getType() != null || dto.getStatus() != null;
        boolean changeSale = dto.getBeginTime() != null || dto.getEndTime() != null
                || dto.getAllowedLevels() != null || dto.getMinLevel() != null;
        if (!changeBase && !changeSale || dto.getAllowedCities() != null) {
            throw new CityHubFrameException("请提供有效的活动修改字段，当前不支持按城市限制");
        }
        if (dto.getType() != null && dto.getType() != 1 || dto.getStatus() != null
                && VoucherStatus.getRc(dto.getStatus()) == null) {
            throw new CityHubFrameException("秒杀券类型或状态无效");
        }
        if (dto.getTitle() != null && dto.getTitle().isBlank()
                || dto.getSubTitle() != null && dto.getSubTitle().isBlank()) {
            throw new CityHubFrameException("优惠券标题不能为空");
        }
        checkLevels(dto.getAllowedLevels(), dto.getMinLevel());
        // 先持写锁，再读取旧数据。提交成功后清理缓存并广播，回滚只释放写锁。
        RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, id);
        serviceLockTool.lockForTransaction(lock);
        serviceLockTool.lockForTransaction(serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, id));
        SeckillVoucher current = seckillMapper.findByVoucherId(id);
        Voucher original = getById(id);
        if (current == null || original == null || !Integer.valueOf(1).equals(original.getType())) {
            throw new CityHubFrameException("秒杀优惠券不存在");
        }
        checkAmounts(dto.getPayValue() == null ? original.getPayValue() : dto.getPayValue(),
                dto.getActualValue() == null ? original.getActualValue() : dto.getActualValue());
        if (changeBase) {
            Voucher patch = new Voucher().setId(id).setTitle(dto.getTitle()).setSubTitle(dto.getSubTitle())
                    .setRules(dto.getRules()).setPayValue(dto.getPayValue()).setActualValue(dto.getActualValue())
                    .setType(dto.getType()).setStatus(dto.getStatus()).setUpdateTime(LocalDateTime.now());
            if (!updateById(patch)) {
                throw new CityHubFrameException("更新优惠券失败");
            }
        }
        if (changeSale) {
            checkPeriod(dto.getBeginTime() == null ? current.getBeginTime() : dto.getBeginTime(),
                    dto.getEndTime() == null ? current.getEndTime() : dto.getEndTime());
            // 只更新传入字段，不能把查询时的库存快照写回；按 voucher_id 精确路由。
            SeckillVoucher patch = new SeckillVoucher().setBeginTime(dto.getBeginTime()).setEndTime(dto.getEndTime())
                    .setMinLevel(dto.getMinLevel()).setAllowedLevels(dto.getAllowedLevels())
                    .setUpdateTime(LocalDateTime.now());
            if (seckillMapper.update(patch, Wrappers.<SeckillVoucher>lambdaUpdate()
                    .eq(SeckillVoucher::getVoucherId, id)) != 1) {
                throw new CityHubFrameException("更新秒杀优惠券失败");
            }
        }
        LocalDateTime begin = dto.getBeginTime() == null ? current.getBeginTime() : dto.getBeginTime();
        Integer status = dto.getStatus() == null ? original.getStatus() : dto.getStatus();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidationPublisher.publishInvalidate(id, "update");
                if (VoucherStatus.AVAILABLE.getCode().equals(status)
                        && (!begin.equals(current.getBeginTime()) || !status.equals(original.getStatus()))) {
                    reminderQueue.schedule(id, begin);
                }
            }
        });
    }

    private void checkNewVoucher(Long shopId, Integer type, int expectedType, Integer status, Long pay, Long actual) {
        if (shopId == null || shopId <= 0 || shops.selectById(shopId) == null) {
            throw new CityHubFrameException("商铺不存在");
        }
        if (type == null || type != expectedType || status == null || VoucherStatus.getRc(status) == null) {
            throw new CityHubFrameException("优惠券类型或状态无效");
        }
        checkAmounts(pay, actual);
    }

    private static void checkAmounts(Long pay, Long actual) {
        if (pay == null || actual == null || pay < 0 || actual <= 0 || pay > actual) {
            throw new CityHubFrameException("优惠券金额无效，支付金额不能高于抵扣金额");
        }
    }

    private static void checkLevels(String levels, Integer minimum) {
        if (minimum != null && (minimum < 0 || minimum > 9)
                || levels != null && !levels.isEmpty() && !levels.matches("[0-9](,[0-9]){0,9}")) {
            throw new CityHubFrameException("会员等级范围为 0 至 9，多个等级请用英文逗号分隔");
        }
    }

    private static void checkPeriod(LocalDateTime begin, LocalDateTime end) {
        if (begin == null || end == null || !end.isAfter(begin)) {
            throw new CityHubFrameException("结束时间必须晚于开始时间");
        }
        if (!end.isAfter(LocalDateTime.now())) {
            throw new CityHubFrameException("结束时间必须晚于当前时间");
        }
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeckillVoucherStock(UpdateSeckillVoucherStockDto dto) {
        Long id = dto.getVoucherId();
        if (id == null || id <= 0 || dto.getInitStock() == null || dto.getInitStock() < 1) {
            throw new CityHubFrameException("优惠券 ID 或初始库存无效");
        }
        // 同时涉及详情和库存时统一先锁详情，避免更新活动时间与调整库存交叉覆盖。
        serviceLockTool.lockForTransaction(serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, id));
        RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_STOCK_LOCK, id);
        serviceLockTool.lockForTransaction(lock);
        SeckillVoucher sale = seckillMapper.findByVoucherId(id);
        if (sale == null) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_NOT_EXIST);
        }
        if (!sale.getEndTime().isAfter(LocalDateTime.now())) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_IS_OVER);
        }
        int delta = dto.getInitStock() - sale.getInitStock();
        if (delta == 0) {
            return;
        }
        // 不能把尚在 Kafka 中排队的预扣份额减掉，重建库存时也会扣除同一批预扣。
        long remaining = (long) sale.getStock() + delta;
        String pending = redisCache.fullKey(createRedisKey(RedisKeyManage.SECKILL_PENDING_TAG_KEY, id));
        long available = remaining - redis.opsForZSet().zCard(pending);
        var stockKey = createRedisKey(RedisKeyManage.SECKILL_STOCK_TAG_KEY, id);
        Integer oldRedisStock = redisCache.get(stockKey, Integer.class);
        if (available < 0 || remaining > Integer.MAX_VALUE || (oldRedisStock != null && (long) oldRedisStock + delta < 0)) {
            throw new CityHubFrameException(BaseCode.AFTER_SECKILL_VOUCHER_REMAIN_STOCK_NOT_NEGATIVE_NUMBER);
        }
        if (seckillMapper.update(null, Wrappers.<SeckillVoucher>lambdaUpdate()
                .eq(SeckillVoucher::getVoucherId, id)
                .set(SeckillVoucher::getInitStock, dto.getInitStock())
                .set(SeckillVoucher::getStock, (int) remaining)
                .set(SeckillVoucher::getUpdateTime, LocalDateTime.now())) != 1) {
            throw new CityHubFrameException("调整秒杀券库存失败");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                // 冷缓存也要扣除已售及待确认份额。用活动截止时间约束 TTL，不延长可售期。
                try {
                    long ttl = Math.max(1, Duration.between(LocalDateTime.now(), sale.getEndTime()).getSeconds());
                    redisCache.set(stockKey, available, ttl, TimeUnit.SECONDS);
                    redisCache.del(createRedisKey(RedisKeyManage.SECKILL_VOUCHER_TAG_KEY, id));
                    invalidationPublisher.publishLocalInvalidation(id, "stock");
                } catch (RuntimeException ex) {
                    log.error("库存同步失败，触发失效补偿 voucherId={}", id, ex);
                    invalidationPublisher.publishInvalidate(id, "update");
                }
            }
        });
        if (delta > 0) {
            events.publishEvent(new StockReleased(id, null, delta));
        }
    }
    
    @Override
    public void subscribe(VoucherSubscribeDto dto) {
        Long voucherId = dto.getVoucherId();
        Long userId = UserHolder.getUser().getId();
        var sale = seckillVoucherService.queryByVoucherId(voucherId);
        if (!VoucherStatus.AVAILABLE.getCode().equals(sale.getStatus())) {
            throw new CityHubFrameException(BaseCode.VOUCHER_UNAVAILABLE);
        }
        if (sale.getEndTime() == null || !sale.getEndTime().isAfter(LocalDateTime.now())) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_IS_OVER);
        }
        // 预扣已写入 Redis 已购集合，但订单仍可能失败。只有有效订单才表示已领取。
        RLock lock = serviceLockTool.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + voucherId, userId);
        serviceLockTool.acquire(lock);
        try {
            if (orderMapper.findNormal(userId, voucherId, OrderStatus.NORMAL.getCode()) != null) {
                subscriptions.purchased(voucherId, userId, sale.getEndTime());
                return;
            }
            seckillVoucherService.loadVoucherStock(voucherId);
            int result = subscriptions.subscribe(voucherId, userId, sale.getEndTime());
            if (result != SubscribeStatus.SUBSCRIBED.getCode() && result != SubscribeStatus.SUCCESS.getCode()) {
                throw new CityHubFrameException(BaseCode.getRc(result));
            }
        } finally {
            lock.unlock();
        }
    }
    
    @Override
    public void unsubscribe(VoucherSubscribeDto dto) {
        Long voucherId = dto.getVoucherId();
        Long userId = UserHolder.getUser().getId();
        // 与落单使用同一把锁：退订先完成时，消费者会拒绝尚未落库的自动发券。
        RLock lock = serviceLockTool.getLock(LockType.Reentrant, SECKILL_VOUCHER_ORDER + ":" + voucherId, userId);
        serviceLockTool.acquire(lock);
        try {
            subscriptions.unsubscribe(voucherId, userId);
        } finally {
            lock.unlock();
        }
    }
    
    @Override
    public Integer getSubscribeStatus(VoucherSubscribeDto dto) {
        return subscriptions.status(dto.getVoucherId(), UserHolder.getUser().getId());
    }
    
    @Override
    public List<GetSubscribeStatusVo> getSubscribeStatusBatch(VoucherSubscribeBatchDto dto) {
        Long userId = UserHolder.getUser().getId();
        return dto.getVoucherIdList().stream().distinct()
                .map(id -> new GetSubscribeStatusVo(id, subscriptions.status(id, userId))).toList();
    }
    
    
    @Override
    public void delayVoucherReminder(DelayVoucherReminderDto dto) {
        if (dto.getDelaySeconds() == null || dto.getDelaySeconds() < 0) {
            throw new CityHubFrameException("提醒延迟不能为负数");
        }
        var sale = seckillVoucherService.queryByVoucherId(dto.getVoucherId());
        if (!VoucherStatus.AVAILABLE.getCode().equals(sale.getStatus())) {
            throw new CityHubFrameException(BaseCode.VOUCHER_UNAVAILABLE);
        }
        reminderQueue.scheduleAfter(dto.getVoucherId(), sale.getBeginTime(), dto.getDelaySeconds());
    }
}
