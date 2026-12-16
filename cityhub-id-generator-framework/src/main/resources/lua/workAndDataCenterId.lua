-- 一个 Hash 保存 1024 个节点的占用截止时间。游标只用于选择起点，绕回时仍需检查占用。
local key = KEYS[1]
local owner, previous = ARGV[1], tonumber(ARGV[2])
local start, duration, count = tonumber(ARGV[3]), tonumber(ARGV[4]), tonumber(ARGV[5])
local time = redis.call('TIME')
local now = time[1] * 1000 + math.floor(time[2] / 1000)
local first = tonumber(redis.call('HGET', key, 'cursor') or '0')
if previous >= 0 and redis.call('HGET', key, 'owner:' .. previous) == owner then
    first = previous
end

for offset = 0, count - 1 do
    local node = (first + offset) % count
    local deadline = tonumber(redis.call('HGET', key, node) or '0')
    -- 新持有者的时钟也必须越过旧区间，防止机器时差或进程暂停导致重复发号。
    if (node == previous and redis.call('HGET', key, 'owner:' .. node) == owner)
            or deadline <= math.min(start, now) then
        local finish = math.max(now, start) + duration
        redis.call('HSET', key, node, finish, 'owner:' .. node, owner)
        if node ~= previous then
            redis.call('HSET', key, 'cursor', (node + 1) % count)
        end
        return {node, finish}
    end
end
return {}
