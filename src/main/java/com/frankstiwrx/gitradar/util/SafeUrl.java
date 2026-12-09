package com.frankstiwrx.gitradar.util;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** Validação de URLs vindas da API antes de abri-las ou carregá-las (conteúdo externo não é confiável). */
public final class SafeUrl {

    private static final Pattern LOGIN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$");

    private SafeUrl() {
    }

    /** Aceita apenas https://github.com/... (ou www.github.com), sem credenciais embutidas. */
    public static Optional<URI> githubPage(String url) {
        return parse(url).filter(u -> {
            String h = u.getHost().toLowerCase(Locale.ROOT);
            return h.equals("github.com") || h.equals("www.github.com");
        });
    }

    /** Aceita apenas https em domínios de avatar do GitHub (*.githubusercontent.com). */
    public static Optional<URI> avatar(String url) {
        return parse(url).filter(u -> u.getHost().toLowerCase(Locale.ROOT).endsWith(".githubusercontent.com"));
    }

    /** URL do perfil: usa a URL informada se for segura; senão monta a partir do login validado. */
    public static Optional<URI> profile(String htmlUrl, String login) {
        Optional<URI> safe = githubPage(htmlUrl);
        if (safe.isPresent()) {
            return safe;
        }
        if (login != null && LOGIN.matcher(login).matches()) {
            return Optional.of(URI.create("https://github.com/" + login));
        }
        return Optional.empty();
    }

    private static Optional<URI> parse(String url) {
        if (url == null || url.isBlank()) {
            return Optional.empty();
        }
        try {
            URI u = URI.create(url.trim());
            if (!"https".equalsIgnoreCase(u.getScheme()) || u.getHost() == null || u.getUserInfo() != null) {
                return Optional.empty();
            }
            return Optional.of(u);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
