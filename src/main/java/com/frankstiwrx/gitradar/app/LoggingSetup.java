package com.frankstiwrx.gitradar.app;

import java.nio.file.Path;

/**
 * Define o diretório de logs antes da inicialização do Logback.
 * Deve ser chamado antes de qualquer criação de Logger.
 */
public final class LoggingSetup {

    public static final String LOG_DIR_PROPERTY = "gitradar.logdir";

    private LoggingSetup() {
    }

    public static void configure(Path logsDir) {
        if (System.getProperty(LOG_DIR_PROPERTY) == null) {
            System.setProperty(LOG_DIR_PROPERTY, logsDir.toAbsolutePath().toString());
        }
    }
}
