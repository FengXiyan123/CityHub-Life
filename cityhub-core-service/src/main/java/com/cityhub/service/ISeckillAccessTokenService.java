package com.cityhub.service;

/**
 * @program:CityHub-Life重构版
 * @description: 绑定当前用户和优惠券的一次性抢购凭证
 * @author:FengXiyan
 */
public interface ISeckillAccessTokenService {
    boolean isEnabled();

    String issueAccessToken(Long voucherId, Long userId);

    boolean validateAndConsume(Long voucherId, Long userId, String token);
}
