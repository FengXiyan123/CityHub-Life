package com.cityhub.mq.producer;

import com.cityhub.mq.MessageExtend;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.util.Assert;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * @program:CityHub-Life重构版
 * @description: Kafka 发送模板，重试和死信复用原始标识、生产时间及路由键
 * @author:FengXiyan
 */
@Slf4j
public abstract class AbstractProducerHandler<T> {
    protected final KafkaTemplate<String, Object> kafka;
    private final Executor callbacks;

    protected AbstractProducerHandler(KafkaTemplate<String, Object> kafka, Executor callbacks) {
        this.kafka = kafka;
        this.callbacks = callbacks;
    }

    public final CompletableFuture<SendResult<String, Object>> sendRecord(String topic, MessageExtend<T> message) {
        return send(topic, message, null);
    }

    public final SendResult<String, Object> sendAndWait(String topic, MessageExtend<T> message, long timeout,
            TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        // 等待超时并不证明投递失败，仍以 Kafka 的最终回调为准。
        return sendRecord(topic, message).get(timeout, unit);
    }

    public final CompletableFuture<Void> sendBatch(String topic, List<MessageExtend<T>> messages) {
        List<CompletableFuture<?>> results = new ArrayList<>(messages.size());
        for (MessageExtend<T> message : messages) {
            try {
                results.add(sendRecord(topic, message));
            } catch (RuntimeException error) {
                results.add(CompletableFuture.failedFuture(error));
            }
        }
        return CompletableFuture.allOf(results.toArray(CompletableFuture[]::new));
    }

    public final CompletableFuture<SendResult<String, Object>> sendToDlq(String topic, MessageExtend<T> message,
                                                                         String reason) {
        Assert.isTrue(!topic.endsWith(".DLQ"), "禁止重复转发死信");
        Assert.hasText(reason, "缺少死信原因");
        return send(topic + ".DLQ", message, reason);
    }

    private CompletableFuture<SendResult<String, Object>> send(String topic, MessageExtend<T> message, String reason) {
        Assert.hasText(topic, "消息主题不能为空");
        Assert.notNull(message.getMessageBody(), "消息体不能为空");
        CompletableFuture<SendResult<String, Object>> future;
        try {
            var record = new ProducerRecord<String, Object>(topic, message.getKey(), wireValue(message));
            message.getHeaders().forEach((key, value) -> record.headers().add(key, value.getBytes(UTF_8)));
            if (reason != null) {
                record.headers().add("dlqReason", reason.getBytes(UTF_8));
            }
            future = kafka.send(record);
        } catch (RuntimeException error) {
            // 元数据或序列化失败可能在返回 Future 之前抛出，不能漏掉同步异常。
            afterSendFailure(topic, message, error);
            throw error;
        }
        return future.whenCompleteAsync((result, error) -> {
            if (error == null) {
                afterSendSuccess(topic, message, result);
            } else {
                afterSendFailure(topic, message, error);
            }
        }, callbacks);
    }

    protected Object wireValue(MessageExtend<T> message) {
        return message;
    }

    protected void afterSendSuccess(String topic, MessageExtend<T> message, SendResult<String, Object> result) {}

    protected void afterSendFailure(String topic, MessageExtend<T> message, Throwable error) {
        log.error("Kafka 投递失败 topic={} uuid={}", topic, message.getUuid(), error);
    }
}
