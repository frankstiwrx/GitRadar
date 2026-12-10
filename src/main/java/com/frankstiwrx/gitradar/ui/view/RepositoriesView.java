package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.analytics.*;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.ui.component.*;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Tela de repositórios: indicadores, filtros e tabela virtualizada. Sem lógica de rede. */
public final class RepositoriesView extends ScreenFrame {

    public record Actions(Runnable refresh, Consumer<RepoInfo> open) {
    }

    private static final String ALL_LANGS = "Todas as linguagens";
    private static final String NO_LANG = "Sem linguagem detectada";

    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();
    private final TextField search = new TextField();
    private final ComboBox<String> language = new ComboBox<>();
    private final ComboBox<RepoFilter.Kind> kind = new ComboBox<>(FXCollections.observableArrayList(RepoFilter.Kind.values()));
    private final ComboBox<RepoSort> sort = new ComboBox<>(FXCollections.observableArrayList(RepoSort.values()));
    private final ToggleButton desc = new ToggleButton("Decrescente");
    private final CheckBox includeForks = new CheckBox("Incluir forks nas métricas");
    private final CheckBox includeArchived = new CheckBox("Incluir arquivados nas métricas");
    private final TableView<RepoInfo> table = new TableView<>();
    private final ObservableList<RepoInfo> rows = FXCollections.observableArrayList();
    private final Label count = new Label();
    private final VBox statsBox = new VBox(16);
    private final VBox root = new VBox(14);
    private List<RepoInfo> all = List.of();
    private boolean complete = true;
    private String incompleteReason;
    private boolean updating;

    public RepositoriesView(Actions actions) {
        super("Repositórios");
        this.actions = actions;
        Button refresh = new Button("Atualizar");
        refresh.setOnAction(e -> actions.refresh().run());
        actions().getChildren().add(refresh);

        search.setPromptText("Buscar por nome ou descrição");
        kind.setConverter(new javafx.util.StringConverter<>() {
            public String toString(RepoFilter.Kind k) { return k == null ? "" : k.label(); }
            public RepoFilter.Kind fromString(String s) { return null; }
        });
        sort.setConverter(new javafx.util.StringConverter<>() {
            public String toString(RepoSort k) { return k == null ? "" : k.label(); }
            public RepoSort fromString(String s) { return null; }
        });
        desc.setMinWidth(110);
        kind.setValue(RepoFilter.Kind.ALL);
        sort.setValue(RepoSort.PUSHED);
        desc.setSelected(true);
        language.setPrefWidth(190);
        Runnable apply = this::applyFilters;
        search.textProperty().addListener((o, a, b) -> apply.run());
        language.valueProperty().addListener((o, a, b) -> apply.run());
        kind.valueProperty().addListener((o, a, b) -> apply.run());
        sort.valueProperty().addListener((o, a, b) -> apply.run());
        desc.setOnAction(e -> apply.run());
        includeForks.setSelected(true);
        includeArchived.setSelected(true);
        includeForks.setOnAction(e -> renderStats());
        includeArchived.setOnAction(e -> renderStats());

        HBox toolbar = new HBox(8, search, language, kind, new Label("Ordenar por"), sort, desc);
        toolbar.getStyleClass().add("toolbar");
        toolbar.getChildren().stream().filter(n -> n instanceof Label).forEach(n -> n.getStyleClass().add("text-muted"));

        buildTable();
        count.getStyleClass().add("note");
        VBox.setVgrow(table, Priority.ALWAYS);
        table.setMinHeight(420);
        VBox tableBox = new VBox(8, toolbar, table, count);
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(statsBox, tableBox);
        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollNode = scroll;
        showNoProfile();
    }

    private final ScrollPane scrollNode;

    public void showNoProfile() {
        setSubtitle("");
        showEmpty("Nenhum perfil selecionado", "Consulte um perfil no Dashboard para analisar seus repositórios públicos.");
    }

    public void showFailure(String title, String text) {
        showError(Banner.Level.ERROR, title, text);
    }

    /** @param complete false quando a coleta foi interrompida: totais não são definitivos */
    public void showData(String login, List<RepoInfo> repos, boolean complete, String incompleteReason) {
        this.all = repos;
        this.complete = complete;
        this.incompleteReason = incompleteReason;
        setSubtitle("@" + login + " · repositórios públicos próprios");
        updating = true;
        List<String> langs = new ArrayList<>();
        langs.add(ALL_LANGS);
        langs.addAll(RepoAnalytics.languagesOf(repos));
        langs.add(NO_LANG);
        language.setItems(FXCollections.observableArrayList(langs));
        language.setValue(ALL_LANGS);
        updating = false;
        renderStats();
        applyFilters();
        showContent(scrollNode);
    }

    private void renderStats() {
        RepoStats s = RepoAnalytics.stats(all, includeForks.isSelected(), includeArchived.isSelected());
        statsBox.getChildren().clear();
        if (!complete) {
            statsBox.getChildren().add(new Banner(Banner.Level.WARN, "Coleta incompleta — totais parciais",
                    "Os valores abaixo consideram apenas os repositórios obtidos e não são definitivos. "
                            + (incompleteReason == null ? "" : incompleteReason)));
        }
        String partial = complete ? "" : " (parcial)";
        FlowPane cards = new FlowPane(14, 14);
        cards.getChildren().addAll(
                card("Repositórios" + partial, String.valueOf(s.total()), "metric-blue", "Públicos, no escopo selecionado"),
                card("Originais", String.valueOf(s.originals()), "metric-green", "Não são forks"),
                card("Forks", String.valueOf(s.forks()), "metric-blue", "Derivados de outros repositórios"),
                card("Arquivados", String.valueOf(s.archived()), "metric-blue", "Somente leitura no GitHub"),
                card("Estrelas (originais)" + partial, Formatters.count((int) Math.min(Integer.MAX_VALUE, s.starsOriginals())),
                        "metric-green", "Dos repositórios; não são estrelas do perfil"),
                card("Estrelas dos forks", Formatters.count((int) Math.min(Integer.MAX_VALUE, s.starsForks())),
                        "metric-blue", "Total geral: " + s.starsTotal()),
                card("Forks recebidos (originais)", Formatters.count((int) Math.min(Integer.MAX_VALUE, s.forksReceivedOriginals())),
                        "metric-blue", "Total com forks: " + s.forksReceivedTotal()));
        for (Node n : cards.getChildren()) {
            ((Region) n).setPrefWidth(166);
            ((Region) n).setMinWidth(150);
        }
        statsBox.getChildren().add(new HBox(16, includeForks, includeArchived));
        statsBox.getChildren().add(cards);
        if (s.unknownCounters() > 0) {
            statsBox.getChildren().add(new Label(s.unknownCounters() + " repositório(s) sem contadores informados pela API (não contados como zero nos detalhes)."));
            statsBox.getChildren().get(statsBox.getChildren().size() - 1).getStyleClass().add("note");
        }

        HBox lists = new HBox(14, topList("Mais populares (estrelas)", s.mostPopular(),
                r -> Formatters.count(r.stars()) + " ★"),
                topList("Atualizados recentemente (push)", s.recentlyUpdated(),
                        r -> Formatters.dateOrDash(r.pushedAt(), zone)),
                languageList(s));
        for (Node n : lists.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
            ((Region) n).setPrefWidth(300);
        }
        statsBox.getChildren().add(lists);
    }

    private static MetricCard card(String title, String value, String accent, String hint) {
        MetricCard c = new MetricCard(title, accent);
        c.set(value, true, hint);
        return c;
    }

    private Node topList(String title, List<RepoInfo> repos, Function<RepoInfo, String> detail) {
        VBox box = new VBox(6);
        if (repos.isEmpty()) {
            Label l = new Label("Sem dados para exibir.");
            l.getStyleClass().add("note");
            box.getChildren().add(l);
        }
        for (RepoInfo r : repos) {
            Hyperlink link = new Hyperlink(r.name());
            link.getStyleClass().add("button-link");
            link.setOnAction(e -> actions.open().accept(r));
            Region g = new Region();
            HBox.setHgrow(g, Priority.ALWAYS);
            Label d = new Label(detail.apply(r));
            d.getStyleClass().add("text-muted");
            box.getChildren().add(new HBox(8, link, g, d));
        }
        return new SectionCard(title, box);
    }

    private Node languageList(RepoStats s) {
        List<BarList.Row> rows = s.primaryLanguages().entrySet().stream().limit(6)
                .map(e -> new BarList.Row(e.getKey(), e.getValue(), e.getValue() + " repo(s)")).toList();
        Node content = rows.isEmpty() ? note("Nenhuma linguagem principal detectada.") : new BarList(rows, "bar-blue");
        return new SectionCard("Linguagens principais (nº de repositórios)", content);
    }

    private static Label note(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("note");
        return l;
    }

    private void applyFilters() {
        if (updating) {
            return;
        }
        String lang = language.getValue();
        String langFilter = lang == null || lang.equals(ALL_LANGS) ? null : lang.equals(NO_LANG) ? RepoFilter.NO_LANGUAGE : lang;
        RepoFilter f = new RepoFilter(search.getText(), langFilter, kind.getValue());
        rows.setAll(RepoAnalytics.filterAndSort(all, f, sort.getValue(), desc.isSelected()));
        count.setText("Exibindo " + rows.size() + " de " + all.size() + " repositório(s)"
                + (complete ? "." : " — lista parcial."));
    }

    @SuppressWarnings("unchecked")
    private void buildTable() {
        table.setItems(rows);
        table.setPlaceholder(new Label("Nenhum repositório corresponde aos filtros."));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                col("Nome", 190, r -> r.name(), false),
                col("Tipo", 110, r -> (r.fork() ? "Fork" : "Original") + (r.archived() ? " · Arquivado" : ""), false),
                col("Descrição", 280, r -> r.description() == null ? "—" : r.description(), false),
                col("Linguagem", 110, r -> r.language() == null || r.language().isBlank() ? "—" : r.language(), false),
                col("Estrelas", 80, r -> Formatters.count(r.stars()), true),
                col("Forks", 70, r -> Formatters.count(r.forks()), true),
                col("Issues abertas*", 110, r -> Formatters.count(r.openIssues()), true),
                col("Criação", 95, r -> Formatters.dateOrDash(r.createdAt(), zone), false),
                col("Atualização", 95, r -> Formatters.dateOrDash(r.updatedAt(), zone), false),
                col("Último push", 95, r -> Formatters.dateOrDash(r.pushedAt(), zone), false),
                col("Licença", 100, r -> r.license() == null ? "—" : r.license(), false));
        table.setRowFactory(tv -> {
            TableRow<RepoInfo> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    actions.open().accept(row.getItem());
                }
            });
            return row;
        });
        Tooltip.install(table, new Tooltip("Duplo clique abre o repositório no navegador.\n"
                + "*Issues abertas: a API inclui pull requests abertos nesse contador."));
    }

    private TableColumn<RepoInfo, String> col(String title, double width, Function<RepoInfo, String> value, boolean numeric) {
        TableColumn<RepoInfo, String> c = new TableColumn<>(title);
        c.setPrefWidth(width);
        c.setSortable(false);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(value.apply(cd.getValue())));
        if (numeric) {
            c.setStyle("-fx-alignment: center-right;");
        }
        return c;
    }
}
