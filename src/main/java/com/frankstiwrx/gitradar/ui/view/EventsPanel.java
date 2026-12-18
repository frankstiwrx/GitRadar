package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.ChangeType;
import com.frankstiwrx.gitradar.model.ConnectionEvent;
import com.frankstiwrx.gitradar.ui.component.SectionCard;
import com.frankstiwrx.gitradar.ui.component.StateBox;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Lista cronológica de alterações de conexões com filtros, histórico por conta, abertura de perfil e exportação. */
public final class EventsPanel extends VBox {

    public record Actions(BiConsumer<String, List<ConnectionEvent>> export, java.util.function.Consumer<String> openProfile) {
    }

    private record Period(String label, Integer days) {
    }

    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();
    private final ComboBox<ChangeType> type = new ComboBox<>();
    private final ComboBox<Period> period = new ComboBox<>(FXCollections.observableArrayList(
            new Period(I18n.t("events_panel.todo_o_periodo"), null), new Period(I18n.t("common.ultimos_7_dias"), 7), new Period(I18n.t("common.ultimos_30_dias"), 30),
            new Period(I18n.t("common.ultimos_90_dias"), 90)));
    private final TextField search = new TextField();
    private final TableView<ConnectionEvent> table = new TableView<>();
    private final Label count = new Label();
    private final VBox accountBox = new VBox();
    private final VBox content = new VBox(12);
    private final HBox bar = new HBox(8);
    private final Button openBtn = new Button(I18n.t("events_panel.abrir_perfil_no_navegador"));
    private List<ConnectionEvent> all = List.of();
    private boolean enoughData;

    public EventsPanel(Actions actions) {
        this.actions = actions;
        setSpacing(12);
        getStyleClass().add("events-panel");
        setPadding(new javafx.geometry.Insets(14, 0, 0, 0));

        type.getItems().add(null);
        type.getItems().addAll(ChangeType.values());
        type.setConverter(new StringConverter<>() {
            public String toString(ChangeType t) { return t == null ? I18n.t("events_panel.todas_as_classificacoes") : t.label(); }
            public ChangeType fromString(String s) { return null; }
        });
        period.setConverter(new StringConverter<>() {
            public String toString(Period p) { return p == null ? "" : p.label(); }
            public Period fromString(String s) { return null; }
        });
        type.setValue(null);
        period.setValue(period.getItems().get(0));
        search.setPromptText(I18n.t("common.buscar_por_username"));
        type.valueProperty().addListener((o, a, b) -> refresh());
        period.valueProperty().addListener((o, a, b) -> refresh());
        search.textProperty().addListener((o, a, b) -> refresh());

        Button csv = new Button(I18n.t("common.exportar"));
        csv.setOnAction(e -> actions.export().accept("", shown()));
        openBtn.setDisable(true);
        openBtn.setOnAction(e -> {
            ConnectionEvent sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) actions.openProfile().accept(sel.login());
        });
        for (Button b : new Button[]{csv, openBtn}) b.setMinWidth(Region.USE_PREF_SIZE);
        bar.getChildren().addAll(type, period, search, csv, openBtn);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("toolbar");
        HBox.setHgrow(search, Priority.ALWAYS);

        table.setPlaceholder(new Label(I18n.t("common.nenhum_evento_para_os_filtros")));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col(I18n.t("events_panel.detectado_em"), 140, e -> Formatters.dateTime(e.detectedAt(), zone)));
        table.getColumns().add(col(I18n.t("events_panel.classificacao"), 210, e -> e.type().label()));
        table.getColumns().add(col(I18n.t("events_panel.conta"), 150, e -> "@" + e.login()));
        table.getColumns().add(col(I18n.t("events_panel.intervalo_observado"), 200, e -> interval(e)));
        table.getSelectionModel().selectedItemProperty().addListener((o, a, sel) -> {
            openBtn.setDisable(sel == null);
            showAccount(sel);
        });
        table.setPrefHeight(300);
        count.getStyleClass().add("note");
        content.getChildren().addAll(bar, table, count, accountBox);
        getChildren().add(content);
    }

    private String interval(ConnectionEvent e) {
        if (e.previousObservedAt() == null) return "-";
        Duration d = Duration.between(e.previousObservedAt(), e.detectedAt());
        String dur = d.toDays() >= 1 ? I18n.t("events_panel.dur_days", d.toDays()) : d.toHours() >= 1 ? I18n.t("events_panel.dur_hours", d.toHours()) : I18n.t("events_panel.dur_min", Math.max(1, d.toMinutes()));
        return I18n.t("events_panel.between", dur);
    }

    private TableColumn<ConnectionEvent, String> col(String title, double w, Function<ConnectionEvent, String> f) {
        TableColumn<ConnectionEvent, String> c = new TableColumn<>(title);
        c.setPrefWidth(w);
        c.setSortable(false);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(f.apply(cd.getValue())));
        return c;
    }

    /** @param enoughData false enquanto houver menos de 2 coletas completas (nenhum indicador histórico antes disso) */
    public void show(List<ConnectionEvent> events, boolean enoughData, String problem) {
        this.all = events;
        this.enoughData = enoughData;
        content.getChildren().clear();
        if (problem != null) {
            Label p = new Label(problem);
            p.setWrapText(true);
            p.getStyleClass().add("text-danger");
            content.getChildren().add(p);
        }
        if (!enoughData) {
            content.getChildren().add(StateBox.empty(I18n.t("events_panel.ainda_nao_ha_historico_para"),
                    I18n.t("events_panel.empty_hint")));
            return;
        }
        if (events.isEmpty()) {
            Label none = new Label(I18n.t("events_panel.nenhuma_alteracao_de_conexoes_detectada"));
            none.getStyleClass().add("note");
            content.getChildren().add(none);
        }
        content.getChildren().addAll(table, count, accountBox);
        content.getChildren().add(0, bar);
        refresh();
    }

    public List<ConnectionEvent> shown() {
        ChangeType t = type.getValue();
        Period p = period.getValue();
        Instant from = p == null || p.days() == null ? null : Instant.now().minus(Duration.ofDays(p.days()));
        String q = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        return all.stream().filter(e -> (t == null || e.type() == t) && (from == null || !e.detectedAt().isBefore(from))
                        && (q.isEmpty() || e.login().toLowerCase(Locale.ROOT).contains(q)))
                .sorted((a, b) -> b.detectedAt().compareTo(a.detectedAt()))
                .toList();
    }

    private void refresh() {
        List<ConnectionEvent> s = shown();
        table.setItems(FXCollections.observableArrayList(s));
        count.setText(I18n.t("events_panel.count", s.size(), all.size()));
        showAccount(table.getSelectionModel().getSelectedItem());
    }

    private void showAccount(ConnectionEvent sel) {
        accountBox.getChildren().clear();
        if (sel == null) return;
        VBox box = new VBox(6);
        all.stream().filter(e -> e.accountId() == sel.accountId())
                .sorted((a, b) -> a.detectedAt().compareTo(b.detectedAt()))
                .forEach(e -> {
                    Label l = new Label(Formatters.dateTime(e.detectedAt(), zone) + " · " + e.type().label()
                            + (e.type() == ChangeType.CONNECTION_RESTORED && e.detail() != null ? I18n.t("events_panel.restored_as", e.detail()) : ""));
                    l.setWrapText(true);
                    l.getStyleClass().add("note");
                    box.getChildren().add(l);
                    if (e.type() == ChangeType.POSSIBLE_PATTERN && e.detail() != null) {
                        Label d = new Label(e.detail());
                        d.setWrapText(true);
                        d.getStyleClass().add("note");
                        box.getChildren().add(d);
                    }
                });
        accountBox.getChildren().add(new SectionCard(I18n.t("events_panel.account_history", sel.login()), box));
    }

    public boolean enoughData() {
        return enoughData;
    }
}
