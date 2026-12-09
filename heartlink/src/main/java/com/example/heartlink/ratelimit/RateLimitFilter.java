package com.example.heartlink.ratelimit;

import com.example.heartlink.common.error.ErrorResponses;
import com.example.heartlink.common.security.CurrentUser;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.regex.Pattern;

/**
 * Throttling at the entrance (slide pattern: Throttling / Gatekeeper offloading). Runs after
 * JwtAuthFilter so authenticated operations are limited per user; the auth endpoints, which have no
 * user yet, are limited per client address. Over the limit: 429 + Retry-After.
 */
@Component
@Order(20)
public class RateLimitFilter extends OncePerRequestFilter {
    private static final Pattern SEND_MESSAGE = Pattern.compile("^/api/v1/matches/\\d+/messages$");

    private final RateLimiter limiter;
    private final RateLimitProperties properties;

    public RateLimitFilter(RateLimiter limiter, RateLimitProperties properties) {
        this.limiter = limiter;
        this.properties = properties;
    }

    /** What is being limited for this request: bucket name and policy, or null when not limited. */
    private record Target(String bucket, RateLimiter.Policy policy, boolean perUser) { }

    private Target targetOf(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if ("POST".equals(method) && path.equals("/api/v1/swipes")) {
            return new Target("swipe", properties.swipe().policy(), true);
        }
        if ("POST".equals(method) && SEND_MESSAGE.matcher(path).matches()) {
            return new Target("chat", properties.chat().policy(), true);
        }
        if ("GET".equals(method) && path.equals("/api/v1/notifications/stream")) {
            return new Target("sse", properties.sse().policy(), true);
        }
        if ("POST".equals(method) && path.startsWith("/api/v1/auth/")) {
            return new Target("auth", properties.auth().policy(), false);
        }
        return null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !properties.enabled() || targetOf(request) == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Target target = targetOf(request);
        String key;
        if (target.perUser()) {
            Object userId = request.getAttribute(CurrentUser.ID);
            key = userId == null ? "ip:" + clientAddress(request) + ":" + target.bucket()
                    : "u:" + userId + ":" + target.bucket();
        } else {
            key = "ip:" + clientAddress(request) + ":" + target.bucket();
        }
        RateLimiter.Decision decision = limiter.tryAcquire(key, target.policy());
        if (!decision.allowed()) {
            ErrorResponses.write(response, 429, "RATE_LIMITED", "Too many requests, slow down",
                    String.valueOf(Math.max(1, decision.retryAfterSeconds())));
            return;
        }
        chain.doFilter(request, response);
    }

    /** nginx overwrites X-Forwarded-For with the real peer address, so its value can be trusted behind it. */
    private static String clientAddress(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
