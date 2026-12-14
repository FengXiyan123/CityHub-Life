-- 只有匹配才删除。校验和核销之间不允许其他请求插入。
if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
return redis.call('DEL', KEYS[1])
