package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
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

    private final String ALL_LANGS = I18n.t("repositories_view.all_langs");
    private final String NO_LANG = I18n.t("repositories_view.no_lang");

    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();
    private final TextField search = new TextField();
    private final ComboBox<String> language = new ComboBox<>();
    private final ComboBox<RepoFilter.Kind> kind = new ComboBox<>(FXCollections.observableArrayList(RepoFilter.Kind.values()));
    private final ComboBox<RepoSort> sort = new ComboBox<>(FXCollections.observableArrayList(RepoSort.values()));
    private final ToggleButton desc = new ToggleButton(I18n.t("repositories_view.decrescente"));
    private final CheckBox includeForks = new CheckBox(I18n.t("repositories_view.incluir_forks_nas_metricas"));
    private final CheckBox includeArchived = new CheckBox(I18n.t("repositories_view.incluir_arquivados_nas_metricas"));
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
        super(I18n.t("common.repositorios"));
        this.actions = actions;
        Button refresh = new Button(I18n.t("common.atualizar"));
        refresh.setOnAction(e -> actions.refresh().run());
        actions().getChildren().add(refresh);

        search.setPromptText(I18n.t("repositories_view.buscar_por_nome_ou_descricao"));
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

        HBox toolbar = new HBox(8, search, language, kind, new Label(I18n.t("repositories_view.ordenar_por")), sort, desc);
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
        showEmpty(I18n.t("common.nenhum_perfil_selecionado"), I18n.t("repositories_view.consulte_um_perfil_no_dashboard"));
    }

    public void showFailure(String title, String text) {
        showError(Banner.Level.ERROR, title, text);
    }

    /** @param complete false quando a coleta foi interrompida: totais não são definitivos */
    public void showData(String login, List<RepoInfo> repos, boolean complete, String incompleteReason) {
        this.all = repos;
        this.complete = complete;
        this.incompleteReason = incompleteReason;
        setSubtitle(I18n.t("repositories_view.subtitle", "@" + login));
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
            statsBox.getChildren().add(new Banner(Banner.Level.WARN, I18n.t("repositories_view.coleta_incompleta_totais_parciais"),
                    I18n.t("repositories_view.partial_banner", incompleteReason == null ? "" : incompleteReason)));
        }
        String partial = complete ? "" : I18n.t("repositories_view.parcial");
        FlowPane cards = new FlowPane(14, 14);
        cards.getChildren().addAll(
                card(I18n.t("repositories_view.card_repos", partial), String.valueOf(s.total()), "metric-blue", I18n.t("repositories_view.publicos_no_escopo_selecionado")),
                card(I18n.t("common.originais"), String.valueOf(s.originals()), "metric-green", I18n.t("repositories_view.nao_sao_forks")),
                card(I18n.t("common.forks_2"), String.valueOf(s.forks()), "metric-blue", I18n.t("repositories_view.derivados_de_outros_repositorios")),
                card(I18n.t("common.arquivados"), String.valueOf(s.archived()), "metric-blue", I18n.t("repositories_view.somente_leitura_no_github")),
                card(I18n.t("repositories_view.card_stars_orig", partial), Formatters.count((int) Math.min(Integer.MAX_VALUE, s.starsOriginals())),
                        "metric-green", I18n.t("repositories_view.dos_repositorios_nao_sao_estrelas")),
                card(I18n.t("repositories_view.estrelas_dos_forks"), Formatters.count((int) Math.min(Integer.MAX_VALUE, s.starsForks())),
                        "metric-blue", I18n.t("repositories_view.total_all", s.starsTotal())),
                card(I18n.t("repositories_view.forks_recebidos_originais"), Formatters.count((int) Math.min(Integer.MAX_VALUE, s.forksReceivedOriginals())),
                        "metric-blue", I18n.t("repositories_view.total_with_forks", s.forksReceivedTotal())));
        for (Node n : cards.getChildren()) {
            ((Region) n).setPrefWidth(166);
            ((Region) n).setMinWidth(150);
        }
        statsBox.getChildren().add(new HBox(16, includeForks, includeArchived));
        statsBox.getChildren().add(cards);
        if (s.unknownCounters() > 0) {
            statsBox.getChildren().add(new Label(I18n.t("repositories_view.unknown_counters", s.unknownCounters())));
            statsBox.getChildren().get(statsBox.getChildren().size() - 1).getStyleClass().add("note");
        }

        HBox lists = new HBox(14, topList(I18n.t("repositories_view.mais_populares_estrelas"), s.mostPopular(),
                r -> Formatters.count(r.stars()) + " ★"),
                topList(I18n.t("repositories_view.atualizados_recentemente_push"), s.recentlyUpdated(),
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
            Label l = new Label(I18n.t("repositories_view.sem_dados_para_exibir"));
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
                .map(e -> new BarList.Row(e.getKey(), e.getValue(), I18n.t("repositories_view.repo_n", e.getValue()))).toList();
        Node content = rows.isEmpty() ? note(I18n.t("repositories_view.nenhuma_linguagem_principal_detectada")) : new BarList(rows, "bar-blue");
        return new SectionCard(I18n.t("repositories_view.linguagens_principais_no_de_repositorios"), content);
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
        count.setText(I18n.t("repositories_view.showing", rows.size(), all.size(), complete ? "." : I18n.t("repositories_view.lista_parcial")));
    }

    @SuppressWarnings("unchecked")
    private void buildTable() {
        table.setItems(rows);
        table.setPlaceholder(new Label(I18n.t("repositories_view.nenhum_repositorio_corresponde_aos_filtros")));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                col(I18n.t("common.nome"), 190, r -> r.name(), false),
                col(I18n.t("common.tipo"), 110, r -> (r.fork() ? I18n.t("repositories_view.fork") : I18n.t("repositories_view.original")) + (r.archived() ? I18n.t("repositories_view.arquivado") : ""), false),
                col(I18n.t("repositories_view.descricao"), 280, r -> r.description() == null ? "-" : r.description(), false),
                col(I18n.t("repositories_view.linguagem"), 110, r -> r.language() == null || r.language().isBlank() ? "-" : r.language(), false),
                col(I18n.t("common.estrelas_2"), 80, r -> Formatters.count(r.stars()), true),
                col(I18n.t("common.forks_2"), 70, r -> Formatters.count(r.forks()), true),
                col(I18n.t("repositories_view.issues_abertas"), 110, r -> Formatters.count(r.openIssues()), true),
                col(I18n.t("common.criacao"), 95, r -> Formatters.dateOrDash(r.createdAt(), zone), false),
                col(I18n.t("common.atualizacao"), 95, r -> Formatters.dateOrDash(r.updatedAt(), zone), false),
                col(I18n.t("common.ultimo_push"), 95, r -> Formatters.dateOrDash(r.pushedAt(), zone), false),
                col(I18n.t("repositories_view.licenca"), 100, r -> r.license() == null ? "-" : r.license(), false));
        table.setRowFactory(tv -> {
            TableRow<RepoInfo> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    actions.open().accept(row.getItem());
                }
            });
            return row;
        });
        Tooltip.install(table, new Tooltip(I18n.t("repositories_view.table_tooltip")));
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
