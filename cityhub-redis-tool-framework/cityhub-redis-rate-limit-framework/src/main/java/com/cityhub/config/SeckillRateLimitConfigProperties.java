package com.cityhub.config;

import lombok.Data;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Collections;
import java.util.Set;

/**
 * @program:CityHub-Life重构版
 * @description: IP 和用户双维度限流配置
 * @author:FengXiyan
 */
@Data
@ConfigurationProperties(prefix = "rate-limit")
public class SeckillRateLimitConfigProperties implements InitializingBean {
    private boolean enableSlidingWindow;
    private int ipWindowMillis = 5_000;
    private int ipMaxAttempts = 3;
    private int userWindowMillis = 60_000;
    private int userMaxAttempts = 5;
    private Set<String> ipWhitelist = Collections.emptySet();
    private Set<Long> userWhitelist = Collections.emptySet();
    private boolean enablePenalty;
    private int violationWindowSeconds = 60;
    private int ipBlockThreshold = 5;
    private int userBlockThreshold = 5;
    private int ipBlockTtlSeconds = 300;
    private int userBlockTtlSeconds = 300;
    private EndpointLimit issue = new EndpointLimit();
    private EndpointLimit seckill = new EndpointLimit();

    @Override
    public void afterPropertiesSet() {
        issue.inherit(this);
        seckill.inherit(this);
        if (violationWindowSeconds <= 0 || ipBlockThreshold <= 0 || userBlockThreshold <= 0
                || ipBlockTtlSeconds <= 0 || userBlockTtlSeconds <= 0) {
            throw new IllegalArgumentException("rate-limit 的违规统计窗口、封禁阈值和时长必须为正数");
        }
    }

    @Data
    public static class EndpointLimit {
        private Integer ipWindowMillis;
        private Integer ipMaxAttempts;
        private Integer userWindowMillis;
        private Integer userMaxAttempts;

        private void inherit(SeckillRateLimitConfigProperties defaults) {
            if (ipWindowMillis == null) ipWindowMillis = defaults.ipWindowMillis;
            if (ipMaxAttempts == null) ipMaxAttempts = defaults.ipMaxAttempts;
            if (userWindowMillis == null) userWindowMillis = defaults.userWindowMillis;
            if (userMaxAttempts == null) userMaxAttempts = defaults.userMaxAttempts;
            if (ipWindowMillis <= 0 || ipMaxAttempts <= 0 || userWindowMillis <= 0 || userMaxAttempts <= 0) {
                throw new IllegalArgumentException("rate-limit 的限流窗口和次数必须为正数");
            }
        }
    }
}
