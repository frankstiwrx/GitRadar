package com.frankstiwrx.gitradar.config;

import java.time.Duration;
import java.util.Optional;

/**
 * Configuração da aplicação. O token (opcional) nunca aparece em {@link #toString()}.
 */
public record AppConfig(String githubBaseUrl, Duration requestTimeout, String defaultUsername, String githubToken) {

    public Optional<String> token() {
        return Optional.ofNullable(githubToken);
    }

    @Override
    public String toString() {
        return "AppConfig[githubBaseUrl=" + githubBaseUrl
                + ", requestTimeout=" + requestTimeout
                + ", defaultUsername=" + defaultUsername
                + ", githubToken=" + (githubToken == null ? "ausente" : "***") + "]";
    }
}
