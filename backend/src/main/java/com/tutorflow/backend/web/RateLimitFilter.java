package com.tutorflow.backend.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Simple per-IP fixed-window limiter for authentication and chat endpoints.
 * This is abuse protection for a single-instance deployment; a shared store
 * (for example Redis) should replace the in-memory map when scaling out.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000L;
    private static final int MAX_TRACKED_KEYS = 20_000;

    private final ObjectMapper objectMapper;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    @Value("${tutorflow.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${tutorflow.rate-limit.auth-per-minute:20}")
    private int authLimitPerMinute;

    @Value("${tutorflow.rate-limit.chat-per-minute:60}")
    private int chatLimitPerMinute;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        if (!enabled || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        int limit;
        String bucket;
        if (path.startsWith("/api/v1/auth/")) {
            limit = authLimitPerMinute;
            bucket = "auth";
        } else if (path.startsWith("/api/v1/chat/")) {
            limit = chatLimitPerMinute;
            bucket = "chat";
        } else {
            filterChain.doFilter(request, response);
            return;
        }

        if (limit > 0 && !allow(bucket + ":" + request.getRemoteAddr(), limit)) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("timestamp", LocalDateTime.now());
            body.put("status", 429);
            body.put("error", "Too Many Requests");
            body.put("message", "Too many requests. Please wait a moment and try again.");
            String requestId = MDC.get(RequestIdFilter.MDC_KEY);
            if (requestId != null) {
                body.put("requestId", requestId);
            }
            objectMapper.writeValue(response.getOutputStream(), body);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean allow(String key, int limit) {
        long window = System.currentTimeMillis() / WINDOW_MILLIS;
        Window current = windows.compute(key, (ignored, existing) -> {
            if (existing == null || existing.window != window) {
                return new Window(window, 1);
            }
            existing.count++;
            return existing;
        });
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.entrySet().removeIf(entry -> entry.getValue().window != window);
        }
        return current.count <= limit;
    }

    private static final class Window {
        private final long window;
        private int count;

        private Window(long window, int count) {
            this.window = window;
            this.count = count;
        }
    }
}
