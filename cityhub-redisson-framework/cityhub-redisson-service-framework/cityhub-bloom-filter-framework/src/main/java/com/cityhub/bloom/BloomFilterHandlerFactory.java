package com.cityhub.bloom;

import java.util.Map;

/**
 * @program:CityHub-Life重构版
 * @description: 按 bloom-filter.filters 配置创建并复用各业务的布隆过滤器
 * @author:FengXiyan
 */
public class BloomFilterHandlerFactory {
    private final Map<String, BloomFilterHandler> handlers;

    public BloomFilterHandlerFactory(Map<String, BloomFilterHandler> handlers) {
        this.handlers = Map.copyOf(handlers);
    }

    public BloomFilterHandler get(String name) {
        BloomFilterHandler handler = handlers.get(beanName(name));
        if (handler == null) {
            throw new IllegalArgumentException("未配置布隆过滤器：" + name);
        }
        return handler;
    }

    public static String beanName(String alias) {
        return alias + "BloomFilterHandler";
    }
}
