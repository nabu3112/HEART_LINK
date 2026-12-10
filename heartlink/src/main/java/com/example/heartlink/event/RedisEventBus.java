package com.example.heartlink.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Publishes to a Redis channel; every instance (including this one) is subscribed and delivers to its own SSE
 * connections, so an event reaches the user wherever they are connected. If Redis is down the event is delivered
 * to this instance only; users connected elsewhere recover from REST history (an accepted loss, see R4).
 */
public class RedisEventBus implements EventBus {
    public static final String CHANNEL = "heartlink.events";
    private static final Logger log = LoggerFactory.getLogger(RedisEventBus.class);

    private final StringRedisTemplate redis;
    private final LocalDelivery local;

    public RedisEventBus(StringRedisTemplate redis, LocalDelivery local) {
        this.redis = redis;
        this.local = local;
    }

    @Override
    public void publish(UserEvent event) {
        try {
            redis.convertAndSend(CHANNEL, EventCodec.encode(event));
        } catch (RuntimeException e) {
            log.warn("Redis publish failed; delivering to local connections only", e);
            local.deliver(event);
        }
    }

    /** Called by the subscription container for every message on the channel. */
    public void onMessage(String text) {
        try {
            local.deliver(EventCodec.decode(text));
        } catch (RuntimeException e) {
            log.warn("Ignoring malformed event from Redis", e);
        }
    }
}
