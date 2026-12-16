package com.cityhub.toolkit;

import java.util.concurrent.ThreadLocalRandom;

/**
 * @program:CityHub-Life重构版
 * @description: 41 位时间戳、5 位机房、5 位机器、12 位序列，沿用历史雪花纪元
 * @author:FengXiyan
 */
public class SnowflakeIdGenerator {
    private static final long EPOCH = 1288834974657L;
    private static final int MAX_SEQUENCE = 4095;
    private final WorkAndDataCenterIdHandler nodes;
    private WorkDataCenterId node;
    private long lastTimestamp = -1;
    private int sequence;

    public SnowflakeIdGenerator(WorkAndDataCenterIdHandler nodes) {
        this.nodes = nodes;
        this.node = nodes.getWorkAndDataCenterId(null, System.currentTimeMillis());
    }

    public synchronized long nextId() {
        long now = System.currentTimeMillis();
        long floor = Math.max(lastTimestamp, node.validFrom());
        if (now < floor && floor - now <= 5) {
            pause(floor - now);
            now = System.currentTimeMillis();
        }
        if (now < floor) {
            throw new IllegalStateException("系统时钟回拨，暂停发号：" + (floor - now) + "ms");
        }
        if (now == lastTimestamp && sequence == MAX_SEQUENCE) {
            pause(1);
            now = System.currentTimeMillis();
            if (now <= lastTimestamp) {
                throw new IllegalStateException("当前毫秒序列已耗尽，系统时钟未前进");
            }
        }
        if (now < EPOCH || now - EPOCH >= (1L << 41)) {
            throw new IllegalStateException("系统时间超出雪花时间戳范围");
        }
        // 按需续租，空闲实例不占用后台线程。即使停顿后恢复，也不能越过已分配的区间。
        if (now >= node.expiresAt()) {
            node = nodes.getWorkAndDataCenterId(node, now);
        }
        // 分库、分表使用最低两位，低流量时也要覆盖全部四种路由。
        sequence = now == lastTimestamp ? sequence + 1 : ThreadLocalRandom.current().nextInt(4);
        lastTimestamp = now;
        return ((now - EPOCH) << 22) | ((long) node.nodeId() << 12) | sequence;
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待雪花时钟前进时被中断", e);
        }
    }
}
