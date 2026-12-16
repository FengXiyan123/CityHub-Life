package com.cityhub.config;

import com.cityhub.bloom.BloomFilterHandler;
import com.cityhub.bloom.BloomFilterHandlerFactory;
import com.cityhub.constant.Constant;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.config.RuntimeBeanReference;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.ImportBeanDefinitionRegistrar;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotationMetadata;
import org.springframework.util.Assert;

import java.util.HashSet;
import java.util.Map;

/**
 * @program:CityHub-Life重构版
 * @description: 每个业务别名注册一个独立的过滤器，禁止不同业务误用同一位图
 * @author:FengXiyan
 */
public class BloomFilterHandlerRegistrar implements ImportBeanDefinitionRegistrar {
    private final Environment environment;

    public BloomFilterHandlerRegistrar(Environment environment) {
        this.environment = environment;
    }

    public record Filter(String name, long expectedInsertions, double falseProbability) {}

    @Override
    public void registerBeanDefinitions(AnnotationMetadata metadata, BeanDefinitionRegistry registry) {
        String prefix = environment.getProperty(Constant.PREFIX_DISTINCTION_NAME, Constant.DEFAULT_PREFIX_DISTINCTION_NAME);
        Map<String, Filter> filters = Binder.get(environment)
                .bind("bloom-filter.filters", Bindable.mapOf(String.class, Filter.class)).orElse(Map.of());
        var names = new HashSet<String>();
        filters.forEach((alias, filter) -> {
            Assert.hasText(filter.name(), "布隆过滤器名称不能为空：" + alias);
            Assert.isTrue(names.add(filter.name()), "布隆过滤器名称重复：" + filter.name());
            Assert.isTrue(filter.expectedInsertions() > 0 && filter.falseProbability() > 0
                    && filter.falseProbability() < 1, "布隆过滤器容量或误判率无效：" + alias);
            String beanName = BloomFilterHandlerFactory.beanName(alias);
            if (!registry.containsBeanDefinition(beanName)) {
                var definition = BeanDefinitionBuilder.genericBeanDefinition(BloomFilterHandler.class)
                        .addConstructorArgValue(new RuntimeBeanReference(RedissonClient.class))
                        .addConstructorArgValue(prefix + ":" + filter.name())
                        .addConstructorArgValue(filter.expectedInsertions())
                        .addConstructorArgValue(filter.falseProbability());
                registry.registerBeanDefinition(beanName, definition.getBeanDefinition());
            }
        });
    }
}
