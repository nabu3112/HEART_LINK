package com.example.heartlink.ratelimit;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

/** Token bucket shared by all instances; the bucket update is one atomic Lua script (token_bucket.lua). */
public class RedisTokenBucketLimiter implements RateLimiter {
    private final StringRedisTemplate redis;
    private final DefaultRedisScript<List> script;

    @SuppressWarnings({"rawtypes", "unchecked"})
    public RedisTokenBucketLimiter(StringRedisTemplate redis) {
        this.redis = redis;
        this.script = new DefaultRedisScript<>();
        this.script.setLocation(new ClassPathResource("ratelimit/token_bucket.lua"));
        this.script.setResultType(List.class);
    }

    @Override
    public Decision tryAcquire(String key, Policy policy) {
        List<?> result = redis.execute(script, List.of("rl:" + key),
                String.valueOf(policy.capacity()), String.valueOf(policy.refillPerSecond()));
        if (result == null || result.size() < 2) {
            throw new IllegalStateException("Unexpected reply from the rate limit script");
        }
        boolean allowed = ((Number) result.get(0)).longValue() == 1L;
        return new Decision(allowed, ((Number) result.get(1)).longValue());
    }
}
