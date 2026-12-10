package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.model.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

/** Construtores de snapshots sintéticos para testes. */
public final class TestSnapshots {

    private TestSnapshots() {
    }

    public static List<AccountEntry> accounts(long... ids) {
        return LongStream.of(ids).mapToObj(i -> new AccountEntry(i, "u" + i)).collect(Collectors.toList());
    }

    public static Snapshot of(long profileId, String start, DataStatus fs, List<AccountEntry> followers,
                              DataStatus gs, List<AccountEntry> following) {
        Instant s = Instant.parse(start);
        return new Snapshot(Snapshot.CURRENT_SCHEMA, Snapshot.idFor(s, profileId), profileId, "perfil" + profileId, s,
                s.plusSeconds(5), DataStatus.COMPLETE, followers.size(), following.size(), 3,
                fs, fs.usable() ? followers : List.of(), gs, gs.usable() ? following : List.of(),
                DataStatus.COMPLETE, List.of(new RepoMetric(1, "r1", false, false, "Java", 4, 1, s)),
                DataStatus.NOT_COLLECTED, Map.of(), null);
    }

    public static Snapshot complete(long profileId, String start, long[] followers, long[] following) {
        return of(profileId, start, DataStatus.COMPLETE, accounts(followers), DataStatus.COMPLETE, accounts(following));
    }
}
