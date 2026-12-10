package com.example.heartlink.event;

import java.io.Serializable;

/**
 * Something to push to every open SSE connection of one user.
 *
 * @param userId  recipient
 * @param eventId SSE id (the notification or message id)
 * @param name    SSE event name, e.g. "match.created", "message.created"
 * @param data    payload already serialized as JSON text, so the bus never depends on a JSON library
 */
public record UserEvent(Long userId, String eventId, String name, String data) implements Serializable {
}
