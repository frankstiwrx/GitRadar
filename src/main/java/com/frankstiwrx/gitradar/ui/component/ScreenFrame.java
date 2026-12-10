package com.frankstiwrx.gitradar.ui.component;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Estrutura comum das telas: título, subtítulo, ações no cabeçalho e um corpo que alterna entre estados. */
public class ScreenFrame extends VBox {

    private final Label subtitle = new Label();
    private final HBox actions = new HBox(8);
    private final StackPane body = new StackPane();

    public ScreenFrame(String title) {
        getStyleClass().add("page");
        setSpacing(16);
        Label t = new Label(title);
        t.getStyleClass().add("text-title");
        subtitle.getStyleClass().addAll("text-muted");
        VBox titles = new VBox(2, t, subtitle);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        actions.setAlignment(Pos.CENTER_RIGHT);
        HBox header = new HBox(12, titles, grow, actions);
        header.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(body, Priority.ALWAYS);
        getChildren().addAll(header, body);
    }

    public void setSubtitle(String text) {
        subtitle.setText(text == null ? "" : text);
    }

    public HBox actions() {
        return actions;
    }

    public void showContent(Node node) {
        body.getChildren().setAll(node);
    }

    public void showLoading(String title, String text) {
        showContent(StateBox.loading(title, text));
    }

    public void showEmpty(String title, String text) {
        showContent(StateBox.empty(title, text));
    }

    public void showError(Banner.Level level, String title, String text) {
        VBox box = new VBox(new Banner(level, title, text));
        showContent(box);
    }
}
