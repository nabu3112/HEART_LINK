package com.example.heartlink.notification;

import com.example.heartlink.common.error.ApiException;
import com.example.heartlink.event.LocalDelivery;
import com.example.heartlink.event.UserEvent;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * SSE connections of THIS instance (A7). The thread that publishes an event (an HTTP request thread, right after
 * its commit) only enqueues; a worker thread does the slow network writes. Each connection has a bounded queue:
 * a client that cannot keep up is disconnected instead of stalling the others, and reconnects (history is
 * available from the REST endpoints).
 */
@Component
@EnableScheduling
public class NotificationStream implements LocalDelivery {
    private static final Logger log = LoggerFactory.getLogger(NotificationStream.class);
    private final ConcurrentHashMap<Long, Set<Connection>> connections = new ConcurrentHashMap<>();
    private final Clock clock;
    private final int queueCapacity;
    private final ExecutorService writers = Executors.newFixedThreadPool(4, runnable -> {
        var thread = new Thread(runnable, "sse-writer");
        thread.setDaemon(true);
        return thread;
    });

    public NotificationStream(Clock clock, @Value("${app.sse.queue-capacity:64}") int queueCapacity) {
        this.clock = clock;
        this.queueCapacity = queueCapacity;
    }

    public SseEmitter subscribe(Long userId, Instant expiresAt) {
        long timeout = Duration.between(clock.instant(), expiresAt).toMillis();
        if (timeout <= 0) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Access token has expired");
        }
        var emitter = newEmitter(timeout);
        var connection = new Connection(userId, expiresAt, emitter, new ArrayBlockingQueue<>(queueCapacity));
        emitter.onCompletion(() -> remove(connection));
        emitter.onTimeout(() -> close(connection));
        emitter.onError(error -> remove(connection));
        connections.compute(userId, (id, current) -> {
            var set = current == null ? ConcurrentHashMap.<Connection>newKeySet() : current;
            set.add(connection);
            return set;
        });
        enqueue(connection, SseEmitter.event().comment("connected").reconnectTime(3000));
        return emitter;
    }

    /** Seam for tests that need an emitter with a controllable send(). */
    protected SseEmitter newEmitter(long timeoutMillis) {
        return new SseEmitter(timeoutMillis);
    }

    @Override
    public void deliver(UserEvent event) {
        var clients = connections.get(event.userId());
        if (clients == null) {
            return;
        }
        for (var connection : clients) {
            enqueue(connection, SseEmitter.event().id(event.eventId()).name(event.name()).data(event.data()));
        }
    }

    @Scheduled(fixedDelay = 15000)
    public void heartbeat() {
        connections.values().forEach(clients -> clients.forEach(connection ->
                enqueue(connection, SseEmitter.event().comment("heartbeat"))));
    }

    /** Number of open connections in this instance (used by tests and the readiness details). */
    public int connectionCount() {
        return connections.values().stream().mapToInt(Set::size).sum();
    }

    private void enqueue(Connection connection, SseEmitter.SseEventBuilder event) {
        if (!clock.instant().isBefore(connection.expiresAt())) {
            close(connection);
            return;
        }
        if (!connection.queue().offer(event)) {
            log.debug("SSE queue full for user {}; closing the slow connection", connection.userId());
            close(connection);
            return;
        }
        scheduleDrain(connection);
    }

    private void scheduleDrain(Connection connection) {
        if (!connection.draining().compareAndSet(false, true)) {
            return;                      // the running drain will also take the new element
        }
        try {
            writers.execute(() -> drain(connection));
        } catch (RejectedExecutionException shuttingDown) {
            connection.draining().set(false);
        }
    }

    private void drain(Connection connection) {
        try {
            SseEmitter.SseEventBuilder event;
            while ((event = connection.queue().poll()) != null) {
                try {
                    connection.emitter().send(event);
                } catch (IOException | IllegalStateException exception) {
                    // A disconnected client must not turn a committed match into a failed API response.
                    log.debug("Closing notification stream for user {}", connection.userId(), exception);
                    close(connection);
                    return;
                } catch (RuntimeException exception) {
                    log.warn("Notification delivery failed for user {}; history remains available",
                            connection.userId(), exception);
                    close(connection);
                    return;
                }
            }
        } finally {
            connection.draining().set(false);
            // An element offered between the last poll and the flag reset must not be stranded.
            if (!connection.queue().isEmpty() && !connection.closed().get()) {
                scheduleDrain(connection);
            }
        }
    }

    private void remove(Connection connection) {
        connection.closed().set(true);
        connections.computeIfPresent(connection.userId(), (id, clients) -> {
            clients.remove(connection);
            return clients.isEmpty() ? null : clients;
        });
    }

    private void close(Connection connection) {
        remove(connection);
        connection.queue().clear();
        connection.emitter().complete();
    }

    @PreDestroy
    public void shutdown() {
        connections.values().forEach(clients -> clients.forEach(this::close));
        writers.shutdown();
    }

    /** Close async requests before the web server begins its graceful-shutdown wait. */
    @EventListener(ContextClosedEvent.class)
    public void onContextClosed() {
        connections.values().forEach(clients -> clients.forEach(this::close));
    }

    private record Connection(Long userId, Instant expiresAt, SseEmitter emitter,
                              BlockingQueue<SseEmitter.SseEventBuilder> queue,
                              AtomicBoolean draining, AtomicBoolean closed) {
        Connection(Long userId, Instant expiresAt, SseEmitter emitter, BlockingQueue<SseEmitter.SseEventBuilder> queue) {
            this(userId, expiresAt, emitter, queue, new AtomicBoolean(), new AtomicBoolean());
        }
    }
}
