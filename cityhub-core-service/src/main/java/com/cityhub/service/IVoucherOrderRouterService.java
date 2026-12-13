package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.GetVoucherOrderRouterDto;
import com.cityhub.entity.VoucherOrderRouter;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单路由 接口
 * @author:FengXiyan
 **/
public interface IVoucherOrderRouterService extends IService<VoucherOrderRouter> {
    
    Long get(GetVoucherOrderRouterDto getVoucherOrderRouterDto);

    VoucherOrderRouter findByOrderId(Long orderId);
}
