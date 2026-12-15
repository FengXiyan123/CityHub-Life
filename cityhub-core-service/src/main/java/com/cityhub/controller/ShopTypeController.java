package com.cityhub.controller;

import com.cityhub.dto.Result;
import com.cityhub.entity.ShopType;
import com.cityhub.service.IShopTypeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺分类查询
 * @author:FengXiyan
 */
@RestController
@RequestMapping("/shop-type")
@RequiredArgsConstructor
public class ShopTypeController {
    private final IShopTypeService typeService;

    @GetMapping("/list")
    public Result<List<ShopType>> queryTypeList() {
        return Result.ok(typeService.lambdaQuery()
                .orderByAsc(ShopType::getSort, ShopType::getId).list());
    }
}
