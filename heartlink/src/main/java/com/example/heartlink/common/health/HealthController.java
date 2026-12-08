package com.example.heartlink.common.health;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.util.Map;

/**
 * Health Endpoint Monitoring. {@code /health/live} only says "the process answers" and never touches
 * the database, so a slow DB cannot make an orchestrator restart a healthy application.
 * {@code /health/ready} also checks the dependencies (each with a one second timeout) and answers
 * 503 when this instance should not receive traffic.
 */
@RestController
@RequestMapping("/health")
public class HealthController {
    private final JdbcTemplate jdbc;
    private final ObjectProvider<StringRedisTemplate> redis;
    private final boolean redisEnabled;

    public HealthController(DataSource dataSource, ObjectProvider<StringRedisTemplate> redis,
                            @Value("${app.redis.enabled:false}") boolean redisEnabled) {
        this.jdbc = new JdbcTemplate(dataSource);
        this.jdbc.setQueryTimeout(1);
        this.redis = redis;
        this.redisEnabled = redisEnabled;
    }

    @GetMapping("/live")
    public Map<String, String> live() {
        return Map.of("status", "UP");
    }

    @GetMapping("/ready")
    public ResponseEntity<Map<String, String>> ready() {
        try {
            jdbc.queryForObject("select 1", Integer.class);
        } catch (RuntimeException e) {
            return down("database");
        }
        if (redisEnabled) {
            try {
                var template = redis.getIfAvailable();
                if (template == null || template.execute((org.springframework.data.redis.core.RedisCallback<String>)
                        connection -> connection.ping()) == null) {
                    return down("redis");
                }
            } catch (RuntimeException e) {
                return down("redis");
            }
        }
        return ResponseEntity.ok(Map.of("status", "UP"));
    }

    private static ResponseEntity<Map<String, String>> down(String component) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("status", "DOWN", "component", component));
    }
}
