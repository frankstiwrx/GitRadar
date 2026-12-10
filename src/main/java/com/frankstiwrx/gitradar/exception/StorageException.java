package com.frankstiwrx.gitradar.exception;

/** Falha de leitura ou gravação do armazenamento local. */
public class StorageException extends GitRadarException {

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
