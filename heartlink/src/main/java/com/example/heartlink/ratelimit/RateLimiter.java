package com.example.heartlink.ratelimit;

/** Token-bucket throttling decision for one key (e.g. one user and one kind of operation). */
public interface RateLimiter {
    /** Capacity = burst size; refillPerSecond = sustained rate. */
    record Policy(int capacity, double refillPerSecond) { }

    /** retryAfterSeconds is only meaningful when allowed is false. */
    record Decision(boolean allowed, long retryAfterSeconds) { }

    Decision tryAcquire(String key, Policy policy);
}
