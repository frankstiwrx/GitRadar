package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.analytics.EventSummary;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.service.EventService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.*;
import static org.junit.jupiter.api.Assertions.*;

class EventPipelineTest {

    Path dir = TempDirs.create();
    JsonSnapshotRepository snaps = new JsonSnapshotRepository(dir);
    JsonEventRepository events = new JsonEventRepository(dir);
    EventService service = new EventService(snaps, events);

    @AfterEach
    void clean() { TempDirs.cleanup(dir); }

    @Test
    void firstSyncCreatesReferenceThenLaterSyncDetectsAndRepeatedProcessingDoesNotDuplicate() {
        snaps.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        var r1 = service.process(1);
        assertTrue(r1.ok());
        assertEquals(0, r1.total());
        snaps.save(complete(1, "2025-01-02T00:00:00Z", new long[]{1, 2}, new long[]{}));
        assertEquals(1, service.process(1).added());
        var again = service.process(1);
        assertEquals(0, again.added());
        assertEquals(1, again.total());
        // reinício: novo repositório sobre o mesmo diretório
        assertEquals(1, new JsonEventRepository(dir).load(1).items().size());
    }

    @Test
    void profilesHaveIsolatedEvents() {
        snaps.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        snaps.save(complete(1, "2025-01-02T00:00:00Z", new long[]{}, new long[]{}));
        snaps.save(complete(2, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        service.process(1);
        service.process(2);
        assertEquals(1, events.load(1).items().size());
        assertEquals(0, events.load(2).items().size());
    }

    @Test
    void corruptEventsFileIsPreservedAndNeverOverwritten() throws Exception {
        snaps.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        snaps.save(complete(1, "2025-01-02T00:00:00Z", new long[]{}, new long[]{}));
        Path f = dir.resolve("1").resolve("events.json");
        Files.writeString(f, "{ quebrado");
        var r = service.process(1);
        assertFalse(r.ok());
        assertEquals("{ quebrado", Files.readString(f));
        assertTrue(events.load(1).items().isEmpty());
        assertFalse(events.load(1).corrupt().isEmpty());
        assertThrows(CorruptDataException.class, () -> events.append(1, List.of()));
    }

    @Test
    void corruptSnapshotBlocksDerivationInsteadOfInventingEvents() throws Exception {
        snaps.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        snaps.save(complete(1, "2025-01-03T00:00:00Z", new long[]{}, new long[]{}));
        Files.writeString(dir.resolve("1").resolve("snapshots").resolve("lixo.json"), "x");
        var r = service.process(1);
        assertFalse(r.ok());
        assertEquals(0, r.added());
        assertTrue(events.load(1).items().isEmpty());
    }

    @Test
    void summaryAndExports() throws Exception {
        snaps.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        snaps.save(complete(1, "2025-01-02T00:00:00Z", new long[]{2}, new long[]{}));
        service.process(1);
        var list = events.load(1).items();
        var sum = EventSummary.since(list, Instant.parse("2025-01-01T12:00:00Z"));
        assertEquals(1, sum.count(ChangeType.NEW_FOLLOWER));
        assertEquals(1, sum.count(ChangeType.FOLLOWER_REMOVED));
        assertEquals(0, EventSummary.since(list, Instant.parse("2025-02-01T00:00:00Z")).total());
        String csv = com.frankstiwrx.gitradar.export.ReportWriter.render(com.frankstiwrx.gitradar.export.Reports.events("p", list), com.frankstiwrx.gitradar.export.ReportFormat.CSV);
        assertTrue(csv.contains("Novo seguidor"));
        assertTrue(com.frankstiwrx.gitradar.export.ReportWriter.render(com.frankstiwrx.gitradar.export.Reports.events("p", list), com.frankstiwrx.gitradar.export.ReportFormat.JSON).contains("Seguidor removido da lista"));
    }

    @Test
    void csvIsProtectedAgainstFormulaInjectionInLogin() {
        var e = new ConnectionEvent("a", 1, ChangeType.NEW_FOLLOWER, 5, "=cmd|x", Instant.parse("2025-01-01T00:00:00Z"), null, "s", "p", null);
        assertTrue(com.frankstiwrx.gitradar.export.ReportWriter.render(com.frankstiwrx.gitradar.export.Reports.events("p", List.of(e)), com.frankstiwrx.gitradar.export.ReportFormat.CSV).contains("'=cmd|x"));
    }
}
