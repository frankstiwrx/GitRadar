package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis.Category;
import com.frankstiwrx.gitradar.analytics.ConnectionAnalyzer;
import com.frankstiwrx.gitradar.model.AccountRef;
import com.frankstiwrx.gitradar.ui.component.*;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Tela de conexões: cartões por categoria, busca, ordenação, lista virtualizada e exportação. */
public final class ConnectionsView extends ScreenFrame {

    public record Actions(Runnable load, Runnable cancel, Consumer<AccountRef> open,
                          java.util.function.BiConsumer<Category, String> export) {
    }

    private final Actions actions;
    private final Map<Category, MetricCard> cards = new EnumMap<>(Category.class);
    private final TextField search = new TextField();
    private final ComboBox<ConnectionAnalyzer.Order> order =
            new ComboBox<>(FXCollections.observableArrayList(ConnectionAnalyzer.Order.values()));
    private final ListView<AccountRef> list = new ListView<>();
    private final Label count = new Label();
    private final VBox body = new VBox(14);
    private final VBox bannerHost = new VBox();
    private ConnectionAnalysis analysis;

    /** Verdadeiro quando ambas as listas foram coletadas por completo. */
    public boolean definitive() {
        return analysis != null && analysis.definitive();
    }

    private Category selected = Category.FOLLOWERS;
    private String login;

    public ConnectionsView(Actions actions) {
        super(I18n.t("common.conexoes"));
        this.actions = actions;
        order.setConverter(new javafx.util.StringConverter<>() {
            public String toString(ConnectionAnalyzer.Order o) { return o == null ? "" : o.label(); }
            public ConnectionAnalyzer.Order fromString(String s) { return null; }
        });
        order.setValue(ConnectionAnalyzer.Order.LOGIN_ASC);
        search.setPromptText(I18n.t("common.buscar_por_username"));
        search.textProperty().addListener((o, a, b) -> refreshList());
        order.valueProperty().addListener((o, a, b) -> refreshList());

        FlowPane cardRow = new FlowPane(12, 12);
        for (Category c : Category.values()) {
            MetricCard m = new MetricCard(c.label(), c == Category.MUTUAL ? "metric-green" : "metric-blue");
            m.setPrefWidth(160);
            m.getStyleClass().add("selectable");
            m.setOnMouseClicked(e -> select(c));
            cards.put(c, m);
            cardRow.getChildren().add(m);
        }
        Button csv = new Button(I18n.t("common.exportar"));
        csv.setOnAction(e -> actions.export().accept(selected, ""));
        Region g = new Region();
        HBox.setHgrow(g, Priority.ALWAYS);
        HBox toolbar = new HBox(8, search, order, g, csv);
        toolbar.getStyleClass().add("toolbar");
        list.setCellFactory(lv -> new UserListCell(actions.open()));
        list.setPlaceholder(new Label(I18n.t("connections_view.nenhuma_conta_nesta_categoria")));
        VBox.setVgrow(list, Priority.ALWAYS);
        count.getStyleClass().add("note");
        body.getChildren().addAll(bannerHost, cardRow, toolbar, list, count);
        showNoProfile();
    }

    public void showNoProfile() {
        setSubtitle("");
        showEmpty(I18n.t("common.nenhum_perfil_selecionado"), I18n.t("connections_view.consulte_um_perfil_no_dashboard"));
    }

    /** Estado inicial: aguardando o usuário iniciar a coleta (manual por causa do limite da API). */
    public void showReady(String login, String estimate, boolean hasToken) {
        this.login = login;
        setSubtitle("@" + login);
        VBox box = new VBox(12);
        box.getStyleClass().add("state-box");
        Label t = new Label(I18n.t("connections_view.conexoes_ainda_nao_carregadas"));
        t.getStyleClass().add("state-title");
        Label d = new Label(I18n.t("connections_view.hint", estimate));
        d.getStyleClass().add("state-text");
        d.setWrapText(true);
        d.setMaxWidth(520);
        Button go = new Button(I18n.t("connections_view.carregar_conexoes"));
        go.getStyleClass().add("button-primary");
        go.setOnAction(e -> actions.load().run());
        box.getChildren().addAll(new RadarLogo(64), t, d, go);
        showContent(box);
    }

    public void showLoading(String text, Runnable cancel) {
        VBox box = new VBox(12);
        box.getStyleClass().add("state-box");
        Button c = new Button(I18n.t("common.cancelar"));
        c.setOnAction(e -> cancel.run());
        Label l = new Label(text);
        l.getStyleClass().add("state-text");
        box.getChildren().addAll(StateBox.loading(I18n.t("connections_view.coletando_conexoes"), ""), l, c);
        showContent(box);
    }

    public void showFailure(String title, String text, boolean offerRetry) {
        VBox box = new VBox(12, new Banner(Banner.Level.ERROR, title, text));
        if (offerRetry) {
            Button retry = new Button(I18n.t("connections_view.tentar_novamente"));
            retry.setOnAction(e -> actions.load().run());
            box.getChildren().add(retry);
        }
        showContent(box);
    }

    public void showAnalysis(String login, ConnectionAnalysis a, String followersNote, String followingNote) {
        this.login = login;
        this.analysis = a;
        setSubtitle("@" + login);
        bannerHost.getChildren().clear();
        if (!a.definitive()) {
            bannerHost.getChildren().add(new Banner(Banner.Level.WARN, I18n.t("connections_view.coleta_incompleta_categorias_derivadas_indisponiveis"),
                    I18n.t("connections_view.derived_banner", followersNote, followingNote)));
        }
        for (Category c : Category.values()) {
            MetricCard m = cards.get(c);
            if (c.derived() && !a.definitive()) {
                m.set("-", false, I18n.t("connections_view.indisponivel_coleta_incompleta"));
            } else {
                m.set(Formatters.count(a.of(c).size()), true, hint(c));
            }
        }
        if (!a.definitive() && selected.derived()) {
            selected = Category.FOLLOWERS;
        }
        highlight();
        refreshList();
        showContent(body);
    }

    private static String hint(Category c) {
        return switch (c) {
            case FOLLOWERS -> I18n.t("connections_view.seguem_o_perfil");
            case FOLLOWING -> I18n.t("connections_view.seguidas_pelo_perfil");
            case MUTUAL -> I18n.t("connections_view.seguem_e_sao_seguidas");
            case NOT_FOLLOWING_BACK -> I18n.t("connections_view.seguidas_nao_seguidoras");
            case NOT_RECIPROCATED -> I18n.t("connections_view.seguidoras_nao_seguidas");
        };
    }

    private void select(Category c) {
        if (analysis == null || c.derived() && !analysis.definitive()) {
            return;
        }
        selected = c;
        highlight();
        refreshList();
    }

    private void highlight() {
        cards.forEach((c, m) -> {
            m.getStyleClass().remove("selected-card");
            if (c == selected) {
                m.getStyleClass().add("selected-card");
            }
        });
    }

    private void refreshList() {
        if (analysis == null) {
            return;
        }
        List<AccountRef> base = analysis.of(selected);
        List<AccountRef> shown = ConnectionAnalyzer.order(ConnectionAnalyzer.search(base, search.getText()), order.getValue());
        list.setItems(FXCollections.observableArrayList(shown));
        count.setText(I18n.t("connections_view.showing", selected.label(), shown.size(), base.size()));
    }

    /** Lista atualmente exibida (para exportação). */
    public List<AccountRef> currentList(Category c) {
        return analysis == null ? List.of() : analysis.of(c);
    }

    public String login() {
        return login;
    }
}
