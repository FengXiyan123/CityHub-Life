package com.cityhub.config;

import jakarta.annotation.Resource;
import com.cityhub.utils.LoginInterceptor;
import com.cityhub.utils.RefreshTokenInterceptor;
import com.cityhub.utils.SystemConstants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.Set;

/**
 * @program:CityHub-Life重构版
 * @description: 配置登录态刷新、公开访问和管理权限
 * @author:FengXiyan
 **/
@Configuration
public class MvcConfig implements WebMvcConfigurer {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Value("${cityhub.admin.user-ids:}")
    private Set<Long> adminUserIds;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 登录拦截器
        registry.addInterceptor(new LoginInterceptor(adminUserIds))
                .excludePathPatterns(
                        "/shop/{id:[0-9]+}",
                        "/shop/of/type",
                        "/shop/of/name",
                        "/voucher/list/*",
                        "/voucher/seckill/*",
                        "/shop-type/list",
                        SystemConstants.BLOG_IMAGE_PATH + "**",
                        "/blog/hot",
                        "/user/code",
                        "/user/login",
                        "/user/logout" // 会话过期或重复退出时也返回成功
                ).order(1);
        // token刷新的拦截器
        registry.addInterceptor(new RefreshTokenInterceptor(stringRedisTemplate)).addPathPatterns("/**").order(0);
    }
}
