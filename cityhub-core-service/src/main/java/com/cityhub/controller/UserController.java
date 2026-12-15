package com.cityhub.controller;

import cn.hutool.core.bean.BeanUtil;
import com.cityhub.config.AdminOperation;
import com.cityhub.dto.LoginFormDTO;
import com.cityhub.dto.Result;
import com.cityhub.dto.UserDTO;
import com.cityhub.dto.UserInfoDTO;
import com.cityhub.entity.User;
import com.cityhub.entity.UserInfo;
import com.cityhub.enums.BaseCode;
import com.cityhub.service.IUserInfoService;
import com.cityhub.service.IUserService;
import com.cityhub.utils.UserHolder;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * @program:CityHub-Life重构版
 * @description: 用户登录、资料查询与签到
 * @author:FengXiyan
 */
@RestController
@RequestMapping("/user")
@RequiredArgsConstructor
public class UserController {
    private final IUserService users;
    private final IUserInfoService userInfoService;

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

    @PostMapping("/logout")
    public Result<Void> logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String token) {
        return users.logout(token);
    }

    @GetMapping("/{id}")
    public Result<UserDTO> queryUserById(@PathVariable("id") Long userId) {
        User user = users.getById(userId);
        return user == null ? Result.fail(BaseCode.USER_NOT_EXIST) : Result.ok(BeanUtil.copyProperties(user, UserDTO.class));
    }

    @GetMapping("/info/{id}")
    public Result<UserInfoDTO> info(@PathVariable("id") Long userId) {
        // 资料表的主键与用户 ID 不同，按分片字段 user_id 查询。
        UserInfo info = userInfoService.getByUserId(userId);
        if (info == null) {
            return users.getById(userId) == null ? Result.fail(BaseCode.USER_NOT_EXIST) : Result.ok();
        }
        return Result.ok(UserInfoDTO.from(info, userId.equals(UserHolder.getUser().getId())));
    }

    @AdminOperation
    @PostMapping("/level/update")
    public Result<Void> updateLevel(@RequestParam(value = "userId", required = false) Long userId,
                                    @RequestParam("newLevel") Integer newLevel) {
        Long target = userId == null ? UserHolder.getUser().getId() : userId;
        return userInfoService.updateUserLevel(target, newLevel);
    }

    @PostMapping("/sign")
    public Result<Void> sign() {
        return users.sign();
    }

    @GetMapping("/sign/count")
    public Result<Integer> signCount() {
        return users.signCount();
    }
}
