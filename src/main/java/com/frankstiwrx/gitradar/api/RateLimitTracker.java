package com.frankstiwrx.gitradar.api;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Guarda o último limite observado por recurso e notifica ouvintes (ex.: a interface gráfica). */
public final class RateLimitTracker {

    public static final String CORE = "core";

    private final Map<String, RateLimit> byResource = new ConcurrentHashMap<>();
    private final List<Consumer<RateLimit>> listeners = new CopyOnWriteArrayList<>();

    public void update(RateLimit limit) {
        byResource.put(limit.resource(), limit);
        listeners.forEach(l -> l.accept(limit));
    }

    public Optional<RateLimit> get(String resource) {
        return Optional.ofNullable(byResource.get(resource));
    }

    public Optional<RateLimit> core() {
        return get(CORE);
    }

    /** O ouvinte pode ser chamado de qualquer thread. */
    public void addListener(Consumer<RateLimit> listener) {
        listeners.add(listener);
    }
}
