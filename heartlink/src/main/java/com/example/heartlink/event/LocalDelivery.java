package com.example.heartlink.event;

/** Delivers an event to the SSE connections that live in THIS instance. */
public interface LocalDelivery {
    void deliver(UserEvent event);
}
