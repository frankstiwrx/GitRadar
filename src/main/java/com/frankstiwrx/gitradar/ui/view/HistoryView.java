package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.History;
import com.frankstiwrx.gitradar.analytics.SnapshotComparator;
import com.frankstiwrx.gitradar.model.DataStatus;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.model.SyncFailure;
import com.frankstiwrx.gitradar.ui.component.*;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Tela de histórico: sincronização manual, snapshots, evolução, comparação e falhas. */
public final class HistoryView extends ScreenFrame {

    public record Actions(Runnable sync, Runnable cancel) {
    }

    private record Period(String label, Integer days) {
    }

    private record Metric(String label, Function<Snapshot, Long> fn) {
    }

    
    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();
    private final Button syncButton = new Button(I18n.t("common.sincronizar_agora"));
    private final VBox progressHost = new VBox();
    private final TabPane tabs = new TabPane();
    private final VBox snapshotsTab = new VBox(14);
    private final ComboBox<Period> period = new ComboBox<>(FXCollections.observableArrayList(
            new Period(I18n.t("common.todo_o_historico"), null), new Period(I18n.t("common.ultimos_7_dias"), 7), new Period(I18n.t("common.ultimos_30_dias"), 30),
            new Period(I18n.t("common.ultimos_90_dias"), 90), new Period(I18n.t("common.ultimos_180_dias"), 180), new Period(I18n.t("common.ultimo_ano"), 365)));
    private final ComboBox<Metric> metric = new ComboBox<>(FXCollections.observableArrayList(
            new Metric(I18n.t("history_view.seguidores_contagem_do_perfil"), s -> s.followersCount() == null ? null : s.followersCount().longValue()),
            new Metric(I18n.t("history_view.seguindo_contagem_do_perfil"), s -> s.followingCount() == null ? null : s.followingCount().longValue()),
            new Metric(I18n.t("common.repositorios_publicos"), s -> s.publicRepos() == null ? null : s.publicRepos().longValue()),
            new Metric(I18n.t("history_view.estrelas_dos_repositorios"), Snapshot::starsTotal),
            new Metric(I18n.t("history_view.forks_recebidos"), Snapshot::forksTotal)));
    private final TableView<Snapshot> table = new TableView<>();
    private final Button compare = new Button(I18n.t("history_view.comparar_os_2_selecionados"));
    private final VBox compareBox = new VBox();
    private final VBox chartBox = new VBox();
    private final VBox failuresBox = new VBox(6);
    private final Label count = new Label();
    private ProgressPanel progress;
    private List<Snapshot> all = List.of();
    private List<SyncFailure> failures = List.of();
    private final Tab eventsTab = new Tab(I18n.t("history_view.alteracoes_de_conexoes"));

    public HistoryView(Actions actions) {
        super(I18n.t("common.historico"));
        this.actions = actions;
        syncButton.getStyleClass().add("button-primary");
        syncButton.setOnAction(e -> actions.sync().run());
        actions().getChildren().add(syncButton);

        period.setConverter(new javafx.util.StringConverter<>() {
            public String toString(Period p) { return p == null ? "" : p.label(); }
            public Period fromString(String s) { return null; }
        });
        metric.setConverter(new javafx.util.StringConverter<>() {
            public String toString(Metric m) { return m == null ? "" : m.label(); }
            public Metric fromString(String s) { return null; }
        });
        period.setValue(period.getItems().get(0));
        metric.setValue(metric.getItems().get(0));
        period.valueProperty().addListener((o, a, b) -> refresh());
        metric.valueProperty().addListener((o, a, b) -> renderChart());
        table.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        compare.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        compare.setDisable(true);
        table.getSelectionModel().getSelectedItems().addListener(
                (javafx.collections.ListChangeListener<Snapshot>) c -> compare.setDisable(table.getSelectionModel().getSelectedItems().size() != 2));
        compare.setOnAction(e -> {
            var sel = table.getSelectionModel().getSelectedItems();
            if (sel.size() == 2) showComparison(SnapshotComparator.compare(sel.get(0), sel.get(1)));
        });
        buildTable();
        eventsTab.setClosable(false);
        Tab snaps = new Tab(I18n.t("common.snapshots"));
        snaps.setClosable(false);
        ScrollPane scroll = new ScrollPane(snapshotsTab);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        snaps.setContent(scroll);
        tabs.getTabs().add(snaps);
        showNoProfile();
    }

    /** Aba adicional (ex.: alterações de conexões). */
    public void setEventsContent(Node node) {
        eventsTab.setContent(node);
        if (!tabs.getTabs().contains(eventsTab)) {
            tabs.getTabs().add(eventsTab);
        }
    }

    public void showNoProfile() {
        setSubtitle("");
        syncButton.setDisable(true);
        showEmpty(I18n.t("common.nenhum_perfil_selecionado"), I18n.t("history_view.consulte_um_perfil_no_dashboard"));
    }

    public void setSyncEnabled(boolean enabled) {
        syncButton.setDisable(!enabled);
    }

    public void showProgress(String message) {
        progressHost.getChildren().clear();
        if (message == null) {
            progress = null;
            return;
        }
        progress = new ProgressPanel(I18n.t("history_view.sincronizacao_em_andamento"), actions.cancel());
        progress.update(0, 0, message);
        progressHost.getChildren().add(progress);
    }

    /** Atualiza o progresso, criando o painel se ainda não existir. */
    public void updateProgressOrShow(String message) {
        if (progress == null) {
            showProgress(message);
        } else {
            updateProgress(message);
        }
    }

    public void updateProgress(String message) {
        if (progress != null) {
            progress.update(0, 0, message);
        }
    }

    public void showData(String login, List<Snapshot> snapshots, List<String> corrupt, List<SyncFailure> failures) {
        this.all = snapshots;
        this.failures = failures;
        setSubtitle(I18n.t("history_view.subtitle", "@" + login));
        syncButton.setDisable(false);
        snapshotsTab.getChildren().clear();
        snapshotsTab.getChildren().add(progressHost);
        if (!corrupt.isEmpty()) {
            snapshotsTab.getChildren().add(new Banner(Banner.Level.ERROR, I18n.t("history_view.arquivos_de_historico_invalidos_foram"),
                    I18n.t("history_view.corrupt_files", corrupt.size(), String.join("; ", corrupt))));
        }
        if (snapshots.isEmpty()) {
            snapshotsTab.getChildren().add(StateBox.empty(I18n.t("history_view.nenhuma_coleta_registrada"),
                    I18n.t("history_view.a_primeira_sincronizacao_estabelece_a")));
        } else {
            HBox toolbar = new HBox(8, new Label(I18n.t("common.periodo")), period, compare);
            toolbar.getStyleClass().add("toolbar");
            toolbar.getChildren().get(0).getStyleClass().add("text-muted");
            snapshotsTab.getChildren().addAll(toolbar, chartBox, table, count, compareBox);
            refresh();
        }
        if (!failures.isEmpty()) {
            snapshotsTab.getChildren().add(failuresCard());
        }
        showContent(tabs);
    }

    private Node failuresCard() {
        failuresBox.getChildren().clear();
        failures.stream().sorted((a, b) -> b.at().compareTo(a.at())).limit(20).forEach(f -> {
            Label l = new Label(Formatters.dateTime(f.at(), zone) + " · " + com.frankstiwrx.gitradar.model.SyncFailure.stageLabel(f.stage()) + ": " + f.message());
            l.getStyleClass().add("note");
            failuresBox.getChildren().add(l);
        });
        return new SectionCard(I18n.t("history_view.failures_title", failures.size()), failuresBox);
    }

    private List<Snapshot> filtered() {
        Period p = period.getValue();
        Instant from = p == null || p.days() == null ? null : Instant.now().minus(Duration.ofDays(p.days()));
        return History.between(all, from, null);
    }

    private void refresh() {
        List<Snapshot> shown = filtered();
        table.setItems(FXCollections.observableArrayList(new ArrayList<>(shown).reversed()));
        table.setPrefHeight(Math.min(360, 60 + 34.0 * Math.max(1, shown.size())));
        count.setText(I18n.t("history_view.count_period", shown.size(), all.size()));
        count.getStyleClass().add("note");
        renderChart();
    }

    private void renderChart() {
        chartBox.getChildren().clear();
        List<History.Point> pts = History.series(filtered(), metric.getValue().fn());
        VBox inner = new VBox(8);
        HBox head = new HBox(10, new Label(I18n.t("common.metrica")), metric);
        head.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        inner.getChildren().add(head);
        if (pts.size() < 2) {
            Label l = new Label(I18n.t("history_view.evolution_hint"));
            l.getStyleClass().add("note");
            l.setWrapText(true);
            inner.getChildren().add(l);
        } else {
            CategoryAxis x = new CategoryAxis();
            NumberAxis y = new NumberAxis();
            y.setForceZeroInRange(false);
            LineChart<String, Number> chart = new LineChart<>(x, y);
            chart.setLegendVisible(false);
            chart.setAnimated(false);
            chart.setCreateSymbols(true);
            chart.setPrefHeight(230);
            XYChart.Series<String, Number> s = new XYChart.Series<>();
            pts.forEach(p -> s.getData().add(new XYChart.Data<>(Formatters.stamp(p.at(), zone), p.value())));
            chart.getData().add(s);
            inner.getChildren().add(chart);
        }
        chartBox.getChildren().add(new SectionCard(I18n.t("history_view.evolucao"), inner));
    }

    @SuppressWarnings("unchecked")
    private void buildTable() {
        table.setPlaceholder(new Label(I18n.t("history_view.nenhuma_coleta_no_periodo")));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                col(I18n.t("history_view.coletado_em"), 160, s -> Formatters.dateTime(s.completedAt(), zone)),
                col(I18n.t("common.seguidores"), 90, s -> Formatters.count(s.followersCount())),
                col(I18n.t("common.seguindo"), 80, s -> Formatters.count(s.followingCount())),
                col(I18n.t("history_view.repos"), 70, s -> Formatters.count(s.publicRepos())),
                col(I18n.t("common.estrelas_2"), 80, s -> s.starsTotal() == null ? "-" : String.valueOf(s.starsTotal())),
                col(I18n.t("common.forks_2"), 70, s -> s.forksTotal() == null ? "-" : String.valueOf(s.forksTotal())),
                col(I18n.t("history_view.lista_de_seguidores"), 130, s -> status(s.followersStatus(), s.followers().size())),
                col(I18n.t("history_view.lista_de_seguindo"), 130, s -> status(s.followingStatus(), s.following().size())),
                col(I18n.t("common.repositorios"), 120, s -> status(s.repositoriesStatus(), s.repositories().size())),
                col(I18n.t("common.linguagens"), 120, s -> status(s.languagesStatus(), s.languagesAnalyzedRepos() == null ? 0 : s.languagesAnalyzedRepos())));
    }

    static String status(DataStatus st, int n) {
        return switch (st) {
            case COMPLETE -> I18n.t("history_view.status_complete", n);
            case SUSPECT -> I18n.t("history_view.suspeito");
            case PARTIAL -> I18n.t("history_view.parcial_descartado");
            case FAILED -> I18n.t("history_view.falhou");
            case NOT_COLLECTED -> I18n.t("history_view.nao_coletado");
        };
    }

    private TableColumn<Snapshot, String> col(String title, double w, Function<Snapshot, String> f) {
        TableColumn<Snapshot, String> c = new TableColumn<>(title);
        c.setPrefWidth(w);
        c.setSortable(false);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(f.apply(cd.getValue())));
        return c;
    }

    private void showComparison(SnapshotComparator.Diff d) {
        VBox box = new VBox(6);
        box.getChildren().add(note(I18n.t("history_view.compare_range", Formatters.dateTime(d.older().completedAt(), zone),
                Formatters.dateTime(d.newer().completedAt(), zone))));
        for (var dl : d.deltas()) {
            String text = dl.absolute() == null ? I18n.t("history_view.indisponivel_em_uma_das_coletas")
                    : sign(dl.absolute()) + (dl.percent() == null ? I18n.t("history_view.variacao_percentual_indefinida")
                    : " (" + Formatters.percent(dl.percent(), 1, true) + ")");
            box.getChildren().add(note(I18n.t("history_view.metric_line", dl.metric(), fmt(dl.before()), fmt(dl.after()), text)));
        }
        box.getChildren().add(note(I18n.t("history_view.followers_line", ids(d.followersAdded(), "history_view.n_new_m"), ids(d.followersRemoved(), "history_view.n_gone"))));
        box.getChildren().add(note(I18n.t("history_view.following_line", ids(d.followingAdded(), "history_view.n_new_f"), ids(d.followingRemoved(), "history_view.n_unfollowed"))));
        if (!d.reposAdded().isEmpty()) box.getChildren().add(note(I18n.t("history_view.repos_new", String.join(", ", d.reposAdded()))));
        if (!d.reposRemoved().isEmpty()) box.getChildren().add(note(I18n.t("history_view.repos_gone", String.join(", ", d.reposRemoved()))));
        d.reposChanged().stream().limit(10).forEach(c -> box.getChildren().add(note(I18n.t("history_view.repo_changed", c.name(), fmt(c.starsBefore()), fmt(c.starsAfter()), fmt(c.forksBefore()), fmt(c.forksAfter())))));
        compareBox.getChildren().setAll(new SectionCard(I18n.t("history_view.comparacao_entre_coletas"), box));
    }

    private static String ids(Integer n, String key) {
        return n == null ? I18n.t("history_view.indisponivel_lista_incompleta") : I18n.t(key, n);
    }

    private static String fmt(Number n) {
        return n == null ? "-" : String.valueOf(n);
    }

    private static String sign(long v) {
        return (v > 0 ? "+" : "") + v;
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("note");
        l.setWrapText(true);
        return l;
    }
}
