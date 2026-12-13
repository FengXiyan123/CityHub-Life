package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.model.SeckillVoucherFullModel;
import com.cityhub.service.ISeckillVoucherService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀券详情查询，不包含实时库存
 * @author:FengXiyan
 */
@RestController
@RequiredArgsConstructor
public class SeckillVoucherController {
    private final ISeckillVoucherService vouchers;

    @GetMapping("/voucher/seckill/{id}")
    public Result<SeckillVoucherFullModel> query(@PathVariable("id") Long id) {
        return Result.ok(vouchers.queryByVoucherId(id));
    }
}
