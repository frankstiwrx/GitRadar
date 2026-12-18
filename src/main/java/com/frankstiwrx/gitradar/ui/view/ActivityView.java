package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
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
    private final CheckBox comparePrev = new CheckBox(I18n.t("activity_view.comparar_com_o_periodo_anterior"));
    private final ComboBox<Metric> metric = new ComboBox<>(FXCollections.observableArrayList(Metric.values()));
    private final VBox growthBody = new VBox(12);
    private List<Snapshot> snapshots = List.of();
    private final Tab growthTab = new Tab(I18n.t("activity_view.crescimento"));
    private final Tab activityTab = new Tab(I18n.t("activity_view.atividades_publicas"));
    private final TabPane tabs = new TabPane(activityTab, growthTab);
    private final VBox activityBody = new VBox(10);

    public ActivityView(Actions actions) {
        super(I18n.t("activity_view.atividades_e_crescimento"));
        this.actions = actions;
        Button refresh = new Button(I18n.t("activity_view.atualizar_atividades"));
        refresh.setOnAction(e -> actions.refresh().run());
        actions().getChildren().add(refresh);

        type.setConverter(new StringConverter<>() {
            public String toString(String t) { return t == null ? I18n.t("activity_view.todos_os_tipos") : ActivityAnalytics.label(t); }
            public String fromString(String s) { return null; }
        });
        type.valueProperty().addListener((o, a, b) -> renderActivities());
        repoSearch.setPromptText(I18n.t("activity_view.filtrar_por_repositorio"));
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
        from.setPromptText(I18n.t("activity_view.inicio"));
        to.setPromptText(I18n.t("activity_view.fim"));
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
        boolean custom = period.getValue() != null && period.getValue().label().equals(I18n.t("common.periodo_personalizado"));
        from.setVisible(custom);
        from.setManaged(custom);
        to.setVisible(custom);
        to.setManaged(custom);
    }

    public void showNoProfile() {
        setSubtitle("");
        showEmpty(I18n.t("common.nenhum_perfil_selecionado"), I18n.t("activity_view.consulte_um_perfil_no_dashboard"));
    }

    public void showData(String login, List<PublicEvent> events, boolean complete, String reason, List<Snapshot> snapshots) {
        this.events = events;
        this.snapshots = snapshots;
        setSubtitle("@" + login);
        type.getItems().setAll((String) null);
        ActivityAnalytics.countByType(events).forEach(e -> type.getItems().add(e.getKey()));
        type.setValue(null);
        activityBody.getChildren().clear();
        Label disclaimer = new Label(I18n.t("activity_view.disclaimer"));
        disclaimer.setWrapText(true);
        disclaimer.getStyleClass().add("note");
        activityBody.getChildren().add(disclaimer);
        if (!complete) {
            activityBody.getChildren().add(new Banner(Banner.Level.WARN, I18n.t("activity_view.lista_de_eventos_parcial"), reason == null ? I18n.t("activity_view.a_coleta_foi_interrompida") : reason));
        }
        if (events.isEmpty()) {
            activityBody.getChildren().add(StateBox.empty(I18n.t("activity_view.nenhuma_atividade_publica_recente"), I18n.t("activity_view.o_perfil_nao_possui_eventos")));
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
        StringBuilder sb = new StringBuilder(I18n.t("activity_view.summary", shown.size(), events.size()));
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
        table.setPlaceholder(new Label(I18n.t("common.nenhum_evento_para_os_filtros")));
        table.getColumns().addAll(
                col(I18n.t("activity_view.quando"), 150, e -> e.createdAt() == null ? "-" : Formatters.dateTime(e.createdAt(), zone)),
                col(I18n.t("common.tipo"), 240, e -> ActivityAnalytics.label(e.type())),
                col(I18n.t("common.repositorio"), 260, e -> e.repoName() == null ? "-" : e.repoName()));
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
        if (p.label().equals(I18n.t("common.periodo_personalizado"))) {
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
        HBox bar = new HBox(8, new Label(I18n.t("common.periodo")), period, from, to, comparePrev);
        bar.setAlignment(Pos.CENTER_LEFT);
        growthBody.getChildren().add(bar);
        if (snapshots.isEmpty()) {
            growthBody.getChildren().add(StateBox.empty(I18n.t("activity_view.sem_coletas_registradas"),
                    I18n.t("activity_view.a_evolucao_e_construida_a")));
            return;
        }
        Period p = selected();
        if (p == null) {
            growthBody.getChildren().add(note(I18n.t("activity_view.o_fim_do_periodo_personalizado")));
            return;
        }
        var inPeriod = GrowthAnalyzer.inPeriod(snapshots, p);
        growthBody.getChildren().add(note(I18n.t("activity_view.in_period", inPeriod.size(), snapshots.size())));
        VBox rows = new VBox(6);
        for (var g : GrowthAnalyzer.growth(snapshots, p)) {
            rows.getChildren().add(note(growthText(g)));
        }
        growthBody.getChildren().add(new SectionCard(I18n.t("common.variacao_no_periodo"), rows));
        if (comparePrev.isSelected()) {
            Period prev = p.previous();
            if (prev == null) {
                growthBody.getChildren().add(note(I18n.t("activity_view.nao_ha_periodo_anterior_para")));
            } else {
                VBox cmp = new VBox(6);
                for (var c : GrowthAnalyzer.compare(snapshots, p, prev)) {
                    cmp.getChildren().add(note(I18n.t("activity_view.vs_previous", c.metric().label(), variation(c.current().absolute(), c.current().percent()),
                            variation(c.previous().absolute(), c.previous().percent()),
                            c.difference() == null ? "" : I18n.t("activity_view.difference", sign(c.difference())))));
                }
                growthBody.getChildren().add(new SectionCard(I18n.t("activity_view.comparacao_entre_periodos"), cmp));
            }
        }
        // gráfico
        HBox mb = new HBox(8, new Label(I18n.t("activity_view.metrica_do_grafico")), metric);
        mb.setAlignment(Pos.CENTER_LEFT);
        VBox chartBox = new VBox(8, mb);
        var pts = History.series(inPeriod, metric.getValue().fn());
        if (pts.size() < 2) {
            chartBox.getChildren().add(note(I18n.t("activity_view.o_grafico_exige_pelo_menos")));
        } else {
            CategoryAxis x = new CategoryAxis();
            NumberAxis y = new NumberAxis();
            y.setForceZeroInRange(false);
            LineChart<String, Number> chart = new LineChart<>(x, y);
            chart.setLegendVisible(false);
            chart.setAnimated(false);
            chart.setPrefHeight(240);
            XYChart.Series<String, Number> s = new XYChart.Series<>();
            pts.forEach(pt -> s.getData().add(new XYChart.Data<>(Formatters.stamp(pt.at(), zone), pt.value())));
            chart.getData().add(s);
            chartBox.getChildren().add(chart);
        }
        growthBody.getChildren().add(new SectionCard(I18n.t("activity_view.evolucao_temporal"), chartBox));
        var langs = GrowthAnalyzer.languages(snapshots, p);
        VBox lb = new VBox(6);
        if (langs.isEmpty()) {
            lb.getChildren().add(note(I18n.t("activity_view.evolucao_de_linguagens_indisponivel_exige")));
        } else {
            langs.stream().limit(10).forEach(l -> lb.getChildren().add(note(I18n.t("activity_view.lang_line", l.language(), l.before(), l.after(), variation(l.absolute(), l.percent())))));
        }
        growthBody.getChildren().add(new SectionCard(I18n.t("activity_view.evolucao_das_linguagens_bytes"), lb));
    }

    private static String growthText(GrowthAnalyzer.Growth g) {
        if (g.points() == 0) return I18n.t("activity_view.growth_none", g.metric().label());
        if (g.points() == 1) return I18n.t("activity_view.growth_one", g.metric().label(), g.first());
        return I18n.t("activity_view.growth_many", g.metric().label(), g.first(), g.last(), variation(g.absolute(), g.percent()));
    }

    private static String variation(Long abs, Double pct) {
        if (abs == null) return I18n.t("common.indisponivel");
        return sign(abs) + (pct == null ? I18n.t("activity_view.pct_undefined") : " (" + Formatters.percent(pct, 1, true) + ")");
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
