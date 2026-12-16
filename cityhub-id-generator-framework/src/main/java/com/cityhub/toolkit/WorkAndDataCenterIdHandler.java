package com.cityhub.toolkit;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * @program:CityHub-Life重构版
 * @description: 通过 Lua 原子分配或续租节点，分配失败时禁止退回可能冲突的本机编号
 * @author:FengXiyan
 */
public class WorkAndDataCenterIdHandler {
    private static final long LEASE_MILLIS = TimeUnit.SECONDS.toMillis(30);
    private static final DefaultRedisScript<List> ALLOCATE = new DefaultRedisScript<>();
    static {
        ALLOCATE.setLocation(new ClassPathResource("lua/workAndDataCenterId.lua"));
        ALLOCATE.setResultType(List.class);
    }

    private final StringRedisTemplate redis;
    private final String key;
    private final String owner = UUID.randomUUID().toString();

    public WorkAndDataCenterIdHandler(StringRedisTemplate redis, String prefix) {
        this.redis = redis;
        this.key = prefix + ":snowflake:nodes";
    }

    public WorkDataCenterId getWorkAndDataCenterId(WorkDataCenterId previous, long timestamp) {
        int preferred = previous == null ? -1 : previous.nodeId();
        List<?> result = redis.execute(ALLOCATE, List.of(key), owner, Integer.toString(preferred),
                Long.toString(timestamp), Long.toString(LEASE_MILLIS), Integer.toString(WorkDataCenterId.NODE_COUNT));
        if (result == null || result.size() != 2) {
            throw new IllegalStateException("没有可用的雪花节点，请检查实例数量和系统时钟");
        }
        int node = Integer.parseInt(result.get(0).toString());
        return new WorkDataCenterId(node & 31, node >>> 5, timestamp, Long.parseLong(result.get(1).toString()));
    }
}
