package com.frankstiwrx.gitradar.exception;

/** Uma consulta paginada terminou parcialmente e o chamador exigiu resultado completo. */
public class IncompleteResultException extends GitHubApiException {

    public IncompleteResultException(String message, Throwable cause) {
        super(message, 0, cause);
    }
}
