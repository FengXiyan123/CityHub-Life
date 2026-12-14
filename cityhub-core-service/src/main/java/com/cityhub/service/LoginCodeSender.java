package com.cityhub.service;

/**
 * @program:CityHub-Life重构版
 * @description: 对接短信平台的边界，发送失败由实现抛出异常，禁止记录验证码
 * @author:FengXiyan
 */
@FunctionalInterface
public interface LoginCodeSender {
    void send(String phone, String code);
}
