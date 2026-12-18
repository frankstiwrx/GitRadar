package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.AccountEntry;
import com.frankstiwrx.gitradar.model.RepoMetric;
import com.frankstiwrx.gitradar.model.Snapshot;

import java.util.*;
import java.util.stream.Collectors;

/** Comparação entre dois snapshots do mesmo perfil. Métricas indisponíveis ficam nulas (nunca zero). */
public final class SnapshotComparator {

    private SnapshotComparator() {
    }

    /** @param percent nulo quando o valor anterior é nulo ou zero (divisão por zero) */
    public record Delta(String metric, Long before, Long after, Long absolute, Double percent) {
    }

    public record RepoChange(String name, Integer starsBefore, Integer starsAfter, Integer forksBefore, Integer forksAfter) {
    }

    /** Contagens por id: nulas quando um dos snapshots não tem a lista utilizável. */
    public record Diff(Snapshot older, Snapshot newer, List<Delta> deltas,
                       Integer followersAdded, Integer followersRemoved, Integer followingAdded, Integer followingRemoved,
                       List<String> reposAdded, List<String> reposRemoved, List<RepoChange> reposChanged) {
    }

    public static Diff compare(Snapshot a, Snapshot b) {
        if (a.profileId() != b.profileId()) {
            throw new IllegalArgumentException(I18n.t("snapshot_comparator.snapshots_de_perfis_diferentes_nao"));
        }
        Snapshot older = a.startedAt().isAfter(b.startedAt()) ? b : a;
        Snapshot newer = older == a ? b : a;
        List<Delta> deltas = List.of(
                delta(I18n.t("common.seguidores_informado_pelo_perfil"), longOf(older.followersCount()), longOf(newer.followersCount())),
                delta(I18n.t("common.seguindo_informado_pelo_perfil"), longOf(older.followingCount()), longOf(newer.followingCount())),
                delta(I18n.t("common.repositorios_publicos_informado_pelo_perfil"), longOf(older.publicRepos()), longOf(newer.publicRepos())),
                delta(I18n.t("snapshot_comparator.estrelas_dos_repositorios_coletados"), older.starsTotal(), newer.starsTotal()),
                delta(I18n.t("snapshot_comparator.forks_recebidos_pelos_repositorios_coletados"), older.forksTotal(), newer.forksTotal()));

        Integer fa = null, fr = null, ga = null, gr = null;
        if (older.followersStatus().usable() && newer.followersStatus().usable()) {
            Set<Long> o = ids(older.followers()), n = ids(newer.followers());
            fa = (int) n.stream().filter(i -> !o.contains(i)).count();
            fr = (int) o.stream().filter(i -> !n.contains(i)).count();
        }
        if (older.followingStatus().usable() && newer.followingStatus().usable()) {
            Set<Long> o = ids(older.following()), n = ids(newer.following());
            ga = (int) n.stream().filter(i -> !o.contains(i)).count();
            gr = (int) o.stream().filter(i -> !n.contains(i)).count();
        }
        List<String> added = List.of(), removed = List.of();
        List<RepoChange> changed = List.of();
        if (older.repositoriesStatus().usable() && newer.repositoriesStatus().usable()) {
            Map<Long, RepoMetric> o = older.repositories().stream().collect(Collectors.toMap(RepoMetric::id, r -> r));
            Map<Long, RepoMetric> n = newer.repositories().stream().collect(Collectors.toMap(RepoMetric::id, r -> r));
            added = n.values().stream().filter(r -> !o.containsKey(r.id())).map(RepoMetric::name).sorted().toList();
            removed = o.values().stream().filter(r -> !n.containsKey(r.id())).map(RepoMetric::name).sorted().toList();
            changed = n.values().stream()
                    .filter(r -> o.containsKey(r.id()) && (!Objects.equals(o.get(r.id()).stars(), r.stars())
                            || !Objects.equals(o.get(r.id()).forks(), r.forks())))
                    .map(r -> new RepoChange(r.name(), o.get(r.id()).stars(), r.stars(), o.get(r.id()).forks(), r.forks()))
                    .sorted(Comparator.comparing(RepoChange::name)).toList();
        }
        return new Diff(older, newer, deltas, fa, fr, ga, gr, added, removed, changed);
    }

    private static Set<Long> ids(List<AccountEntry> l) {
        return l.stream().map(AccountEntry::id).collect(Collectors.toSet());
    }

    private static Long longOf(Integer i) {
        return i == null ? null : i.longValue();
    }

    public static Delta delta(String metric, Long before, Long after) {
        if (before == null || after == null) {
            return new Delta(metric, before, after, null, null);
        }
        long abs = after - before;
        return new Delta(metric, before, after, abs, before == 0 ? null : abs * 100.0 / before);
    }
}
