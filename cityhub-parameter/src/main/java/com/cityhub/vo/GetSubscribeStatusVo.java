package com.cityhub.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.io.Serializable;

/**
 * @program:CityHub-Life重构版
 * @description: 优惠券订阅状态
 * @author:FengXiyan
 **/
@Data
@EqualsAndHashCode(callSuper = false)
@AllArgsConstructor
public class GetSubscribeStatusVo implements Serializable {
    
    @Serial
    private static final long serialVersionUID = 1L;
    
    /**
     * 优惠券id
     * */
    private Long voucherId;
    
    /**
     * 0：未订阅或已取消；1：正在候补；2：已领取
     * */
    private Integer subscribeStatus;
}
