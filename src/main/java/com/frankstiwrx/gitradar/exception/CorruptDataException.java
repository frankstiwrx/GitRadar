package com.frankstiwrx.gitradar.exception;

/** Arquivo de armazenamento inválido ou de versão não suportada. O arquivo nunca é sobrescrito. */
public class CorruptDataException extends StorageException {

    public CorruptDataException(String message) {
        super(message);
    }

    public CorruptDataException(String message, Throwable cause) {
        super(message, cause);
    }
}
