package com.frankstiwrx.gitradar.exception;

/** HTTP 404: o recurso não existe ou não é público. */
public class NotFoundException extends GitHubApiException {

    public NotFoundException(String message) {
        super(message, 404);
    }
}
