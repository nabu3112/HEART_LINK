package com.example.heartlink.common.resilience;

import com.example.heartlink.common.error.ErrorResponses;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Bulkhead for the swipe compartment. At most {@code max-concurrent} swipes run at once; the rest wait
 * up to {@code max-wait-ms} and then get 503 + Retry-After. The permit is taken <em>before</em> the
 * service opens its transaction, so a rejected swipe never borrows a database connection and the
 * remaining connections of the Hikari pool stay available to chat and reads.
 */
@Component
@Order(30)
public class SwipeBulkheadFilter extends OncePerRequestFilter {
    private final Bulkhead bulkhead;

    public SwipeBulkheadFilter(@Value("${app.bulkhead.swipe.max-concurrent:6}") int maxConcurrent,
                               @Value("${app.bulkhead.swipe.max-wait-ms:200}") long maxWaitMs) {
        this.bulkhead = Bulkhead.of("swipe", BulkheadConfig.custom()
                .maxConcurrentCalls(maxConcurrent)
                .maxWaitDuration(Duration.ofMillis(maxWaitMs))
                .build());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equals(request.getMethod()) && request.getRequestURI().endsWith("/api/v1/swipes"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (!bulkhead.tryAcquirePermission()) {
            ErrorResponses.write(response, HttpServletResponse.SC_SERVICE_UNAVAILABLE, "SERVER_BUSY",
                    "Too many swipes are being processed, retry shortly", "1");
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            bulkhead.releasePermission();
        }
    }
}
