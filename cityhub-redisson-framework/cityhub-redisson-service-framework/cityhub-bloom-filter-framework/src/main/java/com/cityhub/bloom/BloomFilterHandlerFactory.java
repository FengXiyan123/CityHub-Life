package com.cityhub.bloom;

import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

import static com.cityhub.constant.Constant.SPRING_INJECT_PREFIX_DISTINCTION_NAME;

/**
 * @program:CityHub-Life重构版
 * @description: 按 bloom-filter.filters 配置创建并复用各业务的布隆过滤器
 * @author:FengXiyan
 */
@Component
@EnableConfigurationProperties(BloomFilterHandlerFactory.Settings.class)
public class BloomFilterHandlerFactory {
    @ConfigurationProperties("bloom-filter")
    public record Settings(Map<String, Filter> filters) {}
    public record Filter(String name, long expectedInsertions, double falseProbability) {}

    private final Map<String, BloomFilterHandler> handlers = new HashMap<>();

    public BloomFilterHandlerFactory(RedissonClient redis, Settings settings,
                                     @Value(SPRING_INJECT_PREFIX_DISTINCTION_NAME) String prefix) {
        settings.filters().forEach((name, config) -> handlers.put(name,
                new BloomFilterHandler(redis, prefix + ":" + config.name(),
                        config.expectedInsertions(), config.falseProbability())));
    }

    public BloomFilterHandler get(String name) {
        BloomFilterHandler handler = handlers.get(name);
        if (handler == null) {
            throw new IllegalArgumentException("未配置布隆过滤器：" + name);
        }
        return handler;
    }
}
