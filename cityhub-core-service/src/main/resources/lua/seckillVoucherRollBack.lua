local stockKey = KEYS[1]
local seckillUserKey = KEYS[2]
local traceLogKey = KEYS[3]
local pendingKey = KEYS[4]
local voucherId = ARGV[1]
local userId = ARGV[2]
local orderId = ARGV[3]
local seckillVoucherOrderOperate = tonumber(ARGV[4])
local traceId = ARGV[5]
local logType = ARGV[6]
local beforeQty = tonumber(ARGV[7])
local changeQty = tonumber(ARGV[8])
local afterQty = tonumber(ARGV[9])
local originalTraceId = ARGV[10]
-- 库存键可能已失效。只根据未确认的原始预扣判断归属，不能误删重试产生的新订单。
if not redis.call('zscore', pendingKey, originalTraceId) then
    return 0
end
local original = redis.call('hget', traceLogKey, originalTraceId)
if not original then return 10009 end
local entry = cjson.decode(original)
if entry.orderId ~= orderId or entry.userId ~= userId or entry.voucherId ~= voucherId then
    return 10009
end
local owner = redis.call('hget', KEYS[5], userId)
if seckillVoucherOrderOperate == 1 and (not owner or owner == orderId) then
    redis.call('srem', seckillUserKey, userId)
    redis.call('hdel', KEYS[5], userId)
elseif seckillVoucherOrderOperate == 0 then
    -- 库里已有有效订单，Redis 标记即便被淘汰也要补回。
    redis.call('sadd', seckillUserKey, userId)
    local ttl = redis.call('pttl', traceLogKey)
    if ttl > 0 then redis.call('pexpire', seckillUserKey, ttl) end
end
-- 下次读取按数据库库存减去未落库预扣重建，避免在不确定的库存上直接加一。
redis.call('del', stockKey)
local timeArr = redis.call('TIME')
local nowMillis = tonumber(timeArr[1]) * 1000 + math.floor(tonumber(timeArr[2]) / 1000)
local logEntry = cjson.encode({
    logType = logType,
    ts = nowMillis,
    orderId = orderId,
    uuid = entry.uuid,
    traceId = traceId,
    userId = userId,
    voucherId = voucherId,
    beforeQty = beforeQty,
    changeQty = changeQty,
    afterQty = afterQty
})
redis.call('hset', traceLogKey, traceId, logEntry)
redis.call('zrem', pendingKey, originalTraceId)
return 0
