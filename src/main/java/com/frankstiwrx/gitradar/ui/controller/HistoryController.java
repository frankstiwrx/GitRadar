package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.model.SyncFailure;
import com.frankstiwrx.gitradar.repository.LoadResult;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import com.frankstiwrx.gitradar.service.EventService;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.ui.view.EventsPanel;
import com.frankstiwrx.gitradar.model.ConnectionEvent;
import javafx.stage.FileChooser;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.List;
import com.frankstiwrx.gitradar.service.SyncService;
import com.frankstiwrx.gitradar.ui.view.HistoryView;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.scene.Node;

import java.util.concurrent.Executor;

/** Carrega o histórico do perfil atual (leitura fora da thread gráfica) e aciona a sincronização manual. */
public final class HistoryController extends ProfileScreenController {

    private final SnapshotRepository repository;
    private final SyncController sync;
    private final Executor worker;
    private final HistoryView view;
    private final EventService events;
    private final EventsPanel panel;

    public HistoryController(ProfileContext context, SnapshotRepository repository, SyncController sync,
                             Executor worker, HostServices host, EventService events) {
        super(context, host);
        this.repository = repository;
        this.sync = sync;
        this.worker = worker;
        this.view = new HistoryView(new HistoryView.Actions(this::startSync, sync::cancel));
        this.events = events;
        this.panel = new EventsPanel(new EventsPanel.Actions(this::exportEvents,
                login -> openUrl(null, login)));
        view.setEventsContent(panel);
        sync.addListener(new SyncController.Listener() {
            @Override
            public void onProgress(String login, String message) {
                if (isCurrentLogin(login)) {
                    if (message == null) view.showProgress(null);
                    else view.updateProgressOrShow(message);
                }
            }

            @Override
            public void onFinished(String login, SyncService.Outcome outcome) {
                GitHubUser u = context.current();
                if (u != null && isShowing()) {
                    forceReload();
                }
            }
        });
    }

    private boolean isCurrentLogin(String login) {
        GitHubUser u = context.current();
        return u != null && u.login().equalsIgnoreCase(login);
    }

    @Override
    public Node root() {
        return view;
    }

    @Override
    protected void showNoProfile() {
        view.showNoProfile();
    }

    private void startSync() {
        GitHubUser u = context.current();
        if (u != null) {
            sync.start(u.login());
        }
    }

    @Override
    protected void load(GitHubUser user) {
        view.showLoading(I18n.t("history_controller.lendo_o_historico_local"), "");
        worker.execute(() -> {
            try {
                LoadResult<Snapshot> snaps = repository.list(user.id());
                LoadResult<SyncFailure> fails = repository.failures(user.id(), user.login());
                LoadResult<ConnectionEvent> evs = events.load(user.id());
                boolean enough = snaps.items().stream().filter(Snapshot::connectionsUsable).count() >= 2;
                ifCurrent(user, () -> {
                    view.showData(user.login(), snaps.items(), snaps.corrupt(), fails.items());
                    panel.show(evs.items(), enough, evs.hasCorruption() ? I18n.t("history_controller.o_arquivo_de_eventos_esta") : null);
                    if (sync.isRunning()) view.updateProgressOrShow(I18n.t("history_controller.sincronizacao_em_andamento"));
                });
            } catch (RuntimeException e) {
                ifCurrent(user, () -> view.showError(com.frankstiwrx.gitradar.ui.component.Banner.Level.ERROR,
                        I18n.t("history_controller.nao_foi_possivel_ler_o"), e.getMessage()));
            }
        });
    }

    private void exportEvents(String format, List<ConnectionEvent> list) {
        GitHubUser u = context.current();
        if (u == null) return;
        com.frankstiwrx.gitradar.ui.ExportSupport.save(view.getScene().getWindow(), u.login() + "-alteracoes",
                com.frankstiwrx.gitradar.export.Reports.events(u.login(), list), worker);
    }
}
