package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.DelayVoucherReminderDto;
import com.cityhub.dto.Result;
import com.cityhub.dto.SeckillVoucherDto;
import com.cityhub.dto.UpdateSeckillVoucherDto;
import com.cityhub.dto.UpdateSeckillVoucherStockDto;
import com.cityhub.dto.VoucherDto;
import com.cityhub.dto.VoucherSubscribeBatchDto;
import com.cityhub.dto.VoucherSubscribeDto;
import com.cityhub.entity.Voucher;
import com.cityhub.vo.GetSubscribeStatusVo;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券 接口
 * @author:FengXiyan
 **/
public interface IVoucherService extends IService<Voucher> {

    Long addVoucher(VoucherDto voucherDto);
    
    Result<List<Voucher>> queryVoucherOfShop(Long shopId);

    Long addSeckillVoucher(SeckillVoucherDto seckillVoucherDto);
    
    void updateSeckillVoucher(UpdateSeckillVoucherDto updateSeckillVoucherDto);
    
    void updateSeckillVoucherStock(UpdateSeckillVoucherStockDto updateSeckillVoucherDto);
    
    void subscribe(VoucherSubscribeDto voucherSubscribeDto);
    
    void unsubscribe(VoucherSubscribeDto voucherSubscribeDto);
    
    Integer getSubscribeStatus(VoucherSubscribeDto voucherSubscribeDto);
    
    List<GetSubscribeStatusVo> getSubscribeStatusBatch(VoucherSubscribeBatchDto voucherSubscribeBatchDto);
    
    void delayVoucherReminder(DelayVoucherReminderDto delayVoucherReminderDto);
}
