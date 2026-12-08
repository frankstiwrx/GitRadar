package com.frankstiwrx.gitradar;

import com.frankstiwrx.gitradar.app.GitRadarApp;

/**
 * Ponto de entrada do GitRadar. Toda a lógica fica em {@link GitRadarApp}.
 */
public class Main {

    public static void main(String[] args) {
        System.exit(GitRadarApp.run(args));
    }
}
