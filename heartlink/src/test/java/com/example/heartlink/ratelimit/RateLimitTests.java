package com.example.heartlink.ratelimit;

import com.example.heartlink.common.security.CurrentUser;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimitTests {
    /** A clock the tests move by hand. */
    static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-12-06T00:00:00Z");
        void advance(Duration d) { now = now.plus(d); }
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    static final RateLimiter.Policy THREE = new RateLimiter.Policy(3, 1.0);

    @Test
    void localBucketDeniesAfterCapacityAndTellsWhenToRetry() {
        var limiter = new LocalTokenBucketLimiter(new MutableClock());
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("u:1:swipe", THREE).allowed()).isTrue();
        }
        var denied = limiter.tryAcquire("u:1:swipe", THREE);
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterSeconds()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void localBucketRefillsWithTime() {
        var clock = new MutableClock();
        var limiter = new LocalTokenBucketLimiter(clock);
        for (int i = 0; i < 3; i++) limiter.tryAcquire("k", THREE);
        assertThat(limiter.tryAcquire("k", THREE).allowed()).isFalse();
        clock.advance(Duration.ofSeconds(2));
        assertThat(limiter.tryAcquire("k", THREE).allowed()).isTrue();
        assertThat(limiter.tryAcquire("k", THREE).allowed()).isTrue();
        assertThat(limiter.tryAcquire("k", THREE).allowed()).isFalse();
    }

    private RateLimitFilter filter(RateLimiter limiter) {
        var rule = new RateLimitProperties.Rule(3, 1.0);
        return new RateLimitFilter(limiter, new RateLimitProperties(true, rule, rule, rule, rule));
    }

    private MockHttpServletRequest swipeBy(long userId) {
        var request = new MockHttpServletRequest("POST", "/api/v1/swipes");
        request.setRequestURI("/api/v1/swipes");
        request.setAttribute(CurrentUser.ID, userId);
        return request;
    }

    @Test
    void filterReturns429WithRetryAfterAndSeparatesUsers() throws Exception {
        var filter = filter(new LocalTokenBucketLimiter(new MutableClock()));
        for (int i = 0; i < 3; i++) {
            var ok = new MockHttpServletResponse();
            filter.doFilter(swipeBy(1), ok, new MockFilterChain());
            assertThat(ok.getStatus()).isEqualTo(200);
        }
        var limited = new MockHttpServletResponse();
        filter.doFilter(swipeBy(1), limited, new MockFilterChain());
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(Integer.parseInt(limited.getHeader("Retry-After"))).isGreaterThanOrEqualTo(1);
        assertThat(limited.getContentAsString()).contains("RATE_LIMITED");

        var otherUser = new MockHttpServletResponse();
        filter.doFilter(swipeBy(2), otherUser, new MockFilterChain());
        assertThat(otherUser.getStatus()).isEqualTo(200);
    }

    @Test
    void authEndpointsAreLimitedPerClientAddress() throws Exception {
        var filter = filter(new LocalTokenBucketLimiter(new MutableClock()));
        int status = 200;
        for (int i = 0; i < 4; i++) {
            var request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            request.setRequestURI("/api/v1/auth/login");
            request.addHeader("X-Forwarded-For", "203.0.113.9");
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            status = response.getStatus();
        }
        assertThat(status).isEqualTo(429);
    }

    @Test
    void redisFailureOpensBreakerAndFallsBackToLocalWithoutErrors() {
        RateLimiter brokenRedis = (key, policy) -> { throw new IllegalStateException("redis down"); };
        var breaker = CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .slidingWindowSize(10).minimumNumberOfCalls(5).failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofSeconds(30)).build());
        var limiter = new ResilientRateLimiter(brokenRedis, new LocalTokenBucketLimiter(new MutableClock()), breaker);
        int allowed = 0;
        for (int i = 0; i < 10; i++) {
            if (limiter.tryAcquire("u:1:swipe", new RateLimiter.Policy(5, 1.0)).allowed()) allowed++;
        }
        assertThat(allowed).isEqualTo(5);                       // the local bucket still enforces the limit
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }
}
