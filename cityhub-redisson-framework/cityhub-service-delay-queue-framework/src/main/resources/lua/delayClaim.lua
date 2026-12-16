-- 领取时将分数推进到可见性截止时间。进程中断后任务自动重新到期。
local time = redis.call('TIME')
local now = time[1] * 1000 + math.floor(time[2] / 1000)
local due = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', now, 'LIMIT', 0, 1)
if not due[1] then return nil end
redis.call('ZADD', KEYS[1], now + tonumber(ARGV[2]), due[1])
redis.call('HSET', KEYS[2], due[1], ARGV[1])
return due[1]
