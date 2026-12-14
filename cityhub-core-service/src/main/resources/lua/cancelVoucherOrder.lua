-- 只在数据库取消事务提交后执行；库存按数据库剩余量减去待确认数重新加载。
local user = ARGV[1]
redis.call('DEL', KEYS[1])
local owner = redis.call('HGET', KEYS[7], user)
if not owner or owner == ARGV[3] then
    redis.call('SREM', KEYS[2], user)
    redis.call('HDEL', KEYS[7], user)
end
redis.call('SREM', KEYS[3], user)
redis.call('ZREM', KEYS[4], user)
redis.call('HDEL', KEYS[5], user)
local clock = redis.call('TIME')
local before = tonumber(ARGV[5])
local entry = cjson.encode({
    logType = '1', ts = clock[1] * 1000 + math.floor(clock[2] / 1000),
    orderId = ARGV[3], traceId = ARGV[2], userId = user, voucherId = ARGV[4],
    beforeQty = before, changeQty = 1, afterQty = before + 1
})
redis.call('HSET', KEYS[6], ARGV[2], entry)
if redis.call('TTL', KEYS[6]) < 0 then redis.call('EXPIRE', KEYS[6], 86400) end
return 1
