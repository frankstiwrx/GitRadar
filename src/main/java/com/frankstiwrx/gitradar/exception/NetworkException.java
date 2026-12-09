package com.frankstiwrx.gitradar.exception;

/** Falha de conexão, timeout ou erro de servidor (5xx) após esgotar as tentativas. */
public class NetworkException extends GitHubApiException {

    private final boolean timeout;

    public NetworkException(String message, int status, boolean timeout, Throwable cause) {
        super(message, status, cause);
        this.timeout = timeout;
    }

    public boolean isTimeout() {
        return timeout;
    }
}
