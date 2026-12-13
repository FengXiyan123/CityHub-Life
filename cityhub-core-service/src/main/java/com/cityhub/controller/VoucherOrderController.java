package com.cityhub.controller;

import com.cityhub.dto.GetVoucherOrderByVoucherIdDto;
import com.cityhub.dto.GetVoucherOrderDto;
import com.cityhub.dto.Result;
import com.cityhub.service.IVoucherOrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @program:CityHub-Life重构版
 * @description: 登录用户的秒杀申请和订单确认。受理号不代表已经落单
 * @author:FengXiyan
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/voucher-order")
public class VoucherOrderController {
    private final IVoucherOrderService voucherOrderService;

    @PostMapping("/seckill/{id}")
    public Result<Long> seckillVoucher(@PathVariable("id") Long voucherId) {
        return voucherOrderService.seckillVoucher(voucherId);
    }

    @PostMapping("/get/seckill/voucher/order-id")
    public Result<Long> getSeckillVoucherOrder(@Valid @RequestBody GetVoucherOrderDto dto) {
        return Result.ok(voucherOrderService.getSeckillVoucherOrder(dto));
    }

    @PostMapping("/get/seckill/voucher/order-id/by/voucher-id")
    public Result<Long> getSeckillVoucherOrderIdByVoucherId(@Valid @RequestBody GetVoucherOrderByVoucherIdDto dto) {
        return Result.ok(voucherOrderService.getSeckillVoucherOrderIdByVoucherId(dto));
    }
}
