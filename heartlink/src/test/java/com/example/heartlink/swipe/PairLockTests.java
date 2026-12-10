package com.example.heartlink.swipe;

import com.example.heartlink.AbstractDbTest;
import com.example.heartlink.swipe.dto.SwipeRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** R1: the lock is per pair, so unrelated pairs sharing one user do not wait for each other. */
class PairLockTests extends AbstractDbTest {
    @Autowired PairLock pairLock;
    @Autowired SwipeService swipes;
    @Autowired PlatformTransactionManager txManager;

    @Test
    void pairKeyIsSymmetricAndDistinguishesPairs() {
        assertThat(PairLock.pairKey(1, 2)).isEqualTo(PairLock.pairKey(2, 1));
        assertThat(PairLock.pairKey(1, 2)).isNotEqualTo(PairLock.pairKey(1, 3));
        assertThat(PairLock.pairKey(1, 3)).isNotEqualTo(PairLock.pairKey(2, 3));
    }

    /** Holds the lock of pair (a,b) in its own transaction until release is counted down. */
    private Future<?> holder(ExecutorService pool, long a, long b, CountDownLatch held, CountDownLatch release) {
        return pool.submit(() -> new TransactionTemplate(txManager).executeWithoutResult(status -> {
            pairLock.acquire(a, b);
            held.countDown();
            try { release.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }));
    }

    private Future<?> acquirer(ExecutorService pool, long a, long b) {
        return pool.submit(() -> new TransactionTemplate(txManager).executeWithoutResult(status -> pairLock.acquire(a, b)));
    }

    @Test
    void differentPairsSharingAUserDoNotBlockEachOther() throws Exception {
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(3)) {
            var first = holder(pool, 1, 2, held, release);
            assertThat(held.await(5, TimeUnit.SECONDS)).isTrue();
            acquirer(pool, 1, 3).get(500, TimeUnit.MILLISECONDS);   // completes while (1,2) is still held
            release.countDown();
            first.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void samePairInEitherOrderWaitsUntilTheHolderCommits() throws Exception {
        var held = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(3)) {
            var first = holder(pool, 1, 2, held, release);
            assertThat(held.await(5, TimeUnit.SECONDS)).isTrue();
            var second = acquirer(pool, 2, 1);
            assertThatThrownBy(() -> second.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            release.countDown();
            second.get(5, TimeUnit.SECONDS);
            first.get(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void reciprocalLikesRepeatedlyCreateExactlyOneMatchAndTwoNotifications() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 100; round++) {
                Long a = user("a" + round);
                Long b = user("b" + round);
                var gate = new CyclicBarrier(2);
                var x = pool.submit(() -> { gate.await(5, TimeUnit.SECONDS); return swipes.swipe(a, new SwipeRequest(b, "like")); });
                var y = pool.submit(() -> { gate.await(5, TimeUnit.SECONDS); return swipes.swipe(b, new SwipeRequest(a, "like")); });
                assertThat(x.get(15, TimeUnit.SECONDS).matched() ^ y.get(15, TimeUnit.SECONDS).matched()).isTrue();
                Long low = Math.min(a, b), high = Math.max(a, b);
                assertThat(jdbc.queryForObject("select count(*) from matches where user_a_id = ? and user_b_id = ?",
                        Long.class, low, high)).isEqualTo(1L);
            }
        }
        assertThat(count("matches")).isEqualTo(100);
        assertThat(count("notifications")).isEqualTo(200);
    }
}
