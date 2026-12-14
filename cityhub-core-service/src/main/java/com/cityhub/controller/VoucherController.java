package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.dto.VoucherSubscribeBatchDto;
import com.cityhub.dto.VoucherSubscribeDto;
import com.cityhub.entity.Voucher;
import com.cityhub.service.IAutoIssueNotifyService;
import com.cityhub.service.IVoucherService;
import com.cityhub.utils.UserHolder;
import com.cityhub.vo.GetSubscribeStatusVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺券列表和当前登录用户的到券提醒
 * @author:FengXiyan
 */
@RestController
@RequestMapping("/voucher")
@RequiredArgsConstructor
public class VoucherController {
    private final IVoucherService voucherService;
    private final IAutoIssueNotifyService notifications;

    @GetMapping("/subscribe/notifications")
    public Result<List<IAutoIssueNotifyService.Notice>> notifications() {
        return Result.ok(notifications.listNotices(UserHolder.getUser().getId()));
    }

    @GetMapping("/list/{shopId}")
    public Result<List<Voucher>> queryVoucherOfShop(@PathVariable("shopId") Long shopId) {
        return voucherService.queryVoucherOfShop(shopId);
    }

    @PostMapping("/subscribe")
    public Result<Void> subscribe(@Valid @RequestBody VoucherSubscribeDto dto) {
        voucherService.subscribe(dto);
        return Result.ok();
    }

    @PostMapping("/unsubscribe")
    public Result<Void> unsubscribe(@Valid @RequestBody VoucherSubscribeDto dto) {
        voucherService.unsubscribe(dto);
        return Result.ok();
    }

    @PostMapping("/get/subscribe/status")
    public Result<Integer> getSubscribeStatus(@Valid @RequestBody VoucherSubscribeDto dto) {
        return Result.ok(voucherService.getSubscribeStatus(dto));
    }

    @PostMapping("/get/subscribe/status/batch")
    public Result<List<GetSubscribeStatusVo>> getSubscribeStatusBatch(@Valid @RequestBody VoucherSubscribeBatchDto dto) {
        return Result.ok(voucherService.getSubscribeStatusBatch(dto));
    }
}
