package com.dani.bookit.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryRateLimiterTest {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-05-20T10:00:00Z"));
    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter(clock);

    @Test
    void allowsRequestsUpToTheLimit(){

        assertThat(limiter.tryAcquire("ip", 2, WINDOW).allowed()).isTrue();
        assertThat(limiter.tryAcquire("ip", 2, WINDOW).allowed()).isTrue();
    }

    @Test
    void rejectsRequest_whenLimitIsReached(){

        limiter.tryAcquire("ip", 1, WINDOW);
        InMemoryRateLimiter.Result result = limiter.tryAcquire("ip", 1, WINDOW);

        assertThat(result.allowed()).isFalse();
        assertThat(result.retryAfterSeconds()).isEqualTo(60);
    }

    @Test
    void allowsAgain_whenWindowHasPassed(){

        limiter.tryAcquire("ip", 1, WINDOW);
        assertThat(limiter.tryAcquire("ip", 1, WINDOW).allowed()).isFalse();

        clock.advance(WINDOW.plusSeconds(1));

        assertThat(limiter.tryAcquire("ip", 1, WINDOW).allowed()).isTrue();
    }

    @Test
    void keepsSeparateCountersPerKey(){

        assertThat(limiter.tryAcquire("ip-1", 1, WINDOW).allowed()).isTrue();
        assertThat(limiter.tryAcquire("ip-2", 1, WINDOW).allowed()).isTrue();
    }

    private static final class MutableClock extends Clock {

        private Instant instant;
        private final ZoneId zone = ZoneId.of("UTC");

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
