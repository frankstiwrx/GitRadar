package com.frankstiwrx.gitradar.exception;

/** Falha na comunicação com a API do GitHub. {@code status} é 0 quando não houve resposta HTTP. */
public class GitHubApiException extends GitRadarException {

    private final int status;

    public GitHubApiException(String message, int status) {
        super(message);
        this.status = status;
    }

    public GitHubApiException(String message, int status, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
