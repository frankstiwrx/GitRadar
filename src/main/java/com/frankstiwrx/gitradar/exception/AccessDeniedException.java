package com.frankstiwrx.gitradar.exception;

/** HTTP 403 que não é limite de requisições (acesso proibido ao recurso). */
public class AccessDeniedException extends GitHubApiException {

    public AccessDeniedException(String message) {
        super(message, 403);
    }
}
