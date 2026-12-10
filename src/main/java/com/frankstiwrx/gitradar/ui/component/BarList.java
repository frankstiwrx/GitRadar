package com.frankstiwrx.gitradar.ui.component;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/** Gráfico de barras horizontais simples: rótulo, barra proporcional ao maior valor e texto do valor. */
public final class BarList extends VBox {

    public record Row(String label, double value, String valueText) {
    }

    public BarList(List<Row> rows, String accentClass) {
        getStyleClass().add("bar-list");
        setSpacing(6);
        double max = rows.stream().mapToDouble(Row::value).max().orElse(0);
        for (Row r : rows) {
            Label name = new Label(r.label());
            name.getStyleClass().add("bar-label");
            name.setMinWidth(130);
            name.setPrefWidth(130);
            name.setMaxWidth(130);
            Region fill = new Region();
            fill.getStyleClass().addAll("bar-fill", accentClass);
            StackPane track = new StackPane(fill);
            track.getStyleClass().add("bar-track");
            StackPane.setAlignment(fill, Pos.CENTER_LEFT);
            double ratio = max <= 0 ? 0 : r.value() / max;
            fill.maxWidthProperty().bind(track.widthProperty().multiply(Math.max(ratio, 0.0)));
            fill.setMinWidth(0);
            if (ratio > 0) {
                fill.setPrefWidth(2);
            }
            fill.setPrefHeight(10);
            track.setPrefHeight(10);
            track.setMaxHeight(10);
            HBox.setHgrow(track, Priority.ALWAYS);
            Label val = new Label(r.valueText());
            val.getStyleClass().add("bar-value");
            val.setMinWidth(96);
            val.setAlignment(Pos.CENTER_RIGHT);
            HBox row = new HBox(10, name, track, val);
            row.setAlignment(Pos.CENTER_LEFT);
            getChildren().add(row);
        }
    }
}
