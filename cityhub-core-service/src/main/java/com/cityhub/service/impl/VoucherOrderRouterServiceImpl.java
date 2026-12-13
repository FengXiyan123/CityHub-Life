package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.cityhub.dto.GetVoucherOrderRouterDto;
import com.cityhub.entity.VoucherOrder;
import com.cityhub.entity.VoucherOrderRouter;
import com.cityhub.enums.OrderStatus;
import com.cityhub.enums.BaseCode;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.mapper.VoucherOrderMapper;
import com.cityhub.mapper.VoucherOrderRouterMapper;
import com.cityhub.service.IVoucherOrderRouterService;
import com.cityhub.utils.UserHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单路由实现 接口
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
@Service
public class VoucherOrderRouterServiceImpl extends ServiceImpl<VoucherOrderRouterMapper, VoucherOrderRouter> implements IVoucherOrderRouterService {
    private final VoucherOrderMapper orders;
    
    @Override
    public Long get(GetVoucherOrderRouterDto dto) {
        // 按券查我的订单时已经有两个分片键，无需扫描以 order_id 路由的表。
        var user = UserHolder.getUser();
        if (user == null || user.getId() == null) {
            throw new CityHubFrameException(BaseCode.USER_NOT_EXIST);
        }
        VoucherOrder order = orders.findNormal(user.getId(), dto.getVoucherId(), OrderStatus.NORMAL.getCode());
        return order == null ? null : order.getId();
    }

    @Override
    public VoucherOrderRouter findByOrderId(Long orderId) {
        return lambdaQuery().eq(VoucherOrderRouter::getOrderId, orderId).one();
    }
}
