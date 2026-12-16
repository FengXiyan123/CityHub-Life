package com.cityhub.toolkit;

/**
 * @program:CityHub-Life重构版
 * @description: 雪花节点及其可用时间区间，结束毫秒不属于本次分配
 * @author:FengXiyan
 */
public record WorkDataCenterId(int workId, int dataCenterId, long validFrom, long expiresAt) {
    static final int NODE_COUNT = 1 << 10;

    public WorkDataCenterId {
        if (workId < 0 || workId > 31 || dataCenterId < 0 || dataCenterId > 31 || validFrom >= expiresAt) {
            throw new IllegalArgumentException("雪花节点编号或可用时间区间无效");
        }
    }

    int nodeId() {
        return (dataCenterId << 5) | workId;
    }
}
