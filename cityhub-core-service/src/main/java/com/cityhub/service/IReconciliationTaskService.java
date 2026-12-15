package com.cityhub.service;

/**
 * @program:CityHub-Life重构版
 * @description: 对账执行 接口
 * @author:FengXiyan
 **/
public interface IReconciliationTaskService {
    
    /** 返回 false 表示有其他实例正在执行本轮对账。 */
    boolean reconciliationTaskExecute();

    void reconciliationTaskExecute(Long voucherId);

    /**
     * 删除指定券的 Redis 库存键，触发按需重载。
     */
    void delRedisStock(Long voucherId);
}
