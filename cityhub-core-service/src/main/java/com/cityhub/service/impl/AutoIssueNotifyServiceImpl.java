package com.cityhub.service.impl;

import lombok.extern.slf4j.Slf4j;
import com.cityhub.service.IAutoIssueNotifyService;
import org.springframework.stereotype.Service;

/**
 * @program:CityHub-Life重构版
 * @description: 自动发券成功后的用户通知服务接口实现
 * @author:FengXiyan
 **/
@Slf4j
@Service
public class AutoIssueNotifyServiceImpl implements IAutoIssueNotifyService {

    

    @Override
    public void sendAutoIssueNotify(Long voucherId, Long userId, Long orderId) {
        
    }
}