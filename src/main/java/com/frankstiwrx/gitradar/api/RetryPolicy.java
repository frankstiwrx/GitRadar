package com.frankstiwrx.gitradar.api;

import java.time.Duration;

/**
 * Política de novas tentativas, sempre limitada.
 *
 * @param maxAttempts  total de tentativas por requisição (inclui a primeira)
 * @param baseBackoff  espera inicial para falhas transitórias (dobra a cada tentativa)
 * @param maxWait      maior espera tolerada; esperas maiores (ex.: limite primário) viram erro
 */
public record RetryPolicy(int maxAttempts, Duration baseBackoff, Duration maxWait) {

    public RetryPolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts deve ser >= 1");
        }
    }

    public static RetryPolicy standard() {
        return new RetryPolicy(3, Duration.ofSeconds(1), Duration.ofSeconds(30));
    }

    public Duration backoff(int attemptsDone) {
        return baseBackoff.multipliedBy(1L << Math.min(attemptsDone - 1, 6));
    }
}
