package com.cityhub.exception;

import lombok.Data;

/**
 * @program:CityHub-Life重构版
 * @description: 参数错误
 * @author:FengXiyan
 **/
@Data
public class ArgumentError {
	
	private String argumentName;
	
	private String message;
}
