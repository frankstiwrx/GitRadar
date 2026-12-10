package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.PagedResult;
import com.frankstiwrx.gitradar.exception.NotFoundException;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.storage.JsonSnapshotRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SyncServiceTest {

    Path dir = com.frankstiwrx.gitradar.storage.TempDirs.create();

    @org.junit.jupiter.api.AfterEach
    void cleanDir() {
        com.frankstiwrx.gitradar.storage.TempDirs.cleanup(dir);
    }
    final ExecutorService pool = Executors.newCachedThreadPool();
    final StubGitHub gh = new StubGitHub();
    ProfileDataHub hub;
    LanguageCollector langs;
    JsonSnapshotRepository repo;
    SyncService sync;
    volatile Instant now = Instant.parse("2025-01-01T00:00:00Z");

    final Clock clock = new Clock() {
        public ZoneOffset getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public synchronized Instant instant() { now = now.plusSeconds(1); return now; }
    };

    static AccountRef acc(long id) { return new AccountRef(id, "u" + id, null, null, "User"); }
    static List<AccountRef> accs(int n) { return IntStream.rangeClosed(1, n).mapToObj(SyncServiceTest::acc).toList(); }
    static RepoInfo repoInfo(long id, boolean fork) {
        return new RepoInfo(id, "r" + id, "ana/r" + id, 7, "ana", null, "Java", fork, false, "public", 1, 0, 0, null, null,
                Instant.parse("2024-01-01T00:00:00Z"), null, null, "main");
    }
    static GitHubUser profile(int followers, int following) {
        return new GitHubUser(7, "ana", null, null, null, null, null, null, null, "User", null, null, followers, following, 2);
    }

    void setup(int followers, int following) {
        hub = new ProfileDataHub(gh, pool, clock);
        langs = new LanguageCollector(gh);
        repo = new JsonSnapshotRepository(dir);
        sync = new SyncService(gh, hub, langs, repo, clock);
        gh.user = (u, c) -> profile(followers, following);
        gh.followers = (u, c) -> StubGitHub.complete(accs(followers));
        gh.following = (u, c) -> StubGitHub.complete(accs(following));
        gh.repos = (u, c) -> StubGitHub.complete(List.of(repoInfo(1, false), repoInfo(2, true)));
    }

    @AfterEach
    void stop() { pool.shutdownNow(); }

    @Test
    void completeSyncStoresEverythingWithStatuses() {
        setup(3, 2);
        var out = sync.sync("ana", CancellationToken.create(), null);
        assertTrue(out.saved());
        assertTrue(out.problems().isEmpty());
        Snapshot s = repo.list(7).items().get(0);
        assertEquals(DataStatus.COMPLETE, s.followersStatus());
        assertEquals(3, s.followers().size());
        assertEquals(2, s.following().size());
        assertEquals(2, s.repositories().size());
        assertEquals(DataStatus.NOT_COLLECTED, s.languagesStatus());
        assertTrue(repo.failures(7L, "ana").items().isEmpty());
        assertTrue(s.completedAt().isAfter(s.startedAt()));
    }

    @Test
    void partialFollowersAreNotStoredButOtherSetsAre() {
        setup(3, 2);
        gh.followers = (u, c) -> StubGitHub.partial(accs(2), "limite de requisições");
        var out = sync.sync("ana", CancellationToken.create(), null);
        Snapshot s = repo.list(7).items().get(0);
        assertEquals(DataStatus.PARTIAL, s.followersStatus());
        assertTrue(s.followers().isEmpty());
        assertEquals(DataStatus.COMPLETE, s.followingStatus());
        assertFalse(s.connectionsUsable());
        assertEquals(1, out.problems().size());
        var f = repo.failures(7L, "ana").items();
        assertEquals(1, f.size());
        assertEquals("seguidores", f.get(0).stage());
    }

    @Test
    void failedDatasetIsRecordedAsFailed() {
        setup(3, 2);
        gh.following = (u, c) -> { throw new NotFoundException("x"); };
        sync.sync("ana", CancellationToken.create(), null);
        assertEquals(DataStatus.FAILED, repo.list(7).items().get(0).followingStatus());
    }

    @Test
    void countMismatchOrDuplicatesMakeCollectionSuspect() {
        setup(50, 2);
        gh.followers = (u, c) -> StubGitHub.complete(accs(30));   // o perfil diz 50
        sync.sync("ana", CancellationToken.create(), null);
        assertEquals(DataStatus.SUSPECT, repo.list(7).items().get(0).followersStatus());
        setup(5, 2);
        gh.followers = (u, c) -> new PagedResult<>(accs(5), true, 2, 1, null, null);
        sync.sync("ana", CancellationToken.create(), null);
        assertEquals(DataStatus.SUSPECT, repo.list(7).items().get(0).followersStatus());
        assertEquals(DataStatus.SUSPECT, Consistency.classify(10, 20, 0));
        assertEquals(DataStatus.COMPLETE, Consistency.classify(1000, 1008, 0));
        assertEquals(DataStatus.COMPLETE, Consistency.classify(0, null, 0));
    }

    @Test
    void profileFailureSavesNothingAndRecordsFailure() {
        setup(1, 1);
        gh.user = (u, c) -> { throw new NotFoundException("Recurso não encontrado"); };
        var out = sync.sync("ghost", CancellationToken.create(), null);
        assertFalse(out.saved());
        assertTrue(repo.profileIds().isEmpty());
        assertEquals(1, repo.failures(null, "ghost").items().size());
    }

    @Test
    void cancellationSavesNothing() {
        setup(3, 2);
        var token = CancellationToken.create();
        gh.followers = (u, c) -> { token.cancel(); throw new OperationCancelledException(); };
        var out = sync.sync("ana", token, null);
        assertTrue(out.cancelled());
        assertFalse(out.saved());
        assertTrue(repo.list(7).items().isEmpty());
        assertEquals(1, repo.failures(null, "ana").items().size());
    }

    @Test
    void secondConcurrentSyncOfSameProfileIsRejected() throws Exception {
        setup(3, 2);
        CountDownLatch inside = new CountDownLatch(1), go = new CountDownLatch(1);
        gh.user = (u, c) -> {
            inside.countDown();
            try { go.await(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            return profile(3, 2);
        };
        var first = pool.submit(() -> sync.sync("ana", CancellationToken.create(), null));
        assertTrue(inside.await(3, TimeUnit.SECONDS));
        var second = sync.sync("Ana", CancellationToken.create(), null);
        assertFalse(second.saved());
        assertTrue(second.problems().get(0).contains("andamento"));
        go.countDown();
        assertTrue(first.get(5, TimeUnit.SECONDS).saved());
        assertFalse(sync.isRunning("ana"));
    }

    @Test
    void languagesComeOnlyFromCacheAndNeverTriggerRequests() {
        setup(1, 1);
        gh.languages = (r, c) -> new LanguageBreakdown(Map.of("Java", 100L));
        sync.sync("ana", CancellationToken.create(), null);
        assertEquals(0, gh.languageCalls.get());
        langs.collect(List.of(repoInfo(1, false)), CancellationToken.create(), null);
        sync.sync("ana", CancellationToken.create(), null);
        Snapshot s = repo.list(7).items().get(1);
        assertEquals(DataStatus.COMPLETE, s.languagesStatus());
        assertEquals(100L, s.languageBytes().get("Java"));
    }

    @Test
    void afterSaveListenersReceiveSavedSnapshotsOnly() {
        setup(1, 1);
        var seen = new java.util.ArrayList<Snapshot>();
        sync.addAfterSave(seen::add);
        sync.sync("ana", CancellationToken.create(), null);
        gh.user = (u, c) -> { throw new NotFoundException("x"); };
        sync.sync("ana", CancellationToken.create(), null);
        assertEquals(1, seen.size());
    }
}
