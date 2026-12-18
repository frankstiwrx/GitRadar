package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.ProfileComparator;
import com.frankstiwrx.gitradar.analytics.ProfileComparator.ProfileData;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.exception.GitRadarException;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;

/**
 * Coleta os dados dos perfis a comparar reutilizando o cache compartilhado. Listas de conexões só são consultadas
 * quando solicitado (podem exigir muitas requisições). Linguagens detalhadas nunca são consultadas aqui.
 * Bloqueante: execute fora da thread gráfica.
 */
public final class ComparisonService {

    private final GitHubService github;
    private final ProfileDataHub hub;
    private final SnapshotRepository snapshots;

    public ComparisonService(GitHubService github, ProfileDataHub hub, SnapshotRepository snapshots) {
        this.github = github;
        this.hub = hub;
        this.snapshots = snapshots;
    }

    public ProfileComparator.Result compare(List<String> logins, boolean includeConnections, CancellationToken cancel) {
        List<String> distinct = new ArrayList<>();
        for (String l : logins) {
            String t = l == null ? "" : l.trim();
            if (!t.isEmpty() && distinct.stream().noneMatch(d -> d.equalsIgnoreCase(t))) distinct.add(t);
        }
        if (distinct.size() < 2) throw new IllegalArgumentException(I18n.t("comparison_service.informe_pelo_menos_dois_perfis"));
        List<ProfileData> data = new ArrayList<>();
        for (String login : distinct) {
            cancel.throwIfCancelled();
            GitHubUser u = github.getUser(login, cancel);
            var repos = join(hub.repositories(login, false), cancel);
            var followers = includeConnections ? join(hub.followers(login, false), cancel) : null;
            var following = includeConnections ? join(hub.following(login, false), cancel) : null;
            List<com.frankstiwrx.gitradar.model.Snapshot> snaps;
            try {
                snaps = snapshots.list(u.id()).items();
            } catch (RuntimeException e) {
                snaps = List.of();
            }
            data.add(new ProfileData(u, repos.result().items(), repos.complete(),
                    followers == null ? null : followers.result().items(), followers != null && followers.complete(),
                    following == null ? null : following.result().items(), following != null && following.complete(), snaps));
        }
        return ProfileComparator.compare(data, Instant.now());
    }

    private static <D> D join(CompletableFuture<D> f, CancellationToken cancel) {
        try {
            return f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OperationCancelledException();
        } catch (ExecutionException | CompletionException e) {
            Throwable c = e.getCause() == null ? e : e.getCause();
            if (cancel.isCancelled()) throw new OperationCancelledException();
            if (c instanceof RuntimeException re) throw re;
            throw new GitRadarException(String.valueOf(c.getMessage()), c);
        }
    }

    static String key(String l) {
        return l.toLowerCase(Locale.ROOT);
    }
}
