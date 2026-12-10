package com.cityhub.utils;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * @program:CityHub-Life重构版
 * @description: redis数据
 * @author:FengXiyan
 **/
@Data
public class RedisData {
    private LocalDateTime expireTime;
    private Object data;
}
