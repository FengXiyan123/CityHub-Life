package com.cityhub;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

/**
 * @program:CityHub-Life重构版
 * @description: CityHub-Life 核心服务启动入口
 * @author:FengXiyan
 **/
@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan("com.cityhub.mapper")
@SpringBootApplication
public class CityHubLifeApplication {

    public static void main(String[] args) {
        SpringApplication.run(CityHubLifeApplication.class, args);
    }

}
