package com.example.heartlink.event;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Wire format for Redis: four fields separated by '|', text fields Base64 so separators and newlines are safe. */
public final class EventCodec {
    private EventCodec() { }

    public static String encode(UserEvent e) {
        return e.userId() + "|" + b64(e.eventId()) + "|" + b64(e.name()) + "|" + b64(e.data());
    }

    /** @throws IllegalArgumentException when the text is not a well-formed event (a foreign or corrupted message). */
    public static UserEvent decode(String text) {
        String[] p = text.split("\\|", -1);
        if (p.length != 4) {
            throw new IllegalArgumentException("Malformed event");
        }
        return new UserEvent(Long.valueOf(p[0]), unb64(p[1]), unb64(p[2]), unb64(p[3]));
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private static String unb64(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }
}
