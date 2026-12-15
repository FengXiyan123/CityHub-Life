package com.cityhub.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.cityhub.dto.LoginFormDTO;
import com.cityhub.dto.Result;
import com.cityhub.entity.User;
import jakarta.servlet.http.HttpSession;


/**
 * @program:CityHub-Life重构版
 * @description: 用户 接口
 * @author:FengXiyan
 **/
public interface IUserService extends IService<User> {

    Result<String> sendCode(String phone, HttpSession session);

    Result<String> login(LoginFormDTO loginForm, HttpSession session);

    Result<Void> logout(String token);

    Result<Void> sign();

    Result<Integer> signCount();

}
