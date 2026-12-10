package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.RateLimit;
import com.frankstiwrx.gitradar.exception.NotFoundException;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.exception.RateLimitException;
import com.frankstiwrx.gitradar.model.LanguageBreakdown;
import com.frankstiwrx.gitradar.model.RepoInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Coleta manual, sequencial e cancelável das linguagens (bytes) por repositório — uma requisição por
 * repositório. Reaproveita o cache (chave: id + último push, que muda quando o código muda), para na
 * primeira indicação de limite esgotado e nunca insiste.
 */
public final class LanguageCollector {

    private static final Logger LOG = LoggerFactory.getLogger(LanguageCollector.class);
    private static final int MAX_CONSECUTIVE_ERRORS = 3;

    public enum StopReason { NONE, RATE_LIMIT, CANCELLED, ERRORS }

    /**
     * @param perRepo   linguagens por id de repositório (cache + coletado agora)
     * @param requested repositórios solicitados
     * @param fetched   requisições realmente feitas
     * @param fromCache repositórios atendidos pelo cache
     * @param failed    nomes de repositórios que falharam
     */
    public record Result(Map<Long, LanguageBreakdown> perRepo, int requested, int fetched, int fromCache,
                         StopReason stopReason, List<String> failed) {
        public boolean complete() {
            return stopReason == StopReason.NONE && failed.isEmpty() && perRepo.size() >= requested;
        }
    }

    @FunctionalInterface
    public interface Progress {
        void update(int done, int total, String repoName);
    }

    private final GitHubService github;
    private final Map<String, LanguageBreakdown> cache = new ConcurrentHashMap<>();

    public LanguageCollector(GitHubService github) {
        this.github = github;
    }

    private static String key(RepoInfo r) {
        return r.id() + "@" + (r.pushedAt() == null ? "" : r.pushedAt());
    }

    public void clearCache() {
        cache.clear();
    }

    public Optional<LanguageBreakdown> cached(RepoInfo r) {
        return Optional.ofNullable(cache.get(key(r)));
    }

    /** Número de requisições necessárias (repositórios ainda sem cache). */
    public int estimateRequests(List<RepoInfo> repos) {
        return (int) repos.stream().filter(r -> !cache.containsKey(key(r))).count();
    }

    public Result collect(List<RepoInfo> repos, CancellationToken cancel, Progress progress) {
        Map<Long, LanguageBreakdown> out = new LinkedHashMap<>();
        List<String> failed = new ArrayList<>();
        int fetched = 0, fromCache = 0, done = 0, errors = 0;
        StopReason stop = StopReason.NONE;
        for (RepoInfo r : repos) {
            if (cancel.isCancelled()) {
                stop = StopReason.CANCELLED;
                break;
            }
            LanguageBreakdown cached = cache.get(key(r));
            if (cached != null) {
                out.put(r.id(), cached);
                fromCache++;
            } else {
                if (limitExhausted()) {
                    stop = StopReason.RATE_LIMIT;
                    break;
                }
                try {
                    LanguageBreakdown lb = github.getLanguages(r.ownerLogin(), r.name(), cancel);
                    fetched++;
                    cache.put(key(r), lb);
                    out.put(r.id(), lb);
                    errors = 0;
                } catch (OperationCancelledException e) {
                    stop = StopReason.CANCELLED;
                    break;
                } catch (RateLimitException e) {
                    stop = StopReason.RATE_LIMIT;
                    break;
                } catch (NotFoundException e) {
                    failed.add(r.name());
                } catch (RuntimeException e) {
                    LOG.warn("Falha ao obter linguagens de {}: {}", r.fullName(), e.getMessage());
                    failed.add(r.name());
                    if (++errors >= MAX_CONSECUTIVE_ERRORS) {
                        stop = StopReason.ERRORS;
                        break;
                    }
                }
            }
            done++;
            if (progress != null) {
                progress.update(done, repos.size(), r.name());
            }
        }
        return new Result(Collections.unmodifiableMap(out), repos.size(), fetched, fromCache, stop, List.copyOf(failed));
    }

    private boolean limitExhausted() {
        Optional<RateLimit> rl = github.rateLimits().core();
        return rl.isPresent() && rl.get().isExhausted() && rl.get().resetAt().isAfter(Instant.now());
    }
}
