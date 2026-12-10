package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.Snapshot;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Consultas sobre a lista cronológica de snapshots de um perfil. */
public final class History {

    private History() {
    }

    public record Point(Instant at, long value) {
    }

    /** Snapshots com início no intervalo [from, to]; limites nulos são abertos. */
    public static List<Snapshot> between(List<Snapshot> all, Instant from, Instant to) {
        return all.stream().filter(s -> (from == null || !s.startedAt().isBefore(from))
                && (to == null || !s.startedAt().isAfter(to))).toList();
    }

    /** Última coleta com seguidores e seguindo completos. */
    public static Optional<Snapshot> lastCompleteConnections(List<Snapshot> chronological) {
        for (int i = chronological.size() - 1; i >= 0; i--) {
            if (chronological.get(i).connectionsUsable()) {
                return Optional.of(chronological.get(i));
            }
        }
        return Optional.empty();
    }

    /** Série de uma métrica; snapshots em que ela é indisponível não geram ponto (sem inventar dados). */
    public static List<Point> series(List<Snapshot> chronological, Function<Snapshot, Long> metric) {
        List<Point> out = new ArrayList<>();
        for (Snapshot s : chronological) {
            Long v = metric.apply(s);
            if (v != null) {
                out.add(new Point(s.completedAt(), v));
            }
        }
        return out;
    }
}
