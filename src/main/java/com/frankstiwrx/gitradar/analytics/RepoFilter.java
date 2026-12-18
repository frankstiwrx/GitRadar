package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.RepoInfo;

import java.util.Locale;

/**
 * Filtro de listagem de repositórios.
 *
 * @param query    texto buscado no nome e na descrição (vazio = sem filtro)
 * @param language linguagem principal exata; {@link #NO_LANGUAGE} = sem linguagem detectada; nulo = qualquer
 * @param kind     tipo de repositório
 */
public record RepoFilter(String query, String language, Kind kind) {

    public static final String NO_LANGUAGE = "\u0000sem-linguagem";

    public enum Kind {
        ALL("repo_filter.todos"), ORIGINAL("common.originais"), FORK("common.forks_2"), ARCHIVED("common.arquivados");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return I18n.t(label);
        }
    }

    public static RepoFilter none() {
        return new RepoFilter("", null, Kind.ALL);
    }

    public boolean matches(RepoInfo r) {
        boolean kindOk = switch (kind == null ? Kind.ALL : kind) {
            case ALL -> true;
            case ORIGINAL -> !r.fork();
            case FORK -> r.fork();
            case ARCHIVED -> r.archived();
        };
        if (!kindOk) {
            return false;
        }
        if (language != null) {
            boolean ok = language.equals(NO_LANGUAGE) ? r.language() == null || r.language().isBlank()
                    : language.equals(r.language());
            if (!ok) {
                return false;
            }
        }
        if (query == null || query.isBlank()) {
            return true;
        }
        String q = query.strip().toLowerCase(Locale.ROOT);
        return r.name().toLowerCase(Locale.ROOT).contains(q)
                || (r.description() != null && r.description().toLowerCase(Locale.ROOT).contains(q));
    }
}
