package com.frankstiwrx.gitradar.util;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.i18n.Language;

import java.text.NumberFormat;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Formatação de apresentação conforme o idioma selecionado. Valores ausentes nunca viram "0".
 * Serializações técnicas (JSON persistido, ids, ISO-8601) não usam estas funções.
 */
public final class Formatters {

    private Formatters() {
    }

    public static String unavailable() {
        return I18n.t("common.unavailable");
    }

    private static String datePattern(Language l) {
        return l == Language.EN ? "MM/dd/yyyy" : "dd/MM/yyyy";
    }

    private static String shortPattern(Language l) {
        return l == Language.EN ? "MM/dd HH:mm:ss" : "dd/MM HH:mm:ss";
    }

    /** Número inteiro com separador de milhar do idioma; nulo → "-" (indisponível), zero → "0". */
    public static String count(Integer value) {
        return value == null ? "-" : NumberFormat.getIntegerInstance(I18n.locale()).format(value);
    }

    public static String number(long value) {
        return NumberFormat.getIntegerInstance(I18n.locale()).format(value);
    }

    /** Número decimal com a quantidade de casas indicada e o separador do idioma. */
    public static String decimal(double value, int digits) {
        NumberFormat f = NumberFormat.getNumberInstance(I18n.locale());
        f.setMinimumFractionDigits(digits);
        f.setMaximumFractionDigits(digits);
        return f.format(value);
    }

    /** Percentual (valor em pontos percentuais, ex.: 12.5 → "12,5%"), opcionalmente com sinal. */
    public static String percent(double value, int digits, boolean signed) {
        String s = decimal(value, digits) + "%";
        return signed && value >= 0 ? "+" + s : s;
    }

    /** Tamanho em KB/MB a partir de bytes. */
    public static String bytes(long bytes) {
        double kb = bytes / 1024.0;
        return kb < 1024 ? decimal(kb, 1) + " KB" : decimal(kb / 1024.0, 2) + " MB";
    }

    public static String date(Instant instant, ZoneId zone) {
        return instant == null ? unavailable() : fmt(datePattern(I18n.language())).format(instant.atZone(zone));
    }

    public static String dateOrDash(Instant instant, ZoneId zone) {
        return instant == null ? "-" : fmt(datePattern(I18n.language())).format(instant.atZone(zone));
    }

    public static String dateTime(Instant instant, ZoneId zone) {
        return instant == null ? unavailable() : fmt(datePattern(I18n.language()) + " HH:mm:ss").format(instant.atZone(zone));
    }

    /** Data e hora curtas (sem ano), para eixos de gráficos. */
    public static String stamp(Instant instant, ZoneId zone) {
        return instant == null ? "-" : fmt(shortPattern(I18n.language())).format(instant.atZone(zone));
    }

    public static String time(Instant instant, ZoneId zone) {
        return instant == null ? unavailable() : fmt("HH:mm").format(instant.atZone(zone));
    }

    public static String orUnavailable(String text) {
        return text == null || text.isBlank() ? unavailable() : text.strip();
    }

    private static DateTimeFormatter fmt(String pattern) {
        Locale l = I18n.locale();
        return DateTimeFormatter.ofPattern(pattern, l);
    }
}
