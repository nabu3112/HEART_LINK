package com.example.heartlink.ratelimit;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory token bucket: used when Redis is off and as the fallback when Redis fails. Per instance only. */
public class LocalTokenBucketLimiter implements RateLimiter {
    private static final int MAX_BUCKETS = 100_000;

    private static final class Bucket {
        double tokens;
        long lastMillis;
    }

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final Clock clock;

    public LocalTokenBucketLimiter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Decision tryAcquire(String key, Policy policy) {
        if (buckets.size() > MAX_BUCKETS) {
            buckets.clear(); // crude memory bound: forgetting buckets only makes the limiter more permissive
        }
        long now = clock.millis();
        Bucket bucket = buckets.computeIfAbsent(key, k -> {
            Bucket created = new Bucket();
            created.tokens = policy.capacity();
            created.lastMillis = now;
            return created;
        });
        synchronized (bucket) {
            double elapsedSeconds = Math.max(0, now - bucket.lastMillis) / 1000.0;
            bucket.tokens = Math.min(policy.capacity(), bucket.tokens + elapsedSeconds * policy.refillPerSecond());
            bucket.lastMillis = now;
            if (bucket.tokens >= 1) {
                bucket.tokens -= 1;
                return new Decision(true, 0);
            }
            return new Decision(false, (long) Math.ceil((1 - bucket.tokens) / policy.refillPerSecond()));
        }
    }
}
