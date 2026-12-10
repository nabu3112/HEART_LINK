package com.example.heartlink.event;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
@ConditionalOnProperty(name = "app.redis.enabled", havingValue = "true")
public class RedisEventBusConfig {
    @Bean
    RedisEventBus redisEventBus(StringRedisTemplate redis, LocalDelivery local) {
        return new RedisEventBus(redis, local);
    }

    @Bean
    RedisMessageListenerContainer eventListenerContainer(RedisConnectionFactory factory, RedisEventBus bus) {
        var container = new RedisMessageListenerContainer();
        container.setConnectionFactory(factory);
        container.addMessageListener((message, pattern) -> bus.onMessage(new String(message.getBody(),
                java.nio.charset.StandardCharsets.UTF_8)), new ChannelTopic(RedisEventBus.CHANNEL));
        return container;
    }
}
