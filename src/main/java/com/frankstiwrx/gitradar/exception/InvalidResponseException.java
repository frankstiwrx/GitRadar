package com.frankstiwrx.gitradar.exception;

/** A resposta da API é inválida: JSON corrompido, formato inesperado ou campos obrigatórios ausentes. */
public class InvalidResponseException extends GitHubApiException {

    public InvalidResponseException(String message) {
        super(message, 0);
    }

    public InvalidResponseException(String message, Throwable cause) {
        super(message, 0, cause);
    }
}
