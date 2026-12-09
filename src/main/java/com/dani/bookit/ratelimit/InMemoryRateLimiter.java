package com.dani.bookit.ratelimit;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Rate limiter en memoria basado en ventana deslizante.
 *
 * Guarda las marcas de tiempo de las últimas peticiones por clave. Es suficiente
 * para una sola instancia (plan gratuito de Render). Con varias instancias cada
 * una llevaría su propia cuenta, por lo que habría que moverlo a Redis o a base
 * de datos.
 */
@Component
public class InMemoryRateLimiter {

    /** Pasado este tiempo una clave sin actividad se puede olvidar. */
    private static final Duration MAX_TRACKED_WINDOW = Duration.ofHours(1);
    private static final long CLEANUP_EVERY = 1000;

    private final Clock clock;
    private final Map<String, Deque<Instant>> hits = new ConcurrentHashMap<>();
    private final AtomicLong operations = new AtomicLong();

    public InMemoryRateLimiter(Clock clock) {
        this.clock = clock;
    }

    public Result tryAcquire(String key, int maxRequests, Duration window) {
        Instant now = clock.instant();
        Instant threshold = now.minus(window);
        Deque<Instant> timestamps = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());

        synchronized (timestamps) {
            discardExpired(timestamps, threshold);
            if (timestamps.size() >= maxRequests) {
                long retryAfter = retryAfterSeconds(timestamps.peekFirst(), now, window);
                return Result.deny(retryAfter);
            }
            timestamps.addLast(now);
        }

        cleanupExpired(now);
        return Result.permit();
    }

    private void discardExpired(Deque<Instant> timestamps, Instant threshold) {
        while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(threshold)) {
            timestamps.pollFirst();
        }
    }

    private long retryAfterSeconds(Instant oldest, Instant now, Duration window) {
        Duration remaining = Duration.between(now, oldest.plus(window));
        long seconds = remaining.getSeconds();
        if (remaining.getNano() > 0) {
            seconds++;
        }
        return Math.max(1, seconds);
    }

    private void cleanupExpired(Instant now) {
        if (operations.incrementAndGet() % CLEANUP_EVERY != 0) {
            return;
        }
        Instant threshold = now.minus(MAX_TRACKED_WINDOW);
        hits.entrySet().removeIf(entry -> {
            Deque<Instant> timestamps = entry.getValue();
            synchronized (timestamps) {
                return timestamps.isEmpty() || !timestamps.peekLast().isAfter(threshold);
            }
        });
    }

    public record Result(boolean allowed, long retryAfterSeconds) {

        static Result permit() {
            return new Result(true, 0);
        }

        static Result deny(long retryAfterSeconds) {
            return new Result(false, retryAfterSeconds);
        }
    }
}
