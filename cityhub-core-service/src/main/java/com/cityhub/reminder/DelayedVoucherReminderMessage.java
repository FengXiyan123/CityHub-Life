package com.cityhub.reminder;

import java.time.LocalDateTime;

/**
 * @program:CityHub-Life重构版
 * @description: 开抢提醒携带原计划开始时间，用于识别已改期的消息
 * @author:FengXiyan
 */
public record DelayedVoucherReminderMessage(Long voucherId, LocalDateTime beginTime) {
}
