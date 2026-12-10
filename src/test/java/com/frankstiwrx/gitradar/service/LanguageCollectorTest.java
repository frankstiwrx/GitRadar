package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.RateLimit;
import com.frankstiwrx.gitradar.exception.NetworkException;
import com.frankstiwrx.gitradar.exception.NotFoundException;
import com.frankstiwrx.gitradar.exception.RateLimitException;
import com.frankstiwrx.gitradar.model.LanguageBreakdown;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.service.LanguageCollector.StopReason;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.frankstiwrx.gitradar.analytics.RepoAnalyticsTest.repo;
import static org.junit.jupiter.api.Assertions.*;

class LanguageCollectorTest {

    final StubGitHub gh = new StubGitHub();
    final LanguageCollector collector = new LanguageCollector(gh);
    final List<RepoInfo> repos = List.of(
            repo(1, "a", null, "Java", false, false, 1, 0, "2024-01-01T00:00:00Z"),
            repo(2, "b", null, "Java", false, false, 1, 0, "2024-01-01T00:00:00Z"),
            repo(3, "c", null, "Java", false, false, 1, 0, "2024-01-01T00:00:00Z"));

    @Test
    void collectsAllAndEstimates() {
        gh.languages = (r, c) -> new LanguageBreakdown(Map.of("Java", 10L));
        assertEquals(3, collector.estimateRequests(repos));
        var res = collector.collect(repos, CancellationToken.create(), null);
        assertTrue(res.complete());
        assertEquals(3, res.fetched());
        assertEquals(3, gh.languageCalls.get());
    }

    @Test
    void secondRunUsesCacheWithoutRequests() {
        collector.collect(repos, CancellationToken.create(), null);
        int calls = gh.languageCalls.get();
        assertEquals(0, collector.estimateRequests(repos));
        var res = collector.collect(repos, CancellationToken.create(), null);
        assertEquals(calls, gh.languageCalls.get());
        assertEquals(3, res.fromCache());
        assertTrue(res.complete());
    }

    @Test
    void cacheIsInvalidatedByNewPush() {
        collector.collect(repos, CancellationToken.create(), null);
        var pushed = List.of(repo(1, "a", null, "Java", false, false, 1, 0, "2025-06-01T00:00:00Z"));
        assertEquals(1, collector.estimateRequests(pushed));
    }

    @Test
    void stopsOnRateLimitAndKeepsPartialResults() {
        gh.languages = (r, c) -> {
            if (r.endsWith("/c")) throw new RateLimitException("limite", 403, Instant.now().plusSeconds(3000), false);
            return new LanguageBreakdown(Map.of("Java", 10L));
        };
        var res = collector.collect(repos, CancellationToken.create(), null);
        assertEquals(StopReason.RATE_LIMIT, res.stopReason());
        assertFalse(res.complete());
        assertEquals(2, res.perRepo().size());
    }

    @Test
    void doesNotInsistWhenLimitAlreadyExhausted() {
        gh.tracker.update(new RateLimit(60, 0, 60, Instant.now().plusSeconds(3000), "core"));
        var res = collector.collect(repos, CancellationToken.create(), null);
        assertEquals(StopReason.RATE_LIMIT, res.stopReason());
        assertEquals(0, gh.languageCalls.get());
    }

    @Test
    void cancellationStopsAndReturnsPartial() {
        var token = CancellationToken.create();
        gh.languages = (r, c) -> {
            token.cancel();
            return new LanguageBreakdown(Map.of("Java", 1L));
        };
        var res = collector.collect(repos, token, null);
        assertEquals(StopReason.CANCELLED, res.stopReason());
        assertEquals(1, res.perRepo().size());
        assertEquals(1, gh.languageCalls.get());
    }

    @Test
    void notFoundIsRecordedAndContinues() {
        gh.languages = (r, c) -> {
            if (r.endsWith("/b")) throw new NotFoundException("x");
            return new LanguageBreakdown(Map.of());
        };
        var res = collector.collect(repos, CancellationToken.create(), null);
        assertEquals(List.of("b"), res.failed());
        assertEquals(2, res.perRepo().size());
        assertFalse(res.complete());
    }

    @Test
    void repeatedErrorsStopCollection() {
        gh.languages = (r, c) -> { throw new NetworkException("x", 0, false, null); };
        var res = collector.collect(repos, CancellationToken.create(), null);
        assertEquals(StopReason.ERRORS, res.stopReason());
        assertEquals(3, gh.languageCalls.get());
    }

    @Test
    void reportsProgress() {
        int[] last = {0};
        collector.collect(repos, CancellationToken.create(), (d, t, n) -> last[0] = d * 10 + t);
        assertEquals(33, last[0]);
    }
}
