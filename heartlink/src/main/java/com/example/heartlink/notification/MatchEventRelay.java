package com.example.heartlink.notification;

import com.example.heartlink.event.EventBus;
import com.example.heartlink.event.UserEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** After a match transaction commits, turn its notifications into bus events. */
@Component
public class MatchEventRelay {
    private final EventBus bus;

    public MatchEventRelay(EventBus bus) {
        this.bus = bus;
    }

    @TransactionalEventListener
    public void onNotificationsCreated(NotificationsCreated event) {
        for (var delivery : event.deliveries()) {
            var n = delivery.notification();
            String json = "{\"notification_id\":" + n.id() + ",\"match_id\":" + n.matchId() + "}";
            bus.publish(new UserEvent(delivery.userId(), n.id().toString(), "match.created", json));
        }
    }
}
