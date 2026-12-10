package com.example.heartlink.event;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Default bus: one instance, so local delivery is the whole story. */
@Component
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "false", matchIfMissing = true)
public class InProcessEventBus implements EventBus {
    private final LocalDelivery delivery;

    public InProcessEventBus(LocalDelivery delivery) {
        this.delivery = delivery;
    }

    @Override
    public void publish(UserEvent event) {
        delivery.deliver(event);
    }
}
