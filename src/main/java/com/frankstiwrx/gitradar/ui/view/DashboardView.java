package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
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
    private final Button searchButton = new Button(I18n.t("dashboard_view.consultar"));
    private final StackPane stateHost = new StackPane();
    private final VBox changesHost = new VBox();
    private final ZoneId zone = ZoneId.systemDefault();

    public DashboardView(Actions actions, String prefill) {
        this.actions = actions;
        getStyleClass().add("page");
        setSpacing(18);

        Label title = new Label(I18n.t("common.dashboard"));
        title.getStyleClass().add("text-title");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);

        searchField.setPromptText(I18n.t("dashboard_view.username_do_github"));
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
        setContent(StateBox.empty(I18n.t("dashboard_view.nenhum_perfil_consultado"),
                I18n.t("dashboard_view.digite_um_username_publico_do")));
    }

    public void render(ProfileState state) {
        if (!(state instanceof ProfileState.Loaded)) {
            setChanges(null);
        }
        switch (state) {
            case ProfileState.Loading l -> setContent(StateBox.loading(I18n.t("dashboard_view.loading", l.username()),
                    I18n.t("dashboard_view.buscando_dados_na_api_publica")));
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
            case INVALID_INPUT -> I18n.t("dashboard_view.username_invalido");
            case NOT_FOUND -> I18n.t("dashboard_view.perfil_nao_encontrado");
            case RATE_LIMIT -> I18n.t("dashboard_view.limite_de_requisicoes_atingido");
            case AUTHENTICATION -> I18n.t("dashboard_view.falha_de_autenticacao");
            case NETWORK -> I18n.t("dashboard_view.nao_foi_possivel_falar_com");
            case INVALID_RESPONSE -> I18n.t("dashboard_view.resposta_inesperada_do_github");
            case OTHER -> I18n.t("dashboard_view.nao_foi_possivel_consultar_o");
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
        Label bio = new Label(u.bio() == null || u.bio().isBlank() ? I18n.t("dashboard_view.sem_biografia_publica") : u.bio().strip());
        bio.getStyleClass().add("profile-bio");
        bio.setWrapText(true);

        FlowPane chips = new FlowPane(8, 6);
        chips.getChildren().add(chip(I18n.t("dashboard_view.company", Formatters.orUnavailable(u.company()))));
        chips.getChildren().add(chip(I18n.t("dashboard_view.location", Formatters.orUnavailable(u.location()))));
        chips.getChildren().add(chip(I18n.t("dashboard_view.created", Formatters.date(u.createdAt(), zone))));
        if (u.type() != null && !u.type().equals("User")) {
            chips.getChildren().add(chip(I18n.t("dashboard_view.type", u.type())));
        }

        Button open = new Button(I18n.t("dashboard_view.abrir_no_github"));
        open.setOnAction(e -> actions.openProfile().run());
        Button refresh = new Button(I18n.t("common.atualizar"));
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
                metric(I18n.t("common.seguidores"), u.followers(), "metric-green", I18n.t("dashboard_view.contas_que_seguem_este_perfil")),
                metric(I18n.t("common.seguindo"), u.following(), "metric-blue", I18n.t("dashboard_view.contas_seguidas_por_este_perfil")),
                metric(I18n.t("common.repositorios_publicos"), u.publicRepos(), "metric-blue", I18n.t("dashboard_view.total_informado_pelo_perfil")));

        metrics.getChildren().forEach(n -> ((Region) n).setPrefWidth(230));
        Label sync = new Label(I18n.t("dashboard_view.last_sync", Formatters.dateTime(ok.syncedAt(), zone)));
        sync.getStyleClass().add("sync-line");
        Label note = new Label(I18n.t("dashboard_view.note"));
        note.getStyleClass().add("note");

        VBox box = new VBox(18, top, metrics, sync, note);
        box.setFillWidth(true);
        return box;
    }

    private static MetricCard metric(String title, Integer value, String accent, String hint) {
        MetricCard c = new MetricCard(title, accent);
        c.set(Formatters.count(value), value != null, value != null ? hint : I18n.t("dashboard_view.nao_informado_pela_api"));
        return c;
    }

    private static Node chip(String text) {
        Label l = new Label(text);
        HBox h = new HBox(l);
        h.getStyleClass().add("chip");
        return h;
    }
}
