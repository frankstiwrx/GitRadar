package com.frankstiwrx.gitradar.i18n;

import com.frankstiwrx.gitradar.config.UserConfig;
import com.frankstiwrx.gitradar.storage.TempDirs;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class LanguagePersistenceTest {

    final Path dir = TempDirs.create();

    @AfterEach
    void clean() {
        TempDirs.cleanup(dir);
        I18n.setLanguage(Language.PT_BR);
    }

    @Test
    void savesAndRestoresThePreferenceWithoutTouchingOtherSettings() throws Exception {
        Path f = dir.resolve("config.properties");
        Files.writeString(f, "# nota\ngithub.defaultUsername=ana\n");
        var cfg = new UserConfig(f);
        cfg.set("ui.language", Language.ES.code());
        String txt = Files.readString(f);
        assertTrue(txt.contains("# nota"));
        assertTrue(txt.contains("github.defaultUsername=ana"));
        assertTrue(txt.contains("ui.language=es"));

        var again = new UserConfig(f);
        assertEquals(Language.ES, Language.parse(again.get("ui.language", null)).orElse(Language.DEFAULT));
    }

    @Test
    void freshInstallDefaultsToPortugueseRegardlessOfOs() {
        var cfg = new UserConfig(dir.resolve("config.properties"));
        assertEquals(Language.PT_BR, Language.parse(cfg.get("ui.language", null)).orElse(Language.DEFAULT));
    }

    @Test
    void invalidStoredValueFallsBackToDefault() throws Exception {
        Path f = dir.resolve("config.properties");
        Files.writeString(f, "ui.language=klingon\n");
        var cfg = new UserConfig(f);
        assertEquals(Language.DEFAULT, Language.parse(cfg.get("ui.language", null)).orElse(Language.DEFAULT));
    }

    @Test
    void switchingLanguageTwiceKeepsTheLatest() {
        I18n.setLanguage(Language.EN);
        I18n.setLanguage(Language.ES);
        assertEquals(Language.ES, I18n.language());
        assertEquals("Archivados", I18n.t("common.arquivados"));
    }
}
