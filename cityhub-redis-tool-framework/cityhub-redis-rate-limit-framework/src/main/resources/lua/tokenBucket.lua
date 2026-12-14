-- 非 HTTP 调用只传用户键；Redis TIME 使多个实例共用同一补充时钟。
local ipKey = KEYS[1]
local userKey = KEYS[#KEYS]
local ipWindow = tonumber(ARGV[1] or '0')
local ipMax = tonumber(ARGV[2] or '0')
local userWindow = tonumber(ARGV[3] or '0')
local userMax = tonumber(ARGV[4] or '0')
local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)
local function consume(key, window, capacity)
    if not key or key == '' or window <= 0 or capacity <= 0 then return true end
    local state = redis.call('HMGET', key, 'last_ms', 'tokens')
    local last = tonumber(state[1]) or now
    local tokens = tonumber(state[2]) or capacity
    -- 初始满桶，保留不足一枚的配额；时钟回退时不重复补充。
    local delta = math.max(0, math.min(now - last, window * 2))
    tokens = math.min(capacity, tokens + delta * capacity / window)
    local allowed = tokens >= 1
    if allowed then tokens = tokens - 1 end
    redis.call('HSET', key, 'tokens', tokens, 'last_ms', math.max(last, now))
    redis.call('PEXPIRE', key, window * 2 + math.random(0, math.max(1, math.floor(window / 10))))
    return allowed
end
if #KEYS > 1 and not consume(ipKey, ipWindow, ipMax) then return 10007 end
if not consume(userKey, userWindow, userMax) then return 10008 end
return 0
