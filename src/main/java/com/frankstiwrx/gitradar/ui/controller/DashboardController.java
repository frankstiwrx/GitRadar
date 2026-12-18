package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.EventService;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.SyncService;
import com.frankstiwrx.gitradar.ui.view.RecentChangesCard;
import javafx.application.Platform;
import java.util.concurrent.Executor;
import com.frankstiwrx.gitradar.service.ProfileSearch;
import com.frankstiwrx.gitradar.service.ProfileState;
import com.frankstiwrx.gitradar.ui.view.DashboardView;
import com.frankstiwrx.gitradar.util.SafeUrl;
import javafx.application.HostServices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Liga a tela do dashboard às consultas. Todas as respostas chegam já na thread da interface. */
public final class DashboardController {

    private static final Logger LOG = LoggerFactory.getLogger(DashboardController.class);

    private final ProfileSearch search;
    private final HostServices hostServices;
    private final DashboardView view;
    private final ProfileContext context;
    private String lastQuery;
    private GitHubUser shown;

    private final EventService events;
    private final SyncController sync;
    private final Executor worker;
    private final Runnable openHistory;
    private String syncMessage;

    public DashboardController(ProfileSearch search, HostServices hostServices, String prefill, ProfileContext context,
                               EventService events, SyncController sync, Executor worker, Runnable openHistory) {
        this.events = events;
        this.sync = sync;
        this.worker = worker;
        this.openHistory = openHistory;
        sync.addListener(new SyncController.Listener() {
            @Override
            public void onProgress(String login, String message) {
                syncMessage = message;
                if (message != null) refreshChanges();
            }

            @Override
            public void onFinished(String login, SyncService.Outcome outcome) {
                syncMessage = outcome.cancelled() ? I18n.t("common.sincronizacao_cancelada")
                        : !outcome.saved() ? I18n.t("dashboard_controller.sync_failed", String.join("; ", outcome.problems()))
                        : outcome.problems().isEmpty() ? I18n.t("dashboard_controller.sincronizacao_concluida")
                        : I18n.t("dashboard_controller.sync_caveats", String.join("; ", outcome.problems()));
                refreshChanges();
            }
        });
        this.context = context;
        this.search = search;
        this.hostServices = hostServices;
        this.view = new DashboardView(new DashboardView.Actions(this::search, this::refresh, this::openProfile), prefill);
    }

    public DashboardView view() {
        return view;
    }

    /** Reabre o perfil informado (usado após trocar o idioma, para reconstruir a tela). */
    public void reopen(String username) {
        search(username);
    }

    private void search(String username) {
        lastQuery = username == null ? "" : username.trim();
        search.search(lastQuery, this::onState);
    }

    private void refresh() {
        if (lastQuery != null && !lastQuery.isEmpty()) {
            search.search(lastQuery, this::onState);
        }
    }

    private void onState(ProfileState state) {
        shown = state instanceof ProfileState.Loaded l ? l.user() : null;
        if (shown != null) {
            context.set(shown);
        }
        view.render(state);
        refreshChanges();
    }

    private void refreshChanges() {
        GitHubUser u = shown;
        if (u == null) {
            return;
        }
        worker.execute(() -> {
            EventService.Overview o;
            try {
                o = events.overview(u.id());
            } catch (RuntimeException e) {
                LOG.warn("Não foi possível ler o histórico para o dashboard", e);
                return;
            }
            Platform.runLater(() -> {
                if (shown != null && shown.id() == u.id()) {
                    boolean running = sync.isRunning();
                    view.setChanges(new RecentChangesCard(o, () -> sync.start(u.login()), openHistory, running, syncMessage));
                }
            });
        });
    }

    private void openProfile() {
        if (shown == null) {
            return;
        }
        SafeUrl.profile(shown.htmlUrl(), shown.login()).ifPresentOrElse(
                uri -> hostServices.showDocument(uri.toString()),
                () -> LOG.warn("URL de perfil recusada pela validação"));
    }

    public void shutdown() {
        search.cancel();
    }
}
