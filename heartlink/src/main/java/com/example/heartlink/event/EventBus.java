package com.example.heartlink.event;

/**
 * Hands a {@link UserEvent} to whichever instance holds the recipient's SSE connection.
 * Implementations: in-process (one instance) or Redis pub/sub (several instances behind nginx).
 */
public interface EventBus {
    /** Never blocks the caller for long and never throws: a lost push is recovered from history by the client. */
    void publish(UserEvent event);
}
