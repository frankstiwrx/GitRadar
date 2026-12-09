package com.frankstiwrx.gitradar.exception;

import java.time.Instant;

/** Limite de requisições (primário ou secundário) atingido e a espera excede o tolerável. */
public class RateLimitException extends GitHubApiException {

    private final Instant retryAt;
    private final boolean secondary;

    public RateLimitException(String message, int status, Instant retryAt, boolean secondary) {
        super(message, status);
        this.retryAt = retryAt;
        this.secondary = secondary;
    }

    /** Momento a partir do qual novas requisições são permitidas; pode ser nulo se desconhecido. */
    public Instant retryAt() {
        return retryAt;
    }

    public boolean isSecondary() {
        return secondary;
    }
}
