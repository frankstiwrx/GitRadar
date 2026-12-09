package com.frankstiwrx.gitradar.ui.component;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;

/** Logotipo próprio do GitRadar: anéis de radar com varredura e um ponto de destaque. */
public final class RadarLogo extends Pane {

    public RadarLogo(double size) {
        double c = size / 2;
        Circle outer = ring(c, size * 0.46);
        Circle mid = ring(c, size * 0.30);
        Arc sweep = new Arc(c, c, size * 0.46, size * 0.46, 20, 70);
        sweep.setType(ArcType.ROUND);
        sweep.setFill(Color.web("#3FB950", 0.28));
        sweep.setStroke(null);
        Circle dot = new Circle(c + size * 0.17, c - size * 0.15, size * 0.07, Color.web("#3FB950"));
        Circle core = new Circle(c, c, size * 0.05, Color.web("#58A6FF"));
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        getChildren().addAll(outer, mid, sweep, dot, core);
    }

    private static Circle ring(double c, double r) {
        Circle circle = new Circle(c, c, r);
        circle.setFill(Color.TRANSPARENT);
        circle.setStroke(Color.web("#30363D"));
        circle.setStrokeWidth(1.6);
        return circle;
    }
}
