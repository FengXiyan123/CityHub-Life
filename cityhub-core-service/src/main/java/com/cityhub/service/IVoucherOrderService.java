package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.CancelVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderByVoucherIdDto;
import com.cityhub.dto.GetVoucherOrderDto;
import com.cityhub.dto.Result;
import com.cityhub.entity.VoucherOrder;
import com.cityhub.kafka.SeckillVoucherMessage;
import com.cityhub.mq.MessageExtend;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单 接口
 * @author:FengXiyan
 **/
public interface IVoucherOrderService extends IService<VoucherOrder> {

    Result<Long> seckillVoucher(Long voucherId);

    /** 由 Kafka 消费端通过 Spring 代理调用，事务提交后才可确认消息。 */
    boolean createVoucherOrderV2(MessageExtend<SeckillVoucherMessage> message);
    
    Long getSeckillVoucherOrder(GetVoucherOrderDto getVoucherOrderDto);
    
    Boolean cancel(CancelVoucherOrderDto cancelVoucherOrderDto);
    
    boolean autoIssueVoucherToEarliestSubscriber(final Long voucherId, final Long excludeUserId);
    
    Long getSeckillVoucherOrderIdByVoucherId(GetVoucherOrderByVoucherIdDto getVoucherOrderByVoucherIdDto);
}
