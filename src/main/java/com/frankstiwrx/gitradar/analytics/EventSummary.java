package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.ChangeType;
import com.frankstiwrx.gitradar.model.ConnectionEvent;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Contagem de eventos recentes por classificação. */
public record EventSummary(Map<ChangeType, Integer> counts, int total) {

    public static EventSummary since(List<ConnectionEvent> events, Instant from) {
        Map<ChangeType, Integer> m = new EnumMap<>(ChangeType.class);
        for (ChangeType t : ChangeType.values()) m.put(t, 0);
        int total = 0;
        for (ConnectionEvent e : events) {
            if (from == null || !e.detectedAt().isBefore(from)) {
                m.merge(e.type(), 1, Integer::sum);
                total++;
            }
        }
        return new EventSummary(m, total);
    }

    public int count(ChangeType t) {
        return counts.getOrDefault(t, 0);
    }
}
