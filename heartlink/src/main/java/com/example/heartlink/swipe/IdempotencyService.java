package com.example.heartlink.swipe;

import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.entity.IdempotencyKey;
import com.example.heartlink.repository.IdempotencyKeyRepository;
import com.example.heartlink.swipe.dto.SwipeResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Makes retrying a swipe safe. The record is written in the same transaction as the swipe (and after the pair
 * lock is held), so "swipe done" and "response stored" commit or roll back together, and two concurrent
 * requests with the same key cannot both do the work.
 */
@Service
public class IdempotencyService {
    private static final Pattern VALID_KEY = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final IdempotencyKeyRepository keys;
    private final Clock clock;
    private final Duration ttl;

    public IdempotencyService(IdempotencyKeyRepository keys, Clock clock,
                              @Value("${app.idempotency.ttl-hours:24}") long ttlHours) {
        this.keys = keys;
        this.clock = clock;
        this.ttl = Duration.ofHours(ttlHours);
    }

    public static void validateKey(String key) {
        if (key == null || !VALID_KEY.matcher(key).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Idempotency-Key must be 1-64 characters of letters, digits, '_' or '-'");
        }
    }

    public static String hash(String requestFingerprint) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(requestFingerprint.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Same key and same request: the stored response. Same key, different request: 422. Unknown key: empty. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<SwipeResponse> find(Long userId, String key, String requestHash) {
        return keys.findByUserIdAndIdemKey(userId, key).map(stored -> {
            if (!stored.getRequestHash().equals(requestHash)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                        "This Idempotency-Key was already used with a different request");
            }
            return decode(stored.getResponseBody());
        });
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void store(Long userId, String key, String requestHash, SwipeResponse response) {
        keys.saveAndFlush(IdempotencyKey.builder().userId(userId).idemKey(key).requestHash(requestHash)
                .statusCode(201).responseBody(encode(response)).createdAt(clock.instant()).build());
    }

    /** Deletes records older than the TTL; returns how many. */
    @Transactional
    public int purge() {
        return keys.deleteOlderThan(clock.instant().minus(ttl));
    }

    // "swipeId|matched|matchId|withUserId" with empty match fields when there is no match; plain text on purpose.
    static String encode(SwipeResponse r) {
        var m = r.match();
        return r.swipeId() + "|" + r.matched() + "|" + (m == null ? "" : m.id()) + "|" + (m == null ? "" : m.withUserId());
    }

    static SwipeResponse decode(String body) {
        String[] p = body.split("\\|", -1);
        var match = p[2].isEmpty() ? null : new SwipeResponse.MatchInfo(Long.valueOf(p[2]), Long.valueOf(p[3]));
        return new SwipeResponse(Long.valueOf(p[0]), Boolean.parseBoolean(p[1]), match);
    }
}
