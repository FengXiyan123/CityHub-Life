package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺 接口
 * @author:FengXiyan
 **/
public interface IShopService extends IService<Shop> {

    Result<Long> saveShop(Shop shop);
    
    Result<Shop> queryById(Long id);

    Result<Void> update(Shop shop);

    Result<List<Shop>> queryShopByType(Integer typeId, Integer current, Double x, Double y);

    Result<List<Shop>> queryShopByName(String name, Integer current);
}
