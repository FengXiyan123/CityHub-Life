package com.cityhub.controller;

import com.cityhub.config.AdminOperation;
import com.cityhub.dto.Result;
import com.cityhub.entity.Shop;
import com.cityhub.service.IShopService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺详情、分类和名称查询
 * @author:FengXiyan
 */
@RestController
@RequestMapping("/shop")
@RequiredArgsConstructor
public class ShopController {
    private final IShopService shops;

    @AdminOperation(preventRepeat = true)
    @PostMapping
    public Result<Long> saveShop(@RequestBody Shop shop) {
        return shops.saveShop(shop);
    }

    @AdminOperation
    @PutMapping
    public Result<Void> updateShop(@RequestBody Shop shop) {
        return shops.update(shop);
    }

    @GetMapping("/{id}")
    public Result<Shop> queryShopById(@PathVariable("id") Long id) {
        return shops.queryById(id);
    }

    @GetMapping("/of/type")
    public Result<List<Shop>> queryShopByType(
            @RequestParam("typeId") Integer typeId,
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "x", required = false) Double x,
            @RequestParam(value = "y", required = false) Double y) {
        return shops.queryShopByType(typeId, current, x, y);
    }

    @GetMapping("/of/name")
    public Result<List<Shop>> queryShopByName(
            @RequestParam(value = "name", required = false) String name,
            @RequestParam(value = "current", defaultValue = "1") Integer current) {
        return shops.queryShopByName(name, current);
    }
}
