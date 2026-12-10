package com.frankstiwrx.gitradar.ui.component;

import javafx.scene.control.Label;

/** Etiqueta de estado (ex.: "Completo", "Parcial"). */
public final class StatusChip extends Label {

    public enum Kind { OK, WARN, ERROR, MUTED }

    public StatusChip(String text, Kind kind) {
        super(text);
        getStyleClass().addAll("status-chip", switch (kind) {
            case OK -> "status-ok";
            case WARN -> "status-warn";
            case ERROR -> "status-error";
            case MUTED -> "status-muted";
        });
    }
}
