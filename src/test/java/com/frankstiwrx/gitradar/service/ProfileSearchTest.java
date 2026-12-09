package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.PagedResult;
import com.frankstiwrx.gitradar.api.RateLimitTracker;
import com.frankstiwrx.gitradar.exception.*;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.service.ProfileState.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

class ProfileSearchTest {

    /** GitHubService falso: só getUser é usado. */
    static class FakeService implements GitHubService {
        BiFunction<String, CancellationToken, GitHubUser> onUser;

        public GitHubUser getUser(String u, CancellationToken c) { return onUser.apply(u, c); }
        public PagedResult<RepoInfo> listRepositories(String u, CancellationToken c) { throw new UnsupportedOperationException(); }
        public PagedResult<AccountRef> listFollowers(String u, CancellationToken c) { throw new UnsupportedOperationException(); }
        public PagedResult<AccountRef> listFollowing(String u, CancellationToken c) { throw new UnsupportedOperationException(); }
        public RepoInfo getRepository(String o, String r, CancellationToken c) { throw new UnsupportedOperationException(); }
        public LanguageBreakdown getLanguages(String o, String r, CancellationToken c) { throw new UnsupportedOperationException(); }
        public PagedResult<PublicEvent> listPublicEvents(String u, CancellationToken c) { throw new UnsupportedOperationException(); }
        public RateLimitTracker rateLimits() { return new RateLimitTracker(); }
    }

    static GitHubUser user(String login) {
        return new GitHubUser(login.hashCode(), login, null, null, null, null, null, null, null, "User", null, null, 0, null, 3);
    }

    final ExecutorService pool = Executors.newCachedThreadPool();
    final BlockingQueue<ProfileState> received = new LinkedBlockingQueue<>();
    final FakeService service = new FakeService();
    final ProfileSearch search = new ProfileSearch(service, pool, Runnable::run, Clock.systemUTC());

    @AfterEach
    void stop() {
        pool.shutdownNow();
    }

    ProfileState next() throws Exception {
        ProfileState s = received.poll(3, TimeUnit.SECONDS);
        assertNotNull(s, "nenhum estado recebido");
        return s;
    }

    @Test
    void successDeliversLoadingThenLoaded() throws Exception {
        service.onUser = (u, c) -> user(u);
        search.search("  ana ", received::add);
        assertEquals(new Loading("ana"), next());
        ProfileState s = next();
        assertInstanceOf(Loaded.class, s);
        assertEquals("ana", ((Loaded) s).user().login());
        assertNotNull(((Loaded) s).syncedAt());
    }

    @Test
    void emptyInputFailsWithoutCallingService() throws Exception {
        service.onUser = (u, c) -> { throw new AssertionError("não deveria consultar"); };
        search.search("   ", received::add);
        Failed f = (Failed) next();
        assertEquals(FailureKind.INVALID_INPUT, f.kind());
    }

    @Test
    void delayedOldResponseNeverOverwritesNewerSearch() throws Exception {
        CountDownLatch releaseA = new CountDownLatch(1);
        CountDownLatch aFinished = new CountDownLatch(1);
        service.onUser = (u, c) -> {
            if (u.equals("a")) {
                try {
                    releaseA.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                } finally {
                    aFinished.countDown();
                }
            }
            return user(u);
        };
        search.search("a", received::add);
        assertEquals(new Loading("a"), next());
        search.search("b", received::add);
        assertEquals(new Loading("b"), next());
        assertEquals("b", ((Loaded) next()).user().login());
        releaseA.countDown();
        assertTrue(aFinished.await(3, TimeUnit.SECONDS));
        Thread.sleep(150);
        assertTrue(received.isEmpty(), "resposta antiga vazou: " + received);
    }

    @Test
    void newSearchCancelsPreviousToken() throws Exception {
        CompletableFuture<CancellationToken> first = new CompletableFuture<>();
        service.onUser = (u, c) -> {
            if (u.equals("a")) {
                first.complete(c);
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ignored) {
                }
            }
            return user(u);
        };
        search.search("a", received::add);
        CancellationToken token = first.get(3, TimeUnit.SECONDS);
        assertFalse(token.isCancelled());
        search.search("b", received::add);
        assertTrue(token.isCancelled());
    }

    @Test
    void cancelDiscardsPendingResult() throws Exception {
        CountDownLatch inside = new CountDownLatch(1);
        CountDownLatch go = new CountDownLatch(1);
        service.onUser = (u, c) -> {
            inside.countDown();
            try {
                go.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            return user(u);
        };
        search.search("a", received::add);
        assertEquals(new Loading("a"), next());
        assertTrue(inside.await(3, TimeUnit.SECONDS));
        search.cancel();
        go.countDown();
        Thread.sleep(200);
        assertTrue(received.isEmpty());
    }

    @Test
    void mapsFailuresToKinds() throws Exception {
        List<RuntimeException> errors = List.of(new NotFoundException("x"), new AuthenticationException("x"),
                new NetworkException("x", 0, true, null), new InvalidResponseException("x"),
                new RateLimitException("x", 403, null, false), new IllegalArgumentException("x"), new IllegalStateException("x"));
        List<FailureKind> expected = List.of(FailureKind.NOT_FOUND, FailureKind.AUTHENTICATION, FailureKind.NETWORK,
                FailureKind.INVALID_RESPONSE, FailureKind.RATE_LIMIT, FailureKind.INVALID_INPUT, FailureKind.OTHER);
        for (int i = 0; i < errors.size(); i++) {
            RuntimeException err = errors.get(i);
            service.onUser = (u, c) -> { throw err; };
            search.search("ana", received::add);
            next(); // Loading
            assertEquals(expected.get(i), ((Failed) next()).kind(), err.getClass().getSimpleName());
        }
    }

    @Test
    void failureMessageNeverContainsCredentials() throws Exception {
        service.onUser = (u, c) -> { throw new AuthenticationException("Token do GitHub inválido ou expirado."); };
        search.search("ana", received::add);
        next();
        assertFalse(((Failed) next()).message().contains("ghp_"));
    }
}
