package com.example.heartlink.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** app.ratelimit.{swipe,chat,auth,sse}.{capacity,refill-per-second}; see application.properties. */
@ConfigurationProperties(prefix = "app.ratelimit")
public record RateLimitProperties(boolean enabled, Rule swipe, Rule chat, Rule auth, Rule sse) {
    public record Rule(int capacity, double refillPerSecond) {
        public RateLimiter.Policy policy() {
            return new RateLimiter.Policy(capacity, refillPerSecond);
        }
    }
}
