package com.cityhub.service.impl;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.CancelVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderByVoucherIdDto;
import com.cityhub.dto.GetVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderRouterDto;
import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.entity.UserInfo;
import com.cityhub.entity.VoucherOrder;
import com.cityhub.entity.VoucherOrderRouter;
import com.cityhub.enums.BaseCode;
import com.cityhub.enums.BusinessType;
import com.cityhub.enums.LogType;
import com.cityhub.enums.OrderStatus;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.kafka.producer.SeckillVoucherProducer;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.VoucherOrderMapper;
import com.cityhub.model.SeckillVoucherDomain;
import com.cityhub.model.SeckillVoucherFullModel;
import com.cityhub.mq.MessageExtend;
import com.cityhub.operate.SeckillVoucherOperate;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.cityhub.redis.RedisKeyManage;
import com.cityhub.service.ISeckillVoucherService;
import com.cityhub.service.IUserInfoService;
import com.cityhub.service.IVoucherOrderRouterService;
import com.cityhub.service.IVoucherOrderService;
import com.cityhub.service.IVoucherReconcileLogService;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
@RequiredArgsConstructor
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder> implements IVoucherOrderService {
    private final ISeckillVoucherService seckillVoucherService;
    private final IUserInfoService userInfoService;
    private final SeckillVoucherMapper seckillVoucherMapper;
    private final IVoucherOrderRouterService voucherOrderRouterService;
    private final IVoucherReconcileLogService voucherReconcileLogService;
    private final SeckillVoucherOperate seckillVoucherOperate;
    private final SeckillVoucherProducer seckillVoucherProducer;
    private final RedisCache redisCache;

    @Override
    public Result<Long> seckillVoucher(Long voucherId) {
        return doSeckillVoucherV2(voucherId);
    }

    public Result<Long> doSeckillVoucherV2(Long voucherId) {
        Long userId = currentUserId();
        SeckillVoucherFullModel sale = seckillVoucherService.queryByVoucherId(voucherId);
        verifyUserLevel(sale, userId);
        seckillVoucherService.loadVoucherStock(voucherId);

        // 订单号用于客户端轮询，traceId 关联两端流水，UUID 标识同一次消息投递。
        long orderId = IdWorker.getId();
        long traceId = IdWorker.getId();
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
                RedisKeyBuild.createRedisKey(RedisKeyManage.SECKILL_PENDING_TAG_KEY, voucherId));
        SeckillVoucherDomain result = seckillVoucherOperate.execute(keys, voucherId.toString(), userId.toString(),
                Long.toString(begin), Long.toString(end), sale.getStatus().toString(), Long.toString(orderId),
                Long.toString(traceId), LogType.DEDUCT.getCode().toString(), Long.toString(traceTtl), uuid);
        if (result.code() != BaseCode.SUCCESS.getCode()) {
            BaseCode code = BaseCode.getRc(result.code());
            throw code == null ? new CityHubFrameException("秒杀预扣失败") : new CityHubFrameException(code);
        }

        // 预扣成功只表示已受理。数据库事务由 Kafka 消费线程独立开启。
        var body = new SeckillVoucherMessage(userId, voucherId, orderId, traceId,
                result.beforeQty(), result.deductQty(), result.afterQty(), false);
        seckillVoucherProducer.sendPayload(new MessageExtend<>(uuid, Long.toString(orderId), producedAt, body));
        return Result.ok(orderId);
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
        if (seckillVoucherMapper.deductStock(body.voucherId()) != 1) {
            throw new CityHubFrameException(BaseCode.SECKILL_VOUCHER_STOCK_INSUFFICIENT);
        }

        LocalDateTime now = LocalDateTime.now();
        VoucherOrder order = new VoucherOrder().setId(body.orderId()).setUserId(body.userId())
                .setVoucherId(body.voucherId()).setStatus(OrderStatus.NORMAL.getCode()).setCreateTime(now);
        VoucherOrderRouter route = new VoucherOrderRouter().setId(IdWorker.getId()).setOrderId(order.getId())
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
    public Boolean cancel(CancelVoucherOrderDto cancelVoucherOrderDto) {
        return false;
    }
    
    @Override
    public boolean autoIssueVoucherToEarliestSubscriber(final Long voucherId, final Long excludeUserId) {
        return false;
    }
}
