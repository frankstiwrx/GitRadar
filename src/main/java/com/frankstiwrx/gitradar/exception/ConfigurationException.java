package com.frankstiwrx.gitradar.exception;

/** Falha ao carregar ou validar a configuração. */
public class ConfigurationException extends GitRadarException {

    public ConfigurationException(String message) {
        super(message);
    }

    public ConfigurationException(String message, Throwable cause) {
        super(message, cause);
    }
}
