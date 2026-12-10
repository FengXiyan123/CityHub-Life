package com.cityhub.dto;

import lombok.Data;
/**
 * @program:CityHub-Life重构版
 * @description: 用户-入参
 * @author:FengXiyan
 **/
@Data
public class UserDTO {
    private Long id;
    private String nickName;
    private String icon;
}
