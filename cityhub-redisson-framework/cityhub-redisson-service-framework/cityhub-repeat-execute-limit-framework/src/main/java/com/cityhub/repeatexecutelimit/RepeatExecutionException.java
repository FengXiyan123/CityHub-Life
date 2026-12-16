package com.cityhub.repeatexecutelimit;

import com.cityhub.exception.CityHubFrameException;

/**
 * @program:CityHub-Life重构版
 * @description: 区分重复执行和业务失败，避免并发投递误触发库存补偿
 * @author:FengXiyan
 */
public class RepeatExecutionException extends CityHubFrameException {
    public RepeatExecutionException(String message) {
        super(message);
    }
}
