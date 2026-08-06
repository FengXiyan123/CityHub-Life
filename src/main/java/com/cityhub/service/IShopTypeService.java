package com.cityhub.service;

import com.cityhub.dto.Result;
import com.cityhub.entity.ShopType;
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
