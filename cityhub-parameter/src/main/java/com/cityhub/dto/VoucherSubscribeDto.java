package com.cityhub.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.io.Serializable;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订阅
 * @author:FengXiyan
 **/
@Data
@EqualsAndHashCode(callSuper = false)
public class VoucherSubscribeDto implements Serializable {
    
    @Serial
    private static final long serialVersionUID = 1L;
    
    /**
     * 优惠券id
     * */
    @NotNull
    @Positive
    private Long voucherId;
}
