package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.dto.GetVoucherOrderRouterDto;
import com.cityhub.entity.VoucherOrderRouter;
import com.cityhub.mapper.VoucherOrderRouterMapper;
import com.cityhub.service.IVoucherOrderRouterService;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单路由实现 接口
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class VoucherOrderRouterServiceImpl extends ServiceImpl<VoucherOrderRouterMapper, VoucherOrderRouter> implements IVoucherOrderRouterService {
    
    @Override
    public Long get(GetVoucherOrderRouterDto getVoucherOrderRouterDto) {
        return null;
    }
}
