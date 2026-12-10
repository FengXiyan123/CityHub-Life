package com.cityhub.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpSession;
import lombok.extern.slf4j.Slf4j;
import com.cityhub.dto.LoginFormDTO;
import com.cityhub.dto.Result;
import com.cityhub.entity.User;
import com.cityhub.mapper.UserMapper;
import com.cityhub.service.IUserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @program:CityHub-Life重构版
 * @description: 用户 接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    

    @Override
    public Result<String> sendCode(String phone, HttpSession session) {
        return null;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<String> login(LoginFormDTO loginForm, HttpSession session) {
        return null;
    }

    @Override
    public Result<Void> sign() {
        return null;
    }

    @Override
    public Result<Integer> signCount() {
        return null;
    }
}
