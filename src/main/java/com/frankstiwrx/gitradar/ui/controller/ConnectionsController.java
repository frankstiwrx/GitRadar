package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis.Category;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalyzer;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.model.AccountRef;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileDataHub;
import com.frankstiwrx.gitradar.service.ProfileDataHub.Dataset;
import com.frankstiwrx.gitradar.ui.view.ConnectionsView;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.stage.FileChooser;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/** Coleta manual de seguidores e contas seguidas (via cache compartilhado) e exportação das listas. */
public final class ConnectionsController extends ProfileScreenController {

    private final ProfileDataHub hub;
    private final Executor worker;
    private final ConnectionsView view;
    private GitHubUser user;

    public ConnectionsController(ProfileContext context, ProfileDataHub hub, Executor worker, HostServices host) {
        super(context, host);
        this.hub = hub;
        this.worker = worker;
        this.view = new ConnectionsView(new ConnectionsView.Actions(this::collect, this::cancel,
                a -> openUrl(a.htmlUrl(), a.login()), this::export));
    }

    @Override
    public Node root() {
        return view;
    }

    @Override
    protected void showNoProfile() {
        view.showNoProfile();
    }

    @Override
    protected void load(GitHubUser u) {
        this.user = u;
        Optional<Dataset<AccountRef>> f = hub.cached("followers", u.login());
        Optional<Dataset<AccountRef>> g = hub.cached("following", u.login());
        if (f.isPresent() && g.isPresent()) {
            show(u, f.get(), g.get());
        } else if (hub.inFlight("followers", u.login()) || hub.inFlight("following", u.login())) {
            collect();
        } else {
            view.showReady(u.login(), estimate(u), false);
        }
    }

    private static String estimate(GitHubUser u) {
        if (u.followers() == null || u.following() == null) {
            return I18n.t("connections_controller.numero_de_contas_nao_informado");
        }
        int pages = Math.max(1, (int) Math.ceil(u.followers() / 100.0)) + Math.max(1, (int) Math.ceil(u.following() / 100.0));
        return I18n.t("connections_controller.estimate", u.followers(), u.following(), pages);
    }

    private void collect() {
        GitHubUser u = user != null ? user : context.current();
        if (u == null) {
            return;
        }
        view.showLoading(I18n.t("connections_controller.loading", u.login()), this::cancel);
        CompletableFuture<Dataset<AccountRef>> f = hub.followers(u.login(), false);
        CompletableFuture<Dataset<AccountRef>> g = hub.following(u.login(), false);
        f.thenCombine(g, (a, b) -> new Dataset[]{a, b}).whenComplete((pair, err) -> ifCurrent(u, () -> {
            if (err != null) {
                Throwable c = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                if (c instanceof OperationCancelledException) {
                    view.showReady(u.login(), estimate(u), false);
                } else {
                    view.showFailure(I18n.t("connections_controller.nao_foi_possivel_carregar_as"), c.getMessage(), true);
                }
                return;
            }
            @SuppressWarnings("unchecked") Dataset<AccountRef> a = pair[0];
            @SuppressWarnings("unchecked") Dataset<AccountRef> b = pair[1];
            show(u, a, b);
        }));
    }

    private void show(GitHubUser u, Dataset<AccountRef> f, Dataset<AccountRef> g) {
        ConnectionAnalysis a = ConnectionAnalyzer.analyze(f.result().items(), f.complete(), g.result().items(), g.complete());
        view.showAnalysis(u.login(), a,
                f.complete() ? "" : I18n.t("connections_controller.followers_incomplete", f.result().incompleteReason()),
                g.complete() ? "" : I18n.t("connections_controller.following_incomplete", g.result().incompleteReason()));
    }

    private void cancel() {
        GitHubUser u = user != null ? user : context.current();
        if (u != null) {
            hub.cancel(u.login());
        }
    }

    private void export(Category category, String format) {
        var accounts = view.currentList(category);
        String login = view.login();
        boolean complete = view.definitive();
        com.frankstiwrx.gitradar.ui.ExportSupport.save(view.getScene().getWindow(),
                login + "-" + category.name().toLowerCase().replace('_', '-'),
                com.frankstiwrx.gitradar.export.Reports.accounts(login, category.label(), accounts, complete), worker);
    }

    private void info(String title, String text) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, text);
        a.setHeaderText(title);
        a.initOwner(view.getScene().getWindow());
        a.showAndWait();
    }
}
