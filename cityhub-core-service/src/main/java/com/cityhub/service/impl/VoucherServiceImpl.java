package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.dto.DelayVoucherReminderDto;
import com.cityhub.dto.Result;
import com.cityhub.dto.SeckillVoucherDto;
import com.cityhub.dto.UpdateSeckillVoucherDto;
import com.cityhub.dto.UpdateSeckillVoucherStockDto;
import com.cityhub.dto.VoucherDto;
import com.cityhub.dto.VoucherSubscribeBatchDto;
import com.cityhub.dto.VoucherSubscribeDto;
import com.cityhub.entity.Voucher;
import com.cityhub.mapper.VoucherMapper;
import com.cityhub.service.IVoucherService;
import com.cityhub.vo.GetSubscribeStatusVo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class VoucherServiceImpl extends ServiceImpl<VoucherMapper, Voucher> implements IVoucherService {
    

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
    public Long addSeckillVoucher(SeckillVoucherDto seckillVoucherDto) {
        return null;
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSeckillVoucher(UpdateSeckillVoucherDto updateSeckillVoucherDto) {
        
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
