package com.frankstiwrx.gitradar.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/** Notificações internas (somente em memória, limitadas). Não envia nada para fora do aplicativo. */
public final class NotificationCenter {

    public enum Level { INFO, WARN, ERROR }

    public record Notification(Instant at, Level level, String message) {
    }

    private static final int MAX = 100;
    private final Clock clock;
    private final List<Notification> items = new ArrayList<>();
    private final List<Consumer<Notification>> listeners = new CopyOnWriteArrayList<>();

    public NotificationCenter(Clock clock) {
        this.clock = clock;
    }

    public void post(Level level, String message) {
        Notification n = new Notification(clock.instant(), level, message);
        synchronized (items) {
            items.add(0, n);
            while (items.size() > MAX) items.remove(items.size() - 1);
        }
        listeners.forEach(l -> l.accept(n));
    }

    /** Mais recentes primeiro. */
    public List<Notification> all() {
        synchronized (items) {
            return List.copyOf(items);
        }
    }

    public void clear() {
        synchronized (items) {
            items.clear();
        }
    }

    public void addListener(Consumer<Notification> l) {
        listeners.add(l);
    }
}
