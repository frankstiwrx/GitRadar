package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.model.AccountRef;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ProfileDataHubTest {

    final ExecutorService pool = Executors.newCachedThreadPool();
    final StubGitHub gh = new StubGitHub();
    final ProfileDataHub hub = new ProfileDataHub(gh, pool, Clock.systemUTC());

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    static AccountRef acc(long id) {
        return new AccountRef(id, "u" + id, null, null, "User");
    }

    @Test
    void concurrentAndRepeatedRequestsShareOneQuery() throws Exception {
        CountDownLatch gate = new CountDownLatch(1);
        gh.followers = (u, c) -> {
            try { gate.await(3, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            return StubGitHub.complete(List.of(acc(1)));
        };
        var a = hub.followers("Ana", false);
        var b = hub.followers("ana", false);   // outra tela, mesma consulta em andamento
        assertSame(a, b);
        assertTrue(hub.inFlight("followers", "ana"));
        gate.countDown();
        a.get(3, TimeUnit.SECONDS);
        assertSame(a, hub.followers("ana", false));
        assertEquals(1, gh.followerCalls.get());
        assertTrue(hub.<AccountRef>cached("followers", "ana").isPresent());
    }

    @Test
    void refreshRefetchesAfterCompletion() throws Exception {
        hub.following("ana", false).get(3, TimeUnit.SECONDS);
        hub.following("ana", true).get(3, TimeUnit.SECONDS);
        assertEquals(2, gh.followingCalls.get());
    }

    @Test
    void failuresAreNotCached() throws Exception {
        gh.followers = (u, c) -> { throw new RuntimeException("falha"); };
        assertThrows(Exception.class, () -> hub.followers("ana", false).get(3, TimeUnit.SECONDS));
        Thread.sleep(50);
        assertTrue(hub.<AccountRef>cached("followers", "ana").isEmpty());
        gh.followers = (u, c) -> StubGitHub.complete(List.of(acc(1)));
        assertTrue(hub.followers("ana", false).get(3, TimeUnit.SECONDS).complete());
        assertEquals(2, gh.followerCalls.get());
    }

    @Test
    void partialResultsAreKeptButMarkedIncomplete() throws Exception {
        gh.followers = (u, c) -> StubGitHub.partial(List.of(acc(1)), "limite");
        var ds = hub.followers("ana", false).get(3, TimeUnit.SECONDS);
        assertFalse(ds.complete());
        assertFalse(hub.<AccountRef>cached("followers", "ana").orElseThrow().complete());
    }

    @Test
    void profilesAreIsolated() throws Exception {
        gh.followers = (u, c) -> StubGitHub.complete(List.of(acc(u.equals("ana") ? 1 : 2)));
        assertEquals(1, hub.followers("ana", false).get(3, TimeUnit.SECONDS).result().items().get(0).id());
        assertEquals(2, hub.followers("bob", false).get(3, TimeUnit.SECONDS).result().items().get(0).id());
    }
}
