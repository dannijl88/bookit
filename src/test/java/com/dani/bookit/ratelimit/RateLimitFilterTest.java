package com.dani.bookit.ratelimit;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class RateLimitFilterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-05-20T10:00:00Z"), ZoneId.of("UTC"));

    @Test
    void allowsRequest_whenUnderTheLimit() throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 1, 900, 60, 60);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean called = new AtomicBoolean(false);

        filter.doFilter(post("/api/auth/login", "203.0.113.10"), response, markAndContinue(called));

        assertThat(called).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void rejectsLogin_whenLimitIsExceeded() throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 1, 900, 60, 60);
        filter.doFilter(post("/api/auth/login", "203.0.113.10"), new MockHttpServletResponse(), (req, res) -> {});

        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean called = new AtomicBoolean(false);

        filter.doFilter(post("/api/auth/login", "203.0.113.10"), response, markAndContinue(called));

        assertThat(called).isFalse();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("900");
        assertThat(response.getContentAsString()).contains("Too many requests");
    }

    @Test
    void rejectsAvailability_whenLimitIsExceeded() throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 10, 900, 1, 60);
        filter.doFilter(get("/api/availability", "203.0.113.10"), new MockHttpServletResponse(), (req, res) -> {});

        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(get("/api/availability", "203.0.113.10"), response, (req, res) -> {});

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("60");
    }

    @Test
    void doesNotLimitOtherRoutes() throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 1, 1, 1, 1);

        for (int i = 0; i < 3; i++) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            AtomicBoolean called = new AtomicBoolean(false);

            filter.doFilter(get("/api/businesses", "203.0.113.10"), response, markAndContinue(called));

            assertThat(called).isTrue();
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void logsRequestHeaders_forAvailability_whenDebugIsEnabled(CapturedOutput output) throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 10, 900, 60, 60, true);
        MockHttpServletRequest request = get("/api/availability", "203.0.113.10");
        request.addHeader("X-Forwarded-For", "198.51.100.7, 10.0.0.1");
        request.addHeader("CF-Connecting-IP", "198.51.100.7");

        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {});

        assertThat(output)
                .contains("IP debug availability")
                .contains("remoteAddr=203.0.113.10")
                .contains("xForwardedFor=198.51.100.7, 10.0.0.1")
                .contains("cfConnectingIp=198.51.100.7")
                .contains("strategy=REMOTE_ADDR")
                .contains("resolved=203.0.113.10");
    }

    @Test
    void doesNotLogHeaders_whenDebugIsDisabled(CapturedOutput output) throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 10, 900, 60, 60, false);

        filter.doFilter(get("/api/availability", "203.0.113.10"), new MockHttpServletResponse(), (req, res) -> {});

        assertThat(output).doesNotContain("IP debug availability");
    }

    @Test
    void doesNotLogHeaders_forLoginEvenWhenDebugIsEnabled(CapturedOutput output) throws Exception {

        RateLimitFilter filter = filter(new InMemoryRateLimiter(CLOCK), 10, 900, 60, 60, true);

        filter.doFilter(post("/api/auth/login", "203.0.113.10"), new MockHttpServletResponse(), (req, res) -> {});

        assertThat(output).doesNotContain("IP debug availability");
    }

    private RateLimitFilter filter(InMemoryRateLimiter limiter, int loginMaxAttempts, long loginWindowSeconds,
                                   int availabilityMaxRequests, long availabilityWindowSeconds) {
        return filter(limiter, loginMaxAttempts, loginWindowSeconds, availabilityMaxRequests, availabilityWindowSeconds, false);
    }

    private RateLimitFilter filter(InMemoryRateLimiter limiter, int loginMaxAttempts, long loginWindowSeconds,
                                   int availabilityMaxRequests, long availabilityWindowSeconds, boolean ipDebug) {
        return new RateLimitFilter(new ClientIpResolver("REMOTE_ADDR", 1), limiter,
                loginMaxAttempts, loginWindowSeconds, availabilityMaxRequests, availabilityWindowSeconds, ipDebug);
    }

    private MockHttpServletRequest post(String path, String remoteAddr) {
        return request("POST", path, remoteAddr);
    }

    private MockHttpServletRequest get(String path, String remoteAddr) {
        return request("GET", path, remoteAddr);
    }

    private MockHttpServletRequest request(String method, String path, String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setServletPath(path);
        request.setRemoteAddr(remoteAddr);
        return request;
    }

    private FilterChain markAndContinue(AtomicBoolean called) {
        return (request, response) -> called.set(true);
    }
}
