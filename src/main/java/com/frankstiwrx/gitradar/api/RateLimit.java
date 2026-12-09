package com.frankstiwrx.gitradar.api;

import java.net.http.HttpHeaders;
import java.time.Instant;
import java.util.Optional;

/** Estado do limite de requisições informado pelos cabeçalhos x-ratelimit-*. */
public record RateLimit(int limit, int remaining, int used, Instant resetAt, String resource) {

    public boolean isExhausted() {
        return remaining <= 0;
    }

    public static Optional<RateLimit> from(HttpHeaders headers) {
        Optional<Integer> limit = intHeader(headers, "x-ratelimit-limit");
        Optional<Integer> remaining = intHeader(headers, "x-ratelimit-remaining");
        Optional<Long> reset = headers.firstValue("x-ratelimit-reset").flatMap(RateLimit::parseLong);
        if (limit.isEmpty() || remaining.isEmpty() || reset.isEmpty()) {
            return Optional.empty();
        }
        int used = intHeader(headers, "x-ratelimit-used").orElse(limit.get() - remaining.get());
        String resource = headers.firstValue("x-ratelimit-resource").orElse("core");
        return Optional.of(new RateLimit(limit.get(), remaining.get(), used, Instant.ofEpochSecond(reset.get()), resource));
    }

    private static Optional<Integer> intHeader(HttpHeaders h, String name) {
        return h.firstValue(name).flatMap(RateLimit::parseLong).map(Long::intValue);
    }

    private static Optional<Long> parseLong(String s) {
        try {
            return Optional.of(Long.parseLong(s.trim()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
