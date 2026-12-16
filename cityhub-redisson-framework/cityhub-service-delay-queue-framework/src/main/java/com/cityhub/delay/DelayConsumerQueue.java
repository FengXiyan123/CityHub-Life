package com.cityhub.delay;

import com.cityhub.config.DelayQueueProperties;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import lombok.extern.slf4j.Slf4j;

import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * @program:CityHub-Life重构版
 * @description: 各主题使用独立线程池，单个分片每轮限量处理，执行前才向 Redis 认领
 * @author:FengXiyan
 */
@Slf4j
public class DelayConsumerQueue implements AutoCloseable {
    private final ConsumerTask task;
    private final DelayQueueContext queue;
    private final DelayQueueProperties properties;
    private final ScheduledThreadPoolExecutor workers;
    private final MeterRegistry meters;

    public DelayConsumerQueue(ConsumerTask task, DelayQueueContext queue, DelayQueueProperties properties,
                              MeterRegistry meters) {
        this.task = task;
        this.queue = queue;
        this.properties = properties;
        this.meters = meters;
        workers = new ScheduledThreadPoolExecutor(properties.workersPerTopic(), action -> {
            Thread thread = new Thread(action, "delay-" + task.topic());
            thread.setDaemon(true);
            return thread;
        });
        workers.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }

    public void listenStart() {
        long interval = task.scanMillis();
        for (String partition : queue.partitions(task.topic())) {
            AtomicLong backlog = new AtomicLong();
            if (meters != null) {
                meters.gauge("cityhub.delay.backlog", Tags.of("topic", task.topic(), "partition", partition), backlog);
            }
            workers.scheduleWithFixedDelay(() -> poll(partition, backlog), interval, interval, TimeUnit.MILLISECONDS);
        }
    }

    private void poll(String partition, AtomicLong backlog) {
        try {
            backlog.set(queue.backlog(partition));
            for (int i = 0; i < properties.batchSize() && !workers.isShutdown(); i++) {
                var claim = queue.claim(partition);
                if (claim == null) {
                    return;
                }
                try {
                    task.execute(claim.content());
                } catch (RuntimeException ex) {
                    log.warn("延迟任务执行失败，退回队列 partition={}", partition, ex);
                    queue.retry(claim);
                    continue;
                }
                if (!queue.acknowledge(claim)) {
                    log.debug("任务已重新调度或被接管 partition={}", partition);
                }
            }
        } catch (RuntimeException ex) {
            // 周期任务抛出异常会终止后续轮询。未能确认的任务由可见性超时恢复。
            log.error("延迟队列轮询失败 partition={}", partition, ex);
        }
    }

    @Override
    public void close() {
        workers.shutdown();
        try {
            if (!workers.awaitTermination(5, TimeUnit.SECONDS)) {
                workers.shutdownNow();
            }
        } catch (InterruptedException ex) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
