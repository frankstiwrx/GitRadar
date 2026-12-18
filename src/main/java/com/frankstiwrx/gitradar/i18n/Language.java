package com.frankstiwrx.gitradar.i18n;

import java.util.Locale;
import java.util.Optional;

/** Idiomas suportados pela interface. O código é o valor gravado na preferência do usuário. */
public enum Language {
    PT_BR("pt-BR", "Português (Brasil)", Locale.forLanguageTag("pt-BR")),
    EN("en", "English", Locale.forLanguageTag("en")),
    ES("es", "Español", Locale.forLanguageTag("es"));

    public static final Language DEFAULT = PT_BR;

    private final String code;
    private final String displayName;
    private final Locale locale;

    Language(String code, String displayName, Locale locale) {
        this.code = code;
        this.displayName = displayName;
        this.locale = locale;
    }

    public String code() {
        return code;
    }

    /** Nome do idioma escrito no próprio idioma (não é traduzido). */
    public String displayName() {
        return displayName;
    }

    public Locale locale() {
        return locale;
    }

    /** Interpreta o código gravado; aceita variações como "pt_BR", "EN" ou "es-ES". Vazio se desconhecido. */
    public static Optional<Language> parse(String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        String t = text.strip().replace('_', '-').toLowerCase(Locale.ROOT);
        for (Language l : values()) {
            if (l.code.toLowerCase(Locale.ROOT).equals(t)) return Optional.of(l);
        }
        String base = t.contains("-") ? t.substring(0, t.indexOf('-')) : t;
        return switch (base) {
            case "pt" -> Optional.of(PT_BR);
            case "en" -> Optional.of(EN);
            case "es" -> Optional.of(ES);
            default -> Optional.empty();
        };
    }

    @Override
    public String toString() {
        return displayName;
    }
}
