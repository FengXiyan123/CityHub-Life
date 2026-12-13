package com.cityhub.operate;

import com.cityhub.redis.RedisCache;
import com.cityhub.redis.RedisKeyBuild;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * @program:CityHub-Life重构版
 * @description: 原子撤销仍属于该订单的预扣，返回 Lua 业务码
 * @author:FengXiyan
 */
@Component
@RequiredArgsConstructor
public class SeckillVoucherRollBackOperate {
    private static final DefaultRedisScript<Long> SCRIPT = new DefaultRedisScript<>();
    static {
        SCRIPT.setLocation(new ClassPathResource("lua/seckillVoucherRollBack.lua"));
        SCRIPT.setResultType(Long.class);
    }

    private final RedisCache redisCache;

    public int execute(List<RedisKeyBuild> keys, String... args) {
        Long result = redisCache.execute(SCRIPT, keys, args);
        return result == null ? -1 : result.intValue();
    }
}
