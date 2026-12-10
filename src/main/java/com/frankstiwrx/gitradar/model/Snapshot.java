package com.frankstiwrx.gitradar.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Registro independente de uma coleta de um perfil. A completude é informada por conjunto de dados;
 * listas de conjuntos não utilizáveis ficam vazias (nunca guardam resultados parciais).
 *
 * @param followersCount contagem informada pelo perfil (não é o tamanho da lista coletada)
 */
public record Snapshot(int schemaVersion, String id, long profileId, String username,
                       Instant startedAt, Instant completedAt,
                       DataStatus profileStatus, Integer followersCount, Integer followingCount, Integer publicRepos,
                       DataStatus followersStatus, List<AccountEntry> followers,
                       DataStatus followingStatus, List<AccountEntry> following,
                       DataStatus repositoriesStatus, List<RepoMetric> repositories,
                       DataStatus languagesStatus, Map<String, Long> languageBytes, Integer languagesAnalyzedRepos) {

    public static final int CURRENT_SCHEMA = 1;

    public static String idFor(Instant startedAt, long profileId) {
        return startedAt.toEpochMilli() + "-" + profileId;
    }

    public boolean connectionsUsable() {
        return followersStatus.usable() && followingStatus.usable();
    }

    /** Soma das estrelas dos repositórios coletados (escopo: repositórios próprios, incluindo forks). Nulo se indisponível. */
    public Long starsTotal() {
        return repositoriesStatus.usable() ? repositories.stream().mapToLong(r -> r.stars() == null ? 0 : r.stars()).sum() : null;
    }

    public Long forksTotal() {
        return repositoriesStatus.usable() ? repositories.stream().mapToLong(r -> r.forks() == null ? 0 : r.forks()).sum() : null;
    }
}
