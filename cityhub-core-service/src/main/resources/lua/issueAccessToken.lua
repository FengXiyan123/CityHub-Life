-- 并发申请必须返回实际生效的凭证；读到已有凭证时不刷新过期时间。
local current = redis.call('GET', KEYS[1])
if current then return current end
redis.call('SET', KEYS[1], ARGV[1], 'EX', ARGV[2])
return ARGV[1]
