package com.cityhub.mapper;

import com.cityhub.entity.Shop;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 商铺 Mapper
 * @author:FengXiyan
 **/
public interface ShopMapper extends BaseMapper<Shop> {
    @Select("SELECT id FROM tb_shop WHERE id > #{cursor} ORDER BY id LIMIT 500")
    List<Long> idsAfter(@Param("cursor") long cursor);
}
