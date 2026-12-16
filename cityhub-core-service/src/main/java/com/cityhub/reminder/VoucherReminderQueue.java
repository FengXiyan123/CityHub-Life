package com.cityhub.reminder;

import com.cityhub.constant.Constant;
import com.cityhub.delay.ConsumerTask;
import com.cityhub.delay.DelayQueueContext;
import com.cityhub.exception.CityHubFrameException;
import com.cityhub.metrics.VoucherMetrics;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 提交后调度开抢提醒，多实例互斥消费；异常保留任务，过期或改期自动跳过
 * @author:FengXiyan
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VoucherReminderQueue implements ConsumerTask {
    private static final JsonMapper JSON = JsonMapper.builder().addModule(new JavaTimeModule()).build();
    private final DelayQueueContext queue;
    private final ConsumerDelayedVoucherReminder consumer;
    private final VoucherMetrics metrics;

    @Value(Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME + "-" + Constant.DELAY_VOUCHER_REMINDER)
    private String topic;
    @Value("${seckill.reminder.ahead-seconds:120}")
    private long aheadSeconds;
    @Value("${seckill.reminder.scan-ms:1000}")
    private long scanMillis;

    public void schedule(Long id, LocalDateTime beginTime) {
        if (beginTime == null) {
            return;
        }
        long due = beginTime.minusSeconds(Math.max(0, aheadSeconds)).atZone(ZoneId.systemDefault())
                .toInstant().toEpochMilli();
        if (due <= System.currentTimeMillis()) {
            return;
        }
        try {
            enqueue(id, beginTime, due);
        } catch (RuntimeException ex) {
            metrics.count("reminder", "schedule_failed");
            log.error("开抢提醒调度失败，券已提交 voucherId={}", id, ex);
        }
    }

    public void scheduleAfter(Long id, LocalDateTime beginTime, int delaySeconds) {
        long due = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(delaySeconds);
        if (beginTime == null || due >= beginTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()) {
            throw new CityHubFrameException("提醒时间必须早于开抢时间");
        }
        enqueue(id, beginTime, due);
    }

    private void enqueue(Long id, LocalDateTime beginTime, long due) {
        try {
            // MySQL 活动时间字段精确到秒，任务和库中时间按相同粒度比较。
            var message = new DelayedVoucherReminderMessage(id, beginTime.withNano(0));
            queue.sendMessage(topic, JSON.writeValueAsString(message), due);
            metrics.count("reminder", "scheduled");
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("开抢消息序列化失败", ex);
        }
    }

    @Override
    public String topic() {
        return topic;
    }

    @Override
    public long scanMillis() {
        return scanMillis;
    }

    @Override
    public void execute(String raw) {
        try {
            var message = JSON.readValue(raw, DelayedVoucherReminderMessage.class);
            if (message == null || message.voucherId() == null || message.beginTime() == null) {
                metrics.count("reminder", "invalid");
                return;
            }
            consumer.execute(message);
        } catch (JsonProcessingException ex) {
            metrics.count("reminder", "invalid");
        } catch (RuntimeException ex) {
            metrics.count("reminder", "retry");
            throw ex;
        }
    }
}
