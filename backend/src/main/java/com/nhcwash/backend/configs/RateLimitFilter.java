package com.nhcwash.backend.configs;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lightweight in-memory rate limiter for the brute-force / abuse-sensitive public POST endpoints
 * (auth: login, register, password reset; plus the public contact form and the public review
 * translation endpoint). Fixed window of {@link #MAX_REQUESTS} requests per {@link #WINDOW_MS} per
 * (IP + path). Self-contained (no external dependency) so it works in offline builds; suitable for a
 * single instance.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_REQUESTS = 10;
    /**
     * Review translation gets its own, higher allowance: the auth limit exists to slow credential
     * guessing, this one only has to stop bursts. A reader opening the wall and translating a dozen
     * cards in a minute is normal behaviour and must not be answered with 429.
     *
     * <p>It is not the monthly DeepL quota that this protects — that is bounded structurally by the
     * server-side cache, since each (review, language) pair can miss at most once ever, however often
     * it is requested.
     */
    private static final int TRANSLATE_MAX_REQUESTS = 30;
    private static final long WINDOW_MS = 60_000L;
    /** Crude memory guard: reset the map if it grows unexpectedly large (e.g. IP spoofing). */
    private static final int MAX_TRACKED_KEYS = 50_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private static final class Window {
        long windowStart;
        int count;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod()) && isRateLimitedPath(strippedUri(request)));
    }

    private static boolean isRateLimitedPath(String uri) {
        return uri.equals("/api/auth/login")
                || uri.equals("/api/auth/register")
                || uri.startsWith("/api/auth/password-reset/")
                || uri.equals("/api/contact")
                || isReviewTranslatePath(uri);
    }

    /** Matches POST /api/reviews/{id}/translate — the public, unauthenticated translation endpoint. */
    private static boolean isReviewTranslatePath(String uri) {
        return uri.startsWith("/api/reviews/") && uri.endsWith("/translate");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (isAllowed(clientKey(request), maxRequestsFor(strippedUri(request)))) {
            filterChain.doFilter(request, response);
            return;
        }
        response.setStatus(429); // 429 Too Many Requests
        response.setHeader("Retry-After", String.valueOf(WINDOW_MS / 1000));
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(
                "{\"error\":\"Too Many Requests\",\"message\":\"Trop de tentatives. Réessayez dans une minute.\"}");
    }

    private static int maxRequestsFor(String uri) {
        return isReviewTranslatePath(uri) ? TRANSLATE_MAX_REQUESTS : MAX_REQUESTS;
    }

    private boolean isAllowed(String key, int maxRequests) {
        if (windows.size() > MAX_TRACKED_KEYS) {
            windows.clear();
        }
        long now = System.currentTimeMillis();
        Window w = windows.computeIfAbsent(key, k -> {
            Window nw = new Window();
            nw.windowStart = now;
            return nw;
        });
        synchronized (w) {
            if (now - w.windowStart >= WINDOW_MS) {
                w.windowStart = now;
                w.count = 0;
            }
            w.count++;
            return w.count <= maxRequests;
        }
    }

    /** Bucket per client IP + endpoint so login/register/reset are limited independently. */
    private static String clientKey(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        String ip = (forwarded != null && !forwarded.isBlank())
                ? forwarded.split(",")[0].trim()
                : request.getRemoteAddr();
        return ip + "|" + bucketPath(strippedUri(request));
    }

    /**
     * Collapses every review id onto one bucket so the translation limit is per visitor, not per visitor
     * per review — otherwise a wall of 50 reviews would multiply the effective allowance by 50.
     */
    private static String bucketPath(String uri) {
        return isReviewTranslatePath(uri) ? "/api/reviews/*/translate" : uri;
    }

    private static String strippedUri(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && uri.startsWith(context)) {
            return uri.substring(context.length());
        }
        return uri;
    }
}
