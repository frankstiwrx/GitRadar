package com.frankstiwrx.gitradar.ui.component;

import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Faixa de mensagem (erro, aviso ou informação). */
public final class Banner extends VBox {

    public enum Level { ERROR, WARN, INFO }

    public Banner(Level level, String title, String text) {
        getStyleClass().addAll("banner", switch (level) {
            case ERROR -> "banner-error";
            case WARN -> "banner-warn";
            case INFO -> "banner-info";
        });
        Label t = new Label(title);
        t.getStyleClass().add("banner-title");
        Label d = new Label(text);
        d.getStyleClass().add("banner-text");
        getChildren().addAll(t, d);
    }
}
