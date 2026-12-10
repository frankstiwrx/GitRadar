package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.LanguageBreakdown;
import com.frankstiwrx.gitradar.model.RepoInfo;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.frankstiwrx.gitradar.analytics.RepoAnalyticsTest.repo;
import static org.junit.jupiter.api.Assertions.*;

class LanguageAnalyticsTest {

    final RepoInfo java1 = repo(1, "a", null, "Java", false, false, 1, 0, null);
    final RepoInfo java2 = repo(2, "b", null, "Java", false, true, 1, 0, null);
    final RepoInfo py = repo(3, "c", null, "Python", true, false, 1, 0, null);
    final RepoInfo none = repo(4, "d", null, null, false, false, 1, 0, null);
    final RepoInfo blank = repo(5, "e", null, " ", false, false, 1, 0, null);

    @Test
    void primaryCountsAndMissingLanguage() {
        var d = LanguageAnalytics.primary(List.of(java1, java2, py, none, blank));
        assertEquals(List.of("Java", "Python"), List.copyOf(d.counts().keySet()));
        assertEquals(2, d.counts().get("Java"));
        assertEquals(2, d.withoutLanguage());
        assertEquals(5, d.total());
    }

    @Test
    void emptyInput() {
        var d = LanguageAnalytics.primary(List.of());
        assertTrue(d.counts().isEmpty());
        assertEquals(0, d.total());
        var b = LanguageAnalytics.bytes(List.of(), Map.of());
        assertEquals(0, b.totalBytes());
        assertTrue(b.complete());
    }

    @Test
    void bytesAggregateAcrossReposAndReportPartialCoverage() {
        Map<Long, LanguageBreakdown> per = Map.of(
                1L, new LanguageBreakdown(Map.of("Java", 700L, "CSS", 100L)),
                3L, new LanguageBreakdown(Map.of("Java", 100L, "Python", 100L)));
        var b = LanguageAnalytics.bytes(List.of(java1, java2, py), per);
        assertEquals(List.of("Java", "CSS", "Python"), List.copyOf(b.bytes().keySet()));
        assertEquals(800, b.bytes().get("Java"));
        assertEquals(1000, b.totalBytes());
        assertEquals(3, b.reposRequested());
        assertEquals(2, b.reposAnalyzed());
        assertFalse(b.complete());
    }

    @Test
    void repoWithNoLanguagesCountsAsAnalyzedButAddsNothing() {
        var b = LanguageAnalytics.bytes(List.of(none), Map.of(4L, new LanguageBreakdown(Map.of())));
        assertTrue(b.complete());
        assertEquals(0, b.totalBytes());
        assertTrue(LanguageAnalytics.percent(0, b.totalBytes()).isEmpty());
    }

    @Test
    void percentages() {
        assertEquals(80.0, LanguageAnalytics.percent(800, 1000).getAsDouble(), 1e-9);
        assertTrue(LanguageAnalytics.percent(5, 0).isEmpty());
    }

    @Test
    void filterByLanguageUsesBytesWhenAvailableElsePrimary() {
        Map<Long, LanguageBreakdown> per = Map.of(1L, new LanguageBreakdown(Map.of("CSS", 10L)));
        var r = LanguageAnalytics.reposUsing("CSS", List.of(java1, java2), per);
        assertEquals(List.of(java1), r);
        assertEquals(List.of(java2), LanguageAnalytics.reposUsing("Java", List.of(java1, java2), per));
    }
}
