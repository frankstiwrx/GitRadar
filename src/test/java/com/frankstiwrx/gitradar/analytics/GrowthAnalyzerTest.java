package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.*;
import com.frankstiwrx.gitradar.model.*;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.*;
import static org.junit.jupiter.api.Assertions.*;

class GrowthAnalyzerTest {

    static final Instant NOW = Instant.parse("2025-03-01T00:00:00Z");

    static Snapshot withLang(String start, Map<String, Long> bytes, DataStatus st) {
        Snapshot b = complete(1, start, new long[]{1}, new long[]{});
        return new Snapshot(b.schemaVersion(), b.id(), 1, b.username(), b.startedAt(), b.completedAt(), b.profileStatus(),
                b.followersCount(), b.followingCount(), b.publicRepos(), b.followersStatus(), b.followers(), b.followingStatus(),
                b.following(), b.repositoriesStatus(), b.repositories(), st, st.usable() ? bytes : Map.of(), 1);
    }

    @Test
    void growthAbsoluteAndPercent() {
        var list = List.of(complete(1, "2025-02-01T00:00:00Z", new long[]{1, 2}, new long[]{}),
                complete(1, "2025-02-20T00:00:00Z", new long[]{1, 2, 3}, new long[]{}));
        var g = GrowthAnalyzer.growth(list, Metric.FOLLOWERS, Period.all(NOW));
        assertEquals(2, g.first());
        assertEquals(3, g.last());
        assertEquals(1, g.absolute());
        assertEquals(50.0, g.percent(), 1e-9);
        assertEquals(2, g.points());
    }

    @Test
    void singlePointAndNoPointsHaveNoVariation() {
        var one = List.of(complete(1, "2025-02-01T00:00:00Z", new long[]{1}, new long[]{}));
        var g = GrowthAnalyzer.growth(one, Metric.FOLLOWERS, Period.all(NOW));
        assertEquals(1, g.points());
        assertNull(g.absolute());
        assertNull(g.percent());
        var none = GrowthAnalyzer.growth(one, Metric.FOLLOWERS, Period.lastDays("x", 7, NOW));
        assertEquals(0, none.points());
        assertNull(none.first());
        assertEquals(0, GrowthAnalyzer.growth(List.of(), Metric.STARS, Period.all(NOW)).points());
    }

    @Test
    void zeroBaselineGivesNullPercentButAbsolute() {
        var list = List.of(complete(1, "2025-02-01T00:00:00Z", new long[]{}, new long[]{}),
                complete(1, "2025-02-02T00:00:00Z", new long[]{1, 2}, new long[]{}));
        var g = GrowthAnalyzer.growth(list, Metric.FOLLOWERS, Period.all(NOW));
        assertEquals(2, g.absolute());
        assertNull(g.percent());
        var same = GrowthAnalyzer.growth(list, Metric.FOLLOWING, Period.all(NOW));
        assertEquals(0, same.absolute());   // zero real, não ausência
        assertNull(same.percent());
    }

    @Test
    void periodsPresetsPreviousAndCustom() {
        var ps = GrowthAnalyzer.presets(NOW);
        assertEquals(6, ps.size());
        assertNull(ps.get(5).from());
        var p30 = ps.get(1);
        assertEquals(Instant.parse("2025-01-30T00:00:00Z"), p30.from());
        assertEquals(Instant.parse("2024-12-31T00:00:00Z"), p30.previous().from());
        assertNull(ps.get(5).previous());
        assertThrows(IllegalArgumentException.class, () -> Period.custom(NOW, NOW.minusSeconds(1)));
        assertTrue(Period.custom(null, NOW).contains(Instant.EPOCH));
    }

    @Test
    void periodFilterUsesOnlySnapshotsInsideIt() {
        var list = List.of(complete(1, "2024-12-01T00:00:00Z", new long[]{1}, new long[]{}),
                complete(1, "2025-02-10T00:00:00Z", new long[]{1, 2}, new long[]{}),
                complete(1, "2025-02-25T00:00:00Z", new long[]{1, 2, 3, 4}, new long[]{}));
        var g = GrowthAnalyzer.growth(list, Metric.FOLLOWERS, Period.lastDays("30", 30, NOW));
        assertEquals(2, g.first());
        assertEquals(4, g.last());
        assertEquals(2, GrowthAnalyzer.inPeriod(list, Period.lastDays("30", 30, NOW)).size());
    }

    @Test
    void periodComparison() {
        var list = List.of(complete(1, "2025-01-05T00:00:00Z", new long[]{1}, new long[]{}),
                complete(1, "2025-01-25T00:00:00Z", new long[]{1, 2}, new long[]{}),
                complete(1, "2025-02-05T00:00:00Z", new long[]{1, 2}, new long[]{}),
                complete(1, "2025-02-27T00:00:00Z", new long[]{1, 2, 3, 4, 5}, new long[]{}));
        var cur = Period.lastDays("30", 30, NOW);
        var cmp = GrowthAnalyzer.compare(list, cur, cur.previous()).get(0);
        assertEquals(3, cmp.current().absolute());
        assertEquals(1, cmp.previous().absolute());
        assertEquals(2, cmp.difference());
        var noPrev = GrowthAnalyzer.compare(list.subList(2, 4), cur, cur.previous()).get(0);
        assertNull(noPrev.difference());
    }

    @Test
    void starsAndForksFromRepositoriesOnlyWhenAvailable() {
        var a = complete(1, "2025-02-01T00:00:00Z", new long[]{}, new long[]{});
        var b = complete(1, "2025-02-02T00:00:00Z", new long[]{}, new long[]{});
        var g = GrowthAnalyzer.growth(List.of(a, b), Metric.STARS, Period.all(NOW));
        assertEquals(0, g.absolute());
        assertEquals(2, GrowthAnalyzer.growth(List.of(a, b), Metric.FORKS, Period.all(NOW)).points());
    }

    @Test
    void languageGrowthNeedsTwoCompleteCollections() {
        var a = withLang("2025-02-01T00:00:00Z", Map.of("Java", 100L, "C", 50L), DataStatus.COMPLETE);
        var skip = withLang("2025-02-05T00:00:00Z", Map.of(), DataStatus.PARTIAL);
        var b = withLang("2025-02-10T00:00:00Z", Map.of("Java", 150L, "Go", 10L), DataStatus.COMPLETE);
        assertTrue(GrowthAnalyzer.languages(List.of(a), Period.all(NOW)).isEmpty());
        assertTrue(GrowthAnalyzer.languages(List.of(a, skip), Period.all(NOW)).isEmpty());
        var res = GrowthAnalyzer.languages(List.of(a, skip, b), Period.all(NOW));
        assertEquals("C", res.get(0).language());
        assertEquals(-50, res.get(0).absolute());
        var go = res.stream().filter(x -> x.language().equals("Go")).findFirst().orElseThrow();
        assertNull(go.percent());
        assertEquals(10, go.absolute());
    }
}
