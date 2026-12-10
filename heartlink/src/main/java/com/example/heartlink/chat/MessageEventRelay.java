package com.example.heartlink.chat;

import com.example.heartlink.event.EventBus;
import com.example.heartlink.event.UserEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Pushes "message.created" to the other participant once the message is committed (R4). */
@Component
public class MessageEventRelay {
    private final EventBus bus;

    public MessageEventRelay(EventBus bus) {
        this.bus = bus;
    }

    @TransactionalEventListener
    public void onMessageCreated(MessageCreated e) {
        String json = "{\"match_id\":" + e.matchId() + ",\"message_id\":" + e.messageId()
                + ",\"sender_id\":" + e.senderId() + "}";
        bus.publish(new UserEvent(e.recipientId(), e.messageId().toString(), "message.created", json));
    }
}
