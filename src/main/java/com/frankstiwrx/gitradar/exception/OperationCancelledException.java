package com.frankstiwrx.gitradar.exception;

import com.frankstiwrx.gitradar.i18n.I18n;

/** A consulta foi cancelada pelo chamador. */
public class OperationCancelledException extends GitRadarException {

    public OperationCancelledException() {
        super(I18n.t("operation_cancelled_exception.consulta_cancelada"));
    }
}
