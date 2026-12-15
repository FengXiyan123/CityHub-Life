package com.cityhub.controller;

import com.cityhub.config.AdminOperation;
import com.cityhub.dto.CancelVoucherOrderDto;
import com.cityhub.dto.GetVoucherOrderByVoucherIdDto;
import com.cityhub.dto.GetVoucherOrderDto;
import com.cityhub.dto.Result;
import com.cityhub.execute.RateLimitHandler;
import com.cityhub.ratelimit.extension.RateLimitScene;
import com.cityhub.service.ISeckillAccessTokenService;
import com.cityhub.service.IReconciliationTaskService;
import com.cityhub.service.IVoucherOrderService;
import com.cityhub.utils.UserHolder;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    private final RateLimitHandler rateLimitHandler;
    private final ISeckillAccessTokenService accessTokenService;
    private final IReconciliationTaskService reconciliation;

    @AdminOperation(preventRepeat = true)
    @PostMapping("/reconciliation/task/all")
    public Result<Void> reconciliationTaskAll() {
        return reconciliation.reconciliationTaskExecute() ? Result.ok() : Result.fail("对账任务正在执行");
    }

    @PostMapping("/cancel")
    public Result<Boolean> cancel(@Valid @RequestBody CancelVoucherOrderDto dto) {
        return Result.ok(voucherOrderService.cancel(dto));
    }

    @GetMapping("/seckill/token/{id}")
    public Result<String> issueSeckillAccessToken(@PathVariable("id") Long voucherId, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        Long userId = UserHolder.getUser().getId();
        rateLimitHandler.execute(voucherId, userId, RateLimitScene.ISSUE_TOKEN);
        return Result.ok(accessTokenService.issueAccessToken(voucherId, userId));
    }

    @PostMapping("/seckill/{id}")
    public Result<Long> seckillVoucher(@PathVariable("id") Long voucherId,
                                      @RequestParam(name = "accessToken", required = false) String accessToken) {
        Long userId = UserHolder.getUser().getId();
        // 先限流，再原子核销。限流拒绝不会消耗尚在有效期内的访问令牌。
        rateLimitHandler.execute(voucherId, userId, RateLimitScene.SECKILL_ORDER);
        if (accessTokenService.isEnabled()
                && !accessTokenService.validateAndConsume(voucherId, userId, accessToken)) {
            return Result.fail("令牌校验失败或令牌已失效");
        }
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
