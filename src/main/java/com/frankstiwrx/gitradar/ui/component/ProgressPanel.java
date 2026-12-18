package com.frankstiwrx.gitradar.ui.component;

import com.frankstiwrx.gitradar.i18n.I18n;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Progresso de uma coleta longa, com botão de cancelamento. */
public final class ProgressPanel extends VBox {

    private final Label text = new Label();
    private final ProgressBar bar = new ProgressBar(0);

    public ProgressPanel(String title, Runnable onCancel) {
        getStyleClass().add("card");
        setSpacing(8);
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        bar.setMaxWidth(Double.MAX_VALUE);
        bar.getStyleClass().add("api-bar");
        Button cancel = new Button(I18n.t("common.cancelar"));
        cancel.setOnAction(e -> onCancel.run());
        HBox row = new HBox(12, bar, cancel);
        HBox.setHgrow(bar, Priority.ALWAYS);
        text.getStyleClass().add("api-detail");
        getChildren().addAll(t, row, text);
    }

    public void update(int done, int total, String message) {
        bar.setProgress(total <= 0 ? ProgressBar.INDETERMINATE_PROGRESS : (double) done / total);
        text.setText(message);
    }
}
