package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.analytics.ProfileComparator.Result;
import com.frankstiwrx.gitradar.analytics.ProfileComparator.Row;
import com.frankstiwrx.gitradar.ui.component.*;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Comparação de perfis: entrada de dois ou mais usernames, tabela comparativa, gráfico e exportação. */
public final class CompareView extends ScreenFrame {

    public record Actions(Consumer<CompareRequest> compare, Runnable cancel, BiConsumer<String, Result> export) {
    }

    public record CompareRequest(List<String> logins, boolean connections) {
    }

    private final Actions actions;
    private final TextField a = new TextField();
    private final TextField b = new TextField();
    private final TextField c = new TextField();
    private final CheckBox connections = new CheckBox("Incluir conexões em comum (consulta todas as listas; usa mais requisições)");
    private final Button run = new Button("Comparar");
    private final Button cancel = new Button("Cancelar");
    private final VBox body = new VBox(14);
    private final ComboBox<Row> metric = new ComboBox<>();
    private final VBox chartHost = new VBox();
    private Result result;

    public CompareView(Actions actions) {
        super("Comparar perfis");
        this.actions = actions;
        a.setPromptText("Perfil A");
        b.setPromptText("Perfil B");
        c.setPromptText("Perfil C (opcional)");
        run.getStyleClass().add("button-primary");
        run.setMinWidth(Region.USE_PREF_SIZE);
        cancel.setMinWidth(Region.USE_PREF_SIZE);
        cancel.setVisible(false);
        cancel.setManaged(false);
        run.setOnAction(e -> submit());
        cancel.setOnAction(e -> actions.cancel().run());
        a.setOnAction(e -> submit());
        b.setOnAction(e -> submit());
        c.setOnAction(e -> submit());
        HBox inputs = new HBox(8, a, b, c, run, cancel);
        inputs.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(a, Priority.ALWAYS);
        HBox.setHgrow(b, Priority.ALWAYS);
        HBox.setHgrow(c, Priority.ALWAYS);
        Label hint = new Label("Compara dados públicos com critérios equivalentes. Não gera ranking nem nota. "
                + "Linguagens detalhadas (bytes) não são consultadas automaticamente.");
        hint.setWrapText(true);
        hint.getStyleClass().add("note");
        body.getChildren().addAll(inputs, connections, hint);
        metric.setConverter(new StringConverter<>() {
            public String toString(Row r) { return r == null ? "" : r.label(); }
            public Row fromString(String s) { return null; }
        });
        metric.valueProperty().addListener((o, x, y) -> renderChart());
        showContent(scroll());
    }

    private ScrollPane scroll() {
        ScrollPane s = new ScrollPane(body);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        return s;
    }

    public void prefill(String login) {
        if (a.getText().isBlank() && login != null) a.setText(login);
    }

    private void submit() {
        List<String> l = new java.util.ArrayList<>();
        for (TextField f : List.of(a, b, c)) if (!f.getText().isBlank()) l.add(f.getText().trim());
        actions.compare().accept(new CompareRequest(l, connections.isSelected()));
    }

    public void setBusy(boolean busy) {
        run.setDisable(busy);
        cancel.setVisible(busy);
        cancel.setManaged(busy);
    }

    private void clearResult() {
        while (body.getChildren().size() > 3) body.getChildren().remove(3);
    }

    public void showMessage(Banner.Level level, String title, String text) {
        clearResult();
        body.getChildren().add(new Banner(level, title, text));
    }

    public void showBusy(String text) {
        clearResult();
        body.getChildren().add(StateBox.loading("Comparando perfis…", text));
    }

    public void showResult(Result r) {
        this.result = r;
        clearResult();
        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(8);
        grid.add(head("Métrica"), 0, 0);
        for (int i = 0; i < r.logins().size(); i++) grid.add(head("@" + r.logins().get(i)), i + 1, 0);
        int row = 1;
        for (Row rw : r.rows()) {
            Label l = new Label(rw.label());
            l.setWrapText(true);
            l.setMaxWidth(320);
            grid.add(l, 0, row);
            for (int i = 0; i < rw.cells().size(); i++) {
                Label v = new Label(rw.cells().get(i).text());
                v.getStyleClass().add(rw.cells().get(i).value() == null ? "note" : "text-primary");
                grid.add(v, i + 1, row);
            }
            row++;
        }
        body.getChildren().add(new SectionCard("Tabela comparativa", grid));
        VBox common = new VBox(6);
        for (var c : r.common()) {
            common.getChildren().add(note("@" + c.a() + " e @" + c.b() + ": seguidores em comum "
                    + (c.followers() == null ? "indisponível" : c.followers())
                    + " · contas seguidas em comum " + (c.following() == null ? "indisponível" : c.following())));
        }
        body.getChildren().add(new SectionCard("Conexões em comum", common));
        List<Row> numeric = r.rows().stream().filter(x -> x.numeric() && x.cells().stream().anyMatch(cell -> cell.value() != null)).toList();
        metric.setItems(FXCollections.observableArrayList(numeric));
        if (!numeric.isEmpty()) {
            metric.setValue(numeric.get(0));
        }
        HBox mb = new HBox(8, new Label("Métrica:"), metric);
        mb.setAlignment(Pos.CENTER_LEFT);
        body.getChildren().add(new SectionCard("Gráfico comparativo", new VBox(8, mb, chartHost)));
        renderChart();
        VBox notes = new VBox(4);
        r.notes().forEach(n -> notes.getChildren().add(note(n)));
        body.getChildren().add(new SectionCard("Cobertura e observações", notes));
        Button csv = new Button("Exportar…");
        Button json = new Button();
        json.setVisible(false);
        json.setManaged(false);
        csv.setOnAction(e -> actions.export().accept("", result));
        json.setOnAction(e -> actions.export().accept("", result));
        body.getChildren().add(new HBox(8, csv, json));
    }

    private void renderChart() {
        chartHost.getChildren().clear();
        Row r = metric.getValue();
        if (r == null || result == null) return;
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        BarChart<String, Number> chart = new BarChart<>(x, y);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setPrefHeight(240);
        XYChart.Series<String, Number> s = new XYChart.Series<>();
        for (int i = 0; i < r.cells().size(); i++) {
            Long v = r.cells().get(i).value();
            if (v != null) s.getData().add(new XYChart.Data<>("@" + result.logins().get(i), v));
        }
        chart.getData().add(s);
        chartHost.getChildren().add(chart);
        if (s.getData().size() < r.cells().size()) {
            chartHost.getChildren().add(note("Perfis sem dado para esta métrica não aparecem no gráfico (indisponível ≠ zero)."));
        }
    }

    private static Label head(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("section-title");
        return l;
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.getStyleClass().add("note");
        return l;
    }
}
