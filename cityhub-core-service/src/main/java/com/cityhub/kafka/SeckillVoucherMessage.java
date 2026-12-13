package com.cityhub.kafka;

/**
 * @program:CityHub-Life重构版
 * @description: 下单消息中的库存变更快照，traceId 对应 Redis 扣减流水
 * @author:FengXiyan
 */
public record SeckillVoucherMessage(Long userId, Long voucherId, Long orderId, Long traceId,
                                    int beforeQty, int changeQty, int afterQty, boolean autoIssue) {
}
