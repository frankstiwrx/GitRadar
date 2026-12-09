package com.frankstiwrx.gitradar.exception;

/** O destino de uma requisição (paginação ou redirecionamento) não pertence à API configurada. */
public class UntrustedDestinationException extends GitHubApiException {

    public UntrustedDestinationException(String message) {
        super(message, 0);
    }
}
