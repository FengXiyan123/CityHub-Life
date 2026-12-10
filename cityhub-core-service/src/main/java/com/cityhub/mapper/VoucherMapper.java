package com.cityhub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cityhub.entity.Voucher;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券 Mapper
 * @author:FengXiyan
 **/
public interface VoucherMapper extends BaseMapper<Voucher> {

    List<Voucher> queryVoucherOfShop(@Param("shopId") Long shopId);
}
