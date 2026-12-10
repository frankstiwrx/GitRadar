package com.frankstiwrx.gitradar.config;

import java.nio.file.Path;
import java.util.Map;

/**
 * Diretórios de dados do usuário, fora do repositório.
 * Ordem: GITRADAR_HOME, %APPDATA%\GitRadar, ~/.gitradar.
 */
public record AppPaths(Path dataDir) {

    public static final String HOME_ENV = "GITRADAR_HOME";

    public static AppPaths resolve(Map<String, String> env) {
        String home = env.get(HOME_ENV);
        if (home != null && !home.isBlank()) {
            return new AppPaths(Path.of(home));
        }
        String appData = env.get("APPDATA");
        if (appData != null && !appData.isBlank()) {
            return new AppPaths(Path.of(appData, "GitRadar"));
        }
        return new AppPaths(Path.of(System.getProperty("user.home"), ".gitradar"));
    }

    public Path logsDir() {
        return dataDir.resolve("logs");
    }

    /** Snapshots, falhas de sincronização e eventos (dados pessoais; nunca dentro do repositório). */
    public Path historyDir() {
        return dataDir.resolve("history");
    }

    public Path monitorFile() {
        return dataDir.resolve("monitor.json");
    }

    public Path configFile() {
        return dataDir.resolve("config.properties");
    }
}
