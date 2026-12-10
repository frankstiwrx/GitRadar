package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.*;
import static org.junit.jupiter.api.Assertions.*;

class ChangeDetectorTest {

    static Snapshot snap(String day, long[] followers, long[] following) {
        return complete(1, "2025-01-" + day + "T00:00:00Z", followers, following);
    }

    static Set<String> kinds(List<ConnectionEvent> ev) {
        return ev.stream().map(e -> e.type() + ":" + e.accountId()).collect(Collectors.toSet());
    }

    @Test
    void firstCollectionIsReferenceWithoutEvents() {
        assertTrue(ChangeDetector.detectAll(List.of(snap("01", new long[]{1, 2}, new long[]{3}))).isEmpty());
        assertTrue(ChangeDetector.detectAll(List.of()).isEmpty());
    }

    @Test
    void basicChangesAreDetectedById() {
        var ev = ChangeDetector.detectAll(List.of(
                snap("01", new long[]{1, 2}, new long[]{2, 3}),
                snap("02", new long[]{2, 4}, new long[]{3, 5})));
        assertEquals(Set.of("NEW_FOLLOWER:4", "FOLLOWER_REMOVED:1", "NEW_FOLLOWING:5", "UNFOLLOWED:2",
                "MUTUAL_BROKEN:2"), kinds(ev));
        var e = ev.stream().filter(x -> x.accountId() == 4).findFirst().orElseThrow();
        assertEquals(java.time.Instant.parse("2025-01-02T00:00:05Z"), e.detectedAt());
        assertEquals(java.time.Instant.parse("2025-01-01T00:00:05Z"), e.previousObservedAt());
    }

    @Test
    void becameMutualAndBroken() {
        var up = ChangeDetector.detectAll(List.of(snap("01", new long[]{1}, new long[]{}), snap("02", new long[]{1}, new long[]{1})));
        assertEquals(Set.of("NEW_FOLLOWING:1", "BECAME_MUTUAL:1"), kinds(up));
        var down = ChangeDetector.detectAll(List.of(snap("01", new long[]{1}, new long[]{1}), snap("02", new long[]{}, new long[]{1})));
        assertEquals(Set.of("FOLLOWER_REMOVED:1", "MUTUAL_BROKEN:1"), kinds(down));
    }

    @Test
    void usernameChangeIsNotARelationshipChange() {
        var a = snap("01", new long[]{1}, new long[]{1});
        var b0 = snap("02", new long[]{1}, new long[]{1});
        var b = new Snapshot(b0.schemaVersion(), b0.id(), 1, b0.username(), b0.startedAt(), b0.completedAt(), b0.profileStatus(),
                b0.followersCount(), b0.followingCount(), b0.publicRepos(), b0.followersStatus(),
                List.of(new AccountEntry(1, "novo-nome")), b0.followingStatus(), List.of(new AccountEntry(1, "novo-nome")),
                b0.repositoriesStatus(), b0.repositories(), b0.languagesStatus(), b0.languageBytes(), null);
        assertTrue(ChangeDetector.detectAll(List.of(a, b)).isEmpty());
    }

    @Test
    void incompleteSuspectOrFailedSnapshotsNeverProduceEvents() {
        var base = snap("01", new long[]{1, 2, 3}, new long[]{1});
        for (DataStatus bad : new DataStatus[]{DataStatus.PARTIAL, DataStatus.SUSPECT, DataStatus.FAILED}) {
            var broken = of(1, "2025-01-02T00:00:00Z", bad, accounts(1), DataStatus.COMPLETE, accounts(1));
            assertTrue(ChangeDetector.detectAll(List.of(base, broken)).isEmpty(), bad.name());
        }
        // a coleta incompleta no meio é ignorada; a comparação ocorre entre as completas
        var broken = of(1, "2025-01-02T00:00:00Z", DataStatus.PARTIAL, accounts(1), DataStatus.COMPLETE, accounts(1));
        var next = snap("03", new long[]{1, 2}, new long[]{1});
        var ev = ChangeDetector.detectAll(List.of(base, broken, next));
        assertEquals(Set.of("FOLLOWER_REMOVED:3"), kinds(ev));
        assertEquals(base.id(), ev.get(0).previousSnapshotId());
    }

    @Test
    void reprocessingGivesIdenticalEventsAndIds() {
        var list = List.of(snap("01", new long[]{1}, new long[]{}), snap("02", new long[]{1, 2}, new long[]{1}), snap("03", new long[]{2}, new long[]{1}));
        var a = ChangeDetector.detectAll(list);
        var b = ChangeDetector.detectAll(list);
        assertEquals(a, b);
        assertEquals(a.size(), a.stream().map(ConnectionEvent::id).distinct().count());
    }

    @Test
    void restoredConnectionAfterRemoval() {
        var ev = ChangeDetector.detectAll(List.of(snap("01", new long[]{1}, new long[]{}), snap("02", new long[]{}, new long[]{}),
                snap("03", new long[]{1}, new long[]{})));
        var last = ev.stream().filter(e -> e.snapshotId().startsWith(String.valueOf(java.time.Instant.parse("2025-01-03T00:00:00Z").toEpochMilli()))).toList();
        assertEquals(1, last.size());
        assertEquals(ChangeType.CONNECTION_RESTORED, last.get(0).type());
        assertEquals("seguidor", last.get(0).detail());
    }

    @Test
    void patternOnlyWithFullRecordedSequence() {
        // 1) conta passa a seguir; 2) perfil segue de volta (mútuo); 3) conta some dos seguidores, perfil continua seguindo
        var ev = ChangeDetector.detectAll(List.of(
                snap("01", new long[]{}, new long[]{}),
                snap("02", new long[]{9}, new long[]{}),
                snap("03", new long[]{9}, new long[]{9}),
                snap("04", new long[]{}, new long[]{9})));
        assertTrue(kinds(ev).contains("POSSIBLE_PATTERN:9"));
        var p = ev.stream().filter(e -> e.type() == ChangeType.POSSIBLE_PATTERN).findFirst().orElseThrow();
        assertTrue(p.detail().contains("Nenhuma intenção"));
    }

    @Test
    void noPatternWhenAnyStepIsMissingOrFollowingStopped() {
        // sem o passo "novo seguidor" registrado (já era seguidor na referência)
        var a = ChangeDetector.detectAll(List.of(snap("01", new long[]{9}, new long[]{}), snap("02", new long[]{9}, new long[]{9}),
                snap("03", new long[]{}, new long[]{9})));
        assertFalse(kinds(a).contains("POSSIBLE_PATTERN:9"));
        // seguidor e seguido na mesma coleta (sem etapas intermediárias inferidas)
        var b = ChangeDetector.detectAll(List.of(snap("01", new long[]{}, new long[]{}), snap("02", new long[]{9}, new long[]{9}),
                snap("03", new long[]{}, new long[]{9})));
        assertFalse(kinds(b).contains("POSSIBLE_PATTERN:9"));
        // perfil deixou de seguir junto com a remoção
        var c = ChangeDetector.detectAll(List.of(snap("01", new long[]{}, new long[]{}), snap("02", new long[]{9}, new long[]{}),
                snap("03", new long[]{9}, new long[]{9}), snap("04", new long[]{}, new long[]{})));
        assertFalse(kinds(c).contains("POSSIBLE_PATTERN:9"));
        // coleta intermediária incompleta: não infere o passo faltante
        var partial = of(1, "2025-01-03T00:00:00Z", DataStatus.PARTIAL, accounts(9), DataStatus.COMPLETE, accounts(9));
        var d = ChangeDetector.detectAll(List.of(snap("01", new long[]{}, new long[]{}), snap("02", new long[]{9}, new long[]{}),
                partial, snap("04", new long[]{}, new long[]{9})));
        assertFalse(kinds(d).contains("POSSIBLE_PATTERN:9"));
    }
}
