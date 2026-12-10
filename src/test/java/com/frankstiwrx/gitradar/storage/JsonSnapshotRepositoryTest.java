package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.exception.StorageException;
import com.frankstiwrx.gitradar.model.DataStatus;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.model.SyncFailure;
import com.frankstiwrx.gitradar.repository.SnapshotRepository.SaveResult;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static com.frankstiwrx.gitradar.storage.TestSnapshots.*;
import static org.junit.jupiter.api.Assertions.*;

class JsonSnapshotRepositoryTest {

    Path dir = com.frankstiwrx.gitradar.storage.TempDirs.create();

    @org.junit.jupiter.api.AfterEach
    void cleanDir() {
        com.frankstiwrx.gitradar.storage.TempDirs.cleanup(dir);
    }

    Path snapFile(long profile, Snapshot s) {
        return dir.resolve(String.valueOf(profile)).resolve("snapshots").resolve(s.id() + ".json");
    }

    @Test
    void savedSnapshotsSurviveRestartInChronologicalOrder() {
        var repo = new JsonSnapshotRepository(dir);
        var b = complete(1, "2025-02-01T00:00:00Z", new long[]{1, 2}, new long[]{2});
        var a = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        assertEquals(SaveResult.SAVED, repo.save(b));
        assertEquals(SaveResult.SAVED, repo.save(a));
        var reopened = new JsonSnapshotRepository(dir).list(1);   // "reinício" da aplicação
        assertFalse(reopened.hasCorruption());
        assertEquals(List.of(a, b), reopened.items());
        assertEquals(DataStatus.COMPLETE, reopened.items().get(1).followersStatus());
    }

    @Test
    void savingSameSnapshotTwiceNeverDuplicatesOrOverwrites() throws Exception {
        var repo = new JsonSnapshotRepository(dir);
        var s = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        repo.save(s);
        byte[] before = Files.readAllBytes(snapFile(1, s));
        assertEquals(SaveResult.ALREADY_EXISTS, repo.save(s));
        assertArrayEquals(before, Files.readAllBytes(snapFile(1, s)));
        assertEquals(1, repo.list(1).items().size());
    }

    @Test
    void corruptFilesAreSkippedAndPreservedUntouched() throws Exception {
        var repo = new JsonSnapshotRepository(dir);
        var good = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        repo.save(good);
        Path snaps = dir.resolve("1").resolve("snapshots");
        Path truncated = snaps.resolve("truncado.json");
        Files.writeString(truncated, "{\"schemaVersion\":1,\"id\":");
        Path future = snaps.resolve("futuro.json");
        String futureJson = Files.readString(snapFile(1, good)).replace("\"schemaVersion\" : 1", "\"schemaVersion\" : 99");
        Files.writeString(future, futureJson);
        Path garbage = snaps.resolve("lixo.json");
        Files.write(garbage, new byte[]{0, 1, 2, 3});
        byte[] t = Files.readAllBytes(truncated), f = Files.readAllBytes(future), g = Files.readAllBytes(garbage);

        var res = repo.list(1);
        assertEquals(List.of(good), res.items());
        assertEquals(3, res.corrupt().size());
        assertArrayEquals(t, Files.readAllBytes(truncated));
        assertArrayEquals(f, Files.readAllBytes(future));
        assertArrayEquals(g, Files.readAllBytes(garbage));
        // e o repositório continua gravando normalmente
        assertEquals(SaveResult.SAVED, repo.save(complete(1, "2025-03-01T00:00:00Z", new long[]{1}, new long[]{})));
    }

    @Test
    void snapshotCopiedIntoAnotherProfilesFolderIsRejected() throws Exception {
        var repo = new JsonSnapshotRepository(dir);
        var s = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        repo.save(s);
        Path other = dir.resolve("2").resolve("snapshots");
        Files.createDirectories(other);
        Files.copy(snapFile(1, s), other.resolve(s.id() + ".json"));
        var res = repo.list(2);
        assertTrue(res.items().isEmpty());
        assertEquals(1, res.corrupt().size());
    }

    @Test
    void profilesHaveSeparateHistories() {
        var repo = new JsonSnapshotRepository(dir);
        repo.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        repo.save(complete(2, "2025-01-01T00:00:00Z", new long[]{9, 8}, new long[]{}));
        assertEquals(1, repo.list(1).items().size());
        assertEquals(2, repo.list(2).items().get(0).followers().size());
        assertEquals(List.of(1L, 2L), repo.profileIds());
        assertTrue(repo.list(3).items().isEmpty());
    }

    @Test
    void incompleteSetsAreStoredAsEmptyWithStatus() {
        var repo = new JsonSnapshotRepository(dir);
        var s = of(1, "2025-01-01T00:00:00Z", DataStatus.PARTIAL, accounts(1, 2, 3), DataStatus.COMPLETE, accounts(1));
        repo.save(s);
        var loaded = repo.list(1).items().get(0);
        assertEquals(DataStatus.PARTIAL, loaded.followersStatus());
        assertTrue(loaded.followers().isEmpty());
        assertFalse(loaded.connectionsUsable());
        assertEquals(3, loaded.followersCount());   // contagem do perfil é mantida
    }

    @Test
    void invalidSnapshotsAreRefusedAtSave() {
        var repo = new JsonSnapshotRepository(dir);
        var ok = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        var partialWithItems = new Snapshot(1, ok.id(), 1, "x", ok.startedAt(), ok.completedAt(), DataStatus.COMPLETE, 1, 1, 1,
                DataStatus.PARTIAL, accounts(1), DataStatus.COMPLETE, List.of(), DataStatus.COMPLETE, List.of(),
                DataStatus.NOT_COLLECTED, java.util.Map.of(), null);
        assertThrows(CorruptDataException.class, () -> repo.save(partialWithItems));
        var dup = new Snapshot(1, ok.id(), 1, "x", ok.startedAt(), ok.completedAt(), DataStatus.COMPLETE, 2, 0, 1,
                DataStatus.COMPLETE, List.of(accounts(1).get(0), accounts(1).get(0)), DataStatus.COMPLETE, List.of(),
                DataStatus.COMPLETE, List.of(), DataStatus.NOT_COLLECTED, java.util.Map.of(), null);
        assertThrows(CorruptDataException.class, () -> repo.save(dup));
        assertTrue(repo.list(1).items().isEmpty());
    }

    @Test
    void leftoverTempFilesFromInterruptedWritesAreIgnored() throws Exception {
        var repo = new JsonSnapshotRepository(dir);
        var s = complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{});
        repo.save(s);
        Files.writeString(dir.resolve("1").resolve("snapshots").resolve(".x.json.tmp-123"), "{meio");
        var res = repo.list(1);
        assertEquals(1, res.items().size());
        assertFalse(res.hasCorruption());
    }

    @Test
    void failuresAreStoredSeparatelyFromSnapshots() {
        var repo = new JsonSnapshotRepository(dir);
        repo.recordFailure(new SyncFailure("f1", 1L, "ana", Instant.parse("2025-01-01T00:00:00Z"), "seguidores", "limite"));
        repo.recordFailure(new SyncFailure("f2", null, "Bob", Instant.parse("2025-01-02T00:00:00Z"), "perfil", "não encontrado"));
        assertTrue(repo.list(1).items().isEmpty());
        assertEquals(1, repo.failures(1L, "ana").items().size());
        assertEquals(1, repo.failures(null, "bob").items().size());   // username sem diferenciar maiúsculas
        assertTrue(repo.profileIds().isEmpty());
    }

    @Test
    void atomicWriteReplacesContentAndLeavesNoTempFile() throws Exception {
        Path f = dir.resolve("a").resolve("x.json");
        AtomicFiles.write(f, "um".getBytes());
        AtomicFiles.write(f, "dois".getBytes());
        assertEquals("dois", Files.readString(f));
        try (var s = Files.list(f.getParent())) {
            assertEquals(1, s.count());
        }
    }

    @Test
    void failedWriteKeepsOriginalUntouched() throws Exception {
        Path f = dir.resolve("x.json");
        AtomicFiles.write(f, "original".getBytes());
        Path blocker = dir.resolve("bloqueio");
        Files.writeString(blocker, "arquivo");           // diretório pai é um arquivo → falha ao criar
        assertThrows(StorageException.class, () -> AtomicFiles.write(blocker.resolve("y.json"), "novo".getBytes()));
        assertEquals("original", Files.readString(f));
    }
}
