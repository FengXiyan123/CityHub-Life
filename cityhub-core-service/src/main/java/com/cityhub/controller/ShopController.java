package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.cityhub.service.IShopService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺详情查询
 * @author:FengXiyan
 */
@RestController
@RequiredArgsConstructor
public class ShopController {
    private final IShopService shops;

    @GetMapping("/shop/{id}")
    public Result<Shop> queryShopById(@PathVariable("id") Long id) {
        return shops.queryById(id);
    }
}
