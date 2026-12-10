package com.example.heartlink.event;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventCodecTests {
    @Test
    void roundTripKeepsEveryFieldIncludingSeparatorsAndUnicode() {
        var event = new UserEvent(42L, "7", "message.created", "{\"a\":\"x|y\\n\",\"b\":\"Xin chào\"}");
        assertThat(EventCodec.decode(EventCodec.encode(event))).isEqualTo(event);
    }

    @Test
    void malformedTextIsRejected() {
        assertThatThrownBy(() -> EventCodec.decode("garbage")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EventCodec.decode("x|a|b|c")).isInstanceOf(IllegalArgumentException.class);
    }
}
