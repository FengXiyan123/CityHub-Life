-- 只有本次认领者可以完成或退回任务，超时后已被接管的旧执行者不得覆盖新状态。
if redis.call('HGET', KEYS[2], ARGV[1]) ~= ARGV[2] then return 0 end
if ARGV[3] == '0' then
    redis.call('ZREM', KEYS[1], ARGV[1])
else
    local time = redis.call('TIME')
    local now = time[1] * 1000 + math.floor(time[2] / 1000)
    redis.call('ZADD', KEYS[1], now + tonumber(ARGV[3]), ARGV[1])
end
redis.call('HDEL', KEYS[2], ARGV[1])
return 1
