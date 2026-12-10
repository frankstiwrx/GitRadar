package com.frankstiwrx.gitradar.ui.view;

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

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss", Locale.forLanguageTag("pt-BR"));

    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();
    private final Button syncButton = new Button("Sincronizar agora");
    private final VBox progressHost = new VBox();
    private final TabPane tabs = new TabPane();
    private final VBox snapshotsTab = new VBox(14);
    private final ComboBox<Period> period = new ComboBox<>(FXCollections.observableArrayList(
            new Period("Todo o histórico", null), new Period("Últimos 7 dias", 7), new Period("Últimos 30 dias", 30),
            new Period("Últimos 90 dias", 90), new Period("Últimos 180 dias", 180), new Period("Último ano", 365)));
    private final ComboBox<Metric> metric = new ComboBox<>(FXCollections.observableArrayList(
            new Metric("Seguidores (contagem do perfil)", s -> s.followersCount() == null ? null : s.followersCount().longValue()),
            new Metric("Seguindo (contagem do perfil)", s -> s.followingCount() == null ? null : s.followingCount().longValue()),
            new Metric("Repositórios públicos", s -> s.publicRepos() == null ? null : s.publicRepos().longValue()),
            new Metric("Estrelas dos repositórios", Snapshot::starsTotal),
            new Metric("Forks recebidos", Snapshot::forksTotal)));
    private final TableView<Snapshot> table = new TableView<>();
    private final Button compare = new Button("Comparar os 2 selecionados");
    private final VBox compareBox = new VBox();
    private final VBox chartBox = new VBox();
    private final VBox failuresBox = new VBox(6);
    private final Label count = new Label();
    private ProgressPanel progress;
    private List<Snapshot> all = List.of();
    private List<SyncFailure> failures = List.of();
    private final Tab eventsTab = new Tab("Alterações de conexões");

    public HistoryView(Actions actions) {
        super("Histórico");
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
        Tab snaps = new Tab("Snapshots");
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
        showEmpty("Nenhum perfil selecionado", "Consulte um perfil no Dashboard. O histórico é construído a partir das sincronizações que você fizer.");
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
        progress = new ProgressPanel("Sincronização em andamento", actions.cancel());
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
        setSubtitle("@" + login + " · armazenamento local");
        syncButton.setDisable(false);
        snapshotsTab.getChildren().clear();
        snapshotsTab.getChildren().add(progressHost);
        if (!corrupt.isEmpty()) {
            snapshotsTab.getChildren().add(new Banner(Banner.Level.ERROR, "Arquivos de histórico inválidos foram ignorados",
                    corrupt.size() + " arquivo(s) não puderam ser lidos e foram preservados sem alterações: " + String.join("; ", corrupt)));
        }
        if (snapshots.isEmpty()) {
            snapshotsTab.getChildren().add(StateBox.empty("Nenhuma coleta registrada",
                    "A primeira sincronização estabelece a referência inicial. O histórico será construído a partir das próximas sincronizações."));
        } else {
            HBox toolbar = new HBox(8, new Label("Período:"), period, compare);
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
            Label l = new Label(Formatters.dateTime(f.at(), zone) + " · " + f.stage() + ": " + f.message());
            l.getStyleClass().add("note");
            failuresBox.getChildren().add(l);
        });
        return new SectionCard("Falhas de sincronização (" + failures.size() + ") — registradas separadamente dos snapshots", failuresBox);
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
        count.setText(shown.size() + " de " + all.size() + " coleta(s) no período.");
        count.getStyleClass().add("note");
        renderChart();
    }

    private void renderChart() {
        chartBox.getChildren().clear();
        List<History.Point> pts = History.series(filtered(), metric.getValue().fn());
        VBox inner = new VBox(8);
        HBox head = new HBox(10, new Label("Métrica:"), metric);
        head.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        inner.getChildren().add(head);
        if (pts.size() < 2) {
            Label l = new Label("A evolução só é exibida com pelo menos 2 coletas que informem esta métrica. "
                    + "Períodos sem coleta não são tratados como zero.");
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
            pts.forEach(p -> s.getData().add(new XYChart.Data<>(STAMP.format(p.at().atZone(zone)), p.value())));
            chart.getData().add(s);
            inner.getChildren().add(chart);
        }
        chartBox.getChildren().add(new SectionCard("Evolução", inner));
    }

    @SuppressWarnings("unchecked")
    private void buildTable() {
        table.setPlaceholder(new Label("Nenhuma coleta no período."));
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getColumns().addAll(
                col("Coletado em", 160, s -> Formatters.dateTime(s.completedAt(), zone)),
                col("Seguidores", 90, s -> Formatters.count(s.followersCount())),
                col("Seguindo", 80, s -> Formatters.count(s.followingCount())),
                col("Repos", 70, s -> Formatters.count(s.publicRepos())),
                col("Estrelas", 80, s -> s.starsTotal() == null ? "—" : String.valueOf(s.starsTotal())),
                col("Forks", 70, s -> s.forksTotal() == null ? "—" : String.valueOf(s.forksTotal())),
                col("Lista de seguidores", 130, s -> status(s.followersStatus(), s.followers().size())),
                col("Lista de seguindo", 130, s -> status(s.followingStatus(), s.following().size())),
                col("Repositórios", 120, s -> status(s.repositoriesStatus(), s.repositories().size())),
                col("Linguagens", 120, s -> status(s.languagesStatus(), s.languagesAnalyzedRepos() == null ? 0 : s.languagesAnalyzedRepos())));
    }

    static String status(DataStatus st, int n) {
        return switch (st) {
            case COMPLETE -> "Completo (" + n + ")";
            case SUSPECT -> "Suspeito";
            case PARTIAL -> "Parcial (descartado)";
            case FAILED -> "Falhou";
            case NOT_COLLECTED -> "Não coletado";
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
        box.getChildren().add(note("De " + Formatters.dateTime(d.older().completedAt(), zone) + " para "
                + Formatters.dateTime(d.newer().completedAt(), zone) + "."));
        for (var dl : d.deltas()) {
            String text = dl.absolute() == null ? "indisponível em uma das coletas"
                    : sign(dl.absolute()) + (dl.percent() == null ? " (variação percentual indefinida)"
                    : String.format(Locale.forLanguageTag("pt-BR"), " (%+.1f%%)", dl.percent()));
            box.getChildren().add(note(dl.metric() + ": " + fmt(dl.before()) + " → " + fmt(dl.after()) + " · " + text));
        }
        box.getChildren().add(note("Seguidores: " + ids(d.followersAdded(), "novos") + " · " + ids(d.followersRemoved(), "não aparecem mais")));
        box.getChildren().add(note("Seguindo: " + ids(d.followingAdded(), "novas") + " · " + ids(d.followingRemoved(), "não mais seguidas")));
        if (!d.reposAdded().isEmpty()) box.getChildren().add(note("Repositórios novos: " + String.join(", ", d.reposAdded())));
        if (!d.reposRemoved().isEmpty()) box.getChildren().add(note("Repositórios que deixaram de aparecer: " + String.join(", ", d.reposRemoved())));
        d.reposChanged().stream().limit(10).forEach(c -> box.getChildren().add(note("• " + c.name() + ": estrelas "
                + fmt(c.starsBefore()) + " → " + fmt(c.starsAfter()) + ", forks " + fmt(c.forksBefore()) + " → " + fmt(c.forksAfter()))));
        compareBox.getChildren().setAll(new SectionCard("Comparação entre coletas", box));
    }

    private static String ids(Integer n, String what) {
        return n == null ? "indisponível (lista incompleta)" : n + " " + what;
    }

    private static String fmt(Number n) {
        return n == null ? "—" : String.valueOf(n);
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
