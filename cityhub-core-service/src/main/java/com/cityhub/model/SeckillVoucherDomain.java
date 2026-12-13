package com.cityhub.model;

/**
 * @program:CityHub-Life重构版
 * @description: 秒杀 Lua 的原子预扣结果，失败时只包含业务码
 * @author:FengXiyan
 */
public record SeckillVoucherDomain(int code, int beforeQty, int deductQty, int afterQty) {
}
