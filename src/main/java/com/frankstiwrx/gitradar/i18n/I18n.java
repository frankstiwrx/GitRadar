package com.frankstiwrx.gitradar.i18n;

import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Serviço central de internacionalização. Resolve chaves nos arquivos {@code i18n/messages_*.properties}
 * (UTF-8), aplica parâmetros {@code {0}}, {@code {1}}... e nunca lança exceção: traduções ausentes caem
 * para o português (Brasil) e, em último caso, para a própria chave.
 */
public final class I18n {

    public static final String BASE = "i18n.messages";

    private static volatile Language current = Language.DEFAULT;
    private static volatile ResourceBundle bundle = load(Language.DEFAULT);
    private static volatile ResourceBundle fallback = bundle;
    private static final List<Consumer<Language>> LISTENERS = new CopyOnWriteArrayList<>();

    private I18n() {
    }

    private static ResourceBundle load(Language l) {
        try {
            return ResourceBundle.getBundle(BASE, l.locale(), ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES));
        } catch (MissingResourceException e) {
            return null;
        }
    }

    public static Language language() {
        return current;
    }

    public static Locale locale() {
        return current.locale();
    }

    /** Define o idioma da aplicação (nulo volta ao padrão) e avisa os ouvintes. */
    public static void setLanguage(Language language) {
        Language l = language == null ? Language.DEFAULT : language;
        ResourceBundle b = load(l);
        bundle = b == null ? fallback : b;
        current = l;
        for (Consumer<Language> c : LISTENERS) {
            try {
                c.accept(l);
            } catch (RuntimeException ignored) {
                // um ouvinte com defeito não pode impedir a troca de idioma
            }
        }
    }

    public static void addListener(Consumer<Language> listener) {
        LISTENERS.add(listener);
    }

    public static void removeListener(Consumer<Language> listener) {
        LISTENERS.remove(listener);
    }

    public static boolean has(String key) {
        return lookup(bundle, key) != null || lookup(fallback, key) != null;
    }

    /** Mensagem no idioma atual; argumentos substituem {0}, {1}... (sem regras de aspas ou de número). */
    public static String t(String key, Object... args) {
        String raw = lookup(bundle, key);
        if (raw == null) raw = lookup(fallback, key);
        if (raw == null) return key;
        return args == null || args.length == 0 ? raw : format(raw, args);
    }

    /** Mensagem em um idioma específico (usada por testes e pela verificação de chaves). */
    public static String in(Language language, String key, Object... args) {
        ResourceBundle b = load(language);
        String raw = lookup(b, key);
        if (raw == null) raw = lookup(fallback, key);
        if (raw == null) return key;
        return args == null || args.length == 0 ? raw : format(raw, args);
    }

    private static String lookup(ResourceBundle b, String key) {
        if (b == null || key == null) return null;
        try {
            String v = b.getString(key);
            return v.isBlank() ? null : v;
        } catch (MissingResourceException e) {
            return null;
        }
    }

    static String format(String pattern, Object[] args) {
        StringBuilder out = new StringBuilder(pattern.length() + 16);
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '{') {
                int end = pattern.indexOf('}', i);
                if (end > i + 1) {
                    String n = pattern.substring(i + 1, end);
                    if (n.chars().allMatch(Character::isDigit)) {
                        int idx = Integer.parseInt(n);
                        out.append(idx < args.length ? String.valueOf(args[idx]) : "{" + n + "}");
                        i = end;
                        continue;
                    }
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
