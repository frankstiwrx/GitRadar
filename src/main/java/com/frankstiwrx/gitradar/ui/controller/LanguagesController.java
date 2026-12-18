package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.RepoAnalytics;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.LanguageBreakdown;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.service.LanguageCollector;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileDataHub;
import com.frankstiwrx.gitradar.ui.view.LanguagesView;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.scene.Node;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/** Coordena a tela de linguagens: repositórios via cache compartilhado e análise detalhada sob demanda. */
public final class LanguagesController extends ProfileScreenController {

    private final ProfileDataHub hub;
    private final LanguageCollector collector;
    private final Executor worker;
    private final java.util.function.Supplier<Integer> remainingApi;
    private final LanguagesView view;
    private List<RepoInfo> repos = List.of();
    private boolean reposComplete = true;
    private String reposReason;
    private final Map<Long, LanguageBreakdown> perRepo = new HashMap<>();
    private LanguageCollector.Result lastRun;
    private CancellationToken running;
    private GitHubUser user;

    public LanguagesController(ProfileContext context, ProfileDataHub hub, LanguageCollector collector, Executor worker,
                               java.util.function.Supplier<Integer> remainingApi, HostServices host) {
        super(context, host);
        this.hub = hub;
        this.collector = collector;
        this.worker = worker;
        this.remainingApi = remainingApi;
        this.view = new LanguagesView(new LanguagesView.Actions(this::startDetailed, this::cancel, this::refresh));
    }

    @Override
    public Node root() {
        return view;
    }

    @Override
    protected void showNoProfile() {
        view.showNoProfile();
    }

    private void refresh() {
        GitHubUser u = context.current();
        if (u != null) {
            load(u, true);
        }
    }

    @Override
    protected void load(GitHubUser u) {
        load(u, false);
    }

    private void load(GitHubUser u, boolean refresh) {
        cancel();
        user = u;
        perRepo.clear();
        lastRun = null;
        view.showLoading(I18n.t("common.carregando_repositorios"), I18n.t("common.querying_user", u.login()));
        hub.repositories(u.login(), refresh).whenComplete((ds, err) -> ifCurrent(u, () -> {
            if (err != null) {
                Throwable c = err.getCause() != null ? err.getCause() : err;
                view.showFailure(I18n.t("common.nao_foi_possivel_carregar_os"), c.getMessage());
                return;
            }
            repos = ds.result().items();
            reposComplete = ds.result().complete();
            reposReason = ds.result().incompleteReason();
            // reaproveita o cache de linguagens já coletado
            repos.forEach(r -> collector.cached(r).ifPresent(lb -> perRepo.put(r.id(), lb)));
            show();
        }));
    }

    private void show() {
        List<RepoInfo> pending = repos.stream().filter(r -> !perRepo.containsKey(r.id())).toList();
        view.showModel(new LanguagesView.Model(user.login(), repos, reposComplete, reposReason,
                Map.copyOf(perRepo), lastRun, collector.estimateRequests(pending), remainingApi.get()));
    }

    private void startDetailed(boolean includeForks, boolean includeArchived) {
        if (running != null || user == null) {
            return;
        }
        GitHubUser u = user;
        List<RepoInfo> targets = RepoAnalytics.scope(repos, includeForks, includeArchived).stream()
                .filter(r -> !perRepo.containsKey(r.id())).toList();
        if (targets.isEmpty()) {
            return;
        }
        CancellationToken token = CancellationToken.create();
        running = token;
        view.showProgress(0, targets.size(), I18n.t("languages_controller.iniciando"), this::cancel);
        worker.execute(() -> {
            LanguageCollector.Result res = collector.collect(targets, token, (d, t, name) ->
                    Platform.runLater(() -> {
                        if (running == token) view.updateProgress(d, t, I18n.t("languages_controller.analyzing", name, d, t));
                    }));
            Platform.runLater(() -> {
                if (running == token) {
                    running = null;
                    view.showProgress(null, null, null, null);
                }
                if (isCurrent(u)) {
                    perRepo.putAll(res.perRepo());
                    lastRun = res;
                    show();
                }
            });
        });
    }

    private void cancel() {
        if (running != null) {
            running.cancel();
        }
    }
}
