package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.*;
import com.frankstiwrx.gitradar.export.Report;
import com.frankstiwrx.gitradar.export.Reports;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import com.frankstiwrx.gitradar.service.EventService;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileDataHub;
import com.frankstiwrx.gitradar.ui.ExportSupport;
import com.frankstiwrx.gitradar.ui.view.ExportView;
import javafx.application.Platform;
import javafx.scene.Node;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executor;

/** Monta relatórios a partir do cache compartilhado e do histórico local, fora da thread gráfica. */
public final class ExportController {

    private final ProfileContext context;
    private final ProfileDataHub hub;
    private final SnapshotRepository snapshots;
    private final EventService events;
    private final Executor worker;
    private final ExportView view;
    private boolean busy;

    public ExportController(ProfileContext context, ProfileDataHub hub, SnapshotRepository snapshots, EventService events, Executor worker) {
        this.context = context;
        this.hub = hub;
        this.snapshots = snapshots;
        this.events = events;
        this.worker = worker;
        this.view = new ExportView(this::run);
    }

    public Node root() {
        return view;
    }

    public void onShow() {
        GitHubUser u = context.current();
        view.setSubtitleLogin(u == null ? null : u.login());
    }

    private void run(ExportView.Request req) {
        GitHubUser u = context.current();
        if (u == null) {
            view.setBusy(false, I18n.t("export_controller.consulte_um_perfil_no_dashboard"));
            return;
        }
        if (busy) return;
        busy = true;
        view.setBusy(true, I18n.t("export_controller.preparando_relatorio"));
        worker.execute(() -> {
            try {
                Report report = build(u, req);
                Platform.runLater(() -> {
                    view.setBusy(false, report.isEmpty() ? I18n.t("export_controller.o_relatorio_esta_vazio_sem") : "");
                    var window = view.getScene().getWindow();
                    if (req.copy()) ExportSupport.copy(window, report);
                    else ExportSupport.save(window, u.login() + "-" + req.dataset().name().toLowerCase().replace('_', '-'), report, worker);
                });
            } catch (RuntimeException e) {
                Platform.runLater(() -> view.setBusy(false, I18n.t("export_controller.failed", e.getMessage())));
            } finally {
                Platform.runLater(() -> busy = false);
            }
        });
    }

    private Report build(GitHubUser u, ExportView.Request req) {
        String login = u.login();
        var period = req.period();
        return switch (req.dataset()) {
            case PROFILE -> Reports.profile(u);
            case SUMMARY -> {
                var repos = repos(login);
                var ov = events.overview(u.id());
                int ev30 = EventSummary.since(ov.events(), Instant.now().minus(Duration.ofDays(30))).total();
                yield Reports.summary(u, repos == null ? null : repos.result().items(), repos != null && repos.complete(), ev30, ov.lastComplete());
            }
            case REPOS -> {
                var r = repos(login);
                yield Reports.repositories(login, r.result().items(), r.complete());
            }
            case LANGUAGES -> {
                var r = repos(login);
                yield Reports.languages(login, r.result().items(), r.complete());
            }
            case FOLLOWERS, FOLLOWING, MUTUAL, NOT_FOLLOWING_BACK, NOT_RECIPROCATED -> connections(login, req.dataset());
            case EVENTS -> Reports.events(login, events.load(u.id()).items().stream().filter(e -> period.contains(e.detectedAt())).toList());
            case GROWTH -> Reports.growth(login, period.label(), GrowthAnalyzer.growth(snapshots.list(u.id()).items(), period));
            case SNAPSHOTS -> Reports.snapshots(login, GrowthAnalyzer.inPeriod(snapshots.list(u.id()).items(), period));
        };
    }

    private ProfileDataHub.Dataset<RepoInfo> repos(String login) {
        return join(hub.repositories(login, false));
    }

    private Report connections(String login, ExportView.Dataset d) {
        var fo = join(hub.followers(login, false));
        var fg = join(hub.following(login, false));
        var a = ConnectionAnalyzer.analyze(fo.result().items(), fo.complete(), fg.result().items(), fg.complete());
        return switch (d) {
            case FOLLOWERS -> Reports.accounts(login, I18n.t("common.seguidores"), a.followers(), fo.complete());
            case FOLLOWING -> Reports.accounts(login, I18n.t("common.seguindo"), a.following(), fg.complete());
            case MUTUAL -> Reports.accounts(login, ConnectionAnalysis.Category.MUTUAL.label(), a.mutual(), a.definitive());
            case NOT_FOLLOWING_BACK -> Reports.accounts(login, ConnectionAnalysis.Category.NOT_FOLLOWING_BACK.label(), a.notFollowingBack(), a.definitive());
            default -> Reports.accounts(login, ConnectionAnalysis.Category.NOT_RECIPROCATED.label(), a.notReciprocated(), a.definitive());
        };
    }

    private static <T> T join(java.util.concurrent.CompletableFuture<T> f) {
        try {
            return f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new com.frankstiwrx.gitradar.exception.OperationCancelledException();
        } catch (java.util.concurrent.ExecutionException e) {
            Throwable c = e.getCause() == null ? e : e.getCause();
            throw c instanceof RuntimeException re ? re : new IllegalStateException(c);
        }
    }
}
