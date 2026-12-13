package com.cityhub.exception;


import lombok.Data;
import lombok.EqualsAndHashCode;
import com.cityhub.enums.BaseCode;

/**
 * @program:CityHub-Life重构版
 * @description: 业务异常
 * @author:FengXiyan
 **/
@EqualsAndHashCode(callSuper = true)
@Data
public class CityHubFrameException extends BaseException {
	
	private Integer code;
	
	private String message;

	public CityHubFrameException() {
		super();
	}

	public CityHubFrameException(String message) {
		super(message);
		this.message = message;
	}
	
	public CityHubFrameException(Integer code, String message) {
		super(message);
		this.code = code;
		this.message = message;
	}
	
	public CityHubFrameException(BaseCode baseCode) {
		super(baseCode.getMsg());
		this.code = baseCode.getCode();
		this.message = baseCode.getMsg();
	}

	public CityHubFrameException(Throwable cause) {
		super(cause);
	}

	public CityHubFrameException(String message, Throwable cause) {
		super(message, cause);
		this.message = message;
	}
}
