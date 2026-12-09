package com.frankstiwrx.gitradar.exception;

/** A consulta foi cancelada pelo chamador. */
public class OperationCancelledException extends GitRadarException {

    public OperationCancelledException() {
        super("Consulta cancelada.");
    }
}
