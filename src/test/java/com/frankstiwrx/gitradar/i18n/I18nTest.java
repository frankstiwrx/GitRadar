package com.frankstiwrx.gitradar.i18n;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class I18nTest {

    @AfterEach
    void reset() {
        I18n.setLanguage(Language.PT_BR);
    }

    @Test
    void defaultLanguageIsPortugueseBrazil() {
        assertEquals(Language.PT_BR, Language.DEFAULT);
        assertEquals("pt-BR", Language.DEFAULT.code());
        assertEquals("Cancelar", I18n.t("common.cancelar"));
    }

    @Test
    void loadsEachLanguage() {
        I18n.setLanguage(Language.EN);
        assertEquals("Cancel", I18n.t("common.cancelar"));
        assertEquals("en", I18n.locale().getLanguage());
        I18n.setLanguage(Language.ES);
        assertEquals("Cancelar", I18n.t("common.cancelar"));
        assertEquals("Configuración", I18n.t("common.configuracoes"));
        I18n.setLanguage(Language.PT_BR);
        assertEquals("Configurações", I18n.t("common.configuracoes"));
    }

    @Test
    void parsesCodesLeniently() {
        assertEquals(Language.PT_BR, Language.parse("pt-BR").orElseThrow());
        assertEquals(Language.PT_BR, Language.parse("pt_BR").orElseThrow());
        assertEquals(Language.EN, Language.parse("EN").orElseThrow());
        assertEquals(Language.ES, Language.parse("es-ES").orElseThrow());
        assertTrue(Language.parse("xx").isEmpty());
        assertTrue(Language.parse(null).isEmpty());
        assertTrue(Language.parse("  ").isEmpty());
    }

    @Test
    void missingKeyNeverThrowsAndReturnsTheKey() {
        for (Language l : Language.values()) {
            I18n.setLanguage(l);
            assertEquals("chave.que.nao.existe", I18n.t("chave.que.nao.existe"));
            assertFalse(I18n.has("chave.que.nao.existe"));
        }
        assertDoesNotThrow(() -> I18n.t(null));
    }

    @Test
    void nullLanguageFallsBackToDefault() {
        I18n.setLanguage(Language.EN);
        I18n.setLanguage(null);
        assertEquals(Language.PT_BR, I18n.language());
    }

    @Test
    void appliesParameters() {
        I18n.setLanguage(Language.EN);
        assertEquals("Language changed to English.", I18n.t("language.changed", "English"));
        I18n.setLanguage(Language.PT_BR);
        assertEquals("Idioma alterado para English.", I18n.t("language.changed", "English"));
        assertEquals("Language changed to Español.", I18n.in(Language.EN, "language.changed", "Español"));
    }

    @Test
    void notifiesListenersAndSurvivesBrokenOnes() {
        List<Language> seen = new ArrayList<>();
        java.util.function.Consumer<Language> broken = l -> { throw new IllegalStateException("x"); };
        java.util.function.Consumer<Language> ok = seen::add;
        I18n.addListener(broken);
        I18n.addListener(ok);
        try {
            I18n.setLanguage(Language.ES);
            assertEquals(List.of(Language.ES), seen);
            assertEquals(Language.ES, I18n.language());
        } finally {
            I18n.removeListener(broken);
            I18n.removeListener(ok);
        }
    }

    @Test
    void languageNamesAreShownInTheirOwnLanguage() {
        assertEquals("Português (Brasil)", Language.PT_BR.displayName());
        assertEquals("English", Language.EN.displayName());
        assertEquals("Español", Language.ES.displayName());
    }
}
