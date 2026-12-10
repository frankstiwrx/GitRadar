package com.frankstiwrx.gitradar.ui.view;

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
        super("Conexões");
        this.actions = actions;
        order.setConverter(new javafx.util.StringConverter<>() {
            public String toString(ConnectionAnalyzer.Order o) { return o == null ? "" : o.label(); }
            public ConnectionAnalyzer.Order fromString(String s) { return null; }
        });
        order.setValue(ConnectionAnalyzer.Order.LOGIN_ASC);
        search.setPromptText("Buscar por username");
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
        Button csv = new Button("Exportar…");
        csv.setOnAction(e -> actions.export().accept(selected, ""));
        Button json = new Button();
        json.setVisible(false);
        json.setManaged(false);
        Region g = new Region();
        HBox.setHgrow(g, Priority.ALWAYS);
        HBox toolbar = new HBox(8, search, order, g, csv, json);
        toolbar.getStyleClass().add("toolbar");
        list.setCellFactory(lv -> new UserListCell(actions.open()));
        list.setPlaceholder(new Label("Nenhuma conta nesta categoria."));
        VBox.setVgrow(list, Priority.ALWAYS);
        count.getStyleClass().add("note");
        body.getChildren().addAll(bannerHost, cardRow, toolbar, list, count);
        showNoProfile();
    }

    public void showNoProfile() {
        setSubtitle("");
        showEmpty("Nenhum perfil selecionado", "Consulte um perfil no Dashboard para analisar seguidores e contas seguidas.");
    }

    /** Estado inicial: aguardando o usuário iniciar a coleta (manual por causa do limite da API). */
    public void showReady(String login, String estimate, boolean hasToken) {
        this.login = login;
        setSubtitle("@" + login);
        VBox box = new VBox(12);
        box.getStyleClass().add("state-box");
        Label t = new Label("Conexões ainda não carregadas");
        t.getStyleClass().add("state-title");
        Label d = new Label("Listar seguidores e contas seguidas exige várias requisições à API (100 contas por página). "
                + estimate + " A coleta só inicia quando você pedir e pode ser cancelada.");
        d.getStyleClass().add("state-text");
        d.setWrapText(true);
        d.setMaxWidth(520);
        Button go = new Button("Carregar conexões");
        go.getStyleClass().add("button-primary");
        go.setOnAction(e -> actions.load().run());
        box.getChildren().addAll(new RadarLogo(64), t, d, go);
        showContent(box);
    }

    public void showLoading(String text, Runnable cancel) {
        VBox box = new VBox(12);
        box.getStyleClass().add("state-box");
        Button c = new Button("Cancelar");
        c.setOnAction(e -> cancel.run());
        Label l = new Label(text);
        l.getStyleClass().add("state-text");
        box.getChildren().addAll(StateBox.loading("Coletando conexões…", ""), l, c);
        showContent(box);
    }

    public void showFailure(String title, String text, boolean offerRetry) {
        VBox box = new VBox(12, new Banner(Banner.Level.ERROR, title, text));
        if (offerRetry) {
            Button retry = new Button("Tentar novamente");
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
            bannerHost.getChildren().add(new Banner(Banner.Level.WARN, "Coleta incompleta — categorias derivadas indisponíveis",
                    "Conexões mútuas, não seguem de volta e não retribuídos só são calculados com as duas listas completas, "
                            + "para não classificar contas de forma errada. " + followersNote + " " + followingNote));
        }
        for (Category c : Category.values()) {
            MetricCard m = cards.get(c);
            if (c.derived() && !a.definitive()) {
                m.set("—", false, "Indisponível: coleta incompleta");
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
            case FOLLOWERS -> "Seguem o perfil";
            case FOLLOWING -> "Seguidas pelo perfil";
            case MUTUAL -> "Seguem e são seguidas";
            case NOT_FOLLOWING_BACK -> "Seguidas, não seguidoras";
            case NOT_RECIPROCATED -> "Seguidoras não seguidas";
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
        count.setText(selected.label() + ": exibindo " + shown.size() + " de " + base.size() + " conta(s).");
    }

    /** Lista atualmente exibida (para exportação). */
    public List<AccountRef> currentList(Category c) {
        return analysis == null ? List.of() : analysis.of(c);
    }

    public String login() {
        return login;
    }
}
