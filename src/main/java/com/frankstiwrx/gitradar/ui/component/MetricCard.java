package com.frankstiwrx.gitradar.ui.component;

import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Cartão de métrica: título, valor e observação. Valor indisponível usa estilo próprio (≠ zero). */
public final class MetricCard extends VBox {

    private final Label value = new Label();
    private final Label hint = new Label();

    public MetricCard(String title, String accentClass) {
        getStyleClass().addAll("card", "metric-card", accentClass);
        Label t = new Label(title);
        t.getStyleClass().add("metric-title");
        t.setWrapText(true);
        t.setMinHeight(Region.USE_PREF_SIZE);
        value.getStyleClass().add("metric-value");
        hint.getStyleClass().add("metric-hint");
        hint.setWrapText(true);
        hint.setMinHeight(Region.USE_PREF_SIZE);
        getChildren().addAll(t, value, hint);
    }

    /** @param available false quando a API não informou o campo (exibido como "-", nunca "0") */
    public void set(String text, boolean available, String hintText) {
        value.setText(text);
        hint.setText(hintText);
        if (available) {
            getStyleClass().remove("metric-unavailable");
        } else if (!getStyleClass().contains("metric-unavailable")) {
            getStyleClass().add("metric-unavailable");
        }
    }
}
