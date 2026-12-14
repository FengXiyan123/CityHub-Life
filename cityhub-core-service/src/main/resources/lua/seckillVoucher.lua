local stockKey = KEYS[1]
local seckillUserKey = KEYS[2]
local traceLogKey = KEYS[3]
-- 待落库流水：成员为扣减 traceId，分值为 Redis 受理时间。用于重建库存和超时补偿。
local pendingKey = KEYS[4]
local voucherId = ARGV[1]
local userId = ARGV[2]
local beginTime = tonumber(ARGV[3])
local endTime = tonumber(ARGV[4])
local status = tonumber(ARGV[5])
local orderId = ARGV[6]
local traceId = ARGV[7]
local logType = ARGV[8]
local ttlSeconds = tonumber(ARGV[9])
local uuid = ARGV[10]
-- 自动发券传入选中候选人时的队列分值。退订或重新排队后，旧候选不能继续预扣。
local queueScore = ARGV[11]
local timeArr = redis.call('TIME')
local nowMillis = tonumber(timeArr[1]) * 1000 + math.floor(tonumber(timeArr[2]) / 1000)

if nowMillis < beginTime then
    return string.format('{"%s": %d}', 'code', 10002)
end
if nowMillis > endTime then
    return string.format('{"%s": %d}', 'code', 10003)
end
if (status ~= 1 and status ~= 3) then
    return string.format('{"%s": %d}', 'code', 10011)
end
if (status == 3) then
    return string.format('{"%s": %d}', 'code', 10012)
end
local stock = redis.call('get', stockKey);
if not stock then
    return string.format('{"%s": %d}', 'code', 10004)
end
if (tonumber(stock) <= 0) then
    return string.format('{"%s": %d}', 'code', 10005)
end
if (redis.call('sismember', seckillUserKey, userId) == 1) then
    return string.format('{"%s": %d}', 'code', 10006)
end
if queueScore and queueScore ~= '' and redis.call('zscore', KEYS[5], userId) ~= queueScore then
    return cjson.encode({code = 10016})
end
-- 在扣减前检查流水键类型。Redis Lua 执行时出错不会自动撤销已经执行的写命令。
if redis.call('hexists', traceLogKey, traceId) == 1 or redis.call('zscore', pendingKey, traceId) then
    return cjson.encode({code = 10006})
end
local beforeQty = tonumber(stock)
-- 已购集合只能表示是否占用，另存归属订单，便于补偿时识别后续新预扣。
redis.call('hset', KEYS[6], userId, orderId)
local changeQty = 1
local afterQty = beforeQty - changeQty
redis.call('incrby', stockKey, -changeQty)
redis.call('sadd', seckillUserKey, userId)
redis.call('zadd', pendingKey, nowMillis, traceId)
local logEntry = cjson.encode({
  logType = logType,
  ts = nowMillis,
  uuid = uuid,
  autoIssue = queueScore ~= nil and queueScore ~= '',
  queueScore = queueScore,
  orderId = orderId,
  traceId = traceId,
  userId = userId,
  voucherId = voucherId,
  beforeQty = beforeQty,
  changeQty = changeQty,
  afterQty = afterQty
})
redis.call('hset', traceLogKey, traceId, logEntry)
if ttlSeconds and ttlSeconds > 0 then
  redis.call('expire', traceLogKey, ttlSeconds)
  redis.call('expire', seckillUserKey, ttlSeconds)
  redis.call('expire', pendingKey, ttlSeconds)
  redis.call('expire', KEYS[6], ttlSeconds)
end
return string.format('{"%s": %d, "%s": %s, "%s": %s, "%s": %s}', 'code', 0, 'beforeQty', beforeQty, 'deductQty', changeQty, 'afterQty', afterQty)
