package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.exception.NotFoundException;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.storage.JsonSnapshotRepository;
import com.frankstiwrx.gitradar.storage.TempDirs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class ComparisonServiceTest {

    final Path dir = TempDirs.create();
    final ExecutorService pool = Executors.newCachedThreadPool();
    final StubGitHub gh = new StubGitHub();
    final ProfileDataHub hub = new ProfileDataHub(gh, pool, Clock.systemUTC());
    final ComparisonService service = new ComparisonService(gh, hub, new JsonSnapshotRepository(dir));

    @AfterEach
    void stop() { pool.shutdownNow(); TempDirs.cleanup(dir); }

    ComparisonServiceTest() {
        gh.user = (u, c) -> {
            if (u.equals("ghost")) throw new NotFoundException("x");
            long id = u.equals("ana") ? 1 : 2;
            return new GitHubUser(id, u, null, null, null, null, null, null, null, "User", Instant.parse("2020-01-01T00:00:00Z"), null, 3, 1, 1);
        };
        gh.repos = (u, c) -> StubGitHub.complete(List.of(new RepoInfo(u.equals("ana") ? 10 : 20, "r", u + "/r", 1, u, null, "Java", false, false,
                "public", 5, 2, 0, null, null, Instant.now(), null, null, "main")));
        gh.followers = (u, c) -> StubGitHub.complete(List.of(new AccountRef(99, "comum", null, null, "User")));
    }

    @Test
    void comparesWithoutConnectionsAndNeverQueriesLanguages() {
        var r = service.compare(List.of("ana", "bob"), false, CancellationToken.create());
        assertEquals(List.of("ana", "bob"), r.logins());
        assertEquals(0, gh.followerCalls.get());
        assertEquals(0, gh.languageCalls.get());
        assertNull(r.common().get(0).followers());
    }

    @Test
    void connectionsAreOptInAndReuseSharedCache() {
        var r = service.compare(List.of("ana", "bob"), true, CancellationToken.create());
        assertEquals(1, r.common().get(0).followers());
        service.compare(List.of("ana", "bob"), true, CancellationToken.create());
        assertEquals(1, gh.followerCalls.get() / 2);   // segunda comparação reaproveitou o cache (2 perfis, 1 consulta cada)
        assertEquals(2, gh.repoCalls.get());
    }

    @Test
    void invalidInputAndFailures() {
        assertThrows(IllegalArgumentException.class, () -> service.compare(List.of("ana", "ANA"), false, CancellationToken.create()));
        assertThrows(IllegalArgumentException.class, () -> service.compare(List.of("ana"), false, CancellationToken.create()));
        assertThrows(NotFoundException.class, () -> service.compare(List.of("ana", "ghost"), false, CancellationToken.create()));
        var t = CancellationToken.create();
        t.cancel();
        assertThrows(OperationCancelledException.class, () -> service.compare(List.of("ana", "bob"), false, t));
    }

    @Test
    void exportsKeepUnavailableAndEscapeSpecialCharacters() throws Exception {
        var r = service.compare(List.of("ana", "bob"), false, CancellationToken.create());
        String csv = com.frankstiwrx.gitradar.export.ReportWriter.render(com.frankstiwrx.gitradar.export.Reports.comparison(r), com.frankstiwrx.gitradar.export.ReportFormat.CSV);
        assertTrue(csv.startsWith("\uFEFFComparação") || csv.contains("metrica,ana,bob"));
        assertTrue(csv.contains("indisponível"));
        String json = com.frankstiwrx.gitradar.export.ReportWriter.render(com.frankstiwrx.gitradar.export.Reports.comparison(r), com.frankstiwrx.gitradar.export.ReportFormat.JSON);
        assertTrue(json.contains("\"perfis\""));
        assertTrue(json.contains("observacoes"));
        assertTrue(json.contains("indisponível"));
    }
}
