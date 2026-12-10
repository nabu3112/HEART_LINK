package com.example.heartlink.swipe;

import com.example.heartlink.AbstractDbTest;
import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.swipe.dto.SwipeRequest;
import com.example.heartlink.swipe.dto.SwipeResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** R5: a retried swipe with the same Idempotency-Key gets the first answer and changes nothing. */
class IdempotencyTests extends AbstractDbTest {
    @Autowired SwipeService swipes;
    @Autowired IdempotencyService idempotency;

    @Test
    void sameKeySameBodyReplaysTheFirstResponseWithoutNewRows() {
        Long a = user("a");
        Long b = user("b");
        swipes.swipe(a, new SwipeRequest(b, "like"));
        SwipeResponse first = swipes.swipe(b, new SwipeRequest(a, "like"), "key-1");
        assertThat(first.matched()).isTrue();

        SwipeResponse second = swipes.swipe(b, new SwipeRequest(a, "like"), "key-1");

        assertThat(second).isEqualTo(first);
        assertThat(count("swipes")).isEqualTo(2);
        assertThat(count("matches")).isEqualTo(1);
        assertThat(count("notifications")).isEqualTo(2);
    }

    @Test
    void sameKeyWithADifferentRequestIs422() {
        Long a = user("a");
        Long b = user("b");
        swipes.swipe(a, new SwipeRequest(b, "like"), "key-2");
        assertThatThrownBy(() -> swipes.swipe(a, new SwipeRequest(b, "pass"), "key-2"))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(422);
                    assertThat(e.getCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
                });
        assertThat(count("swipes")).isEqualTo(1);
    }

    @Test
    void concurrentRequestsWithTheSameKeyDoTheWorkOnce() throws Exception {
        Long a = user("a");
        Long b = user("b");
        var gate = new CyclicBarrier(2);
        Callable<SwipeResponse> call = () -> {
            gate.await(5, TimeUnit.SECONDS);
            return swipes.swipe(a, new SwipeRequest(b, "like"), "key-3");
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var x = pool.submit(call);
            var y = pool.submit(call);
            assertThat(x.get(15, TimeUnit.SECONDS)).isEqualTo(y.get(15, TimeUnit.SECONDS));
        }
        assertThat(count("swipes")).isEqualTo(1);
    }

    @Test
    void withoutAKeyADuplicateIsStill409() {
        Long a = user("a");
        Long b = user("b");
        swipes.swipe(a, new SwipeRequest(b, "like"));
        assertThatThrownBy(() -> swipes.swipe(a, new SwipeRequest(b, "like")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(409));
    }

    @Test
    void malformedKeyIs400() {
        Long a = user("a");
        Long b = user("b");
        for (String key : new String[]{"bad key!", "", "x".repeat(65)}) {
            assertThatThrownBy(() -> swipes.swipe(a, new SwipeRequest(b, "like"), key))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus().value()).isEqualTo(400));
        }
    }

    @Test
    void purgeDeletesOnlyRecordsOlderThanTheTtl() {
        Long a = user("a");
        for (var row : new Object[][]{{"old", "25 hours"}, {"fresh", "1 hour"}}) {
            jdbc.update("insert into idempotency_keys(user_id, idem_key, request_hash, status_code, response_body, created_at)"
                    + " values (?, ?, 'h', 201, '1|false||', now() - cast(? as interval))", a, row[0], row[1]);
        }
        assertThat(idempotency.purge()).isEqualTo(1);
        assertThat(jdbc.queryForList("select idem_key from idempotency_keys", String.class)).containsExactly("fresh");
    }
}
