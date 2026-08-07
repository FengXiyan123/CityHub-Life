package com.cityhub.voucher.service;

import com.cityhub.common.dto.Result;
import com.cityhub.voucher.entity.Voucher;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IVoucherService extends IService<Voucher> {

    Result queryVoucherOfShop(Long shopId);

    void addVoucher(Voucher voucher);

    void addSeckillVoucher(Voucher voucher);
}
