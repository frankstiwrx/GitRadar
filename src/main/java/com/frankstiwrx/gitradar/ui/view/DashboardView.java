package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.ProfileState;
import com.frankstiwrx.gitradar.ui.component.AvatarView;
import com.frankstiwrx.gitradar.ui.component.Banner;
import com.frankstiwrx.gitradar.ui.component.MetricCard;
import com.frankstiwrx.gitradar.ui.component.StateBox;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.ZoneId;
import java.util.function.Consumer;

/** Tela do dashboard: busca por username e exibição passiva do estado do perfil. Sem lógica de rede. */
public final class DashboardView extends VBox {

    public record Actions(Consumer<String> search, Runnable refresh, Runnable openProfile) {
    }

    private final Actions actions;
    private final TextField searchField = new TextField();
    private final Button searchButton = new Button("Consultar");
    private final StackPane stateHost = new StackPane();
    private final VBox changesHost = new VBox();
    private final ZoneId zone = ZoneId.systemDefault();

    public DashboardView(Actions actions, String prefill) {
        this.actions = actions;
        getStyleClass().add("page");
        setSpacing(18);

        Label title = new Label("Dashboard");
        title.getStyleClass().add("text-title");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);

        searchField.setPromptText("Username do GitHub");
        if (prefill != null) {
            searchField.setText(prefill);
        }
        searchField.setOnAction(e -> submit());
        searchButton.getStyleClass().add("button-primary");
        searchButton.setOnAction(e -> submit());
        HBox search = new HBox(searchField, searchButton);
        search.getStyleClass().add("search-bar");

        HBox header = new HBox(12, title, grow, search);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("page-header");

        ScrollPane scroll = new ScrollPane(new VBox(18, stateHost, changesHost));
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().addAll(header, scroll);

        showIdle();
    }

    private void submit() {
        actions.search().accept(searchField.getText());
    }

    public void showIdle() {
        setContent(StateBox.empty("Nenhum perfil consultado",
                "Digite um username público do GitHub e pressione Enter para ver o perfil e as métricas."));
    }

    public void render(ProfileState state) {
        if (!(state instanceof ProfileState.Loaded)) {
            setChanges(null);
        }
        switch (state) {
            case ProfileState.Loading l -> setContent(StateBox.loading("Consultando @" + l.username() + "…",
                    "Buscando dados na API pública do GitHub."));
            case ProfileState.Loaded ok -> setContent(profile(ok));
            case ProfileState.Failed f -> setContent(failure(f));
        }
    }

    /** Bloco de alterações recentes exibido abaixo do perfil (vazio quando não há perfil). */
    public void setChanges(Node node) {
        changesHost.getChildren().setAll(node == null ? new javafx.scene.layout.Region() : node);
    }

    private void setContent(Node node) {
        stateHost.getChildren().setAll(node);
    }

    private Node failure(ProfileState.Failed f) {
        String title = switch (f.kind()) {
            case INVALID_INPUT -> "Username inválido";
            case NOT_FOUND -> "Perfil não encontrado";
            case RATE_LIMIT -> "Limite de requisições atingido";
            case AUTHENTICATION -> "Falha de autenticação";
            case NETWORK -> "Não foi possível falar com o GitHub";
            case INVALID_RESPONSE -> "Resposta inesperada do GitHub";
            case OTHER -> "Não foi possível consultar o perfil";
        };
        Banner.Level level = f.kind() == ProfileState.FailureKind.RATE_LIMIT || f.kind() == ProfileState.FailureKind.INVALID_INPUT
                ? Banner.Level.WARN : Banner.Level.ERROR;
        return new Banner(level, title, f.message());
    }

    private Node profile(ProfileState.Loaded ok) {
        GitHubUser u = ok.user();

        AvatarView avatar = new AvatarView(96);
        avatar.show(u.login(), u.avatarUrl());

        Label name = new Label(u.name() != null && !u.name().isBlank() ? u.name() : u.login());
        name.getStyleClass().add("profile-name");
        Label login = new Label("@" + u.login());
        login.getStyleClass().add("profile-login");
        Label bio = new Label(u.bio() == null || u.bio().isBlank() ? "Sem biografia pública." : u.bio().strip());
        bio.getStyleClass().add("profile-bio");
        bio.setWrapText(true);

        FlowPane chips = new FlowPane(8, 6);
        chips.getChildren().add(chip("Empresa: " + Formatters.orUnavailable(u.company())));
        chips.getChildren().add(chip("Local: " + Formatters.orUnavailable(u.location())));
        chips.getChildren().add(chip("Conta criada em " + Formatters.date(u.createdAt(), zone)));
        if (u.type() != null && !u.type().equals("User")) {
            chips.getChildren().add(chip("Tipo: " + u.type()));
        }

        Button open = new Button("Abrir no GitHub");
        open.setOnAction(e -> actions.openProfile().run());
        Button refresh = new Button("Atualizar");
        refresh.setOnAction(e -> actions.refresh().run());
        HBox buttons = new HBox(8, open, refresh);

        VBox info = new VBox(6, name, login, bio, chips, buttons);
        info.setPadding(new Insets(0, 0, 0, 4));
        HBox.setHgrow(info, Priority.ALWAYS);
        HBox top = new HBox(18, avatar, info);
        top.getStyleClass().addAll("card");
        top.setAlignment(Pos.TOP_LEFT);

        FlowPane metrics = new FlowPane(14, 14);
        metrics.getChildren().addAll(
                metric("Seguidores", u.followers(), "metric-green", "Contas que seguem este perfil"),
                metric("Seguindo", u.following(), "metric-blue", "Contas seguidas por este perfil"),
                metric("Repositórios públicos", u.publicRepos(), "metric-blue", "Total informado pelo perfil"));

        metrics.getChildren().forEach(n -> ((Region) n).setPrefWidth(230));
        Label sync = new Label("Última sincronização: " + Formatters.dateTime(ok.syncedAt(), zone));
        sync.getStyleClass().add("sync-line");
        Label note = new Label("Os valores refletem a consulta atual à API pública do GitHub. "
                + "O histórico é construído a partir das sincronizações manuais.");
        note.getStyleClass().add("note");

        VBox box = new VBox(18, top, metrics, sync, note);
        box.setFillWidth(true);
        return box;
    }

    private static MetricCard metric(String title, Integer value, String accent, String hint) {
        MetricCard c = new MetricCard(title, accent);
        c.set(Formatters.count(value), value != null, value != null ? hint : "Não informado pela API");
        return c;
    }

    private static Node chip(String text) {
        Label l = new Label(text);
        HBox h = new HBox(l);
        h.getStyleClass().add("chip");
        return h;
    }
}
