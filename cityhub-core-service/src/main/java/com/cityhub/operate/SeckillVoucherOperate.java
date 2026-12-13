package com.cityhub.operate;

import com.cityhub.exception.CityHubFrameException;
import com.cityhub.model.SeckillVoucherDomain;
import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 执行秒杀资格校验和原子预扣，解析脚本返回的库存变化
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class SeckillVoucherOperate {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DefaultRedisScript<String> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("lua/seckillVoucher.lua"));
        SCRIPT.setResultType(String.class);
    }

    private final RedisCache redisCache;

    public SeckillVoucherDomain execute(List<RedisKeyBuild> keys, String... args) {
        String result = redisCache.execute(SCRIPT, keys, args);
        try {
            return JSON.readValue(result, SeckillVoucherDomain.class);
        } catch (JsonProcessingException ex) {
            throw new CityHubFrameException("秒杀扣减结果无法解析", ex);
        }
    }
}
