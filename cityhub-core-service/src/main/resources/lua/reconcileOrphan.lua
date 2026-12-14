-- 比对的是扫描时那一条流水。新订单可能在扫描后进入 Lua，不能清除其资格。
local traceId, userId, orderId, snapshot = ARGV[1], ARGV[2], ARGV[3], ARGV[4]
if redis.call('HGET', KEYS[1], traceId) ~= snapshot then return 0 end
local owner = redis.call('HGET', KEYS[5], userId)
redis.call('ZREM', KEYS[2], traceId)
if ARGV[5] == 'release' and (owner == orderId or (not owner and redis.call('ZCARD', KEYS[2]) == 0)) then
    redis.call('SREM', KEYS[3], userId)
    redis.call('HDEL', KEYS[5], userId)
end
redis.call('HDEL', KEYS[1], traceId)
redis.call('DEL', KEYS[4])
return 1
