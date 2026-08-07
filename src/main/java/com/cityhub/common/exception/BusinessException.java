package com.cityhub.common.exception;

/**
 * 业务异常，全局异常处理器会捕获并返回友好提示给前端
 */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) {
        super(message);
    }
}
