package com.cityhub.kafka.producer;

import com.cityhub.kafka.InvalidationMetrics;
import com.cityhub.kafka.SeckillVoucherInvalidationMessage;
import com.cityhub.mq.MessageExtend;
import com.cityhub.mq.producer.AbstractProducerHandler;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static com.cityhub.constant.Constant.SECKILL_VOUCHER_CACHE_INVALIDATION_TOPIC;
import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 发送缓存失效广播，指数退避重试耗尽后转入死信队列
 * @author:FengXiyan
 */
@Slf4j
@Component
public class SeckillVoucherInvalidationProducer extends AbstractProducerHandler<SeckillVoucherInvalidationMessage>
        implements AutoCloseable {
    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private final InvalidationMetrics metrics;
    private final String topic;
    private final int maxRetries;
    private final long initialDelay;
    private final long maxDelay;
    @Value("${cityhub.mq.invalidation.legacy:false}")
    private boolean legacy;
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
        super(kafka, Runnable::run);
        if (maxRetries < 0 || initialDelay <= 0 || maxDelay < initialDelay) {
            throw new IllegalArgumentException("缓存失效重试配置无效");
        }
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
        schedule(new MessageExtend<>(event.uuid(), id.toString(), System.currentTimeMillis(), event), false, 0);
    }

    private void schedule(MessageExtend<SeckillVoucherInvalidationMessage> message, boolean deadLetter, long wait) {
        try {
            scheduler.schedule(() -> {
                var event = message.getMessageBody();
                var headers = new HashMap<String, String>();
                headers.put("retryCount", Integer.toString(event.retries()));
                if (event.lastError() != null) {
                    headers.put("lastError", event.lastError());
                }
                message.setHeaders(headers);
                if (deadLetter) {
                    sendToDlq(topic, message, "send_exhausted");
                } else {
                    sendRecord(topic, message);
                }
            }, wait, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ex) {
            pending.release();
            metrics.count("rejected");
            AUDIT.error("INVALIDATION_SHUTDOWN uuid={}", message.getUuid(), ex);
        }
    }

    @Override
    protected Object wireValue(MessageExtend<SeckillVoucherInvalidationMessage> message) {
        return legacy ? message.getMessageBody() : message;
    }

    @Override
    protected void afterSendSuccess(String target, MessageExtend<SeckillVoucherInvalidationMessage> message,
                                    SendResult<String, Object> result) {
        pending.release();
        if (target.endsWith(SeckillVoucherInvalidationMessage.DLQ)) {
            metrics.count("send_dlq", "topic", topic);
            AUDIT.warn("DLQ_PUBLISH topic={} event={}", target, message.getMessageBody());
        } else {
            metrics.count("send_success", "topic", topic);
        }
    }

    @Override
    protected void afterSendFailure(String target, MessageExtend<SeckillVoucherInvalidationMessage> original,
                                    Throwable error) {
        var event = original.getMessageBody();
        if (target.endsWith(SeckillVoucherInvalidationMessage.DLQ)) {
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
        long delay = 0;
        if (!exhausted) {
            metrics.count("send_retries", "topic", topic);
            delay = initialDelay;
            for (int i = 0; i < event.retries() && delay < maxDelay; i++) {
                delay = delay > maxDelay / 2 ? maxDelay : delay * 2;
            }
        }
        schedule(new MessageExtend<>(original.getUuid(), original.getKey(), original.getProducerTime(), next),
                exhausted, delay);
    }

    @Override
    public void close() {
        scheduler.shutdown();
    }
}
