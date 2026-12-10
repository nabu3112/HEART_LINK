package com.example.heartlink.swipe;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Hourly purge of expired idempotency records (scheduling is enabled by NotificationStream's @EnableScheduling). */
@Component
public class IdempotencyCleanup {
    private final IdempotencyService service;

    public IdempotencyCleanup(IdempotencyService service) {
        this.service = service;
    }

    @Scheduled(fixedDelay = 3_600_000, initialDelay = 60_000)
    public void purge() {
        service.purge();
    }
}
