package com.frankstiwrx.gitradar.ui.component;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Cartão com título e conteúdo. */
public final class SectionCard extends VBox {

    public SectionCard(String title, Node content) {
        getStyleClass().add("card");
        setSpacing(10);
        Label t = new Label(title);
        t.getStyleClass().add("section-title");
        t.setWrapText(true);
        t.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        getChildren().addAll(t, content);
    }
}
