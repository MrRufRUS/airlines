local key = KEYS[1]

local limit = tonumber(ARGV[1])
local window = tonumber(ARGV[2])
local requestId = ARGV[3]

local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000
    + math.floor(tonumber(time[2]) / 1000)

redis.call('ZREMRANGEBYSCORE', key, '-inf', now - window)

local count = redis.call('ZCARD', key)

if count >= limit then
    local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
    local oldestTime = tonumber(oldest[2])

    local retryAfter =
        math.ceil((oldestTime + window - now) / 1000)

    return math.max(1, retryAfter)
end

redis.call('ZADD', key, now, requestId)
redis.call('PEXPIRE', key, window)

return 0