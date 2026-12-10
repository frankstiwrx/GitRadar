package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.RepoInfo;

import java.util.*;
import java.util.stream.Collectors;

/** Filtragem, ordenação e agregação de repositórios (sem dependência da interface gráfica). */
public final class RepoAnalytics {

    private static final int TOP = 5;

    private RepoAnalytics() {
    }

    public static List<RepoInfo> filterAndSort(List<RepoInfo> repos, RepoFilter filter, RepoSort sort, boolean descending) {
        return repos.stream().filter(filter::matches).sorted(sort.comparator(descending)).toList();
    }

    /** Aplica os critérios de inclusão (forks/arquivados) usados nas métricas e nas análises. */
    public static List<RepoInfo> scope(List<RepoInfo> repos, boolean includeForks, boolean includeArchived) {
        return repos.stream().filter(r -> (includeForks || !r.fork()) && (includeArchived || !r.archived())).toList();
    }

    public static RepoStats stats(List<RepoInfo> all, boolean includeForks, boolean includeArchived) {
        List<RepoInfo> repos = scope(all, includeForks, includeArchived);
        int originals = 0, forks = 0, archived = 0, unknown = 0;
        long starsO = 0, starsF = 0, forksO = 0, forksF = 0;
        Map<String, Integer> langs = new HashMap<>();
        for (RepoInfo r : repos) {
            if (r.archived()) archived++;
            if (r.stars() == null || r.forks() == null) unknown++;
            long s = r.stars() == null ? 0 : r.stars();
            long f = r.forks() == null ? 0 : r.forks();
            if (r.fork()) {
                forks++;
                starsF += s;
                forksF += f;
            } else {
                originals++;
                starsO += s;
                forksO += f;
            }
            if (r.language() != null && !r.language().isBlank()) {
                langs.merge(r.language(), 1, Integer::sum);
            }
        }
        Map<String, Integer> sortedLangs = langs.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
        List<RepoInfo> popular = repos.stream().filter(r -> r.stars() != null && r.stars() > 0)
                .sorted(RepoSort.STARS.comparator(true)).limit(TOP).toList();
        List<RepoInfo> recent = repos.stream().filter(r -> r.pushedAt() != null)
                .sorted(RepoSort.PUSHED.comparator(true)).limit(TOP).toList();
        return new RepoStats(repos.size(), originals, forks, archived, starsO, starsF, forksO, forksF, unknown,
                Collections.unmodifiableMap(sortedLangs), popular, recent);
    }

    /** Linguagens principais presentes (para o filtro), em ordem alfabética. */
    public static List<String> languagesOf(List<RepoInfo> repos) {
        return repos.stream().map(RepoInfo::language).filter(l -> l != null && !l.isBlank())
                .distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }
}
