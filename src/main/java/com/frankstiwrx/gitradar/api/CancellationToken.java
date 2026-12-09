package com.frankstiwrx.gitradar.api;

import com.frankstiwrx.gitradar.exception.OperationCancelledException;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Sinalizador de cancelamento cooperativo para consultas em andamento. */
public final class CancellationToken {

    private volatile boolean cancelled;
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();

    public static CancellationToken create() {
        return new CancellationToken();
    }

    public void cancel() {
        if (!cancelled) {
            cancelled = true;
            listeners.forEach(Runnable::run);
        }
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void throwIfCancelled() {
        if (cancelled) {
            throw new OperationCancelledException();
        }
    }

    /** Registra uma ação executada no cancelamento (imediatamente, se já cancelado). Retorna o desregistro. */
    public Runnable onCancel(Runnable action) {
        listeners.add(action);
        if (cancelled) {
            action.run();
        }
        return () -> listeners.remove(action);
    }
}
