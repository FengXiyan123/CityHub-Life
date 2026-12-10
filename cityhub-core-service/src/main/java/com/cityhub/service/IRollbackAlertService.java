package com.cityhub.service;

import com.cityhub.entity.RollbackFailureLog;

/**
 * @program:CityHub-Life重构版
 * @description: 回滚失败通知服务：用于发送短信/邮件告警（可插拔实现）。
 * @author:FengXiyan
 **/
public interface IRollbackAlertService {

    void sendRollbackAlert(RollbackFailureLog log);
}