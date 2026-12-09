package com.example.heartlink.common.cursor;

import com.example.heartlink.common.error.ApiException;
import org.springframework.http.HttpStatus;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Opaque keyset cursor "v1:<userId>:<lastId>" (Base64 URL). Bound to the user so it cannot be replayed by another. */
public final class OpaqueCursor {
    private OpaqueCursor() { }

    public static String encode(Long userId, Long lastId) {
        String value = "v1:" + userId + ":" + lastId;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    /** Returns the last id; throws 400 INVALID_CURSOR for anything malformed or issued to another user. */
    public static long decode(Long userId, String cursor) {
        try {
            if (cursor.length() > 128) {
                throw new IllegalArgumentException();
            }
            String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split(":", -1);
            if (parts.length != 3 || !parts[0].equals("v1") || !Long.valueOf(parts[1]).equals(userId)) {
                throw new IllegalArgumentException();
            }
            long lastId = Long.parseLong(parts[2]);
            if (lastId < 0) {
                throw new IllegalArgumentException();
            }
            return lastId;
        } catch (IllegalArgumentException exception) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "Cursor is invalid for this user");
        }
    }
}
