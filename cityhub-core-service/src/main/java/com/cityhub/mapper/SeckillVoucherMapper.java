package com.cityhub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import com.cityhub.entity.SeckillVoucher;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀优惠券表，与优惠券是一对一关系 Mapper
 * @author:FengXiyan
 **/
public interface SeckillVoucherMapper extends BaseMapper<SeckillVoucher> {
   
    @Update("UPDATE tb_seckill_voucher SET stock = stock + 1,update_time = NOW() WHERE voucher_id = #{voucherId}")
    Integer rollbackStock(@Param("voucherId")Long voucherId);

}
