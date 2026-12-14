package com.cityhub.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Param;
import com.cityhub.entity.VoucherOrder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订单 Mapper
 * @author:FengXiyan
 **/
public interface VoucherOrderMapper extends BaseMapper<VoucherOrder> {
    @Select("SELECT COUNT(*) FROM tb_voucher_order WHERE id=#{id} AND user_id=#{userId} "
            + "AND voucher_id=#{voucherId} AND status=#{status}")
    int countWithStatus(@Param("id") Long id, @Param("userId") Long userId,
                        @Param("voucherId") Long voucherId, @Param("status") Integer status);

    @Select("SELECT * FROM tb_voucher_order WHERE user_id=#{userId} AND voucher_id=#{voucherId} AND status=#{status}")
    VoucherOrder findNormal(@Param("userId") Long userId, @Param("voucherId") Long voucherId,
                            @Param("status") Integer status);

    
    /**
     * 根据优惠券id和用户id删除数据
     * @param voucherId 优惠券id
     * @param userId 用户id
     * @return 删除数量
     */
    @Delete("DELETE FROM tb_voucher_order where voucher_id = #{voucherId} and user_id = #{userId}")
    Integer deleteVoucherOrder(@Param("voucherId")Long voucherId, @Param("userId")Long userId);

}
