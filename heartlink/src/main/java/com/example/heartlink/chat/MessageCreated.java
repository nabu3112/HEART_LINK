package com.example.heartlink.chat;

/** Published inside the send transaction; relayed to the recipient only after commit. */
public record MessageCreated(Long recipientId, Long matchId, Long messageId, Long senderId) {
}
