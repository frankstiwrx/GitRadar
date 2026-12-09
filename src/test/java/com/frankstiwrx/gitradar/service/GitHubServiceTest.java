package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.*;
import com.frankstiwrx.gitradar.api.FakeGitHub.Res;
import com.frankstiwrx.gitradar.exception.*;
import com.frankstiwrx.gitradar.model.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/** Fixtures sintéticas (nenhum dado de perfis reais). */
class GitHubServiceTest {

    FakeGitHub server;
    GitHubServiceImpl service;

    @BeforeEach
    void start() throws Exception {
        server = new FakeGitHub();
        service = new GitHubServiceImpl(new GitHubHttpClient(server.base(), null, Duration.ofSeconds(5),
                new RetryPolicy(2, Duration.ofMillis(1), Duration.ofSeconds(5)), (d, t) -> { }, new RateLimitTracker()));
    }

    @AfterEach
    void stop() {
        server.close();
    }

    static String account(long id, String login) {
        return "{\"id\":" + id + ",\"login\":\"" + login + "\",\"avatar_url\":\"http://a/" + id
                + "\",\"html_url\":\"http://h/" + login + "\",\"type\":\"User\",\"extra\":1}";
    }

    String page(long from, long to) {
        return "[" + IntStream.rangeClosed((int) from, (int) to).mapToObj(i -> account(i, "u" + i))
                .collect(Collectors.joining(",")) + "]";
    }

    String link(int next) {
        return "<" + server.base() + "/users/ana/followers?per_page=100&page=" + next + ">; rel=\"next\"";
    }

    String pageParam(FakeGitHub.Req r) {
        String q = r.query() == null ? "" : r.query();
        var m = java.util.regex.Pattern.compile("(?:^|&)page=([0-9]+)").matcher(q);
        return m.find() ? m.group(1) : "1";
    }

    @Test
    void parsesUserKeepingMissingCountersNullAndZeroDistinct() {
        server.handler(r -> Res.ok("""
                {"id":42,"login":"ana","name":null,"avatar_url":"http://a","html_url":"http://h",
                 "created_at":"2020-01-02T03:04:05Z","followers":0,"campo_novo":true}"""));
        GitHubUser u = service.getUser("ana", CancellationToken.create());
        assertEquals(42, u.id());
        assertNull(u.name());
        assertEquals(0, u.followers());          // zero é um valor
        assertNull(u.following());               // ausente não é zero
        assertEquals(2020, u.createdAt().atZone(java.time.ZoneOffset.UTC).getYear());
    }

    @Test
    void userWithoutIdOrLoginIsInvalid() {
        server.handler(r -> Res.ok("{\"login\":\"ana\"}"));
        assertThrows(InvalidResponseException.class, () -> service.getUser("ana", CancellationToken.create()));
        server.handler(r -> Res.ok("{\"id\":1}"));
        assertThrows(InvalidResponseException.class, () -> service.getUser("ana", CancellationToken.create()));
    }

    @Test
    void corruptedJsonIsInvalidResponse() {
        server.handler(r -> Res.ok("{\"id\":1,"));
        assertThrows(InvalidResponseException.class, () -> service.getUser("ana", CancellationToken.create()));
        server.handler(r -> Res.ok("<html>erro</html>"));
        assertThrows(InvalidResponseException.class, () -> service.listFollowers("ana", CancellationToken.create()));
    }

    @Test
    void invalidUsernameNeverReachesNetwork() {
        for (String bad : new String[]{"", "a/b", "../x", "a b", "-ana", "a".repeat(40), null}) {
            assertThrows(IllegalArgumentException.class, () -> service.getUser(bad, CancellationToken.create()), String.valueOf(bad));
        }
        assertTrue(server.requests.isEmpty());
    }

    @Test
    void followsAllPages() {
        server.handler(r -> switch (pageParam(r)) {
            case "1" -> Res.ok(page(1, 3)).with("Link", link(2));
            case "2" -> Res.ok(page(4, 6)).with("Link", link(3));
            default -> Res.ok(page(7, 8));
        });
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertTrue(res.complete());
        assertEquals(3, res.pagesFetched());
        assertEquals(8, res.items().size());
        assertEquals("u8", res.items().get(7).login());
        assertEquals(8, res.requireComplete().size());
        assertTrue(server.requests.get(0).query().contains("per_page=100"));
    }

    @Test
    void dropsDuplicatesByStableId() {
        server.handler(r -> switch (pageParam(r)) {
            case "1" -> Res.ok(page(1, 3)).with("Link", link(2));
            default -> Res.ok("[" + account(3, "renomeado") + "," + account(4, "u4") + "]");
        });
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertTrue(res.complete());
        assertEquals(4, res.items().size());
        assertEquals(1, res.duplicatesDropped());
        assertEquals("u3", res.items().get(2).login());
    }

    @Test
    void emptyListIsCompleteNotFailure() {
        server.handler(r -> Res.ok("[]"));
        PagedResult<AccountRef> res = service.listFollowing("ana", CancellationToken.create());
        assertTrue(res.complete());
        assertTrue(res.items().isEmpty());
    }

    @Test
    void failureOnLaterPageYieldsExplicitPartialResult() {
        server.handler(r -> pageParam(r).equals("1") ? Res.ok(page(1, 2)).with("Link", link(2)) : Res.status(500, ""));
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertFalse(res.complete());
        assertEquals(2, res.items().size());
        assertNotNull(res.incompleteReason());
        assertInstanceOf(NetworkException.class, res.failure());
        assertThrows(IncompleteResultException.class, res::requireComplete);
    }

    @Test
    void failureOnFirstPageThrows() {
        server.handler(r -> Res.status(404, "{\"message\":\"Not Found\"}"));
        assertThrows(NotFoundException.class, () -> service.listFollowers("ana", CancellationToken.create()));
    }

    @Test
    void rateLimitMidPaginationIsPartial() {
        server.handler(r -> pageParam(r).equals("1") ? Res.ok(page(1, 2)).with("Link", link(2))
                : Res.status(403, "{}").with("x-ratelimit-limit", "60").with("x-ratelimit-remaining", "0")
                .with("x-ratelimit-reset", String.valueOf(java.time.Instant.now().plusSeconds(3000).getEpochSecond())));
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertFalse(res.complete());
        assertInstanceOf(RateLimitException.class, res.failure());
    }

    @Test
    void invalidItemOnLaterPageMakesResultPartial() {
        server.handler(r -> pageParam(r).equals("1") ? Res.ok(page(1, 2)).with("Link", link(2))
                : Res.ok("[{\"login\":\"sem-id\"}]"));
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertFalse(res.complete());
        assertEquals(2, res.items().size());
        assertInstanceOf(InvalidResponseException.class, res.failure());
    }

    @Test
    void nextLinkToForeignHostIsNotFollowed() {
        server.handler(r -> Res.ok(page(1, 2)).with("Link", "<http://localhost:9/x?page=2>; rel=\"next\""));
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertFalse(res.complete());
        assertInstanceOf(UntrustedDestinationException.class, res.failure());
    }

    @Test
    void repeatedPageLinkStopsAsPartial() {
        server.handler(r -> Res.ok(page(1, 2)).with("Link", link(1).replace("page=1", "page=1")));
        // O link aponta para uma URL diferente da primeira (que não tem page=); a segunda aponta para si mesma.
        PagedResult<AccountRef> res = service.listFollowers("ana", CancellationToken.create());
        assertFalse(res.complete());
        assertTrue(res.incompleteReason().contains("repetiu"));
    }

    @Test
    void cancellationBetweenPagesThrows() {
        var token = CancellationToken.create();
        server.handler(r -> {
            token.cancel();
            return Res.ok(page(1, 2)).with("Link", link(2));
        });
        assertThrows(OperationCancelledException.class, () -> service.listFollowers("ana", token));
    }

    @Test
    void parsesRepositoriesWithLicenseAndOptionalFields() {
        server.handler(r -> Res.ok("""
                [{"id":1,"name":"r1","full_name":"ana/r1","owner":{"id":42,"login":"ana"},"description":null,
                  "language":"Java","fork":false,"archived":true,"visibility":"public","stargazers_count":5,
                  "forks_count":0,"open_issues_count":2,"created_at":"2021-01-01T00:00:00Z",
                  "pushed_at":"2022-01-01T00:00:00Z","license":{"key":"mit","name":"MIT License","spdx_id":"MIT"},
                  "html_url":"http://h/r1"},
                 {"id":2,"name":"r2","owner":{"id":42,"login":"ana"},"fork":true}]"""));
        var repos = service.listRepositories("ana", CancellationToken.create()).requireComplete();
        assertEquals(2, repos.size());
        RepoInfo a = repos.get(0);
        assertTrue(a.archived());
        assertEquals("MIT", a.license());
        assertEquals(0, a.forks());
        assertNull(a.updatedAt());
        RepoInfo b = repos.get(1);
        assertTrue(b.fork());
        assertNull(b.stars());                   // ausente ≠ 0
        assertEquals("ana/r2", b.fullName());
        assertTrue(server.requests.get(0).query().contains("type=owner"));
    }

    @Test
    void parsesLanguagesAndRejectsGarbage() {
        server.handler(r -> Res.ok("{\"Java\":1200,\"CSS\":300}"));
        LanguageBreakdown lb = service.getLanguages("ana", "r1", CancellationToken.create());
        assertEquals(1500, lb.totalBytes());
        server.handler(r -> Res.ok("{\"Java\":\"muito\"}"));
        assertThrows(InvalidResponseException.class, () -> service.getLanguages("ana", "r1", CancellationToken.create()));
        server.handler(r -> Res.ok("{}"));
        assertEquals(0, service.getLanguages("ana", "r1", CancellationToken.create()).totalBytes());
    }

    @Test
    void parsesPublicEvents() {
        server.handler(r -> Res.ok("""
                [{"id":"100","type":"PushEvent","actor":{"id":42,"login":"ana"},
                  "repo":{"id":9,"name":"ana/r1"},"created_at":"2024-05-01T10:00:00Z","public":true},
                 {"id":"101","type":"WatchEvent","actor":{"id":42,"login":"ana"},"created_at":"2024-05-01T11:00:00Z"}]"""));
        var events = service.listPublicEvents("ana", CancellationToken.create()).requireComplete();
        assertEquals("PushEvent", events.get(0).type());
        assertEquals("ana/r1", events.get(0).repoName());
        assertNull(events.get(1).repoName());
    }

    @Test
    void getRepositoryUsesOwnerAndRepoPath() {
        server.handler(r -> Res.ok("{\"id\":1,\"name\":\"r1\",\"owner\":{\"id\":42,\"login\":\"ana\"}}"));
        RepoInfo r = service.getRepository("ana", "r1", CancellationToken.create());
        assertEquals("ana/r1", r.fullName());
        assertEquals("/repos/ana/r1", server.requests.get(0).path());
    }

    @Test
    void onlyGetRequestsAreIssued() {
        // O cliente só expõe GET; este teste documenta o contrato verificando o método via API pública.
        assertTrue(java.util.Arrays.stream(GitHubHttpClient.class.getDeclaredMethods())
                .filter(m -> java.lang.reflect.Modifier.isPublic(m.getModifiers()))
                .noneMatch(m -> m.getName().matches("post|put|patch|delete")));
    }
}
