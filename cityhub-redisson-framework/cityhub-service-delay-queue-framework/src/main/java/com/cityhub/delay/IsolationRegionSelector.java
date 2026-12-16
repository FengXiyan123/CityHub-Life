package com.cityhub.delay;

import java.util.List;
import java.util.stream.IntStream;

/**
 * @program:CityHub-Life重构版
 * @description: 同一任务始终投递到相同分片，零号分片兼容历史未分片队列
 * @author:FengXiyan
 */
public record IsolationRegionSelector(int count) {
    public String select(String topic, String content) {
        return partition(topic, Math.floorMod(content.hashCode(), count));
    }

    public List<String> partitions(String topic) {
        return IntStream.range(0, count).mapToObj(index -> partition(topic, index)).toList();
    }

    private String partition(String topic, int index) {
        return index == 0 ? topic : topic + ":part:" + index;
    }
}
