package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.DataStatus;
import com.frankstiwrx.gitradar.model.RepoMetric;
import com.frankstiwrx.gitradar.model.Snapshot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.*;
import static org.junit.jupiter.api.Assertions.*;

class SnapshotComparatorTest {

    @Test
    void deltasAbsolutePercentAndZeroDivision() {
        var d = SnapshotComparator.delta("x", 10L, 15L);
        assertEquals(5, d.absolute());
        assertEquals(50.0, d.percent(), 1e-9);
        var zero = SnapshotComparator.delta("x", 0L, 4L);
        assertEquals(4, zero.absolute());
        assertNull(zero.percent());
        var missing = SnapshotComparator.delta("x", null, 4L);
        assertNull(missing.absolute());
        assertNull(missing.percent());
        assertEquals(-100.0, SnapshotComparator.delta("x", 5L, 0L).percent(), 1e-9);
    }

    @Test
    void idChangesAreComputedFromCompleteSetsAndOrderIsNormalized() {
        var a = complete(1, "2025-01-01T00:00:00Z", new long[]{1, 2, 3}, new long[]{1});
        var b = complete(1, "2025-02-01T00:00:00Z", new long[]{2, 3, 4, 5}, new long[]{1, 9});
        var diff = SnapshotComparator.compare(b, a);   // ordem trocada de propósito
        assertSame(a, diff.older());
        assertEquals(2, diff.followersAdded());
        assertEquals(1, diff.followersRemoved());
        assertEquals(1, diff.followingAdded());
        assertEquals(0, diff.followingRemoved());
        assertEquals(1, diff.deltas().get(0).absolute());
    }

    @Test
    void incompleteSetsYieldNullInsteadOfZero() {
        var a = of(1, "2025-01-01T00:00:00Z", DataStatus.PARTIAL, accounts(1, 2), DataStatus.COMPLETE, accounts(1));
        var b = complete(1, "2025-02-01T00:00:00Z", new long[]{1}, new long[]{1});
        var diff = SnapshotComparator.compare(a, b);
        assertNull(diff.followersAdded());
        assertNull(diff.followersRemoved());
        assertEquals(0, diff.followingAdded());
    }

    @Test
    void repositoryChanges() {
        var a = complete(1, "2025-01-01T00:00:00Z", new long[]{}, new long[]{});
        var s = Instant.parse("2025-02-01T00:00:00Z");
        var b = new Snapshot(1, Snapshot.idFor(s, 1), 1, "x", s, s.plusSeconds(1), DataStatus.COMPLETE, 0, 0, 2,
                DataStatus.COMPLETE, List.of(), DataStatus.COMPLETE, List.of(), DataStatus.COMPLETE,
                List.of(new RepoMetric(1, "r1", false, false, "Java", 9, 1, s), new RepoMetric(2, "novo", false, false, null, 0, 0, s)),
                DataStatus.NOT_COLLECTED, Map.of(), null);
        var diff = SnapshotComparator.compare(a, b);
        assertEquals(List.of("novo"), diff.reposAdded());
        assertTrue(diff.reposRemoved().isEmpty());
        assertEquals(1, diff.reposChanged().size());
        assertEquals(4, diff.reposChanged().get(0).starsBefore());
        assertEquals(9, diff.reposChanged().get(0).starsAfter());
    }

    @Test
    void differentProfilesCannotBeCompared() {
        var a = complete(1, "2025-01-01T00:00:00Z", new long[]{}, new long[]{});
        var b = complete(2, "2025-01-01T00:00:00Z", new long[]{}, new long[]{});
        assertThrows(IllegalArgumentException.class, () -> SnapshotComparator.compare(a, b));
    }

    @Test
    void historyPeriodSeriesAndLastComplete() {
        var s1 = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        var s2 = of(1, "2025-02-01T00:00:00Z", DataStatus.PARTIAL, accounts(1), DataStatus.COMPLETE, accounts());
        var s3 = complete(1, "2025-03-01T00:00:00Z", new long[]{1, 2}, new long[]{});
        var all = List.of(s1, s2, s3);
        assertEquals(List.of(s2), History.between(all, Instant.parse("2025-01-15T00:00:00Z"), Instant.parse("2025-02-15T00:00:00Z")));
        assertEquals(3, History.between(all, null, null).size());
        assertEquals(s3, History.lastCompleteConnections(all).orElseThrow());
        assertEquals(s1, History.lastCompleteConnections(List.of(s1, s2)).orElseThrow());
        assertTrue(History.lastCompleteConnections(List.of(s2)).isEmpty());
        assertEquals(3, History.series(all, s -> s.followersCount() == null ? null : s.followersCount().longValue()).size());
        assertEquals(3, History.series(all, Snapshot::starsTotal).size());
        assertTrue(History.series(List.of(s1), s -> null).isEmpty());
    }
}
