package com.cityhub.service;


/**
 * @program:CityHub-Life重构版
 * @description: 自动发券成功后的用户通知服务接口
 * @author:FengXiyan
 **/
public interface IAutoIssueNotifyService {
    
    void sendAutoIssueNotify(Long voucherId, Long userId, Long orderId);
}