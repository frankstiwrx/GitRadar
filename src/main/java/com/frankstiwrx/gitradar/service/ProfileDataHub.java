package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.PagedResult;
import com.frankstiwrx.gitradar.model.AccountRef;
import com.frankstiwrx.gitradar.model.RepoInfo;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.Function;

/**
 * Cache em memória dos conjuntos de dados por perfil, compartilhado entre as telas.
 * Consultas em andamento são reutilizadas (sem requisições duplicadas ao alternar de tela);
 * falhas não ficam em cache, resultados parciais ficam marcados como tal e podem ser atualizados.
 */
public final class ProfileDataHub {

    /** Resultado de uma coleta com o instante em que terminou. */
    public record Dataset<T>(PagedResult<T> result, Instant fetchedAt) {
        public boolean complete() {
            return result.complete();
        }
    }

    private final GitHubService github;
    private final Executor worker;
    private final Clock clock;
    private final Map<String, CompletableFuture<?>> futures = new ConcurrentHashMap<>();
    private final Map<String, CancellationToken> tokens = new ConcurrentHashMap<>();

    public ProfileDataHub(GitHubService github, Executor worker, Clock clock) {
        this.github = github;
        this.worker = worker;
        this.clock = clock;
    }

    public CompletableFuture<Dataset<RepoInfo>> repositories(String login, boolean refresh) {
        return fetch("repos", login, refresh, t -> github.listRepositories(login, t));
    }

    public CompletableFuture<Dataset<AccountRef>> followers(String login, boolean refresh) {
        return fetch("followers", login, refresh, t -> github.listFollowers(login, t));
    }

    public CompletableFuture<Dataset<AccountRef>> following(String login, boolean refresh) {
        return fetch("following", login, refresh, t -> github.listFollowing(login, t));
    }

    public CompletableFuture<Dataset<com.frankstiwrx.gitradar.model.PublicEvent>> events(String login, boolean refresh) {
        return fetch("events", login, refresh, t -> github.listPublicEvents(login, t));
    }

    /** Conjunto já coletado com sucesso (completo ou parcial), sem disparar consulta. */
    @SuppressWarnings("unchecked")
    public <T> Optional<Dataset<T>> cached(String kind, String login) {
        CompletableFuture<?> f = futures.get(key(kind, login));
        if (f != null && f.isDone() && !f.isCompletedExceptionally()) {
            return Optional.of((Dataset<T>) f.join());
        }
        return Optional.empty();
    }

    public boolean inFlight(String kind, String login) {
        CompletableFuture<?> f = futures.get(key(kind, login));
        return f != null && !f.isDone();
    }

    /** Cancela as coletas em andamento do perfil. */
    public void cancel(String login) {
        String suffix = ":" + login.toLowerCase(Locale.ROOT);
        tokens.forEach((k, t) -> {
            if (k.endsWith(suffix)) {
                t.cancel();
            }
        });
    }

    /** Descarta todos os conjuntos já concluídos (coletas em andamento continuam). */
    public void invalidateAll() {
        futures.keySet().removeIf(k -> futures.get(k).isDone());
    }

    public void invalidate(String login) {
        String suffix = ":" + login.toLowerCase(Locale.ROOT);
        futures.keySet().removeIf(k -> k.endsWith(suffix) && futures.get(k).isDone());
    }

    @SuppressWarnings("unchecked")
    private synchronized <T> CompletableFuture<Dataset<T>> fetch(String kind, String login, boolean refresh,
                                                                  Function<CancellationToken, PagedResult<T>> loader) {
        String key = key(kind, login);
        CompletableFuture<Dataset<T>> existing = (CompletableFuture<Dataset<T>>) futures.get(key);
        if (existing != null && (!existing.isDone() || !refresh && !existing.isCompletedExceptionally())) {
            return existing;
        }
        CancellationToken token = CancellationToken.create();
        tokens.put(key, token);
        CompletableFuture<Dataset<T>> f = CompletableFuture.supplyAsync(
                () -> new Dataset<>(loader.apply(token), clock.instant()), worker);
        futures.put(key, f);
        f.whenComplete((r, e) -> {
            tokens.remove(key, token);
            if (e != null) {
                futures.remove(key, f);   // falhas não ficam em cache
            }
        });
        return f;
    }

    private static String key(String kind, String login) {
        return kind + ":" + login.toLowerCase(Locale.ROOT);
    }
}
