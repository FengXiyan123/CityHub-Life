package com.cityhub.delay;

/**
 * @program:CityHub-Life重构版
 * @description: 每个主题提供一个同步处理器，正常返回表示可确认，异常则延迟重试
 * @author:FengXiyan
 */
public interface ConsumerTask {
    String topic();
    long scanMillis();
    void execute(String content);
}
