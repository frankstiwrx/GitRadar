package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis.Category;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalyzer;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.export.ConnectionExporter;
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
            return "Número de contas não informado pela API; estimativa indisponível.";
        }
        int pages = Math.max(1, (int) Math.ceil(u.followers() / 100.0)) + Math.max(1, (int) Math.ceil(u.following() / 100.0));
        return "Este perfil tem " + u.followers() + " seguidores e " + u.following() + " seguindo: ≈ " + pages + " requisição(ões).";
    }

    private void collect() {
        GitHubUser u = user != null ? user : context.current();
        if (u == null) {
            return;
        }
        view.showLoading("Consultando seguidores e contas seguidas de @" + u.login() + "…", this::cancel);
        CompletableFuture<Dataset<AccountRef>> f = hub.followers(u.login(), false);
        CompletableFuture<Dataset<AccountRef>> g = hub.following(u.login(), false);
        f.thenCombine(g, (a, b) -> new Dataset[]{a, b}).whenComplete((pair, err) -> ifCurrent(u, () -> {
            if (err != null) {
                Throwable c = err instanceof CompletionException && err.getCause() != null ? err.getCause() : err;
                if (c instanceof OperationCancelledException) {
                    view.showReady(u.login(), estimate(u), false);
                } else {
                    view.showFailure("Não foi possível carregar as conexões", c.getMessage(), true);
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
                f.complete() ? "" : "Seguidores: " + f.result().incompleteReason(),
                g.complete() ? "" : "Seguindo: " + g.result().incompleteReason());
    }

    private void cancel() {
        GitHubUser u = user != null ? user : context.current();
        if (u != null) {
            hub.cancel(u.login());
        }
    }

    private void export(Category category, String format) {
        var accounts = view.currentList(category);
        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar " + category.label());
        fc.setInitialFileName(view.login() + "-" + category.name().toLowerCase().replace('_', '-') + "." + format);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(format.toUpperCase(), "*." + format));
        var file = fc.showSaveDialog(view.getScene().getWindow());
        if (file == null) {
            return;
        }
        Path path = file.toPath();
        String login = view.login();
        worker.execute(() -> {
            try {
                String content = format.equals("csv") ? ConnectionExporter.csv(accounts)
                        : ConnectionExporter.json(login, category.label(), accounts);
                ConnectionExporter.write(path, content);
                Platform.runLater(() -> info("Exportação concluída", accounts.size() + " conta(s) gravadas em " + path));
            } catch (Exception e) {
                Platform.runLater(() -> new Alert(Alert.AlertType.ERROR, "Não foi possível exportar: " + e.getMessage()).showAndWait());
            }
        });
    }

    private void info(String title, String text) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, text);
        a.setHeaderText(title);
        a.initOwner(view.getScene().getWindow());
        a.showAndWait();
    }
}
