package com.cityhub.delay;

import com.cityhub.config.DelayQueueProperties;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.util.Assert;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * @program:CityHub-Life重构版
 * @description: 应用预热完成后启动延迟消费，关闭时先停止接收新任务
 * @author:FengXiyan
 */
public class DelayQueueInitHandler implements ApplicationListener<ApplicationReadyEvent>, AutoCloseable {
    private final Map<String, DelayConsumerQueue> consumers = new LinkedHashMap<>();
    private boolean started;

    public DelayQueueInitHandler(List<ConsumerTask> tasks, DelayQueueContext context,
                                 DelayQueueProperties properties, MeterRegistry meters) {
        for (ConsumerTask task : tasks) {
            Assert.hasText(task.topic(), "延迟队列主题不能为空");
            Assert.isTrue(task.scanMillis() > 0, "延迟队列扫描间隔必须为正数");
            Assert.isTrue(!consumers.containsKey(task.topic()), "重复的延迟队列主题：" + task.topic());
            consumers.put(task.topic(), new DelayConsumerQueue(task, context, properties, meters));
        }
    }

    @Override
    public synchronized void onApplicationEvent(ApplicationReadyEvent event) {
        if (!started) {
            consumers.values().forEach(DelayConsumerQueue::listenStart);
            started = true;
        }
    }

    @Override
    public void close() {
        consumers.values().forEach(DelayConsumerQueue::close);
    }
}
