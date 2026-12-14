package com.cityhub.model;

import lombok.Data;

/**
 * @program:CityHub-Life重构版
 * @description: redis 中的记录日志信息
 * @author:FengXiyan
 **/
@Data
public class RedisTraceLogModel {

    private String uuid;
    private boolean autoIssue;
    private String queueScore;

    private String logType;
    
    private Long ts;
    
    private String orderId;
    
    private String traceId;
    
    private String userId;
    
    private String voucherId;
    
    private Integer beforeQty;
    
    private Integer changeQty;
    
    private Integer afterQty;
}
