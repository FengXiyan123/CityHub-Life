package com.cityhub;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan("com.cityhub.mapper")
@EnableRabbit
@SpringBootApplication
public class CityHubApplication {
    //
    public static void main(String[] args) {
        SpringApplication.run(CityHubApplication.class, args);
    }

}
