package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.service.SyncService;
import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Dispara a sincronização manual fora da thread gráfica e notifica as telas interessadas (Dashboard, Histórico). */
public final class SyncController {

    private static final Logger LOG = LoggerFactory.getLogger(SyncController.class);

    public interface Listener {
        /** @param message nulo quando a sincronização não está em andamento */
        void onProgress(String login, String message);

        void onFinished(String login, SyncService.Outcome outcome);
    }

    private final SyncService service;
    private final Executor worker;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private CancellationToken current;
    private String currentLogin;

    public SyncController(SyncService service, Executor worker) {
        this.service = service;
        this.worker = worker;
    }

    public void addListener(Listener l) {
        listeners.add(l);
    }

    /** Thread da interface. */
    public boolean isRunning() {
        return current != null;
    }

    public String runningLogin() {
        return currentLogin;
    }

    public void start(String login) {
        if (current != null) {
            return;
        }
        CancellationToken token = CancellationToken.create();
        current = token;
        currentLogin = login;
        listeners.forEach(l -> l.onProgress(login, I18n.t("sync_controller.iniciando_sincronizacao")));
        worker.execute(() -> {
            SyncService.Outcome outcome;
            try {
                outcome = service.sync(login, token, msg -> Platform.runLater(() -> {
                    if (current == token) listeners.forEach(l -> l.onProgress(login, msg));
                }));
            } catch (RuntimeException e) {
                LOG.error("Erro inesperado na sincronização", e);
                outcome = new SyncService.Outcome(null, false, List.of(I18n.t("sync_controller.unexpected", e.getMessage())));
            }
            SyncService.Outcome result = outcome;
            Platform.runLater(() -> {
                current = null;
                currentLogin = null;
                listeners.forEach(l -> l.onProgress(login, null));
                listeners.forEach(l -> l.onFinished(login, result));
            });
        });
    }

    public void cancel() {
        if (current != null) {
            current.cancel();
        }
    }
}
