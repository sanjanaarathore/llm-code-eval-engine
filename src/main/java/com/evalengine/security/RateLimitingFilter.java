package com.evalengine.security;

import com.evalengine.config.AppProperties;
import com.evalengine.dto.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Sliding-window per-client rate limiter for sensitive endpoints (login, register, evaluation creation).
 */
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;

    private final boolean enabled;
    private final int authMaxPerMinute;
    private final int evalMaxPerMinute;
    private final ObjectMapper mapper;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public RateLimitingFilter(AppProperties properties, ObjectMapper mapper) {
        this.enabled = properties.rateLimit() == null || properties.rateLimit().enabled();
        this.authMaxPerMinute = properties.rateLimit() != null ? properties.rateLimit().authMaxPerMinute() : 20;
        this.evalMaxPerMinute = properties.rateLimit() != null ? properties.rateLimit().evalMaxPerMinute() : 30;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }
        String method = request.getMethod();
        String path = request.getRequestURI();
        int limit = 0;
        String scope = null;

        if ("POST".equalsIgnoreCase(method) && ("/api/v1/auth/login".equals(path) || "/api/v1/auth/register".equals(path))) {
            limit = authMaxPerMinute;
            scope = "auth";
        } else if ("POST".equalsIgnoreCase(method) && ("/api/evals".equals(path) || path.matches("^/api/v1/evals/\\d+/retry$"))) {
            limit = evalMaxPerMinute;
            scope = "eval";
        }

        if (scope == null || limit <= 0) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = scope + ":" + clientIp(request);
        long now = System.currentTimeMillis();
        Bucket bucket = buckets.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs >= WINDOW_MS) {
                return new Bucket(now, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });

        // Opportunistic bound so bucket map cannot grow unboundedly under IP churn.
        if (buckets.size() > 10_000) {
            buckets.entrySet().removeIf(entry -> now - entry.getValue().windowStartMs >= WINDOW_MS * 2);
        }

        if (bucket.count.get() > limit) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setHeader("Retry-After", "60");
            var body = new ApiErrorResponse(
                    Instant.now(),
                    429,
                    "Too Many Requests",
                    "RATE_LIMIT_EXCEEDED",
                    "Rate limit exceeded. Please wait before retrying.",
                    Map.of()
            );
            mapper.writeValue(response.getOutputStream(), body);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String clientIp(HttpServletRequest request) {
        return request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    }

    private record Bucket(long windowStartMs, AtomicInteger count) {
    }
}
