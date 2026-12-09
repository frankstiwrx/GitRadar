package com.frankstiwrx.gitradar.ui;

import com.frankstiwrx.gitradar.app.AppContext;
import javafx.application.Application;

/** Inicia a interface gráfica. Bloqueia até a janela ser fechada. */
public final class UiLauncher {

    private UiLauncher() {
    }

    public static void launch(AppContext context) {
        GitRadarApplication.context = context;
        Application.launch(GitRadarApplication.class);
    }
}
