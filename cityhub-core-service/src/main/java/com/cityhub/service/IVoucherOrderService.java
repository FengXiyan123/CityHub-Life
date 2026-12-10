package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.CancelVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderByVoucherIdDto;
import com.cityhub.dto.GetVoucherOrderDto;
import com.cityhub.dto.Result;
import com.cityhub.entity.VoucherOrder;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单 接口
 * @author:FengXiyan
 **/
public interface IVoucherOrderService extends IService<VoucherOrder> {

    Result<Long> seckillVoucher(Long voucherId);
    
    Long getSeckillVoucherOrder(GetVoucherOrderDto getVoucherOrderDto);
    
    Boolean cancel(CancelVoucherOrderDto cancelVoucherOrderDto);
    
    boolean autoIssueVoucherToEarliestSubscriber(final Long voucherId, final Long excludeUserId);
    
    Long getSeckillVoucherOrderIdByVoucherId(GetVoucherOrderByVoucherIdDto getVoucherOrderByVoucherIdDto);
}
