-- 重新调度使旧认领失效，旧执行者的 ACK 不得删除新任务。候补重试合并尚未开始的重复请求。
local member = ARGV[1]
if ARGV[3] == 'once' and redis.call('ZSCORE', KEYS[1], member)
        and redis.call('HEXISTS', KEYS[2], member) == 0 then
    return 0
end
redis.call('HDEL', KEYS[2], member)
return redis.call('ZADD', KEYS[1], ARGV[2], member)
