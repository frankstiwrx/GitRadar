package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.analytics.ProfileComparator.ProfileData;
import com.frankstiwrx.gitradar.model.*;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.complete;
import static org.junit.jupiter.api.Assertions.*;

class ProfileComparatorTest {

    static final Instant NOW = Instant.parse("2025-01-11T00:00:00Z");

    static GitHubUser user(long id, String login, Integer followers, Integer following, Integer repos, String created) {
        return new GitHubUser(id, login, null, null, null, null, null, null, null, "User",
                created == null ? null : Instant.parse(created), null, followers, following, repos);
    }

    static RepoInfo repo(long id, String lang, boolean fork, int stars, int forks) {
        return new RepoInfo(id, "r" + id, "x/r" + id, 1, "x", null, lang, fork, false, "public", stars, forks, 0, null, null, NOW, null, null, "main");
    }

    static ProfileData full(GitHubUser u, List<RepoInfo> repos) {
        return new ProfileData(u, repos, true, List.of(), true, List.of(), true, List.of());
    }

    @Test
    void numericRowsAndAgeAreComputedWithEquivalentCriteria() {
        var a = full(user(1, "a", 10, 5, 2, "2025-01-01T00:00:00Z"), List.of(repo(1, "Java", false, 3, 1), repo(2, "Java", true, 100, 50)));
        var b = full(user(2, "b", 4, 8, 1, "2024-01-01T00:00:00Z"), List.of(repo(3, "Go", false, 7, 0)));
        var r = ProfileComparator.compare(List.of(a, b), NOW);
        var rows = r.rows().stream().collect(java.util.stream.Collectors.toMap(ProfileComparator.Row::key, x -> x));
        assertEquals(10, rows.get("followers").cells().get(0).value());
        assertEquals(3, rows.get("stars").cells().get(0).value());        // fork não entra
        assertEquals(7, rows.get("stars").cells().get(1).value());
        assertEquals(10, rows.get("ageDays").cells().get(0).value());
        assertEquals("Java (1 de 1)", rows.get("language").cells().get(0).text());
        assertEquals(List.of("a", "b"), r.logins());
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("não mede qualidade")));
    }

    @Test
    void missingDataIsUnavailableNotZero() {
        var a = new ProfileData(user(1, "a", null, 5, null, null), null, false, null, false, null, false, null);
        var b = full(user(2, "b", 1, 1, 1, null), List.of());
        var r = ProfileComparator.compare(List.of(a, b), NOW);
        var rows = r.rows().stream().collect(java.util.stream.Collectors.toMap(ProfileComparator.Row::key, x -> x));
        assertNull(rows.get("followers").cells().get(0).value());
        assertEquals("indisponível", rows.get("followers").cells().get(0).text());
        assertNull(rows.get("stars").cells().get(0).value());
        assertEquals(0, rows.get("stars").cells().get(1).value());          // zero real
        assertEquals("indisponível", rows.get("ageDays").cells().get(0).text());
        assertEquals("nenhuma linguagem informada", rows.get("language").cells().get(1).text());
        assertEquals("sem histórico local", rows.get("growth").cells().get(0).text());
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("@a: repositórios não coletados")));
    }

    @Test
    void partialRepositoriesAreFlagged() {
        var a = new ProfileData(user(1, "a", 1, 1, 1, null), List.of(repo(1, "C", false, 1, 1)), false, List.of(), true, List.of(), true, List.of());
        var r = ProfileComparator.compare(List.of(a, full(user(2, "b", 1, 1, 1, null), List.of())), NOW);
        assertTrue(r.notes().stream().anyMatch(n -> n.contains("parcial")));
    }

    @Test
    void commonConnectionsOnlyWhenBothListsCompleteAndById() {
        var x = new AccountRef(10, "x", null, null, "User");
        var y = new AccountRef(11, "y", null, null, "User");
        var xRenamed = new AccountRef(10, "x-novo", null, null, "User");
        var a = new ProfileData(user(1, "a", 1, 1, 1, null), List.of(), true, List.of(x, y), true, List.of(x), true, null);
        var b = new ProfileData(user(2, "b", 1, 1, 1, null), List.of(), true, List.of(xRenamed), true, List.of(y), true, null);
        var c = ProfileComparator.compare(List.of(a, b), NOW).common().get(0);
        assertEquals(1, c.followers());
        assertEquals(0, c.following());
        var partial = new ProfileData(user(2, "b", 1, 1, 1, null), List.of(), true, List.of(xRenamed), false, List.of(y), true, null);
        var c2 = ProfileComparator.compare(List.of(a, partial), NOW).common().get(0);
        assertNull(c2.followers());
        assertEquals(0, c2.following());
    }

    @Test
    void growthFromLocalHistory() {
        var snaps = List.of(complete(1, "2025-01-01T00:00:00Z", new long[]{1, 2}, new long[]{}), complete(1, "2025-01-05T00:00:00Z", new long[]{1, 2, 3}, new long[]{}));
        var a = new ProfileData(user(1, "a", 3, 1, 1, null), List.of(), true, null, false, null, false, snaps);
        var b = new ProfileData(user(2, "b", 1, 1, 1, null), List.of(), true, null, false, null, false, List.of(snaps.get(0)));
        var rows = ProfileComparator.compare(List.of(a, b), NOW).rows();
        var g = rows.stream().filter(r -> r.key().equals("growth")).findFirst().orElseThrow();
        assertTrue(g.cells().get(0).text().startsWith("+1 (+50"));
        assertEquals("apenas 1 coleta; sem variação", g.cells().get(1).text());
    }

    @Test
    void supportsMoreThanTwoAndRejectsInvalidInput() {
        var ps = List.of(full(user(1, "a", 1, 1, 1, null), List.of()), full(user(2, "b", 1, 1, 1, null), List.of()), full(user(3, "c", 1, 1, 1, null), List.of()));
        var r = ProfileComparator.compare(ps, NOW);
        assertEquals(3, r.rows().get(0).cells().size());
        assertEquals(3, r.common().size());
        assertThrows(IllegalArgumentException.class, () -> ProfileComparator.compare(ps.subList(0, 1), NOW));
        assertThrows(IllegalArgumentException.class, () -> ProfileComparator.compare(List.of(ps.get(0), ps.get(0)), NOW));
    }
}
