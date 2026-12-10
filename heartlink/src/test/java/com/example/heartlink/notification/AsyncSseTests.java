package com.example.heartlink.notification;

import com.example.heartlink.event.UserEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** A7: writing to clients happens off the publishing thread, and a slow client is dropped instead of blocking. */
class AsyncSseTests {
    final CountDownLatch unblock = new CountDownLatch(1);
    final List<String> sent = new CopyOnWriteArrayList<>();
    volatile boolean blockSends;

    /** Stream whose emitters record sends and can be made to hang like a client with a full TCP window. */
    class TestStream extends NotificationStream {
        TestStream(int capacity) { super(Clock.systemUTC(), capacity); }

        @Override
        protected SseEmitter newEmitter(long timeoutMillis) {
            return new SseEmitter(timeoutMillis) {
                @Override
                public synchronized void send(SseEventBuilder builder) throws IOException {
                    if (blockSends) {
                        try { unblock.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    }
                    sent.add(builder.build().stream().map(d -> String.valueOf(d.getData())).reduce("", String::concat));
                }
            };
        }
    }

    TestStream stream;

    @AfterEach
    void tearDown() {
        unblock.countDown();
        if (stream != null) stream.shutdown();
    }

    private static Instant later() { return Instant.now().plus(Duration.ofMinutes(5)); }

    private static UserEvent event(long user, int n) {
        return new UserEvent(user, String.valueOf(n), "match.created", "{\"n\":" + n + "}");
    }

    @Test
    void deliverReturnsImmediatelyEvenWhenTheClientIsStuck() {
        stream = new TestStream(64);
        stream.subscribe(1L, later());
        blockSends = true;

        long start = System.nanoTime();
        for (int i = 0; i < 20; i++) stream.deliver(event(1, i));
        long millis = (System.nanoTime() - start) / 1_000_000;

        assertThat(millis).isLessThan(200);          // the publisher never waits for the network
        assertThat(stream.connectionCount()).isEqualTo(1);
    }

    @Test
    void aClientThatFallsBehindTheQueueCapacityIsDisconnected() {
        stream = new TestStream(4);
        stream.subscribe(1L, later());
        blockSends = true;

        for (int i = 0; i < 50; i++) stream.deliver(event(1, i));

        assertThat(stream.connectionCount()).isZero();
    }

    @Test
    void eventsArriveInOrderAndOnlyForTheirOwner() throws Exception {
        stream = new TestStream(64);
        stream.subscribe(1L, later());
        stream.subscribe(2L, later());

        for (int i = 0; i < 10; i++) stream.deliver(event(1, i));

        long deadline = System.currentTimeMillis() + 3000;
        while (sent.stream().filter(s -> s.contains("\"n\"")).count() < 10 && System.currentTimeMillis() < deadline) {
            Thread.sleep(10);
        }
        var payloads = sent.stream().filter(s -> s.contains("\"n\"")).toList();
        assertThat(payloads).hasSize(10);
        for (int i = 0; i < 10; i++) assertThat(payloads.get(i)).contains("{\"n\":" + i + "}");
    }
}
