package com.cityhub.config;

import jakarta.annotation.Resource;
import com.cityhub.utils.LoginInterceptor;
import com.cityhub.utils.RefreshTokenInterceptor;
import com.cityhub.utils.SystemConstants;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @program:CityHub-Life重构版
 * @description: 跨域配置
 * @author:FengXiyan
 **/
@Configuration
public class MvcConfig implements WebMvcConfigurer {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 登录拦截器
        registry.addInterceptor(new LoginInterceptor())
                .excludePathPatterns(
                        "/shop/**",
                        "/voucher/list/*",
                        "/voucher/seckill/*",
                        "/shop-type/**",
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
