package com.cityhub.utils;

import com.cityhub.config.AdminOperation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * @program:CityHub-Life重构版
 * @description: 登录验证过滤器
 * @author:FengXiyan
 **/
@RequiredArgsConstructor
public class LoginInterceptor implements HandlerInterceptor {
    private final Set<Long> adminUserIds;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1.判断是否需要拦截（ThreadLocal中是否有用户）
        if (UserHolder.getUser() == null) {
            // 没有，需要拦截，设置状态码
            response.setStatus(401);
            // 拦截
            return false;
        }
        // 会员等级仅用于券资格，不能作为管理权限。
        if (handler instanceof HandlerMethod method && method.hasMethodAnnotation(AdminOperation.class)
                && !adminUserIds.contains(UserHolder.getUser().getId())) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            return false;
        }
        return true;
    }
}
