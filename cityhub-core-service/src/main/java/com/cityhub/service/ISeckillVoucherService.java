package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.model.SeckillVoucherFullModel;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀优惠券 接口
 * @author:FengXiyan
 **/
public interface ISeckillVoucherService extends IService<SeckillVoucher> {
    
    SeckillVoucherFullModel queryByVoucherId(Long voucherId);
    
    void loadVoucherStock(Long voucherId);

    int availableStock(Long voucherId);
    
    boolean rollbackStock(Long voucherId);
}
