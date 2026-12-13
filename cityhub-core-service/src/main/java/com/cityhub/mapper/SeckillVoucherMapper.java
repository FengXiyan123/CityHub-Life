package com.cityhub.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;
import org.apache.ibatis.annotations.Select;
import com.cityhub.entity.SeckillVoucher;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀优惠券表，与优惠券是一对一关系 Mapper
 * @author:FengXiyan
 **/
public interface SeckillVoucherMapper extends BaseMapper<SeckillVoucher> {
    // 分片键使用 INLINE 算法，按主键翻页可避免对 voucher_id 做范围路由。
    @Select("SELECT id, voucher_id FROM tb_seckill_voucher WHERE id > #{cursor} ORDER BY id LIMIT 500")
    List<SeckillVoucher> idsAfter(@Param("cursor") long cursor);

    @Select("SELECT * FROM tb_seckill_voucher WHERE voucher_id = #{voucherId}")
    SeckillVoucher findByVoucherId(@Param("voucherId") Long voucherId);

    @Update("UPDATE tb_seckill_voucher SET stock = stock - 1, update_time = NOW() "
            + "WHERE voucher_id = #{voucherId} AND stock > 0")
    int deductStock(@Param("voucherId") Long voucherId);
   
    @Update("UPDATE tb_seckill_voucher SET stock = stock + 1,update_time = NOW() WHERE voucher_id = #{voucherId}")
    Integer rollbackStock(@Param("voucherId")Long voucherId);

}
