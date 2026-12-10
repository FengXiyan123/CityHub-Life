package com.cityhub.dto;

import lombok.Data;

/**
 * @program:CityHub-Life重构版
 * @description: 登录-入参
 * @author:FengXiyan
 **/
@Data
public class LoginFormDTO {
    private String phone;
    private String code;
    private String password;
}
