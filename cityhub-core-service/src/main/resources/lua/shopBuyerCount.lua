-- 订单状态和当日排行同槽。取消先于异步计数到达时也不能把已取消订单计入排行。
local state = redis.call('GET', KEYS[2])
if ARGV[2] == 'cancel' then
    if state == 'counted' then
        local score = redis.call('ZINCRBY', KEYS[1], -1, ARGV[1])
        if tonumber(score) <= 0 then redis.call('ZREM', KEYS[1], ARGV[1]) end
    end
    redis.call('SET', KEYS[2], 'cancelled', 'EX', ARGV[3])
elseif not state then
    redis.call('ZINCRBY', KEYS[1], 1, ARGV[1])
    redis.call('SET', KEYS[2], 'counted', 'EX', ARGV[3])
    if redis.call('TTL', KEYS[1]) < 0 then redis.call('EXPIRE', KEYS[1], ARGV[3]) end
end
return 1
