package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.RateLimit;
import com.frankstiwrx.gitradar.model.DataStatus;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.storage.MonitorSettingsStore;
import com.frankstiwrx.gitradar.storage.TempDirs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.complete;
import static org.junit.jupiter.api.Assertions.*;

class MonitorSchedulerTest {

    static class MutableClock extends Clock {
        volatile Instant now = Instant.parse("2025-01-01T00:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId z) { return this; }
        public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    final MutableClock clock = new MutableClock();
    final NotificationCenter notes = new NotificationCenter(clock);
    final AtomicInteger calls = new AtomicInteger();
    final List<String> synced = Collections.synchronizedList(new ArrayList<>());
    volatile MonitorSettings settings = MonitorSettings.defaults().addProfile("ana").withPaused(false).withInterval(60);
    volatile Optional<RateLimit> limit = Optional.empty();
    volatile SyncService.Outcome result;
    MonitorScheduler sched;
    Path dir = TempDirs.create();

    MonitorSchedulerTest() {
        Snapshot s = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        result = new SyncService.Outcome(s, false, List.of());
        sched = new MonitorScheduler(() -> settings, (l, t) -> { calls.incrementAndGet(); synced.add(l); return result; },
                () -> limit, notes, clock, Duration.ofHours(1));
    }

    @AfterEach
    void cleanup() { sched.stop(); TempDirs.cleanup(dir); }

    void startManual() throws Exception {
        var f = MonitorScheduler.class.getDeclaredField("started");
        f.setAccessible(true);
        f.set(sched, true);   // sem thread: testes chamam tick() diretamente
    }

    @Test
    void firstRunAfterOneMinuteThenEveryInterval() throws Exception {
        startManual();
        sched.tick();
        assertEquals(0, calls.get());
        clock.advance(Duration.ofMinutes(2));
        sched.tick();
        assertEquals(1, calls.get());
        sched.tick();                       // sem sobreposição / sem repetir antes do intervalo
        assertEquals(1, calls.get());
        clock.advance(Duration.ofMinutes(59));
        sched.tick();
        assertEquals(1, calls.get());
        clock.advance(Duration.ofMinutes(2));
        sched.tick();
        assertEquals(2, calls.get());
        var st = sched.statuses().get(0);
        assertNotNull(st.lastSync());
        assertEquals(st.lastSync().plus(Duration.ofMinutes(60)), st.nextSync());
        assertEquals(st.nextSync(), sched.nextSync());
    }

    @Test
    void pausedOrStoppedNeverSyncs() throws Exception {
        settings = settings.withPaused(true);
        startManual();
        clock.advance(Duration.ofHours(5));
        sched.tick();
        assertEquals(0, calls.get());
        assertEquals(MonitorScheduler.State.PAUSED, sched.state());
        assertNull(sched.nextSync());
        settings = settings.withPaused(false);
        sched.stop();
        sched.tick();
        assertEquals(0, calls.get());
        assertEquals(MonitorScheduler.State.STOPPED, sched.state());
    }

    @Test
    void lowRateLimitPostponesUntilResetWithoutCalling() throws Exception {
        startManual();
        sched.tick();
        clock.advance(Duration.ofMinutes(2));
        Instant reset = clock.now.plus(Duration.ofMinutes(30));
        limit = Optional.of(new RateLimit(60, 10, 50, reset, "core"));   // sobra 10 < reserva
        sched.tick();
        assertEquals(0, calls.get());
        assertEquals(MonitorScheduler.State.WAITING_LIMIT, sched.state());
        assertEquals(reset.plusSeconds(5), sched.waitingUntil());
        assertEquals(reset.plusSeconds(5), sched.statuses().get(0).nextSync());
        assertTrue(notes.all().get(0).message().contains("adiado"));
        clock.advance(Duration.ofMinutes(31));   // janela renovada
        sched.tick();
        assertEquals(1, calls.get());
    }

    @Test
    void budgetNeverExceedsHalfOfTheLimit() throws Exception {
        startManual();
        sched.tick();
        clock.advance(Duration.ofMinutes(2));
        limit = Optional.of(new RateLimit(5000, 30, 4970, clock.now.plusSeconds(600), "core"));   // 30-15 = 15 >= 4
        sched.tick();
        assertEquals(1, calls.get());
    }

    @Test
    void failuresBackOffAndThenPauseWithoutInfiniteRetries() throws Exception {
        startManual();
        result = new SyncService.Outcome(null, false, List.of("falha"));
        var paused = new AtomicInteger();
        sched.setOnPauseRequest(() -> { paused.incrementAndGet(); settings = settings.withPaused(true); });
        sched.tick();
        clock.advance(Duration.ofMinutes(2));
        sched.tick();
        assertEquals(1, sched.statuses().get(0).failures());
        clock.advance(Duration.ofMinutes(3));
        sched.tick();
        assertEquals(2, calls.get());
        clock.advance(Duration.ofMinutes(5));
        sched.tick();
        assertEquals(3, calls.get());
        assertEquals(1, paused.get());
        clock.advance(Duration.ofHours(10));
        sched.tick();
        assertEquals(3, calls.get());    // pausado: nenhuma tentativa extra
        assertTrue(notes.all().stream().anyMatch(n -> n.level() == NotificationCenter.Level.ERROR));
    }

    @Test
    void successAfterFailureResetsCounter() throws Exception {
        startManual();
        var ok = result;
        result = new SyncService.Outcome(null, false, List.of("falha"));
        sched.tick();
        clock.advance(Duration.ofMinutes(2));
        sched.tick();
        assertEquals(1, sched.statuses().get(0).failures());
        result = ok;
        clock.advance(Duration.ofMinutes(5));
        sched.tick();
        assertEquals(0, sched.statuses().get(0).failures());
    }

    @Test
    void exceptionInRunnerIsContained() throws Exception {
        var s = new MonitorScheduler(() -> settings, (l, t) -> { throw new IllegalStateException("boom"); }, () -> limit, notes, clock, Duration.ofHours(1));
        var f = MonitorScheduler.class.getDeclaredField("started");
        f.setAccessible(true);
        f.set(s, true);
        s.tick();
        clock.advance(Duration.ofMinutes(2));
        assertDoesNotThrow(s::tick);
        assertEquals(1, s.statuses().get(0).failures());
    }

    @Test
    void noOverlapWhileRunningAndCancelOnStop() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        var tokenRef = new AtomicReference<CancellationToken>();
        var s = new MonitorScheduler(() -> settings, (l, t) -> {
            tokenRef.set(t);
            inside.countDown();
            try { Thread.sleep(2000); } catch (InterruptedException ignored) { }
            return new SyncService.Outcome(null, t.isCancelled(), List.of());
        }, () -> limit, notes, clock, Duration.ofHours(1));
        var f = MonitorScheduler.class.getDeclaredField("started");
        f.setAccessible(true);
        f.set(s, true);
        s.tick();
        clock.advance(Duration.ofMinutes(2));
        ExecutorService ex = Executors.newSingleThreadExecutor();
        var fut = ex.submit(s::tick);
        assertTrue(inside.await(3, TimeUnit.SECONDS));
        assertEquals(MonitorScheduler.State.RUNNING, s.state());
        assertEquals("ana", s.currentLogin());
        s.tick();                                   // segunda chamada concorrente: ignorada
        s.cancelCurrent();
        assertTrue(tokenRef.get().isCancelled());
        fut.get(5, TimeUnit.SECONDS);
        ex.shutdownNow();
        assertEquals(MonitorScheduler.State.IDLE, s.state());
    }

    @Test
    void realThreadStartAndStopTerminatesExecutor() {
        var s = new MonitorScheduler(() -> settings, (l, t) -> result, () -> limit, notes, clock, Duration.ofMillis(20));
        s.start();
        s.start();     // idempotente
        assertTrue(s.isStarted());
        s.stop();
        assertFalse(s.isStarted());
        assertTrue(Thread.getAllStackTraces().keySet().stream().noneMatch(t -> t.getName().equals("gitradar-monitor") && t.isAlive()));
    }

    @Test
    void primaryProfileWinsTies() throws Exception {
        settings = MonitorSettings.defaults().addProfile("ana").addProfile("bob").setPrimary("bob").withPaused(false);
        startManual();
        sched.tick();
        clock.advance(Duration.ofMinutes(2));
        sched.tick();
        assertEquals(List.of("bob"), synced);
    }

    @Test
    void settingsStoreValidatesAndPreservesCorruptFile() throws Exception {
        Path f = dir.resolve("monitor.json");
        var store = new MonitorSettingsStore(f);
        assertNull(store.load().problem());
        var s = MonitorSettings.defaults().addProfile("ana").addRepo("a/b").setFavoriteRepo("a/b", true).withInterval(30);
        store.save(s);
        assertEquals(s, new MonitorSettingsStore(f).load().settings());
        Files.writeString(f, "{ruim");
        var l = store.load();
        assertNotNull(l.problem());
        assertEquals(MonitorSettings.defaults(), l.settings());
        store.save(s);   // regrava, mas preserva o inválido
        try (var st = Files.list(dir)) {
            assertTrue(st.anyMatch(p -> p.getFileName().toString().startsWith("monitor.json.corrupt-")));
        }
        assertThrows(RuntimeException.class, () -> store.save(new MonitorSettings(1, List.of(), List.of(), 1, false)));
        assertEquals(15, MonitorSettings.clampInterval(1));
        assertFalse(MonitorSettings.validLogin("a/b"));
        assertTrue(MonitorSettings.validRepo("a/b.c"));
    }

    @Test
    void settingsMutations() {
        var s = MonitorSettings.defaults().addProfile("ana").addProfile("ANA").addProfile("bob");
        assertEquals(2, s.profiles().size());
        assertTrue(s.profiles().get(0).primary());
        var removed = s.removeProfile("ana");
        assertTrue(removed.profiles().get(0).primary());   // principal reatribuído
        assertTrue(removed.removeProfile("bob").profiles().isEmpty());
        assertTrue(s.setFavoriteProfile("bob", true).profiles().get(1).favorite());
    }

    static class AtomicReference<T> extends java.util.concurrent.atomic.AtomicReference<T> { }
}
