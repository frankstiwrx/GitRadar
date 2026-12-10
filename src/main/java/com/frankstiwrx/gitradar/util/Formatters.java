package com.frankstiwrx.gitradar.util;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formatação em português brasileiro. Valores ausentes nunca viram "0". */
public final class Formatters {

    public static final String UNAVAILABLE = "Não informado";
    private static final Locale PT_BR = Locale.forLanguageTag("pt-BR");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", PT_BR);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", PT_BR);

    private Formatters() {
    }

    /** Número com separador de milhar; nulo → "—" (indisponível), zero → "0". */
    public static String count(Integer value) {
        return value == null ? "—" : NumberFormat.getIntegerInstance(PT_BR).format(value);
    }

    public static String date(Instant instant, ZoneId zone) {
        return instant == null ? UNAVAILABLE : DATE.format(instant.atZone(zone));
    }

    public static String dateOrDash(Instant instant, ZoneId zone) {
        return instant == null ? "—" : DATE.format(instant.atZone(zone));
    }

    public static String dateTime(Instant instant, ZoneId zone) {
        return instant == null ? UNAVAILABLE : DATE_TIME.format(instant.atZone(zone));
    }

    public static String time(Instant instant, ZoneId zone) {
        return instant == null ? UNAVAILABLE : TIME.format(instant.atZone(zone));
    }

    public static String orUnavailable(String text) {
        return text == null || text.isBlank() ? UNAVAILABLE : text.strip();
    }
}
