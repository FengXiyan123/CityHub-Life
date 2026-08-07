package com.cityhub;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan({"com.cityhub.blog.mapper", "com.cityhub.follow.mapper", "com.cityhub.shop.mapper", "com.cityhub.user.mapper", "com.cityhub.voucher.mapper"})
@EnableRabbit
@SpringBootApplication
public class CityHubApplication {
    //
    public static void main(String[] args) {
        SpringApplication.run(CityHubApplication.class, args);
    }

}
