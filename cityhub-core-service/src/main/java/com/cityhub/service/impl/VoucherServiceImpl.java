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
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.lock.LockType;
import com.cityhub.lock.ServiceLockTool;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.mapper.VoucherMapper;
import com.cityhub.service.IVoucherService;
import com.cityhub.vo.GetSubscribeStatusVo;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static com.cityhub.constant.Constant.BLOOM_FILTER_HANDLER_VOUCHER;
import static com.cityhub.constant.DistributedLockConstants.UPDATE_SECKILL_VOUCHER_LOCK;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券 接口实现
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
@Service
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {
    private final SeckillVoucherMapper seckillMapper;
    private final ServiceLockTool serviceLockTool;
    private final BloomFilterHandlerFactory bloomFilterHandlerFactory;
    private final SeckillVoucherCacheInvalidationPublisher invalidationPublisher;

    @Value("${seckill.reminder.ahead.seconds:120}")
    private long reminderAheadSeconds;
    
    @Override
    public Long addVoucher(VoucherDto voucherDto) {
        return null;
    }
    
    @Override
    public Result<List<Voucher>> queryVoucherOfShop(Long shopId) {
        return null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addSeckillVoucher(SeckillVoucherDto dto) {
        checkPeriod(dto.getBeginTime(), dto.getEndTime());
        if (dto.getStock() == null || dto.getStock() < 0) {
            throw new CityHubFrameException("库存不能为负或为空");
        }
        long id = IdWorker.getId();
        RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, id);
        serviceLockTool.lockForTransaction(lock, () -> invalidationPublisher.publishInvalidate(id, "create"));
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
        return id;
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
        if (!changeBase && !changeSale) {
            return;
        }
        // 先持写锁，再读取旧数据。提交成功后清理缓存并广播，回滚只释放写锁。
        RLock lock = serviceLockTool.getLock(LockType.Write, UPDATE_SECKILL_VOUCHER_LOCK, id);
        serviceLockTool.lockForTransaction(lock, () -> invalidationPublisher.publishInvalidate(id, "update"));
        SeckillVoucher current = seckillMapper.findByVoucherId(id);
        if (current == null || (!changeBase && getById(id) == null)) {
            throw new CityHubFrameException("秒杀优惠券不存在");
        }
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
    }

    private static void checkPeriod(LocalDateTime begin, LocalDateTime end) {
        if (begin == null || end == null || !end.isAfter(begin)) {
            throw new CityHubFrameException("结束时间必须晚于开始时间");
        }
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeckillVoucherStock(UpdateSeckillVoucherStockDto updateSeckillVoucherDto) {
        
    }
    
    @Override
    public void subscribe(final VoucherSubscribeDto voucherSubscribeDto) {
        
    }
    
    @Override
    public void unsubscribe(final VoucherSubscribeDto voucherSubscribeDto) {
        
    }
    
    @Override
    public Integer getSubscribeStatus(final VoucherSubscribeDto voucherSubscribeDto) {
        return null;
    }
    
    @Override
    public List<GetSubscribeStatusVo> getSubscribeStatusBatch(final VoucherSubscribeBatchDto voucherSubscribeBatchDto) {
        return null;
    }
    
    
    @Override
    public void delayVoucherReminder(DelayVoucherReminderDto delayVoucherReminderDto) {
        
    }
}
