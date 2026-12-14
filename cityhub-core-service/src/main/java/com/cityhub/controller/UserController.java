package com.cityhub.controller;

import com.cityhub.dto.LoginFormDTO;
import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.service.IUserService;
import com.cityhub.utils.UserHolder;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @program:CityHub-Life重构版
 * @description: 手机验证码登录及当前用户信息
 * @author:FengXiyan
 */
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {
    private final IUserService users;

    @PostMapping("/code")
    public Result<String> sendCode(@RequestParam("phone") String phone) {
        return users.sendCode(phone, null);
    }

    @PostMapping("/login")
    public Result<String> login(@RequestBody LoginFormDTO form, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        return users.login(form, null);
    }

    @GetMapping("/me")
    public Result<UserDTO> me() {
        return Result.ok(UserHolder.getUser());
    }
}
