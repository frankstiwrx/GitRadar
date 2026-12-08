package com.frankstiwrx.gitradar.exception;

/** Exceção base do GitRadar; a mensagem deve ser compreensível ao usuário. */
public class GitRadarException extends RuntimeException {

    public GitRadarException(String message) {
        super(message);
    }

    public GitRadarException(String message, Throwable cause) {
        super(message, cause);
    }
}
