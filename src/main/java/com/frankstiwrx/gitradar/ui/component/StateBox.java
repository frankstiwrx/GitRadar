package com.frankstiwrx.gitradar.ui.component;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.layout.VBox;

/** Estados vazio e de carregamento, com aparência consistente. */
public final class StateBox extends VBox {

    private StateBox(Node visual, String title, String text) {
        getStyleClass().add("state-box");
        Label t = new Label(title);
        t.getStyleClass().add("state-title");
        Label d = new Label(text);
        d.getStyleClass().add("state-text");
        d.setMaxWidth(420);
        getChildren().addAll(visual, t, d);
    }

    public static StateBox empty(String title, String text) {
        return new StateBox(new RadarLogo(72), title, text);
    }

    public static StateBox loading(String title, String text) {
        ProgressIndicator p = new ProgressIndicator();
        p.setPrefSize(40, 40);
        p.setMaxSize(40, 40);
        return new StateBox(p, title, text);
    }
}
