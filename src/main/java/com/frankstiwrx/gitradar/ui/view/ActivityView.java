package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.analytics.ActivityAnalytics;
import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer;
import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.Metric;
import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.Period;
import com.frankstiwrx.gitradar.analytics.History;
import com.frankstiwrx.gitradar.model.PublicEvent;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.ui.component.*;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;

/** Atividades públicas recentes e crescimento a partir do histórico de snapshots. */
public final class ActivityView extends ScreenFrame {

    public record Actions(Runnable refresh, Consumer<String> openRepo) {
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM HH:mm:ss", Locale.forLanguageTag("pt-BR"));
    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();

    // atividades
    private final ComboBox<String> type = new ComboBox<>();
    private final TextField repoSearch = new TextField();
    private final TableView<PublicEvent> table = new TableView<>();
    private final Label summary = new Label();
    private List<PublicEvent> events = List.of();

    // crescimento
    private final ComboBox<Period> period = new ComboBox<>();
    private final DatePicker from = new DatePicker();
    private final DatePicker to = new DatePicker();
    private final CheckBox comparePrev = new CheckBox("Comparar com o período anterior");
    private final ComboBox<Metric> metric = new ComboBox<>(FXCollections.observableArrayList(Metric.values()));
    private final VBox growthBody = new VBox(12);
    private List<Snapshot> snapshots = List.of();
    private final Tab growthTab = new Tab("Crescimento");
    private final Tab activityTab = new Tab("Atividades públicas");
    private final TabPane tabs = new TabPane(activityTab, growthTab);
    private final VBox activityBody = new VBox(10);

    public ActivityView(Actions actions) {
        super("Atividades e crescimento");
        this.actions = actions;
        Button refresh = new Button("Atualizar atividades");
        refresh.setOnAction(e -> actions.refresh().run());
        actions().getChildren().add(refresh);

        type.setConverter(new StringConverter<>() {
            public String toString(String t) { return t == null ? "Todos os tipos" : ActivityAnalytics.label(t); }
            public String fromString(String s) { return null; }
        });
        type.valueProperty().addListener((o, a, b) -> renderActivities());
        repoSearch.setPromptText("Filtrar por repositório");
        repoSearch.textProperty().addListener((o, a, b) -> renderActivities());
        buildTable();

        period.setConverter(new StringConverter<>() {
            public String toString(Period p) { return p == null ? "" : p.label(); }
            public Period fromString(String s) { return null; }
        });
        period.getItems().addAll(GrowthAnalyzer.presets(Instant.now()));
        period.getItems().add(Period.custom(null, null));
        period.setValue(period.getItems().get(1));
        period.valueProperty().addListener((o, a, b) -> { toggleCustom(); renderGrowth(); });
        from.valueProperty().addListener((o, a, b) -> renderGrowth());
        to.valueProperty().addListener((o, a, b) -> renderGrowth());
        comparePrev.selectedProperty().addListener((o, a, b) -> renderGrowth());
        metric.setConverter(new StringConverter<>() {
            public String toString(Metric m) { return m == null ? "" : m.label(); }
            public Metric fromString(String s) { return null; }
        });
        metric.setValue(Metric.FOLLOWERS);
        metric.valueProperty().addListener((o, a, b) -> renderGrowth());
        from.setPromptText("Início");
        to.setPromptText("Fim");
        toggleCustom();

        activityTab.setClosable(false);
        growthTab.setClosable(false);
        ScrollPane a = new ScrollPane(activityBody);
        a.setFitToWidth(true);
        activityTab.setContent(a);
        ScrollPane g = new ScrollPane(growthBody);
        g.setFitToWidth(true);
        growthTab.setContent(g);
        showNoProfile();
    }

    private void toggleCustom() {
        boolean custom = period.getValue() != null && period.getValue().label().equals("Período personalizado");
        from.setVisible(custom);
        from.setManaged(custom);
        to.setVisible(custom);
        to.setManaged(custom);
    }

    public void showNoProfile() {
        setSubtitle("");
        showEmpty("Nenhum perfil selecionado", "Consulte um perfil no Dashboard para ver atividades públicas e o crescimento histórico.");
    }

    public void showData(String login, List<PublicEvent> events, boolean complete, String reason, List<Snapshot> snapshots) {
        this.events = events;
        this.snapshots = snapshots;
        setSubtitle("@" + login);
        type.getItems().setAll((String) null);
        ActivityAnalytics.countByType(events).forEach(e -> type.getItems().add(e.getKey()));
        type.setValue(null);
        activityBody.getChildren().clear();
        Label disclaimer = new Label("Eventos públicos recentes retornados pela API do GitHub (janela limitada a cerca de 30 dias e 300 eventos). "
                + "Não são um registro completo das contribuições nem medem competência profissional.");
        disclaimer.setWrapText(true);
        disclaimer.getStyleClass().add("note");
        activityBody.getChildren().add(disclaimer);
        if (!complete) {
            activityBody.getChildren().add(new Banner(Banner.Level.WARN, "Lista de eventos parcial", reason == null ? "A coleta foi interrompida." : reason));
        }
        if (events.isEmpty()) {
            activityBody.getChildren().add(StateBox.empty("Nenhuma atividade pública recente", "O perfil não possui eventos públicos na janela retornada pela API."));
        } else {
            HBox bar = new HBox(8, type, repoSearch);
            HBox.setHgrow(repoSearch, Priority.ALWAYS);
            bar.setAlignment(Pos.CENTER_LEFT);
            activityBody.getChildren().addAll(bar, table, summary);
            renderActivities();
        }
        renderGrowth();
        showContent(tabs);
    }

    private void renderActivities() {
        var f = new ActivityAnalytics.Filter(type.getValue(), repoSearch.getText(), null, null);
        List<PublicEvent> shown = ActivityAnalytics.filter(events, f);
        table.setItems(FXCollections.observableArrayList(shown));
        table.setPrefHeight(Math.min(380, 60 + 32.0 * Math.max(1, shown.size())));
        StringBuilder sb = new StringBuilder(shown.size() + " de " + events.size() + " evento(s). Mais frequentes: ");
        var counts = ActivityAnalytics.countByType(shown);
        for (int i = 0; i < Math.min(4, counts.size()); i++) {
            sb.append(i > 0 ? "; " : "").append(ActivityAnalytics.label(counts.get(i).getKey())).append(" (").append(counts.get(i).getValue()).append(")");
        }
        summary.setText(sb.toString());
        summary.setWrapText(true);
        summary.getStyleClass().add("note");
    }

    @SuppressWarnings("unchecked")
    private void buildTable() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Nenhum evento para os filtros atuais."));
        table.getColumns().addAll(
                col("Quando", 150, e -> e.createdAt() == null ? "—" : Formatters.dateTime(e.createdAt(), zone)),
                col("Tipo", 240, e -> ActivityAnalytics.label(e.type())),
                col("Repositório", 260, e -> e.repoName() == null ? "—" : e.repoName()));
        table.setRowFactory(tv -> {
            TableRow<PublicEvent> row = new TableRow<>();
            row.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2 && !row.isEmpty()) actions.openRepo().accept(row.getItem().repoName());
            });
            return row;
        });
    }

    private TableColumn<PublicEvent, String> col(String title, double w, Function<PublicEvent, String> f) {
        TableColumn<PublicEvent, String> c = new TableColumn<>(title);
        c.setPrefWidth(w);
        c.setSortable(false);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(f.apply(cd.getValue())));
        return c;
    }

    private Period selected() {
        Period p = period.getValue();
        if (p == null) return Period.all(Instant.now());
        if (p.label().equals("Período personalizado")) {
            Instant f = from.getValue() == null ? null : from.getValue().atStartOfDay(zone).toInstant();
            Instant t = to.getValue() == null ? Instant.now() : to.getValue().plusDays(1).atStartOfDay(zone).toInstant().minusSeconds(1);
            return f != null && t.isBefore(f) ? null : Period.custom(f, t);
        }
        // presets são recalculados em relação ao instante atual
        int idx = period.getItems().indexOf(p);
        return GrowthAnalyzer.presets(Instant.now()).get(idx);
    }

    private void renderGrowth() {
        growthBody.getChildren().clear();
        HBox bar = new HBox(8, new Label("Período:"), period, from, to, comparePrev);
        bar.setAlignment(Pos.CENTER_LEFT);
        growthBody.getChildren().add(bar);
        if (snapshots.isEmpty()) {
            growthBody.getChildren().add(StateBox.empty("Sem coletas registradas",
                    "A evolução é construída a partir das sincronizações. Não há dados anteriores à primeira coleta."));
            return;
        }
        Period p = selected();
        if (p == null) {
            growthBody.getChildren().add(note("O fim do período personalizado é anterior ao início."));
            return;
        }
        var inPeriod = GrowthAnalyzer.inPeriod(snapshots, p);
        growthBody.getChildren().add(note(inPeriod.size() + " coleta(s) no período; total no histórico: " + snapshots.size()
                + ". Métricas indisponíveis em uma coleta não são tratadas como zero."));
        VBox rows = new VBox(6);
        for (var g : GrowthAnalyzer.growth(snapshots, p)) {
            rows.getChildren().add(note(growthText(g)));
        }
        growthBody.getChildren().add(new SectionCard("Variação no período", rows));
        if (comparePrev.isSelected()) {
            Period prev = p.previous();
            if (prev == null) {
                growthBody.getChildren().add(note("Não há período anterior para um período aberto."));
            } else {
                VBox cmp = new VBox(6);
                for (var c : GrowthAnalyzer.compare(snapshots, p, prev)) {
                    cmp.getChildren().add(note(c.metric().label() + ": " + variation(c.current().absolute(), c.current().percent())
                            + " vs. período anterior " + variation(c.previous().absolute(), c.previous().percent())
                            + (c.difference() == null ? "" : " · diferença " + sign(c.difference()))));
                }
                growthBody.getChildren().add(new SectionCard("Comparação entre períodos", cmp));
            }
        }
        // gráfico
        HBox mb = new HBox(8, new Label("Métrica do gráfico:"), metric);
        mb.setAlignment(Pos.CENTER_LEFT);
        VBox chartBox = new VBox(8, mb);
        var pts = History.series(inPeriod, metric.getValue().fn());
        if (pts.size() < 2) {
            chartBox.getChildren().add(note("O gráfico exige pelo menos 2 coletas com esta métrica no período."));
        } else {
            CategoryAxis x = new CategoryAxis();
            NumberAxis y = new NumberAxis();
            y.setForceZeroInRange(false);
            LineChart<String, Number> chart = new LineChart<>(x, y);
            chart.setLegendVisible(false);
            chart.setAnimated(false);
            chart.setPrefHeight(240);
            XYChart.Series<String, Number> s = new XYChart.Series<>();
            pts.forEach(pt -> s.getData().add(new XYChart.Data<>(STAMP.format(pt.at().atZone(zone)), pt.value())));
            chart.getData().add(s);
            chartBox.getChildren().add(chart);
        }
        growthBody.getChildren().add(new SectionCard("Evolução temporal", chartBox));
        var langs = GrowthAnalyzer.languages(snapshots, p);
        VBox lb = new VBox(6);
        if (langs.isEmpty()) {
            lb.getChildren().add(note("Evolução de linguagens indisponível: exige 2 coletas com análise de linguagens completa no período."));
        } else {
            langs.stream().limit(10).forEach(l -> lb.getChildren().add(note(l.language() + ": " + l.before() + " → " + l.after() + " bytes · "
                    + variation(l.absolute(), l.percent()))));
        }
        growthBody.getChildren().add(new SectionCard("Evolução das linguagens (bytes)", lb));
    }

    private static String growthText(GrowthAnalyzer.Growth g) {
        if (g.points() == 0) return g.metric().label() + ": sem dados no período";
        if (g.points() == 1) return g.metric().label() + ": " + g.first() + " (apenas 1 coleta; sem variação calculável)";
        return g.metric().label() + ": " + g.first() + " → " + g.last() + " · " + variation(g.absolute(), g.percent());
    }

    private static String variation(Long abs, Double pct) {
        if (abs == null) return "indisponível";
        return sign(abs) + (pct == null ? " (percentual indefinido)" : String.format(Locale.forLanguageTag("pt-BR"), " (%+.1f%%)", pct));
    }

    private static String sign(long v) {
        return (v > 0 ? "+" : "") + v;
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.getStyleClass().add("note");
        return l;
    }
}
