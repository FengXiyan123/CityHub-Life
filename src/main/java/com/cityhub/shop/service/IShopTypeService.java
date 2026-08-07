package com.cityhub.shop.service;

import com.cityhub.common.dto.Result;
import com.cityhub.shop.entity.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务类
 * </p>
 *
 */
public interface IShopTypeService extends IService<ShopType> {

    Result querySort();
}
