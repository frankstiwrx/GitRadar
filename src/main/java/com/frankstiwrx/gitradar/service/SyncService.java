package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.PagedResult;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Sincronização manual de um perfil: coleta perfil, seguidores, seguindo e repositórios (dados frescos,
 * compartilhados com as telas via {@link ProfileDataHub}), avalia a completude de cada conjunto e grava um
 * snapshot. Falhas são registradas separadamente. Bloqueante: execute fora da thread da interface.
 */
public final class SyncService {

    private static final Logger LOG = LoggerFactory.getLogger(SyncService.class);

    /** @param snapshot nulo quando nada foi gravado (falha no perfil ou cancelamento) */
    public record Outcome(Snapshot snapshot, boolean cancelled, List<String> problems) {
        public boolean saved() {
            return snapshot != null;
        }
    }

    private record Collected<T>(DataStatus status, List<T> items, String problem) {
    }

    private final GitHubService github;
    private final ProfileDataHub hub;
    private final LanguageCollector languages;
    private final SnapshotRepository repository;
    private final Clock clock;
    private final List<Consumer<Snapshot>> afterSave = new ArrayList<>();
    private final Set<String> running = Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    public SyncService(GitHubService github, ProfileDataHub hub, LanguageCollector languages,
                       SnapshotRepository repository, Clock clock) {
        this.github = github;
        this.hub = hub;
        this.languages = languages;
        this.repository = repository;
        this.clock = clock;
    }

    /** Ouvintes chamados após gravar um snapshot (ex.: detecção de alterações). */
    public void addAfterSave(Consumer<Snapshot> listener) {
        afterSave.add(listener);
    }

    public boolean isRunning(String login) {
        return running.contains(login.toLowerCase(Locale.ROOT));
    }

    public Outcome sync(String login, CancellationToken cancel, Consumer<String> progress) {
        String key = login.toLowerCase(Locale.ROOT);
        if (!running.add(key)) {
            return new Outcome(null, false, List.of(I18n.t("sync_service.already_running", login)));
        }
        Runnable unregister = cancel.onCancel(() -> hub.cancel(login));
        try {
            return doSync(login, cancel, progress == null ? s -> { } : progress);
        } catch (OperationCancelledException e) {
            fail(null, login, "sincronização", I18n.t("sync_service.sincronizacao_cancelada_nenhum_dado_historico"));
            return new Outcome(null, true, List.of(I18n.t("common.sincronizacao_cancelada")));
        } finally {
            unregister.run();
            running.remove(key);
        }
    }

    private Outcome doSync(String login, CancellationToken cancel, Consumer<String> progress) {
        Instant start = clock.instant();
        progress.accept(I18n.t("sync_service.consultando_o_perfil"));
        GitHubUser user;
        try {
            user = github.getUser(login, cancel);
        } catch (OperationCancelledException e) {
            throw e;
        } catch (RuntimeException e) {
            fail(null, login, "perfil", e.getMessage());
            return new Outcome(null, false, List.of(I18n.t("sync_service.profile_problem", e.getMessage())));
        }

        progress.accept(I18n.t("sync_service.coletando_seguidores"));
        Collected<AccountEntry> followers = collect(() -> hub.followers(login, true), user.followers(),
                a -> new AccountEntry(a.id(), a.login()), cancel);
        progress.accept(I18n.t("sync_service.coletando_contas_seguidas"));
        Collected<AccountEntry> following = collect(() -> hub.following(login, true), user.following(),
                a -> new AccountEntry(a.id(), a.login()), cancel);
        progress.accept(I18n.t("sync_service.coletando_repositorios"));
        Collected<RepoMetric> repos = collectRepos(login, user, cancel);
        cancel.throwIfCancelled();

        // linguagens: usa apenas o cache já coletado manualmente (nunca dispara requisições aqui)
        List<RepoInfo> nonFork = hub.<RepoInfo>cached("repos", login).map(d -> d.result().items()).orElse(List.of())
                .stream().filter(r -> !r.fork()).toList();
        long cachedCount = nonFork.stream().filter(r -> languages.cached(r).isPresent()).count();
        DataStatus langStatus = nonFork.isEmpty() || cachedCount == 0 ? DataStatus.NOT_COLLECTED
                : cachedCount == nonFork.size() ? DataStatus.COMPLETE : DataStatus.PARTIAL;
        Map<String, Long> bytes = new TreeMap<>();
        if (langStatus.usable()) {
            nonFork.forEach(r -> languages.cached(r).ifPresent(lb -> lb.bytesByLanguage().forEach((l, b) -> bytes.merge(l, b, Long::sum))));
        }

        Instant end = clock.instant();
        Snapshot s = new Snapshot(Snapshot.CURRENT_SCHEMA, Snapshot.idFor(start, user.id()), user.id(), user.login(),
                start, end, DataStatus.COMPLETE, user.followers(), user.following(), user.publicRepos(),
                followers.status(), followers.status().usable() ? followers.items() : List.of(),
                following.status(), following.status().usable() ? following.items() : List.of(),
                repos.status(), repos.status().usable() ? repos.items() : List.of(),
                langStatus, bytes, cachedCount > 0 ? (int) cachedCount : null);

        List<String> problems = new ArrayList<>();
        report(user.id(), user.login(), "seguidores", followers, problems);
        report(user.id(), user.login(), "seguindo", following, problems);
        report(user.id(), user.login(), "repositórios", repos, problems);
        repository.save(s);
        LOG.info("Snapshot {} gravado (seguidores={}, seguindo={}, repositórios={})", s.id(),
                s.followersStatus(), s.followingStatus(), s.repositoriesStatus());
        afterSave.forEach(l -> l.accept(s));
        return new Outcome(s, false, problems);
    }

    private <A, T> Collected<T> collect(Supplier<CompletableFuture<ProfileDataHub.Dataset<A>>> source,
                                        Integer expected, Function<A, T> map, CancellationToken cancel) {
        try {
            PagedResult<A> r = join(source.get(), cancel).result();
            if (!r.complete()) {
                return new Collected<>(DataStatus.PARTIAL, List.of(), r.incompleteReason());
            }
            DataStatus consistency = Consistency.classify(r.items().size(), expected, r.duplicatesDropped());
            String problem = consistency == DataStatus.COMPLETE ? null
                    : I18n.t("sync_service.count_mismatch", r.items().size(), expected, r.duplicatesDropped());
            return new Collected<>(consistency, r.items().stream().map(map).toList(), problem);
        } catch (OperationCancelledException e) {
            throw e;
        } catch (RuntimeException e) {
            return new Collected<>(DataStatus.FAILED, List.of(), e.getMessage());
        }
    }

    private Collected<RepoMetric> collectRepos(String login, GitHubUser user, CancellationToken cancel) {
        return collect(() -> hub.repositories(login, true), user.publicRepos(),
                x -> new RepoMetric(x.id(), x.name(), x.fork(), x.archived(), x.language(), x.stars(), x.forks(), x.pushedAt()),
                cancel);
    }

    private static <D> D join(CompletableFuture<D> f, CancellationToken cancel) {
        try {
            return f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OperationCancelledException();
        } catch (ExecutionException | CompletionException e) {
            Throwable c = e.getCause() == null ? e : e.getCause();
            if (c instanceof OperationCancelledException oc) throw oc;
            if (cancel.isCancelled()) throw new OperationCancelledException();
            throw c instanceof RuntimeException re ? re : new IllegalStateException(c);
        }
    }

    private <T> void report(long profileId, String login, String stage, Collected<T> c, List<String> problems) {
        if (c.status() != DataStatus.COMPLETE) {
            String msg = c.status() + ": " + (c.problem() == null ? I18n.t("sync_service.sem_detalhes") : c.problem());
            problems.add(com.frankstiwrx.gitradar.model.SyncFailure.stageLabel(stage) + " - " + msg);
            fail(profileId, login, stage, msg);
        }
    }

    private void fail(Long profileId, String login, String stage, String message) {
        try {
            repository.recordFailure(new SyncFailure(UUID.randomUUID().toString(), profileId, login, clock.instant(), stage,
                    message == null ? I18n.t("sync_service.sem_detalhes") : message));
        } catch (RuntimeException e) {
            LOG.error("Não foi possível registrar a falha de sincronização", e);
        }
    }
}
