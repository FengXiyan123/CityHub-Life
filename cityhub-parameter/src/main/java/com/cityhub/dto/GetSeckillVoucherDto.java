package com.cityhub.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;

/**
 * @program:CityHub-Life重构版
 * @description: 查询秒杀优惠券
 * @author:FengXiyan
 **/
@Data
@EqualsAndHashCode(callSuper = false)
@Accessors(chain = true)
public class GetSeckillVoucherDto implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
    
    /**
     * 优惠券id
     */
    @NotNull
    private Long voucherId;
}
