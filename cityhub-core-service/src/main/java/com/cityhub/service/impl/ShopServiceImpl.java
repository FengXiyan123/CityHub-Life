package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.cityhub.mapper.ShopMapper;
import com.cityhub.service.IShopService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {
    
    
    
    @Override
    public Result<Long> saveShop(final Shop shop) {
        return null;
    }
    
    @Override
    public Result queryById(Long id) {
        return null;
    }
    
    public Shop queryByIdV1(Long id){
        return null;
    }
    
    public Shop queryByIdV2(Long id){
        return null;
    }
    
    public Shop queryByIdV3(Long id){
        return null;
    }
    
    public Shop queryByIdV4(Long id){
        return null;
    }

    @Override
    @Transactional
    public Result update(Shop shop) {
        return null;
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        return null;
    }
}
