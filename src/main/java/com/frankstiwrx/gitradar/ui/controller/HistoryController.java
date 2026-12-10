package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.model.SyncFailure;
import com.frankstiwrx.gitradar.repository.LoadResult;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import com.frankstiwrx.gitradar.service.EventService;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.ui.view.EventsPanel;
import com.frankstiwrx.gitradar.export.EventExporter;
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
        view.showLoading("Lendo o histórico local…", "");
        worker.execute(() -> {
            try {
                LoadResult<Snapshot> snaps = repository.list(user.id());
                LoadResult<SyncFailure> fails = repository.failures(user.id(), user.login());
                LoadResult<ConnectionEvent> evs = events.load(user.id());
                boolean enough = snaps.items().stream().filter(Snapshot::connectionsUsable).count() >= 2;
                ifCurrent(user, () -> {
                    view.showData(user.login(), snaps.items(), snaps.corrupt(), fails.items());
                    panel.show(evs.items(), enough, evs.hasCorruption() ? "O arquivo de eventos está ilegível e foi preservado sem alterações." : null);
                    if (sync.isRunning()) view.updateProgressOrShow("Sincronização em andamento…");
                });
            } catch (RuntimeException e) {
                ifCurrent(user, () -> view.showError(com.frankstiwrx.gitradar.ui.component.Banner.Level.ERROR,
                        "Não foi possível ler o histórico", e.getMessage()));
            }
        });
    }

    private void exportEvents(String format, List<ConnectionEvent> list) {
        GitHubUser u = context.current();
        if (u == null) return;
        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar alterações de conexões");
        fc.setInitialFileName(u.login() + "-alteracoes." + format);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(format.toUpperCase(), "*." + format));
        var file = fc.showSaveDialog(view.getScene().getWindow());
        if (file == null) return;
        worker.execute(() -> {
            try {
                String content = format.equals("csv") ? EventExporter.csv(list) : EventExporter.json(u.login(), list);
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
                Platform.runLater(() -> new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.INFORMATION,
                        list.size() + " evento(s) gravados em " + file).showAndWait());
            } catch (Exception e) {
                Platform.runLater(() -> new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR,
                        "Não foi possível exportar: " + e.getMessage()).showAndWait());
            }
        });
    }
}
