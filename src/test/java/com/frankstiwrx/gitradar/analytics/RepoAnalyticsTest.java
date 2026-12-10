package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.analytics.RepoFilter.Kind;
import com.frankstiwrx.gitradar.model.RepoInfo;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class RepoAnalyticsTest {

    public static RepoInfo repo(long id, String name, String desc, String lang, boolean fork, boolean archived,
                         Integer stars, Integer forks, String pushed) {
        return new RepoInfo(id, name, "x/" + name, 1, "x", desc, lang, fork, archived, "public", stars, forks, 0,
                Instant.parse("2020-01-01T00:00:00Z"), pushed == null ? null : Instant.parse(pushed),
                pushed == null ? null : Instant.parse(pushed), null, "https://github.com/x/" + name, "main");
    }

    final List<RepoInfo> repos = List.of(
            repo(1, "Alpha", "Servidor web", "Java", false, false, 10, 2, "2024-03-01T00:00:00Z"),
            repo(2, "beta", null, "Python", false, true, 3, 0, "2023-01-01T00:00:00Z"),
            repo(3, "gamma-fork", "Cópia do alpha", "Java", true, false, 50, 7, "2024-05-01T00:00:00Z"),
            repo(4, "delta", "ferramenta", null, false, false, null, null, null),
            repo(5, "epsilon", "", "", false, false, 0, 0, "2022-01-01T00:00:00Z"));

    @Test
    void searchMatchesNameAndDescriptionCaseInsensitive() {
        var r = RepoAnalytics.filterAndSort(repos, new RepoFilter("ALPHA", null, Kind.ALL), RepoSort.NAME, false);
        assertEquals(List.of("Alpha", "gamma-fork"), r.stream().map(RepoInfo::name).toList());
    }

    @Test
    void kindAndLanguageFilters() {
        assertEquals(1, RepoAnalytics.filterAndSort(repos, new RepoFilter("", null, Kind.FORK), RepoSort.NAME, false).size());
        assertEquals(1, RepoAnalytics.filterAndSort(repos, new RepoFilter("", null, Kind.ARCHIVED), RepoSort.NAME, false).size());
        assertEquals(4, RepoAnalytics.filterAndSort(repos, new RepoFilter("", null, Kind.ORIGINAL), RepoSort.NAME, false).size());
        assertEquals(2, RepoAnalytics.filterAndSort(repos, new RepoFilter("", "Java", Kind.ALL), RepoSort.NAME, false).size());
        var none = RepoAnalytics.filterAndSort(repos, new RepoFilter("", RepoFilter.NO_LANGUAGE, Kind.ALL), RepoSort.NAME, false);
        assertEquals(List.of("delta", "epsilon"), none.stream().map(RepoInfo::name).toList());
    }

    @Test
    void sortingPutsMissingValuesLastInBothDirections() {
        var desc = RepoAnalytics.filterAndSort(repos, RepoFilter.none(), RepoSort.STARS, true);
        assertEquals("gamma-fork", desc.get(0).name());
        assertEquals("delta", desc.get(4).name());
        var asc = RepoAnalytics.filterAndSort(repos, RepoFilter.none(), RepoSort.STARS, false);
        assertEquals("epsilon", asc.get(0).name());
        assertEquals("delta", asc.get(4).name());
        var pushed = RepoAnalytics.filterAndSort(repos, RepoFilter.none(), RepoSort.PUSHED, true);
        assertEquals("gamma-fork", pushed.get(0).name());
        assertEquals("delta", pushed.get(4).name());
        var byName = RepoAnalytics.filterAndSort(repos, RepoFilter.none(), RepoSort.NAME, false);
        assertEquals("Alpha", byName.get(0).name());   // ordem sem diferenciar maiúsculas
    }

    @Test
    void statsSeparateOriginalsAndForks() {
        RepoStats s = RepoAnalytics.stats(repos, true, true);
        assertEquals(5, s.total());
        assertEquals(4, s.originals());
        assertEquals(1, s.forks());
        assertEquals(1, s.archived());
        assertEquals(13, s.starsOriginals());
        assertEquals(50, s.starsForks());
        assertEquals(63, s.starsTotal());
        assertEquals(2, s.forksReceivedOriginals());
        assertEquals(7, s.forksReceivedForks());
        assertEquals(1, s.unknownCounters());   // campo ausente não vira zero silenciosamente
        assertEquals(List.of("Java", "Python"), List.copyOf(s.primaryLanguages().keySet()));
        assertEquals(2, s.primaryLanguages().get("Java"));
        assertEquals("gamma-fork", s.mostPopular().get(0).name());
        assertEquals("gamma-fork", s.recentlyUpdated().get(0).name());
    }

    @Test
    void togglesExcludeForksAndArchived() {
        RepoStats noForks = RepoAnalytics.stats(repos, false, true);
        assertEquals(4, noForks.total());
        assertEquals(0, noForks.forks());
        assertEquals(0, noForks.starsForks());
        RepoStats noArchived = RepoAnalytics.stats(repos, true, false);
        assertEquals(4, noArchived.total());
        assertEquals(0, noArchived.archived());
        RepoStats only = RepoAnalytics.stats(repos, false, false);
        assertEquals(3, only.total());
        assertEquals(10, only.starsTotal());
    }

    @Test
    void emptyListYieldsZeroedStats() {
        RepoStats s = RepoAnalytics.stats(List.of(), true, true);
        assertEquals(0, s.total());
        assertTrue(s.primaryLanguages().isEmpty());
        assertTrue(s.mostPopular().isEmpty());
    }

    @Test
    void languagesOfIsSortedAndDistinct() {
        assertEquals(List.of("Java", "Python"), RepoAnalytics.languagesOf(repos));
    }
}
