package com.frankstiwrx.gitradar.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AppPathsTest {

    @Test
    void gitradarHomeHasPriority() {
        AppPaths p = AppPaths.resolve(Map.of("GITRADAR_HOME", "X", "APPDATA", "Y"));
        assertEquals(Path.of("X"), p.dataDir());
        assertEquals(Path.of("X", "logs"), p.logsDir());
    }

    @Test
    void fallsBackToAppData() {
        assertEquals(Path.of("Y", "GitRadar"), AppPaths.resolve(Map.of("APPDATA", "Y")).dataDir());
    }

    @Test
    void fallsBackToUserHome() {
        assertEquals(Path.of(System.getProperty("user.home"), ".gitradar"), AppPaths.resolve(Map.of()).dataDir());
    }
}
