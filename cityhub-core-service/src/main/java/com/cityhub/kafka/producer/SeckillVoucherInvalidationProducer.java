package com.cityhub.kafka.producer;

import com.cityhub.kafka.InvalidationMetrics;
import com.cityhub.kafka.SeckillVoucherInvalidationMessage;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.Constant.SECKILL_VOUCHER_CACHE_INVALIDATION_TOPIC;
import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;
import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * @program:CityHub-Life重构版
 * @description: 发送缓存失效广播，指数退避重试耗尽后转入死信队列
 * @author:FengXiyan
 */
@Slf4j
@Component
public class SeckillVoucherInvalidationProducer implements AutoCloseable {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private final KafkaTemplate<String, Object> kafka;
    private final InvalidationMetrics metrics;
    private final String topic;
    private final int maxRetries;
    private final long initialDelay;
    private final long maxDelay;
    // 一条消息从首次提交到最终成功或死信结束只占一个名额，覆盖排队、在途和退避中的任务。
    private final Semaphore pending = new Semaphore(1024);
    private final ScheduledThreadPoolExecutor scheduler = new ScheduledThreadPoolExecutor(2, task -> {
        Thread thread = new Thread(task, "voucher-invalidation");
        thread.setDaemon(true);
        return thread;
    });

    public SeckillVoucherInvalidationProducer(KafkaTemplate<String, Object> kafka, InvalidationMetrics metrics,
                                             @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix,
                                             @Value("${cache.invalidation.max-retries:3}") int maxRetries,
                                             @Value("${cache.invalidation.initial-backoff-ms:200}") long initialDelay,
                                             @Value("${cache.invalidation.max-backoff-ms:5000}") long maxDelay) {
        if (maxRetries < 0 || initialDelay <= 0 || maxDelay < initialDelay) {
            throw new IllegalArgumentException("缓存失效重试配置无效");
        }
        this.kafka = kafka;
        this.metrics = metrics;
        this.topic = prefix + "-" + SECKILL_VOUCHER_CACHE_INVALIDATION_TOPIC;
        this.maxRetries = maxRetries;
        this.initialDelay = initialDelay;
        this.maxDelay = maxDelay;
    }

    public void sendPayload(Long id, String reason) {
        var event = new SeckillVoucherInvalidationMessage(UUID.randomUUID().toString(), id, reason, 0, null);
        // 首次发送也可能阻塞等待 Kafka 元数据，不能占用提交事务的线程和写锁。
        if (!pending.tryAcquire()) {
            metrics.count("overload");
            AUDIT.error("INVALIDATION_OVERLOAD event={}", event);
            return;
        }
        schedule(event, false, 0, initialDelay);
    }

    private void schedule(SeckillVoucherInvalidationMessage event, boolean deadLetter, long wait, long nextDelay) {
        try {
            scheduler.schedule(() -> send(event, deadLetter, nextDelay), wait, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ex) {
            pending.release();
            metrics.count("rejected");
            AUDIT.error("INVALIDATION_SHUTDOWN event={}", event, ex);
        }
    }

    private void send(SeckillVoucherInvalidationMessage event, boolean deadLetter, long delay) {
        String target = deadLetter ? topic + SeckillVoucherInvalidationMessage.DLQ : topic;
        var record = new ProducerRecord<String, Object>(target, event.voucherId().toString(), event);
        record.headers().add("retryCount", Integer.toString(event.retries()).getBytes(UTF_8));
        if (event.lastError() != null) {
            record.headers().add("lastError", event.lastError().getBytes(UTF_8));
        }
        try {
            kafka.send(record).whenComplete((result, error) -> {
                if (error != null) {
                    afterSendFailure(event, deadLetter, delay, error);
                    return;
                }
                pending.release();
                if (deadLetter) {
                    metrics.count("send_dlq", "topic", topic);
                    AUDIT.warn("DLQ_PUBLISH topic={} event={}", target, event);
                } else {
                    metrics.count("send_success", "topic", topic);
                }
            });
        } catch (RuntimeException ex) {
            afterSendFailure(event, deadLetter, delay, ex);
        }
    }

    private void afterSendFailure(SeckillVoucherInvalidationMessage event, boolean deadLetter, long delay, Throwable error) {
        if (deadLetter) {
            pending.release();
            metrics.count("send_dlq_failures", "topic", topic);
            AUDIT.error("DLQ_SEND_FAILED event={}", event, error);
            return;
        }
        metrics.count("send_failures", "topic", topic);
        String message = error.toString();
        String summary = message.substring(0, Math.min(message.length(), 256));
        log.warn("广播失败 uuid={} voucherId={} retries={} error={}",
                event.uuid(), event.voucherId(), event.retries(), summary);
        boolean exhausted = event.retries() >= maxRetries;
        var next = new SeckillVoucherInvalidationMessage(event.uuid(), event.voucherId(), event.reason(),
                exhausted ? event.retries() : event.retries() + 1, summary);
        if (exhausted) {
            schedule(next, true, 0, delay);
        } else {
            metrics.count("send_retries", "topic", topic);
            long nextDelay = delay > maxDelay / 2 ? maxDelay : delay * 2;
            schedule(next, false, delay, nextDelay);
        }
    }

    @Override
    public void close() {
        scheduler.shutdown();
    }
}
