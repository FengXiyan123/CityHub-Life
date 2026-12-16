package com.cityhub.mq.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static java.nio.charset.StandardCharsets.UTF_8;

/**
 * @program:CityHub-Life重构版
 * @description: 消费重试耗尽后保留原始路由和位点，死信写入失败时不得跳过原记录
 * @author:FengXiyan
 */
@Slf4j
@AutoConfiguration(after = KafkaAutoConfiguration.class)
@ConditionalOnBean(KafkaTemplate.class)
public class ConsumerAutoConfig {
    private static final ObjectMapper JSON = new ObjectMapper();

    @Bean
    @ConditionalOnMissingBean(CommonErrorHandler.class)
    DefaultErrorHandler cityHubKafkaErrorHandler(KafkaTemplate<String, Object> kafka,
            @Value("${cityhub.mq.consumer.retries:3}") int retries,
            @Value("${cityhub.mq.consumer.backoff-ms:1000}") long delay) {
        if (retries < 0 || delay <= 0) {
            throw new IllegalArgumentException("Kafka 消费重试次数或间隔无效");
        }
        var handler = new DefaultErrorHandler((record, error) -> recover(kafka, record, error),
                new FixedBackOff(delay, retries));
        handler.setCommitRecovered(true);
        return handler;
    }

    private void recover(KafkaTemplate<String, Object> kafka, ConsumerRecord<?, ?> record, Exception error) {
        String origin = record.topic() + ":" + record.partition() + ":" + record.offset();
        if (record.topic().endsWith(".DLQ")) {
            log.error("死信审计失败，保留原位点 origin={}", origin, error);
            throw new IllegalStateException("死信审计失败", error);
        }
        // 生产端使用 JSON 序列化器，先还原 JSON 树，避免原始字符串被再次加引号。
        Object payload = record.value();
        if (payload instanceof String raw) {
            try {
                payload = JSON.readTree(raw);
            } catch (JsonProcessingException ignored) {
                payload = raw;
            }
        }
        var dlq = new ProducerRecord<String, Object>(record.topic() + ".DLQ", null,
                (String) record.key(), payload, record.headers());
        dlq.headers().add("originalRecord", origin.getBytes(UTF_8));
        dlq.headers().add("dlqReason", error.getClass().getSimpleName().getBytes(UTF_8));
        try {
            kafka.send(dlq).get(10, TimeUnit.SECONDS);
            log.error("消费失败已转入死信 origin={} key={}", origin, record.key(), error);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("死信投递中断", ex);
        } catch (ExecutionException | TimeoutException ex) {
            throw new IllegalStateException("死信投递未确认：" + origin, ex);
        }
    }
}
