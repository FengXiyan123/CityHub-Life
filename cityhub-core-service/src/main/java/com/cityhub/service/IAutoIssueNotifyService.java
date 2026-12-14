package com.cityhub.service;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 自动发券成功后的用户通知服务接口
 * @author:FengXiyan
 **/
public interface IAutoIssueNotifyService {
    record Notice(String voucherId, String orderId, String content) {}
    
    void sendAutoIssueNotify(Long voucherId, Long userId, Long orderId);

    List<Notice> listNotices(Long userId);
}
