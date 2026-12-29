package com.example.demo.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight, zero-cost in-memory rate limiter for auth and AI endpoints.
 * Enforces per-IP limits on public auth routes and per-user (plus per-IP) limits on AI routes.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_BUCKETS = 50_000;

    private record Rule(String bucketPrefix, int maxRequestsPerMinute, boolean perUser) {}

    private static class WindowCounter {
        final AtomicLong windowStartMs = new AtomicLong(System.currentTimeMillis());
        final AtomicInteger count = new AtomicInteger(0);
    }

    private final Map<String, WindowCounter> buckets = new ConcurrentHashMap<>();
    private final AtomicLong lastCleanupMs = new AtomicLong(System.currentTimeMillis());

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Rule rule = matchRule(request.getMethod(), request.getRequestURI());
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long now = System.currentTimeMillis();
        cleanupIfNeeded(now);

        String ip = extractClientIp(request);
        String key = rule.bucketPrefix + ":ip:" + ip;
        if (!allowRequest(key, rule.maxRequestsPerMinute, now)) {
            sendRateLimitedResponse(response);
            return;
        }

        if (rule.perUser) {
            String userId = extractAuthenticatedUserId();
            if (userId != null) {
                String userKey = rule.bucketPrefix + ":user:" + userId;
                if (!allowRequest(userKey, rule.maxRequestsPerMinute, now)) {
                    sendRateLimitedResponse(response);
                    return;
                }
            }
        }

        filterChain.doFilter(request, response);
    }

    private Rule matchRule(String method, String uri) {
        if ("POST".equalsIgnoreCase(method)) {
            if (uri.equals("/api/auth/login")) return new Rule("auth_login", 10, false);
            if (uri.equals("/api/auth/register")) return new Rule("auth_register", 5, false);
            if (uri.equals("/api/auth/forgot-password")) return new Rule("auth_forgot", 3, false);
            if (uri.equals("/api/auth/reset-password")) return new Rule("auth_reset", 5, false);
            if (uri.equals("/api/auth/refreshtoken")) return new Rule("auth_refresh", 20, false);
        }
        if (uri.startsWith("/api/ai/")) {
            return new Rule("ai", 15, true);
        }
        return null;
    }

    private boolean allowRequest(String key, int limit, long now) {
        WindowCounter counter = buckets.computeIfAbsent(key, k -> new WindowCounter());
        long start = counter.windowStartMs.get();
        if (now - start >= WINDOW_MS) {
            if (counter.windowStartMs.compareAndSet(start, now)) {
                counter.count.set(0);
            }
        }
        return counter.count.incrementAndGet() <= limit;
    }

    private void cleanupIfNeeded(long now) {
        long last = lastCleanupMs.get();
        if (now - last < WINDOW_MS && buckets.size() < MAX_BUCKETS) {
            return;
        }
        if (lastCleanupMs.compareAndSet(last, now)) {
            buckets.entrySet().removeIf(e -> now - e.getValue().windowStartMs.get() >= WINDOW_MS * 2);
        }
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private String extractAuthenticatedUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserDetailsImpl userDetails) {
            return String.valueOf(userDetails.getId());
        }
        return null;
    }

    private void sendRateLimitedResponse(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", "60");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                "{\"error\":\"rate_limit_exceeded\",\"message\":\"Too many requests. Please try again later.\"}"
        );
    }
}
