package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.analytics.ChangeDetector;
import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.model.ConnectionEvent;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.repository.EventRepository;
import com.frankstiwrx.gitradar.repository.LoadResult;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Deriva e armazena eventos a partir do histórico de snapshots. O processamento é idempotente (ids determinísticos)
 * e é recusado se houver snapshots ilegíveis, pois uma lacuna na cadeia poderia gerar eventos incorretos.
 */
public final class EventService {

    private static final Logger LOG = LoggerFactory.getLogger(EventService.class);

    public record Result(int added, int total, String problem) {
        public boolean ok() {
            return problem == null;
        }
    }

    private final SnapshotRepository snapshots;
    private final EventRepository events;

    public EventService(SnapshotRepository snapshots, EventRepository events) {
        this.snapshots = snapshots;
        this.events = events;
    }

    public Result process(long profileId) {
        LoadResult<Snapshot> snaps = snapshots.list(profileId);
        if (snaps.hasCorruption()) {
            return new Result(0, events.load(profileId).items().size(),
                    "Há arquivos de histórico ilegíveis; nenhuma alteração nova foi derivada para evitar conclusões incorretas.");
        }
        try {
            List<ConnectionEvent> detected = ChangeDetector.detectAll(snaps.items());
            int added = events.append(profileId, detected);
            return new Result(added, events.load(profileId).items().size(), null);
        } catch (CorruptDataException e) {
            LOG.warn("Arquivo de eventos inválido; preservado sem alterações: {}", e.getMessage());
            return new Result(0, 0, "O arquivo de eventos está inválido e foi preservado sem alterações.");
        }
    }

    /** Visão para o dashboard: eventos, quantidade de coletas completas e última coleta completa. */
    public record Overview(List<ConnectionEvent> events, int completeSnapshots, java.time.Instant lastComplete, String problem,
                           com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.Growth followers30) {
        public boolean enoughData() {
            return completeSnapshots >= 2;
        }
    }

    public Overview overview(long profileId) {
        LoadResult<Snapshot> snaps = snapshots.list(profileId);
        LoadResult<ConnectionEvent> ev = events.load(profileId);
        List<Snapshot> usable = snaps.items().stream().filter(Snapshot::connectionsUsable).toList();
        String problem = snaps.hasCorruption() || ev.hasCorruption() ? "Há arquivos de histórico ilegíveis (preservados sem alterações)." : null;
        return new Overview(ev.items(), usable.size(), usable.isEmpty() ? null : usable.get(usable.size() - 1).completedAt(), problem,
                com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.growth(snaps.items(),
                        com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.Metric.FOLLOWERS,
                        com.frankstiwrx.gitradar.analytics.GrowthAnalyzer.Period.lastDays("30", 30, java.time.Instant.now())));
    }

    public LoadResult<ConnectionEvent> load(long profileId) {
        return events.load(profileId);
    }
}
