package com.example.heartlink.ratelimit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Opt-in: needs redis-test from docker-compose.test.yml (localhost:56379). */
@EnabledIfEnvironmentVariable(named = "HEARTLINK_REDIS_TESTS", matches = "true")
class RedisRateLimitTests {
    private static StringRedisTemplate template() {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 56379));
        factory.afterPropertiesSet();
        var template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        return template;
    }

    @Test
    void bucketIsSharedAcrossTwoInstances() {
        var instanceA = new RedisTokenBucketLimiter(template());
        var instanceB = new RedisTokenBucketLimiter(template());
        var policy = new RateLimiter.Policy(3, 0.1);
        String key = "test-" + UUID.randomUUID();

        assertThat(instanceA.tryAcquire(key, policy).allowed()).isTrue();
        assertThat(instanceB.tryAcquire(key, policy).allowed()).isTrue();
        assertThat(instanceA.tryAcquire(key, policy).allowed()).isTrue();
        var denied = instanceB.tryAcquire(key, policy);
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterSeconds()).isGreaterThanOrEqualTo(1);
    }
}
