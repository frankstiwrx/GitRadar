package com.frankstiwrx.gitradar.config;

import com.frankstiwrx.gitradar.exception.ConfigurationException;
import com.frankstiwrx.gitradar.storage.TempDirs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class UserConfigTest {

    final Path dir = TempDirs.create();

    @AfterEach
    void clean() { TempDirs.cleanup(dir); }

    @Test
    void setsKeysPreservingOtherLinesAndComments() throws Exception {
        Path f = dir.resolve("config.properties");
        Files.writeString(f, "# meu comentário\ngithub.timeoutSeconds=30\ngithub.defaultUsername=velho\n");
        var c = new UserConfig(f);
        assertEquals("velho", c.get("github.defaultUsername", ""));
        c.set("github.defaultUsername", "novo");
        c.set("backup.auto", "false");
        String txt = Files.readString(f);
        assertTrue(txt.contains("# meu comentário"));
        assertTrue(txt.contains("github.timeoutSeconds=30"));
        assertTrue(txt.contains("github.defaultUsername=novo"));
        assertFalse(c.getBoolean("backup.auto", true));
        assertEquals("fallback", new UserConfig(dir.resolve("nao-existe")).get("x", "fallback"));
        assertTrue(new UserConfig(dir.resolve("nao-existe")).getBoolean("backup.auto", true));
    }

    @Test
    void refusesSensitiveOrUnknownKeysAndMultilineValues() {
        var c = new UserConfig(dir.resolve("c.properties"));
        assertThrows(ConfigurationException.class, () -> c.set("github.token", "abc"));
        assertThrows(ConfigurationException.class, () -> c.set("GITHUB_TOKEN", "abc"));
        assertThrows(ConfigurationException.class, () -> c.set("github.defaultUsername", "a\nb=c"));
        assertFalse(Files.exists(dir.resolve("c.properties")));
    }

    @Test
    void configToStringNeverShowsToken() {
        var cfg = new AppConfig("https://api.github.com", java.time.Duration.ofSeconds(5), "x", "ghp_segredo");
        assertFalse(cfg.toString().contains("ghp_segredo"));
    }
}
