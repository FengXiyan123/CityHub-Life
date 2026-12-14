package com.cityhub.delay;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * @program:CityHub-Life重构版
 * @description: 以到期毫秒为分值的延迟队列，处理完成后才移除任务
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class DelayQueueContext {
    private final StringRedisTemplate redis;
    private static final DefaultRedisScript<Long> ACK = new DefaultRedisScript<>("""
            local score = redis.call('ZSCORE', KEYS[1], ARGV[1])
            if score and tonumber(score) == tonumber(ARGV[2]) then
                return redis.call('ZREM', KEYS[1], ARGV[1])
            end
            return 0
            """, Long.class);

    public void sendMessage(String topic, String content, long dueMillis) {
        redis.opsForZSet().add(topic, content, dueMillis);
    }

    public Set<String> due(String topic, int limit) {
        return redis.opsForZSet().rangeByScore(topic, 0, System.currentTimeMillis(), 0, limit);
    }

    public Double score(String topic, String content) {
        return redis.opsForZSet().score(topic, content);
    }

    public void acknowledge(String topic, String content, long dueMillis) {
        redis.execute(ACK, List.of(topic), content, Long.toString(dueMillis));
    }
}
