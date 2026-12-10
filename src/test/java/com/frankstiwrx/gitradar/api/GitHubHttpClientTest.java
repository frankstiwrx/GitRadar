package com.frankstiwrx.gitradar.api;

import com.frankstiwrx.gitradar.api.FakeGitHub.Res;
import com.frankstiwrx.gitradar.exception.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GitHubHttpClientTest {

    FakeGitHub server;
    List<Duration> sleeps = new CopyOnWriteArrayList<>();
    Sleeper recordingSleeper = (d, t) -> sleeps.add(d);

    @BeforeEach
    void start() throws Exception {
        server = new FakeGitHub();
    }

    @AfterEach
    void stop() {
        server.close();
    }

    GitHubHttpClient client(String token) {
        return client(token, Duration.ofSeconds(5), 3);
    }

    GitHubHttpClient client(String token, Duration timeout, int attempts) {
        return new GitHubHttpClient(server.base(), token, timeout,
                new RetryPolicy(attempts, Duration.ofMillis(10), Duration.ofSeconds(30)),
                recordingSleeper, new RateLimitTracker());
    }

    URI uri(String path) {
        return URI.create(server.base() + path);
    }

    static long inFuture(int seconds) {
        return Instant.now().plusSeconds(seconds).getEpochSecond();
    }

    @Test
    void sendsRecommendedHeadersAndNoAuthorizationWithoutToken() {
        server.handler(r -> Res.ok("{}"));
        client(null).get(uri("/users/x"), CancellationToken.create());
        var req = server.requests.get(0);
        assertEquals("application/vnd.github+json", req.header("Accept"));
        assertEquals("2022-11-28", req.header("X-GitHub-Api-Version"));
        assertTrue(req.header("User-Agent").startsWith("GitRadar/"));
        assertNull(req.header("Authorization"));
    }

    @Test
    void sessionTokenCanBeSetAndRemovedAtRuntime() {
        server.handler(r -> Res.ok("{}"));
        var c = client(null);
        assertFalse(c.isAuthenticated());
        c.setSessionToken("  sess123 ");
        c.get(uri("/users/a"), CancellationToken.create());
        assertEquals("Bearer sess123", server.requests.get(0).header("Authorization"));
        c.setSessionToken(" ");
        assertFalse(c.isAuthenticated());
        c.get(uri("/users/b"), CancellationToken.create());
        assertNull(server.requests.get(1).header("Authorization"));
        c.clearCache();   // não lança e permite novas consultas
        c.get(uri("/users/b"), CancellationToken.create());
        assertEquals(3, server.requests.size());
    }

    @Test
    void sendsTokenOnlyToConfiguredOrigin() {
        server.handler(r -> Res.ok("{}"));
        client("tok123").get(uri("/users/x"), CancellationToken.create());
        assertEquals("Bearer tok123", server.requests.get(0).header("Authorization"));
    }

    @Test
    void refusesDifferentHostAndDoesNotSendCredentials() throws Exception {
        try (FakeGitHub other = new FakeGitHub()) {
            other.handler(r -> Res.ok("{}"));
            URI foreign = URI.create("http://localhost:" + other.port() + "/steal");
            assertThrows(UntrustedDestinationException.class,
                    () -> client("tok123").get(foreign, CancellationToken.create()));
            assertTrue(other.requests.isEmpty());
        }
    }

    @Test
    void mapsHttpErrors() {
        server.handler(r -> switch (r.path()) {
            case "/a" -> Res.status(404, "{\"message\":\"Not Found\"}");
            case "/b" -> Res.status(401, "{\"message\":\"Bad credentials\"}");
            case "/c" -> Res.status(403, "{\"message\":\"Resource not accessible\"}");
            default -> Res.status(422, "{\"message\":\"Validation Failed\"}");
        });
        var c = client("segredo-xyz");
        var ct = CancellationToken.create();
        assertThrows(NotFoundException.class, () -> c.get(uri("/a"), ct));
        var auth = assertThrows(AuthenticationException.class, () -> c.get(uri("/b"), ct));
        assertFalse(auth.getMessage().contains("segredo-xyz"));
        assertThrows(AccessDeniedException.class, () -> c.get(uri("/c"), ct));
        var other = assertThrows(GitHubApiException.class, () -> c.get(uri("/d"), ct));
        assertEquals(422, other.status());
    }

    @Test
    void retriesServerErrorsThenSucceeds() {
        AtomicInteger n = new AtomicInteger();
        server.handler(r -> n.incrementAndGet() < 3 ? Res.status(503, "") : Res.ok("{\"ok\":true}"));
        HttpResult res = client(null).get(uri("/x"), CancellationToken.create());
        assertEquals("{\"ok\":true}", res.body());
        assertEquals(3, server.requests.size());
        assertEquals(List.of(Duration.ofMillis(10), Duration.ofMillis(20)), sleeps);
    }

    @Test
    void givesUpAfterMaxAttempts() {
        server.handler(r -> Res.status(502, ""));
        var ex = assertThrows(NetworkException.class, () -> client(null).get(uri("/x"), CancellationToken.create()));
        assertEquals(502, ex.status());
        assertEquals(3, server.requests.size());
    }

    @Test
    void primaryLimitBeyondMaxWaitFailsWithoutRetry() {
        long reset = inFuture(3000);
        server.handler(r -> Res.status(403, "{\"message\":\"API rate limit exceeded\"}")
                .with("x-ratelimit-limit", "60").with("x-ratelimit-remaining", "0")
                .with("x-ratelimit-reset", String.valueOf(reset)));
        var c = client(null);
        var ex = assertThrows(RateLimitException.class, () -> c.get(uri("/x"), CancellationToken.create()));
        assertFalse(ex.isSecondary());
        assertEquals(Instant.ofEpochSecond(reset), ex.retryAt());
        assertEquals(1, server.requests.size());
        // A próxima chamada nem chega a enviar requisição: o limite já é conhecido.
        assertThrows(RateLimitException.class, () -> c.get(uri("/y"), CancellationToken.create()));
        assertEquals(1, server.requests.size());
        assertEquals(0, c.rateLimits().core().orElseThrow().remaining());
    }

    @Test
    void secondaryLimitHonorsRetryAfterWithBoundedWait() {
        AtomicInteger n = new AtomicInteger();
        server.handler(r -> n.incrementAndGet() == 1
                ? Res.status(429, "{\"message\":\"secondary rate limit\"}").with("retry-after", "2")
                : Res.ok("{}"));
        client(null).get(uri("/x"), CancellationToken.create());
        assertEquals(List.of(Duration.ofSeconds(2)), sleeps);
    }

    @Test
    void secondaryLimitWithLongRetryAfterFails() {
        server.handler(r -> Res.status(429, "{}").with("retry-after", "600"));
        var ex = assertThrows(RateLimitException.class, () -> client(null).get(uri("/x"), CancellationToken.create()));
        assertTrue(ex.isSecondary());
        assertEquals(1, server.requests.size());
    }

    @Test
    void timeoutIsReported() {
        server.delay(1500).handler(r -> Res.ok("{}"));
        var ex = assertThrows(NetworkException.class,
                () -> client(null, Duration.ofMillis(200), 1).get(uri("/x"), CancellationToken.create()));
        assertTrue(ex.isTimeout());
    }

    @Test
    void connectionFailureIsReported() {
        var c = client(null, Duration.ofSeconds(2), 2);
        server.close();
        var ex = assertThrows(NetworkException.class, () -> c.get(uri("/x"), CancellationToken.create()));
        assertFalse(ex.isTimeout());
    }

    @Test
    void cancellationAbortsInFlightRequest() throws Exception {
        server.delay(3000).handler(r -> Res.ok("{}"));
        var token = CancellationToken.create();
        new Thread(() -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException ignored) {
            }
            token.cancel();
        }).start();
        long t0 = System.nanoTime();
        assertThrows(OperationCancelledException.class, () -> client(null).get(uri("/x"), token));
        assertTrue(Duration.ofNanos(System.nanoTime() - t0).toMillis() < 2000);
    }

    @Test
    void preCancelledTokenSendsNothing() {
        var token = CancellationToken.create();
        token.cancel();
        assertThrows(OperationCancelledException.class, () -> client(null).get(uri("/x"), token));
        assertTrue(server.requests.isEmpty());
    }

    @Test
    void etagRevalidationReusesCachedBody() {
        server.handler(r -> r.header("If-None-Match") != null
                ? Res.status(304, "")
                : Res.ok("{\"v\":1}").with("ETag", "\"abc\""));
        var c = client(null);
        HttpResult first = c.get(uri("/x"), CancellationToken.create());
        HttpResult second = c.get(uri("/x"), CancellationToken.create());
        assertFalse(first.fromCache());
        assertTrue(second.fromCache());
        assertEquals("{\"v\":1}", second.body());
        assertEquals("\"abc\"", server.requests.get(1).header("If-None-Match"));
    }

    @Test
    void followsSameOriginRedirectButRefusesForeign() throws Exception {
        server.handler(r -> switch (r.path()) {
            case "/old" -> Res.status(301, "").with("Location", "/new");
            case "/new" -> Res.ok("{\"moved\":true}");
            default -> Res.status(301, "").with("Location", "http://localhost:1/evil");
        });
        var c = client("tok");
        assertEquals("{\"moved\":true}", c.get(uri("/old"), CancellationToken.create()).body());
        assertThrows(UntrustedDestinationException.class, () -> c.get(uri("/evil"), CancellationToken.create()));
    }

    @Test
    void parsesRateLimitHeaders() {
        server.handler(r -> Res.ok("{}").with("x-ratelimit-limit", "5000").with("x-ratelimit-remaining", "4990")
                .with("x-ratelimit-used", "10").with("x-ratelimit-reset", "1700000000").with("x-ratelimit-resource", "core"));
        var c = client(null);
        c.get(uri("/x"), CancellationToken.create());
        RateLimit rl = c.rateLimits().core().orElseThrow();
        assertEquals(5000, rl.limit());
        assertEquals(4990, rl.remaining());
        assertEquals(10, rl.used());
        assertEquals(Instant.ofEpochSecond(1700000000L), rl.resetAt());
    }
}
