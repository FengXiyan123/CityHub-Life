package com.cityhub.mq;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.UUID;

/**
 * @program:CityHub-Life重构版
 * @description: Kafka 消息信封。重放时沿用首次投递的 UUID 和生产时间（毫秒）
 * @author:FengXiyan
 */
@Data
@NoArgsConstructor
public class MessageExtend<T> {
    private String uuid;
    private String key;
    private long producerTime;
    private T messageBody;
    // 新消息的头放在 Kafka record 上，保留原四字段 JSON，旧消费者仍可读取。
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Map<String, String> headers = Map.of();

    public MessageExtend(String uuid, String key, long producerTime, T messageBody) {
        this.uuid = uuid;
        this.key = key;
        this.producerTime = producerTime;
        this.messageBody = messageBody;
    }

    public static <T> MessageExtend<T> of(T body, String key, Map<String, String> headers) {
        var message = new MessageExtend<>(UUID.randomUUID().toString(), key, System.currentTimeMillis(), body);
        message.setHeaders(headers == null ? Map.of() : Map.copyOf(headers));
        return message;
    }
}
