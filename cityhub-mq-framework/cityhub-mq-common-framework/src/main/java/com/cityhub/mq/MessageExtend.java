package com.cityhub.mq;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @program:CityHub-Life重构版
 * @description: Kafka 消息信封。重放时沿用首次投递的 UUID 和生产时间（毫秒）
 * @author:FengXiyan
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MessageExtend<T> {
    private String uuid;
    private String key;
    private long producerTime;
    private T messageBody;

}
