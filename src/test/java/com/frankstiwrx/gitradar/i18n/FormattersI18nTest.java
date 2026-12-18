package com.frankstiwrx.gitradar.i18n;

import com.frankstiwrx.gitradar.util.Formatters;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class FormattersI18nTest {

    static final Instant T = Instant.parse("2025-03-07T15:04:05Z");

    @AfterEach
    void reset() {
        I18n.setLanguage(Language.PT_BR);
    }

    @Test
    void portugueseUsesCommaAndDayFirst() {
        I18n.setLanguage(Language.PT_BR);
        assertEquals("1.234.567", Formatters.number(1_234_567));
        assertEquals("12,5%", Formatters.percent(12.5, 1, false));
        assertEquals("+12,5%", Formatters.percent(12.5, 1, true));
        assertEquals("07/03/2025", Formatters.date(T, ZoneOffset.UTC));
        assertEquals("1,5 KB", Formatters.bytes(1536));
        assertEquals("-", Formatters.count(null));
    }

    @Test
    void englishUsesDotAndMonthFirst() {
        I18n.setLanguage(Language.EN);
        assertEquals("1,234,567", Formatters.number(1_234_567));
        assertEquals("12.5%", Formatters.percent(12.5, 1, false));
        assertEquals("03/07/2025", Formatters.date(T, ZoneOffset.UTC));
        assertEquals("1.5 KB", Formatters.bytes(1536));
        assertTrue(Formatters.dateTime(T, ZoneOffset.UTC).startsWith("03/07/2025"));
        assertEquals("03/07 15:04:05", Formatters.stamp(T, ZoneOffset.UTC));
    }

    @Test
    void spanishUsesDayFirstWithSpanishSeparators() {
        I18n.setLanguage(Language.ES);
        assertTrue(Formatters.number(1_234_567).matches("1.234.567"));
        assertEquals("12,5%", Formatters.percent(12.5, 1, false));
        assertEquals("07/03/2025", Formatters.date(T, ZoneOffset.UTC));
        assertEquals("07/03 15:04:05", Formatters.stamp(T, ZoneOffset.UTC));
    }

    @Test
    void unavailableTextFollowsTheLanguage() {
        I18n.setLanguage(Language.PT_BR);
        assertEquals("Não informado", Formatters.unavailable());
        I18n.setLanguage(Language.EN);
        assertEquals("Not provided", Formatters.unavailable());
        I18n.setLanguage(Language.ES);
        assertEquals("No informado", Formatters.unavailable());
    }
}
