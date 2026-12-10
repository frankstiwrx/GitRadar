package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.config.AppPaths;
import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.service.EventService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.frankstiwrx.gitradar.storage.BackupService.Mode.MERGE;
import static com.frankstiwrx.gitradar.storage.BackupService.Mode.REPLACE;
import static com.frankstiwrx.gitradar.storage.TestSnapshots.complete;
import static org.junit.jupiter.api.Assertions.*;

class BackupServiceTest {

    final Path root = TempDirs.create();
    final Path data = root.resolve("data");
    final Path other = root.resolve("other");
    volatile Instant now = Instant.parse("2025-06-01T00:00:00Z");
    final Clock clock = new Clock() {
        public ZoneOffset getZone() { return ZoneOffset.UTC; }
        public Clock withZone(java.time.ZoneId z) { return this; }
        public Instant instant() { return now; }
    };
    final AppPaths paths = new AppPaths(data);
    final BackupService service = new BackupService(paths, clock);

    @AfterEach
    void clean() { TempDirs.cleanup(root); }

    void seed(AppPaths p) {
        var repo = new JsonSnapshotRepository(p.historyDir());
        repo.save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        repo.save(complete(1, "2025-01-02T00:00:00Z", new long[]{1, 2}, new long[]{}));
        repo.save(complete(2, "2025-01-01T00:00:00Z", new long[]{5}, new long[]{}));
        new EventService(repo, new JsonEventRepository(p.historyDir())).process(1);
        new MonitorSettingsStore(p.monitorFile()).save(MonitorSettings.defaults().addProfile("ana"));
    }

    static byte[] zipOf(String... nameAndContent) throws Exception {
        var bos = new ByteArrayOutputStream();
        try (var z = new ZipOutputStream(bos)) {
            for (int i = 0; i < nameAndContent.length; i += 2) {
                z.putNextEntry(new ZipEntry(nameAndContent[i]));
                z.write(nameAndContent[i + 1].getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return bos.toByteArray();
    }

    @Test
    void roundTripCreateValidateRestoreIntoCleanInstallation() throws Exception {
        seed(paths);
        Path zip = service.create(root.resolve("b.zip"));
        var summary = service.validate(zip);
        assertEquals(2, summary.profiles());
        assertEquals(3, summary.snapshots());
        assertTrue(summary.hasMonitor());

        var otherPaths = new AppPaths(other);
        var res = new BackupService(otherPaths, clock).restore(zip, REPLACE);
        assertEquals(3, res.summary().snapshots());
        assertNull(res.safetyCopy());          // instalação limpa: nada a preservar
        var repo = new JsonSnapshotRepository(otherPaths.historyDir());
        assertEquals(2, repo.list(1).items().size());
        assertEquals(1, new JsonEventRepository(otherPaths.historyDir()).load(1).items().size());
        assertEquals("ana", new MonitorSettingsStore(otherPaths.monitorFile()).load().settings().profiles().get(0).login());
        try (Stream<Path> s = Files.list(other)) {
            assertTrue(s.noneMatch(p -> p.getFileName().toString().startsWith("restore-")));   // staging removido
        }
    }

    @Test
    void backupNeverContainsConfigLogsOrTokens() throws Exception {
        seed(paths);
        Files.writeString(paths.configFile(), "github.defaultUsername=x\n");
        Files.createDirectories(paths.logsDir());
        Files.writeString(paths.logsDir().resolve("a.log"), "GITHUB_TOKEN=ghp_segredo");
        Path zip = service.create(root.resolve("b.zip"));
        try (var z = new java.util.zip.ZipInputStream(Files.newInputStream(zip))) {
            java.util.zip.ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                assertFalse(e.getName().contains("config"), e.getName());
                assertFalse(e.getName().contains("log"), e.getName());
                assertFalse(new String(z.readAllBytes(), StandardCharsets.UTF_8).contains("ghp_"));
            }
        }
    }

    @Test
    void replaceKeepsSafetyCopyOfCurrentData() throws Exception {
        seed(paths);
        Path zip = service.create(root.resolve("b.zip"));
        new JsonSnapshotRepository(paths.historyDir()).save(complete(3, "2025-02-01T00:00:00Z", new long[]{1}, new long[]{}));
        now = now.plusSeconds(5);
        var res = service.restore(zip, REPLACE);
        assertNotNull(res.safetyCopy());
        assertTrue(Files.exists(res.safetyCopy()));
        assertTrue(new JsonSnapshotRepository(paths.historyDir()).list(3).items().isEmpty());   // substituído
        // a cópia de segurança contém o perfil 3
        assertEquals(3, service.validate(res.safetyCopy()).profiles());
    }

    @Test
    void mergeOnlyAddsMissingAndIsIdempotent() throws Exception {
        seed(paths);
        Path zip = service.create(root.resolve("b.zip"));
        var otherPaths = new AppPaths(other);
        var svc = new BackupService(otherPaths, clock);
        new JsonSnapshotRepository(otherPaths.historyDir()).save(complete(1, "2025-01-01T00:00:00Z", new long[]{1}, new long[]{}));
        var first = svc.restore(zip, MERGE);
        assertTrue(first.added() > 0);
        assertEquals(2, new JsonSnapshotRepository(otherPaths.historyDir()).list(1).items().size());
        assertEquals(1, new JsonEventRepository(otherPaths.historyDir()).load(1).items().size());
        assertFalse(Files.exists(otherPaths.monitorFile()));    // mesclar não toca no monitoramento
        now = now.plusSeconds(5);
        var second = svc.restore(zip, MERGE);
        assertEquals(0, second.added());
        assertEquals(2, new JsonSnapshotRepository(otherPaths.historyDir()).list(1).items().size());
    }

    @Test
    void invalidArchivesAreRejectedAndCurrentDataUntouched() throws Exception {
        seed(paths);
        long before;
        try (var s = Files.walk(data)) { before = s.filter(Files::isRegularFile).count(); }
        String manifest = "{\"schemaVersion\":1,\"appVersion\":\"x\",\"createdAt\":\"2025-01-01T00:00:00Z\"}";
        Object[][] bad = {
                {"zip-slip", new String[]{"manifest.json", manifest, "history/../../evil.json", "x"}},
                {"absoluto", new String[]{"manifest.json", manifest, "/etc/passwd", "x"}},
                {"barra invertida", new String[]{"manifest.json", manifest, "history\\1\\events.json", "{}"}},
                {"fora da lista", new String[]{"manifest.json", manifest, "config.properties", "a=b"}},
                {"sem manifesto", new String[]{"monitor.json", "{}"}},
                {"esquema futuro", new String[]{"manifest.json", "{\"schemaVersion\":99,\"appVersion\":\"x\",\"createdAt\":\"2025-01-01T00:00:00Z\"}"}},
                {"snapshot lixo", new String[]{"manifest.json", manifest, "history/1/snapshots/abc.json", "{lixo"}},
                {"monitor inválido", new String[]{"manifest.json", manifest, "monitor.json", "{\"schemaVersion\":1,\"profiles\":[],\"repos\":[],\"intervalMinutes\":1,\"paused\":false}"}},
        };
        int i = 0;
        for (Object[] c : bad) {
            Path z = root.resolve("bad" + (i++) + ".zip");
            Files.write(z, zipOf((String[]) c[1]));
            assertThrows(CorruptDataException.class, () -> service.restore(z, REPLACE), (String) c[0]);
        }
        Path notZip = root.resolve("nao.zip");
        Files.writeString(notZip, "isto não é zip");
        assertThrows(CorruptDataException.class, () -> service.validate(notZip));
        long after;
        try (var s = Files.walk(data)) { after = s.filter(Files::isRegularFile).count(); }
        assertEquals(before, after);   // nenhum arquivo criado ou removido (nem staging, nem cópia de segurança)
        assertEquals(2, new JsonSnapshotRepository(paths.historyDir()).list(1).items().size());
    }

    @Test
    void sizeLimitsAreEnforced() throws Exception {
        String manifest = "{\"schemaVersion\":1,\"appVersion\":\"x\",\"createdAt\":\"2025-01-01T00:00:00Z\"}";
        Path z = root.resolve("big.zip");
        Files.write(z, zipOf("manifest.json", manifest, "monitor.json", "x".repeat(5000)));
        var small = new BackupService(paths, clock, 1000, 100_000);
        assertThrows(CorruptDataException.class, () -> small.validate(z));
        var smallTotal = new BackupService(paths, clock, 100_000, 3000);
        assertThrows(CorruptDataException.class, () -> smallTotal.validate(z));
    }

    @Test
    void v080SnapshotFormatRemainsReadable() throws Exception {
        // snapshot no formato gravado pela v0.7/v0.8 (esquema 1), com campo desconhecido adicional
        String id = Instant.parse("2025-01-01T00:00:00Z").toEpochMilli() + "-9";
        String json = "{\"schemaVersion\":1,\"id\":\"" + id + "\",\"profileId\":9,\"username\":\"antigo\",\"startedAt\":\"2025-01-01T00:00:00Z\","
                + "\"completedAt\":\"2025-01-01T00:00:05Z\",\"profileStatus\":\"COMPLETE\",\"followersCount\":1,\"followingCount\":0,\"publicRepos\":0,"
                + "\"followersStatus\":\"COMPLETE\",\"followers\":[{\"id\":4,\"login\":\"x\"}],\"followingStatus\":\"COMPLETE\",\"following\":[],"
                + "\"repositoriesStatus\":\"COMPLETE\",\"repositories\":[],\"languagesStatus\":\"NOT_COLLECTED\",\"languageBytes\":{},"
                + "\"languagesAnalyzedRepos\":null,\"campoFuturo\":true}";
        Path f = paths.historyDir().resolve("9").resolve("snapshots").resolve(id + ".json");
        Files.createDirectories(f.getParent());
        Files.writeString(f, json);
        var res = new JsonSnapshotRepository(paths.historyDir()).list(9);
        assertFalse(res.hasCorruption());
        assertEquals("antigo", res.items().get(0).username());
    }

    @Test
    void autoBackupIsDailyAndKeepsLatestFive() throws Exception {
        assertNull(service.createAutoIfDue());   // nada para guardar
        seed(paths);
        assertNotNull(service.createAutoIfDue());
        assertNull(service.createAutoIfDue());   // menos de 24 h
        for (int i = 0; i < 7; i++) {
            now = now.plus(java.time.Duration.ofHours(25));
            Path p = service.createAutoIfDue();
            assertNotNull(p);
        }
        assertEquals(BackupService.AUTO_KEEP, service.autoBackups().size());
    }

    @Test
    void deletionCreatesSafetyCopyAndOnlyAffectsChosenProfile() throws Exception {
        seed(paths);
        assertEquals(java.util.Map.of(1L, 2, 2L, 1), service.profilesWithHistory());
        Path safety = service.deleteProfileHistory(1);
        assertTrue(Files.exists(safety));
        assertEquals(java.util.Map.of(2L, 1), service.profilesWithHistory());
        assertEquals(2, service.validate(safety).profiles());
        assertThrows(RuntimeException.class, () -> service.deleteProfileHistory(99));
        service.deleteAllHistory();
        assertTrue(service.profilesWithHistory().isEmpty());
    }
}
