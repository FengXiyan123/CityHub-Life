package com.cityhub.delay;

import com.cityhub.config.DelayQueueProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;
import java.util.UUID;

/**
 * @program:CityHub-Life重构版
 * @description: 通过同槽 ZSet 和认领标识实现至少一次投递，业务处理器须支持重放
 * @author:FengXiyan
 */
public class DelayQueueContext {
    private static final DefaultRedisScript<Long> OFFER = script("delayOffer", Long.class);
    private static final DefaultRedisScript<String> CLAIM = script("delayClaim", String.class);
    private static final DefaultRedisScript<Long> FINISH = script("delayFinish", Long.class);
    private final StringRedisTemplate redis;
    private final DelayQueueProperties properties;
    private final IsolationRegionSelector selector;

    public record Claim(String partition, String content, String owner) {}

    public DelayQueueContext(StringRedisTemplate redis, DelayQueueProperties properties) {
        this.redis = redis;
        this.properties = properties;
        this.selector = new IsolationRegionSelector(properties.isolationRegionCount());
    }

    private static <T> DefaultRedisScript<T> script(String name, Class<T> type) {
        var script = new DefaultRedisScript<T>();
        script.setLocation(new ClassPathResource("lua/" + name + ".lua"));
        script.setResultType(type);
        return script;
    }

    private List<String> keys(String partition) {
        String tag = partition.contains("{") ? partition : "{" + partition + "}";
        return List.of(partition, tag + ":claims");
    }

    public List<String> partitions(String topic) {
        return selector.partitions(topic);
    }

    public void sendMessage(String topic, String content, long dueMillis) {
        redis.execute(OFFER, keys(selector.select(topic, content)), content, Long.toString(dueMillis), "replace");
    }

    public void sendIfAbsent(String topic, String content, long dueMillis) {
        redis.execute(OFFER, keys(selector.select(topic, content)), content, Long.toString(dueMillis), "once");
    }

    public Claim claim(String partition) {
        String owner = UUID.randomUUID().toString();
        String content = redis.execute(CLAIM, keys(partition), owner, Long.toString(properties.visibilityMs()));
        return content == null ? null : new Claim(partition, content, owner);
    }

    public boolean acknowledge(Claim claim) {
        return finish(claim, 0);
    }

    public boolean retry(Claim claim) {
        return finish(claim, properties.retryMs());
    }

    private boolean finish(Claim claim, long delay) {
        return Long.valueOf(1).equals(redis.execute(FINISH, keys(claim.partition()),
                claim.content(), claim.owner(), Long.toString(delay)));
    }

    public long backlog(String partition) {
        return redis.opsForZSet().count(partition, 0, System.currentTimeMillis());
    }
}
