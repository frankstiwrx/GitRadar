package com.frankstiwrx.gitradar.api;

import com.frankstiwrx.gitradar.exception.OperationCancelledException;

import java.time.Duration;

/** Espera controlada e cancelável (substituível em testes). */
@FunctionalInterface
public interface Sleeper {

    void sleep(Duration duration, CancellationToken token);

    /** Implementação real: dorme em fatias curtas, verificando o cancelamento. */
    Sleeper REAL = (duration, token) -> {
        long end = System.nanoTime() + duration.toNanos();
        try {
            long remaining;
            while ((remaining = end - System.nanoTime()) > 0) {
                token.throwIfCancelled();
                Thread.sleep(Math.min(100, Math.max(1, remaining / 1_000_000)));
            }
            token.throwIfCancelled();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OperationCancelledException();
        }
    };
}
