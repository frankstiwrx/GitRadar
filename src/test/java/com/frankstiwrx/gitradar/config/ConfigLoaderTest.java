package com.frankstiwrx.gitradar.config;

import com.frankstiwrx.gitradar.exception.ConfigurationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ConfigLoaderTest {

    @TempDir
    Path dir;

    @Test
    void loadsDefaultsWithoutToken() {
        AppConfig c = ConfigLoader.load(new AppPaths(dir), Map.of());
        assertEquals("https://api.github.com", c.githubBaseUrl());
        assertEquals(Duration.ofSeconds(20), c.requestTimeout());
        assertTrue(c.token().isEmpty());
    }

    @Test
    void userFileOverridesDefaults() throws Exception {
        Files.writeString(dir.resolve("config.properties"), "github.timeoutSeconds=5\n");
        assertEquals(Duration.ofSeconds(5), ConfigLoader.load(new AppPaths(dir), Map.of()).requestTimeout());
    }

    @Test
    void invalidTimeoutIsRejected() throws Exception {
        Files.writeString(dir.resolve("config.properties"), "github.timeoutSeconds=abc\n");
        assertThrows(ConfigurationException.class, () -> ConfigLoader.load(new AppPaths(dir), Map.of()));
    }

    @Test
    void tokenComesFromEnvironmentAndIsNeverPrinted() {
        AppConfig c = ConfigLoader.load(new AppPaths(dir), Map.of("GITHUB_TOKEN", "ghp_segredo123"));
        assertEquals("ghp_segredo123", c.token().orElseThrow());
        assertFalse(c.toString().contains("ghp_segredo123"));
    }

    @Test
    void blankTokenIsTreatedAsAbsent() {
        assertTrue(ConfigLoader.load(new AppPaths(dir), Map.of("GITHUB_TOKEN", "  ")).token().isEmpty());
    }
}
