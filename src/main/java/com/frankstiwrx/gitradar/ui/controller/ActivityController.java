package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.ActivityAnalytics;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileDataHub;
import com.frankstiwrx.gitradar.ui.component.Banner;
import com.frankstiwrx.gitradar.ui.view.ActivityView;
import com.frankstiwrx.gitradar.util.SafeUrl;
import javafx.application.HostServices;
import javafx.scene.Node;

import java.util.List;
import java.util.concurrent.Executor;

/** Eventos públicos (via cache compartilhado) e histórico de snapshots para a tela de atividades e crescimento. */
public final class ActivityController extends ProfileScreenController {

    private final ProfileDataHub hub;
    private final SnapshotRepository snapshots;
    private final Executor worker;
    private final HostServices host;
    private final ActivityView view;

    public ActivityController(ProfileContext context, ProfileDataHub hub, SnapshotRepository snapshots, Executor worker, HostServices host) {
        super(context, host);
        this.hub = hub;
        this.snapshots = snapshots;
        this.worker = worker;
        this.host = host;
        this.view = new ActivityView(new ActivityView.Actions(this::refresh, this::openRepoName));
    }

    @Override
    public Node root() {
        return view;
    }

    @Override
    protected void showNoProfile() {
        view.showNoProfile();
    }

    private void openRepoName(String name) {
        String url = ActivityAnalytics.repoUrl(name);
        if (url != null) {
            openRepo(url);
        }
    }

    private void refresh() {
        GitHubUser u = context.current();
        if (u != null) {
            load(u, true);
        }
    }

    @Override
    protected void load(GitHubUser user) {
        load(user, false);
    }

    private void load(GitHubUser user, boolean refresh) {
        view.showLoading(I18n.t("activity_controller.carregando_atividades"), I18n.t("activity_controller.querying", user.login()));
        hub.events(user.login(), refresh).whenComplete((ds, err) -> worker.execute(() -> {
            List<Snapshot> snaps;
            try {
                snaps = snapshots.list(user.id()).items();
            } catch (RuntimeException e) {
                snaps = List.of();
            }
            List<Snapshot> finalSnaps = snaps;
            ifCurrent(user, () -> {
                if (err != null) {
                    Throwable c = err.getCause() != null ? err.getCause() : err;
                    view.showError(Banner.Level.ERROR, I18n.t("activity_controller.nao_foi_possivel_carregar_as"), c.getMessage());
                } else {
                    view.showData(user.login(), ds.result().items(), ds.result().complete(), ds.result().incompleteReason(), finalSnaps);
                }
            });
        }));
    }
}
