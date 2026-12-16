package com.cityhub.mq.consumer;

import com.cityhub.mq.MessageExtend;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.support.Acknowledgment;

import java.util.HashMap;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * @program:CityHub-Life重构版
 * @description: 保留消息元数据，在消费线程完成业务、确认或补偿后再手动提交位点
 * @author:FengXiyan
 */
public abstract class AbstractConsumerHandler<T> {
    private static final ObjectMapper JSON = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    private final Class<T> payloadType;

    protected AbstractConsumerHandler(Class<T> payloadType) {
        this.payloadType = payloadType;
    }

    protected final void consumeRaw(ConsumerRecord<String, String> record, Acknowledgment ack) {
        MessageExtend<T> message = convert(record);
        consume(message);
        ack.acknowledge();
    }

    public MessageExtend<T> convert(ConsumerRecord<String, String> record) {
        try {
            var root = JSON.readTree(record.value());
            if (root == null || !root.isObject()) {
                throw new IllegalArgumentException("Kafka 消息必须是 JSON 对象");
            }
            MessageExtend<T> message;
            if (root.has("messageBody")) {
                var type = JSON.getTypeFactory().constructParametricType(MessageExtend.class, payloadType);
                message = JSON.convertValue(root, type);
            } else {
                // 历史缓存广播直接发送消息体。不能为缺少标识的订单凭空生成 UUID。
                message = new MessageExtend<>(root.path("uuid").asText(null), record.key(),
                        record.timestamp(), JSON.treeToValue(root, payloadType));
            }
            if (record.key() != null) {
                message.setKey(record.key());
            }
            Map<String, String> headers = new HashMap<>();
            if (message.getHeaders() != null) {
                headers.putAll(message.getHeaders());
            }
            record.headers().forEach(header -> {
                if (header.value() != null) {
                    headers.put(header.key(), new String(header.value(), UTF_8));
                }
            });
            message.setHeaders(Map.copyOf(headers));
            return message;
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Kafka 消息解析失败", ex);
        }
    }

    /** 子类可以在模板外包裹业务锁，成功回调失败不能被误判为事务回滚。 */
    protected void consume(MessageExtend<T> message) {
        if (!beforeConsume(message)) {
            return;
        }
        boolean changed;
        try {
            changed = doConsume(message);
        } catch (RuntimeException error) {
            if (!afterConsumeFailure(message, error)) {
                throw error;
            }
            return;
        }
        afterConsumeSuccess(message, changed);
    }

    protected boolean beforeConsume(MessageExtend<T> message) {
        return true;
    }

    protected abstract boolean doConsume(MessageExtend<T> message);

    protected void afterConsumeSuccess(MessageExtend<T> message, boolean changed) {}

    /** 仅当业务已完成补偿并允许 ACK 时返回 true。 */
    protected boolean afterConsumeFailure(MessageExtend<T> message, RuntimeException error) {
        return false;
    }
}
