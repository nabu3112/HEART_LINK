package com.example.heartlink.chat;

import com.example.heartlink.AbstractDbTest;
import com.example.heartlink.chat.dto.SendMessageRequest;
import com.example.heartlink.common.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A5: a user who is not in the match is refused immediately instead of waiting for the match row lock. */
class ChatLockTests extends AbstractDbTest {
    @Autowired ChatService chat;
    @Autowired PlatformTransactionManager txManager;

    @Test
    void outsiderIsRejectedWhileAnotherTransactionHoldsTheMatchLock() throws Exception {
        Long a = user("a");
        Long b = user("b");
        Long outsider = user("c");
        jdbc.update("insert into matches(user_a_id, user_b_id, status, created_at) values (?, ?, 'ACTIVE', now())",
                Math.min(a, b), Math.max(a, b));
        Long matchId = jdbc.queryForObject("select id from matches", Long.class);

        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var holder = pool.submit(() -> new TransactionTemplate(txManager).executeWithoutResult(s -> {
                jdbc.queryForList("select id from matches where id = ? for update", matchId);
                held.countDown();
                try { release.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }));
            assertThat(held.await(5, TimeUnit.SECONDS)).isTrue();

            var attempt = pool.submit(() -> chat.send(outsider, matchId, new SendMessageRequest("hi")));
            assertThatThrownBy(() -> attempt.get(1, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ApiException.class);   // 403 returned within 1 s, not blocked by the lock

            release.countDown();
            holder.get(5, TimeUnit.SECONDS);
        }
    }
}
