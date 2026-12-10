package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.entity.SeckillVoucher;
import com.cityhub.mapper.SeckillVoucherMapper;
import com.cityhub.model.SeckillVoucherFullModel;
import com.cityhub.service.ISeckillVoucherService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀优惠券 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class SeckillVoucherServiceImpl extends ServiceImpl<SeckillVoucherMapper, SeckillVoucher> implements ISeckillVoucherService {
    
    
    @Override
    public SeckillVoucherFullModel queryByVoucherId(Long voucherId) {
        return null;
    }
    
    @Override
    public void loadVoucherStock(Long voucherId){
       
    }
    
    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean rollbackStock(final Long voucherId) {
        return false;
    }
}
