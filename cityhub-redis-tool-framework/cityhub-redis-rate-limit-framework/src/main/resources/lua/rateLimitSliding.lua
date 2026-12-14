local ipKey = KEYS[1]
local userKey = KEYS[#KEYS]
local ipWindow = tonumber(ARGV[1] or '0')
local ipMax = tonumber(ARGV[2] or '0')
local userWindow = tonumber(ARGV[3] or '0')
local userMax = tonumber(ARGV[4] or '0')
local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)
-- 请求唯一标识由调用方传入，同毫秒的请求不能覆盖；脚本只操作 KEYS 中声明的键。
local member = ARGV[5]
local function check(key, window, max)
    if not key or key == '' or window <= 0 or max <= 0 then return true end
    redis.call('ZREMRANGEBYSCORE', key, '-inf', now - window)
    redis.call('ZADD', key, now, member)
    local count = redis.call('ZCARD', key)
    -- 被拒绝的尝试也计入窗口；只保留最新 max 次就足以判定下一次是否超限。
    if count > max then redis.call('ZREMRANGEBYRANK', key, 0, count - max - 1) end
    redis.call('PEXPIRE', key, window * 2)
    return count <= max
end
if #KEYS > 1 and not check(ipKey, ipWindow, ipMax) then return 10007 end
if not check(userKey, userWindow, userMax) then return 10008 end
return 0
