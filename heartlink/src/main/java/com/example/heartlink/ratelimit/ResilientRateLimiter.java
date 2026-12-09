package com.example.heartlink.ratelimit;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;

/**
 * Circuit Breaker around the shared (Redis) limiter. While Redis is failing the breaker opens, calls
 * skip Redis at once (no waiting for timeouts) and the per-instance limiter answers instead, so a Redis
 * outage degrades rate limiting to "per instance" rather than blocking or failing user requests.
 */
public class ResilientRateLimiter implements RateLimiter {
    private final RateLimiter primary;
    private final RateLimiter fallback;
    private final CircuitBreaker breaker;

    public ResilientRateLimiter(RateLimiter primary, RateLimiter fallback, CircuitBreaker breaker) {
        this.primary = primary;
        this.fallback = fallback;
        this.breaker = breaker;
    }

    @Override
    public Decision tryAcquire(String key, Policy policy) {
        try {
            return breaker.executeSupplier(() -> primary.tryAcquire(key, policy));
        } catch (RuntimeException e) { // includes CallNotPermittedException when the breaker is open
            return fallback.tryAcquire(key, policy);
        }
    }

    public CircuitBreaker breaker() {
        return breaker;
    }
}
