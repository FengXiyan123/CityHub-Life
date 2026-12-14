-- KEYS: 订阅集合、候补队列、状态、可售库存、最近入队分值。全部键使用同一券 ID。
local members, queue, statuses, stock = KEYS[1], KEYS[2], KEYS[3], KEYS[4]
local action, user, deadline = ARGV[1], ARGV[2], tonumber(ARGV[3])
local time = redis.call('TIME')
local now = time[1] * 1000 + math.floor(time[2] / 1000)
local previous = redis.call('HGET', statuses, user)

if action == 'subscribe' then
    if deadline <= now then return 10003 end
    if previous == '2' then return 2 end
    if not redis.call('ZSCORE', queue, user) then
        local available = redis.call('GET', stock)
        if not available then return 10004 end
        if tonumber(available) > 0 then return 10015 end
        -- 即使队尾退订又立即重订，也不能复用旧分值，否则在途消息会误认新订阅。
        local score = math.max(now, (tonumber(redis.call('GET', KEYS[5])) or 0) + 1)
        redis.call('SET', KEYS[5], score)
        redis.call('ZADD', queue, score, user)
    end
    redis.call('SADD', members, user)
    redis.call('HSET', statuses, user, '1')
    for i = 1, 3 do redis.call('PEXPIREAT', KEYS[i], deadline) end
    redis.call('PEXPIREAT', KEYS[5], deadline)
    return 1
end

redis.call('SREM', members, user)
redis.call('ZREM', queue, user)
if action == 'success' and deadline > now then
    redis.call('HSET', statuses, user, '2')
    redis.call('PEXPIREAT', statuses, deadline)
    return 2
end
if action == 'unsubscribe' and previous == '2' then return 2 end
-- 未订阅用字段不存在表示，避免重复取消产生无效记录。
redis.call('HDEL', statuses, user)
return 0
