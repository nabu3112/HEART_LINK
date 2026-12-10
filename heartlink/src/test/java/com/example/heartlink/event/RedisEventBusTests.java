package com.example.heartlink.event;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/** Two "instances" share one Redis: an event published by instance A reaches the connections of instance B. */
@EnabledIfEnvironmentVariable(named = "HEARTLINK_REDIS_TESTS", matches = "true")
class RedisEventBusTests {
    static class Recorder implements LocalDelivery {
        final List<UserEvent> got = new CopyOnWriteArrayList<>();
        public void deliver(UserEvent e) { got.add(e); }
    }

    private RedisEventBus instance(LettuceConnectionFactory factory, Recorder recorder) {
        var template = new StringRedisTemplate(factory);
        var bus = new RedisEventBus(template, recorder);
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((m, p) -> bus.onMessage(new String(m.getBody(), StandardCharsets.UTF_8)),
                new ChannelTopic(RedisEventBus.CHANNEL));
        container.afterPropertiesSet();
        container.start();
        return bus;
    }

    @Test
    void anEventPublishedOnOneInstanceIsDeliveredOnBoth() throws Exception {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 56379));
        factory.afterPropertiesSet();
        var a = new Recorder();
        var b = new Recorder();
        var busA = instance(factory, a);
        instance(factory, b);
        Thread.sleep(300);                       // let the subscriptions register

        var event = new UserEvent(5L, "9", "match.created", "{\"match_id\":3}");
        busA.publish(event);

        long deadline = System.currentTimeMillis() + 3000;
        while ((a.got.isEmpty() || b.got.isEmpty()) && System.currentTimeMillis() < deadline) Thread.sleep(20);
        assertThat(a.got).containsExactly(event);
        assertThat(b.got).containsExactly(event);
        factory.destroy();
    }

    @Test
    void whenRedisIsUnreachableThePublishingInstanceStillDeliversLocally() {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 1));  // nothing listens
        factory.afterPropertiesSet();
        var recorder = new Recorder();
        var bus = new RedisEventBus(new StringRedisTemplate(factory), recorder);

        var event = new UserEvent(1L, "1", "match.created", "{}");
        bus.publish(event);

        assertThat(recorder.got).containsExactly(event);
        factory.destroy();
    }
}
