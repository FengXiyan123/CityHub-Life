package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺 接口
 * @author:FengXiyan
 **/
public interface IShopService extends IService<Shop> {

    Result saveShop(Shop shop);
    
    Result queryById(Long id);

    Result update(Shop shop);

    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);
}
