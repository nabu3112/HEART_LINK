package com.example.heartlink.common.resilience;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class SwipeBulkheadFilterTests {
    private MockHttpServletRequest swipe() {
        var request = new MockHttpServletRequest("POST", "/api/v1/swipes");
        request.setRequestURI("/api/v1/swipes");
        return request;
    }

    @Test
    void seventhConcurrentSwipeGets503WithRetryAfter() throws Exception {
        var filter = new SwipeBulkheadFilter(6, 100);
        var allInside = new CountDownLatch(6);
        var release = new CountDownLatch(1);
        FilterChain blocking = (req, res) -> {
            allInside.countDown();
            try { release.await(10, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        };
        try (var pool = Executors.newFixedThreadPool(6)) {
            for (int i = 0; i < 6; i++) {
                pool.submit(() -> { filter.doFilter(swipe(), new MockHttpServletResponse(), blocking); return null; });
            }
            assertThat(allInside.await(5, TimeUnit.SECONDS)).isTrue();

            var rejected = new MockHttpServletResponse();
            long start = System.nanoTime();
            filter.doFilter(swipe(), rejected, (req, res) -> { throw new AssertionError("must not run"); });
            long elapsedMs = (System.nanoTime() - start) / 1_000_000;

            assertThat(rejected.getStatus()).isEqualTo(503);
            assertThat(rejected.getHeader("Retry-After")).isEqualTo("1");
            assertThat(rejected.getContentAsString()).contains("SERVER_BUSY");
            assertThat(elapsedMs).isLessThan(400);
            release.countDown();
        }
    }

    @Test
    void permitIsReleasedWhenTheChainThrows() throws Exception {
        var filter = new SwipeBulkheadFilter(1, 50);
        FilterChain failing = (req, res) -> { throw new IllegalStateException("boom"); };
        for (int i = 0; i < 3; i++) {
            try { filter.doFilter(swipe(), new MockHttpServletResponse(), failing); } catch (IllegalStateException expected) { }
        }
        var response = new MockHttpServletResponse();
        filter.doFilter(swipe(), response, (req, res) -> ((MockHttpServletResponse) res).setStatus(201));
        assertThat(response.getStatus()).isEqualTo(201);
    }

    @Test
    void otherRequestsAreNotLimited() throws Exception {
        var filter = new SwipeBulkheadFilter(1, 10);
        var request = new MockHttpServletRequest("GET", "/api/v1/recommendations");
        request.setRequestURI("/api/v1/recommendations");
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> ((MockHttpServletResponse) res).setStatus(200));
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
