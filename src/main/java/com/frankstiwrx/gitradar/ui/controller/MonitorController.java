package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.service.MonitorService;
import com.frankstiwrx.gitradar.ui.view.MonitorView;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.util.Duration;

import java.util.concurrent.Executor;

/** Liga a tela de monitoramento ao serviço; atualiza a tela periodicamente enquanto ela está visível. */
public final class MonitorController {

    private final MonitorService service;
    private final Executor worker;
    private final MonitorView view;
    private final Timeline timer;

    public MonitorController(MonitorService service, Executor worker) {
        this.service = service;
        this.worker = worker;
        this.view = new MonitorView(new Handler());
        this.timer = new Timeline(new KeyFrame(Duration.seconds(5), e -> { if (view.getParent() != null) refresh(); }));
        timer.setCycleCount(Timeline.INDEFINITE);
        timer.play();
        service.notifications().addListener(n -> Platform.runLater(() -> { if (view.getParent() != null) refresh(); }));
    }

    public Node root() {
        return view;
    }

    public void onShow() {
        refresh();
    }

    public void shutdown() {
        timer.stop();
    }

    private void refresh() {
        view.render(service.settings(), service.scheduler(), service.notifications().all());
    }

    private void guarded(Runnable r) {
        try {
            r.run();
        } catch (RuntimeException e) {
            view.error(e.getMessage());
        }
        refresh();
    }

    private final class Handler implements MonitorView.Actions {
        public void toggle() { guarded(() -> { if (service.settings().paused()) service.resume(); else service.pause(); }); }
        public void syncNow(String login) {
            worker.execute(() -> {
                var o = service.syncNow(login, CancellationToken.create());
                Platform.runLater(() -> {
                    service.notifications().post(o.saved() ? com.frankstiwrx.gitradar.service.NotificationCenter.Level.INFO
                                    : com.frankstiwrx.gitradar.service.NotificationCenter.Level.WARN,
                            o.saved() ? I18n.t("monitor_controller.manual_ok", login) : I18n.t("monitor_controller.manual_fail", login, String.join("; ", o.problems())));
                    refresh();
                });
            });
        }
        public void cancel() { service.scheduler().cancelCurrent(); refresh(); }
        public void addProfile(String l) { guarded(() -> service.addProfile(l)); }
        public void removeProfile(String l) { guarded(() -> service.removeProfile(l)); }
        public void favoriteProfile(String l, boolean f) { guarded(() -> service.favoriteProfile(l, f)); }
        public void primary(String l) { guarded(() -> service.setPrimary(l)); }
        public void addRepo(String n) { guarded(() -> service.addRepo(n)); }
        public void removeRepo(String n) { guarded(() -> service.removeRepo(n)); }
        public void favoriteRepo(String n, boolean f) { guarded(() -> service.favoriteRepo(n, f)); }
        public void interval(int m) { guarded(() -> service.setInterval(m)); }
        public void clearNotifications() { service.notifications().clear(); refresh(); }
    }
}
