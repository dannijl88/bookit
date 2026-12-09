package com.dani.bookit.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;

/**
 * Rate limiting básico para las dos rutas públicas más sensibles:
 *
 *  - POST /api/auth/login      (evita fuerza bruta)
 *  - GET  /api/availability    (evita bucles de scraping)
 *
 * Responde 429 con Retry-After cuando se supera el límite. Los límites y la
 * ventana se configuran por variables de entorno.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/auth/login";
    private static final String AVAILABILITY_PATH = "/api/availability";

    private final ClientIpResolver clientIpResolver;
    private final InMemoryRateLimiter rateLimiter;
    private final int loginMaxAttempts;
    private final Duration loginWindow;
    private final int availabilityMaxRequests;
    private final Duration availabilityWindow;

    public RateLimitFilter(
            ClientIpResolver clientIpResolver,
            InMemoryRateLimiter rateLimiter,
            @Value("${app.rate-limit.login.max-attempts:10}") int loginMaxAttempts,
            @Value("${app.rate-limit.login.window-seconds:900}") long loginWindowSeconds,
            @Value("${app.rate-limit.availability.max-requests:60}") int availabilityMaxRequests,
            @Value("${app.rate-limit.availability.window-seconds:60}") long availabilityWindowSeconds) {
        this.clientIpResolver = clientIpResolver;
        this.rateLimiter = rateLimiter;
        this.loginMaxAttempts = loginMaxAttempts;
        this.loginWindow = Duration.ofSeconds(loginWindowSeconds);
        this.availabilityMaxRequests = availabilityMaxRequests;
        this.availabilityWindow = Duration.ofSeconds(availabilityWindowSeconds);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isRateLimited(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {

        boolean login = isLogin(request);
        String key = (login ? "login:" : "availability:") + clientIpResolver.resolve(request);
        int maxRequests = login ? loginMaxAttempts : availabilityMaxRequests;
        Duration window = login ? loginWindow : availabilityWindow;

        InMemoryRateLimiter.Result result = rateLimiter.tryAcquire(key, maxRequests, window);
        if (!result.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(result.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"message\":\"Too many requests. Please try again later.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isRateLimited(HttpServletRequest request) {
        return isLogin(request) || isAvailability(request);
    }

    private boolean isLogin(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod())
                && LOGIN_PATH.equals(request.getServletPath());
    }

    private boolean isAvailability(HttpServletRequest request) {
        return "GET".equalsIgnoreCase(request.getMethod())
                && AVAILABILITY_PATH.equals(request.getServletPath());
    }
}
