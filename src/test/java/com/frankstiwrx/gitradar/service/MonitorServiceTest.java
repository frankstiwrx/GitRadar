package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.storage.JsonSnapshotRepository;
import com.frankstiwrx.gitradar.storage.MonitorSettingsStore;
import com.frankstiwrx.gitradar.storage.TempDirs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class MonitorServiceTest {

    final Path dir = TempDirs.create();
    final ExecutorService pool = Executors.newCachedThreadPool();
    final StubGitHub gh = new StubGitHub() {
        int stars = 1;
        @Override public RepoInfo getRepository(String o, String r, CancellationToken c) {
            return new RepoInfo(5, r, o + "/" + r, 1, o, null, "Java", false, false, "public", stars++, 0, 0, null, null, Instant.now(), null, null, "main");
        }
    };
    MonitorService service;

    @AfterEach
    void stop() { if (service != null) service.shutdown(); pool.shutdownNow(); TempDirs.cleanup(dir); }

    MonitorService create() {
        var hub = new ProfileDataHub(gh, pool, Clock.systemUTC());
        var snaps = new JsonSnapshotRepository(dir.resolve("history"));
        var sync = new SyncService(gh, hub, new LanguageCollector(gh), snaps, Clock.systemUTC());
        gh.user = (u, c) -> new GitHubUser(7, u, null, null, null, null, null, null, null, "User", null, null, 0, 0, 0);
        service = new MonitorService(new MonitorSettingsStore(dir.resolve("monitor.json")), sync, gh,
                new NotificationCenter(Clock.systemUTC()), Clock.systemUTC(), Duration.ofHours(1));
        return service;
    }

    @Test
    void settingsPersistAcrossRestartAndAreValidated() {
        var s = create();
        s.addProfile("ana");
        s.addRepo("org/repo");
        s.favoriteRepo("org/repo", true);
        s.setInterval(30);
        s.resume();
        assertThrows(IllegalArgumentException.class, () -> s.addProfile("a/b"));
        assertThrows(IllegalArgumentException.class, () -> s.addRepo("semdono"));
        assertThrows(IllegalArgumentException.class, () -> s.setInterval(5));
        var again = create().settings();
        assertEquals(30, again.intervalMinutes());
        assertFalse(again.paused());
        assertTrue(again.repos().get(0).favorite());
        assertEquals("ana", again.profiles().get(0).login());
    }

    @Test
    void startsPausedByDefaultAndPauseResumeWork() {
        var s = create();
        assertTrue(s.settings().paused());
        s.start();
        assertEquals(MonitorScheduler.State.PAUSED, s.scheduler().state());
        s.resume();
        assertEquals(MonitorScheduler.State.IDLE, s.scheduler().state());
        s.pause();
        assertEquals(MonitorScheduler.State.PAUSED, s.scheduler().state());
        s.shutdown();
        assertEquals(MonitorScheduler.State.STOPPED, s.scheduler().state());
    }

    @Test
    void manualSyncSavesSnapshotAndChecksWatchedReposNotifyingChanges() {
        var s = create();
        s.addRepo("org/repo");
        assertTrue(s.syncNow("ana", CancellationToken.create()).saved());
        assertTrue(s.notifications().all().isEmpty());          // primeira observação é só referência
        s.syncNow("ana", CancellationToken.create());
        assertTrue(s.notifications().all().stream().anyMatch(n -> n.message().contains("org/repo: estrelas 1 → 2")));
    }

    @Test
    void corruptSettingsFileWarnsAndFallsBackToDefaults() throws Exception {
        java.nio.file.Files.writeString(dir.resolve("monitor.json"), "lixo");
        var s = create();
        assertEquals(MonitorSettings.defaults(), s.settings());
        assertFalse(s.notifications().all().isEmpty());
        assertEquals("lixo", java.nio.file.Files.readString(dir.resolve("monitor.json")));   // não sobrescrito sem ação do usuário
    }
}
