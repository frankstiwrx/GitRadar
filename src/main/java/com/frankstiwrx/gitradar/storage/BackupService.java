package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.app.AppInfo;
import com.frankstiwrx.gitradar.config.AppPaths;
import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.exception.StorageException;
import com.frankstiwrx.gitradar.model.SyncFailure;
import com.frankstiwrx.gitradar.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Backups locais em ZIP (histórico + monitor.json + manifesto). Nunca inclui configuração, logs, token ou cache.
 * A restauração valida integralmente o arquivo (nomes, tamanhos, esquemas, ids) em uma área temporária antes de tocar
 * nos dados atuais, e sempre guarda uma cópia de segurança dos dados existentes.
 */
public final class BackupService {

    private static final Logger LOG = LoggerFactory.getLogger(BackupService.class);

    public static final long MAX_ENTRY_BYTES = 64L * 1024 * 1024;
    public static final long MAX_TOTAL_BYTES = 512L * 1024 * 1024;
    public static final int MAX_ENTRIES = 100_000;
    public static final int AUTO_KEEP = 5;
    public static final int SCHEMA = 1;

    private static final Pattern ALLOWED = Pattern.compile(
            "^(manifest\\.json|monitor\\.json|history/[0-9]{1,19}/events\\.json|history/[0-9]{1,19}/snapshots/[A-Za-z0-9_-]{1,60}\\.json|history/failures/[A-Za-z0-9_-]{1,60}\\.json)$");

    public enum Mode { REPLACE, MERGE }

    public record Manifest(int schemaVersion, String appVersion, Instant createdAt) {
    }

    public record Summary(int profiles, int snapshots, int failures, boolean hasMonitor, Instant createdAt, String appVersion) {
    }

    public record RestoreResult(Summary summary, Path safetyCopy, int added, int skipped) {
    }

    private final AppPaths paths;
    private final Clock clock;
    private final long maxEntry;
    private final long maxTotal;

    public BackupService(AppPaths paths, Clock clock) {
        this(paths, clock, MAX_ENTRY_BYTES, MAX_TOTAL_BYTES);
    }

    BackupService(AppPaths paths, Clock clock, long maxEntry, long maxTotal) {
        this.paths = paths;
        this.clock = clock;
        this.maxEntry = maxEntry;
        this.maxTotal = maxTotal;
    }

    public Path backupsDir() {
        return paths.dataDir().resolve("backups");
    }

    // ---------------------------------------------------------------- criação

    /** Cria um backup no arquivo indicado (gravação atômica). */
    public Path create(Path target) {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bos, StandardCharsets.UTF_8)) {
            put(zip, "manifest.json", Json.storage().writeValueAsBytes(new Manifest(SCHEMA, AppInfo.version(), clock.instant())));
            Path monitor = paths.monitorFile();
            if (Files.isRegularFile(monitor)) put(zip, "monitor.json", Files.readAllBytes(monitor));
            Path hist = paths.historyDir();
            if (Files.isDirectory(hist)) {
                try (Stream<Path> s = Files.walk(hist)) {
                    for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                        String rel = "history/" + hist.relativize(p).toString().replace('\\', '/');
                        if (ALLOWED.matcher(rel).matches()) put(zip, rel, Files.readAllBytes(p));
                    }
                }
            }
        } catch (IOException e) {
            throw new StorageException(I18n.t("backup_service.nao_foi_possivel_criar_o_2"), e);
        }
        AtomicFiles.write(target, bos.toByteArray());
        return target;
    }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        zip.putNextEntry(e);
        zip.write(data);
        zip.closeEntry();
    }

    /** Backup automático local (no máximo um por 24 h; mantém os {@value AUTO_KEEP} mais recentes). Retorna nulo se não era necessário. */
    public Path createAutoIfDue() {
        if (!Files.isDirectory(paths.historyDir()) && !Files.isRegularFile(paths.monitorFile())) return null;
        try {
            Files.createDirectories(backupsDir());
            List<Path> autos = autoBackups();
            if (!autos.isEmpty()) {
                String n = autos.get(autos.size() - 1).getFileName().toString();
                Instant last = Instant.ofEpochMilli(Long.parseLong(n.substring(5, n.length() - 4)));
                if (last.isAfter(clock.instant().minus(java.time.Duration.ofHours(24)))) return null;
            }
            Path p = create(backupsDir().resolve("auto-" + clock.instant().toEpochMilli() + ".zip"));
            autos = autoBackups();
            for (int i = 0; i < autos.size() - AUTO_KEEP; i++) Files.deleteIfExists(autos.get(i));
            return p;
        } catch (IOException e) {
            throw new StorageException(I18n.t("backup_service.nao_foi_possivel_criar_o"), e);
        }
    }

    /** Backups automáticos do mais antigo ao mais recente. */
    public List<Path> autoBackups() throws IOException {
        if (!Files.isDirectory(backupsDir())) return List.of();
        try (Stream<Path> s = Files.list(backupsDir())) {
            return s.filter(p -> p.getFileName().toString().matches("auto-[0-9]+\\.zip")).sorted(Comparator.comparingLong(p -> {
                String n = p.getFileName().toString();
                return Long.parseLong(n.substring(5, n.length() - 4));
            })).toList();
        }
    }

    // ------------------------------------------------------------- validação

    /** Valida o arquivo por completo sem alterar nada. @throws CorruptDataException se inválido */
    public Summary validate(Path zip) {
        Path stage = null;
        try {
            stage = extract(zip);
            return check(stage);
        } finally {
            deleteTree(stage);
        }
    }

    private Path extract(Path zip) {
        Path stage;
        try {
            Files.createDirectories(paths.dataDir());
            stage = Files.createTempDirectory(paths.dataDir(), "restore-");
        } catch (IOException e) {
            throw new StorageException(I18n.t("backup_service.nao_foi_possivel_preparar_a"), e);
        }
        long total = 0;
        int count = 0;
        Set<String> seen = new HashSet<>();
        try (InputStream in = new BufferedInputStream(Files.newInputStream(zip)); ZipInputStream zis = new ZipInputStream(in, StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory()) continue;
                if (++count > MAX_ENTRIES) throw new CorruptDataException(I18n.t("backup_service.backup_com_entradas_demais"));
                if (!ALLOWED.matcher(name).matches()) throw new CorruptDataException(I18n.t("backup_service.entry_not_allowed", abbreviate(name)));
                if (!seen.add(name)) throw new CorruptDataException(I18n.t("backup_service.entry_duplicate", name));
                Path dest = stage.resolve(name).normalize();
                if (!dest.startsWith(stage)) throw new CorruptDataException(I18n.t("backup_service.caminho_invalido_no_backup"));
                Files.createDirectories(dest.getParent());
                long size = 0;
                try (OutputStream out = Files.newOutputStream(dest, StandardOpenOption.CREATE_NEW)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = zis.read(buf)) > 0) {
                        size += n;
                        total += n;
                        if (size > maxEntry || total > maxTotal) throw new CorruptDataException(I18n.t("backup_service.backup_excede_os_limites_de"));
                        out.write(buf, 0, n);
                    }
                }
            }
        } catch (CorruptDataException ex) {
            deleteTree(stage);
            throw ex;
        } catch (IOException ex) {
            deleteTree(stage);
            throw new CorruptDataException(I18n.t("backup_service.o_arquivo_nao_e_um"), ex);
        }
        return stage;
    }

    private static String abbreviate(String s) {
        return s.length() > 60 ? s.substring(0, 57) + "..." : s;
    }

    private Summary check(Path stage) {
        Path mf = stage.resolve("manifest.json");
        if (!Files.isRegularFile(mf)) throw new CorruptDataException(I18n.t("backup_service.backup_sem_manifesto"));
        Manifest m;
        try {
            m = Json.storage().readValue(Files.readAllBytes(mf), Manifest.class);
        } catch (IOException e) {
            throw new CorruptDataException(I18n.t("backup_service.manifesto_invalido"), e);
        }
        if (m == null || m.schemaVersion() < 1 || m.schemaVersion() > SCHEMA) {
            throw new CorruptDataException(I18n.t("backup_service.version_unsupported", m == null ? "?" : m.schemaVersion()));
        }
        Path hist = stage.resolve("history");
        int profiles = 0, snaps = 0, fails = 0;
        var repo = new JsonSnapshotRepository(hist);
        for (long pid : repo.profileIds()) {
            var res = repo.list(pid);
            if (res.hasCorruption()) throw new CorruptDataException(I18n.t("backup_service.bad_snapshots", pid, res.corrupt().get(0)));
            snaps += res.items().size();
            profiles++;
            Path ev = hist.resolve(Long.toString(pid)).resolve("events.json");
            if (Files.exists(ev) && new JsonEventRepository(hist).load(pid).hasCorruption()) {
                throw new CorruptDataException(I18n.t("backup_service.bad_events", pid));
            }
        }
        // pastas de perfil sem snapshots (ex.: só events.json) também são verificadas
        if (Files.isDirectory(hist)) {
            try (Stream<Path> s = Files.list(hist)) {
                for (Path d : s.filter(Files::isDirectory).toList()) {
                    if (d.getFileName().toString().equals("failures")) continue;
                    long pid = Long.parseLong(d.getFileName().toString());
                    if (!Files.isDirectory(d.resolve("snapshots")) && Files.exists(d.resolve("events.json"))) {
                        throw new CorruptDataException(I18n.t("backup_service.events_without_snapshots", pid));
                    }
                }
            } catch (IOException e) {
                throw new CorruptDataException(I18n.t("backup_service.nao_foi_possivel_ler_o"), e);
            }
            Path fd = hist.resolve("failures");
            if (Files.isDirectory(fd)) {
                try (Stream<Path> s = Files.list(fd)) {
                    for (Path f : s.toList()) {
                        SyncFailure sf = Json.storage().readValue(Files.readAllBytes(f), SyncFailure.class);
                        if (sf == null || sf.id() == null || sf.at() == null || sf.username() == null) throw new CorruptDataException(I18n.t("backup_service.falha_de_sincronizacao_invalida_no"));
                        fails++;
                    }
                } catch (IOException e) {
                    throw new CorruptDataException(I18n.t("backup_service.falha_de_sincronizacao_ilegivel_no"), e);
                }
            }
        }
        Path monitor = stage.resolve("monitor.json");
        boolean hasMonitor = Files.isRegularFile(monitor);
        if (hasMonitor && new MonitorSettingsStore(monitor).load().problem() != null) throw new CorruptDataException(I18n.t("backup_service.configuracoes_de_monitoramento_invalidas_no"));
        return new Summary(profiles, snaps, fails, hasMonitor, m.createdAt(), m.appVersion());
    }

    // ------------------------------------------------------------ restauração

    /**
     * Restaura ou mescla um backup. Valida tudo antes; guarda cópia de segurança em {@code backups/pre-restore-*.zip}.
     * REPLACE substitui histórico e monitoramento; MERGE só acrescenta snapshots/eventos/falhas inexistentes.
     */
    public RestoreResult restore(Path zip, Mode mode) {
        Path stage = extract(zip);
        try {
            Summary summary = check(stage);
            Path safety = null;
            if (Files.isDirectory(paths.historyDir()) || Files.isRegularFile(paths.monitorFile())) {
                try {
                    Files.createDirectories(backupsDir());
                } catch (IOException e) {
                    throw new StorageException(I18n.t("backup_service.nao_foi_possivel_criar_a"), e);
                }
                safety = create(backupsDir().resolve("pre-restore-" + clock.instant().toEpochMilli() + ".zip"));
            }
            return mode == Mode.REPLACE ? replace(stage, summary, safety) : merge(stage, summary, safety);
        } finally {
            deleteTree(stage);
        }
    }

    private RestoreResult replace(Path stage, Summary summary, Path safety) {
        try {
            Path hist = paths.historyDir();
            Path old = null;
            if (Files.exists(hist)) {
                old = hist.resolveSibling("history.replaced-" + clock.instant().toEpochMilli());
                Files.move(hist, old);
            }
            try {
                if (Files.isDirectory(stage.resolve("history"))) copyTree(stage.resolve("history"), hist);
                else Files.createDirectories(hist);
                if (Files.isRegularFile(stage.resolve("monitor.json"))) {
                    AtomicFiles.write(paths.monitorFile(), Files.readAllBytes(stage.resolve("monitor.json")));
                }
            } catch (IOException | RuntimeException e) {
                deleteTree(hist);                       // desfaz: restaura os dados anteriores
                if (old != null) Files.move(old, hist);
                throw new StorageException(I18n.t("backup_service.falha_ao_restaurar_os_dados"), e);
            }
            deleteTree(old);
            return new RestoreResult(summary, safety, summary.snapshots(), 0);
        } catch (IOException e) {
            throw new StorageException(I18n.t("backup_service.falha_ao_restaurar_o_backup"), e);
        }
    }

    private RestoreResult merge(Path stage, Summary summary, Path safety) {
        int added = 0, skipped = 0;
        Path src = stage.resolve("history");
        if (Files.isDirectory(src)) {
            try (Stream<Path> s = Files.walk(src)) {
                for (Path p : s.filter(Files::isRegularFile).sorted().toList()) {
                    Path rel = src.relativize(p);
                    Path dest = paths.historyDir().resolve(rel.toString());
                    String name = p.getFileName().toString();
                    if (name.equals("events.json")) {
                        long pid = Long.parseLong(rel.getName(0).toString());
                        var incoming = new JsonEventRepository(src).load(pid).items();
                        try {
                            added += new JsonEventRepository(paths.historyDir()).append(pid, incoming);
                        } catch (CorruptDataException e) {
                            skipped += incoming.size();   // eventos atuais inválidos: não sobrescreve
                        }
                    } else if (Files.exists(dest)) {
                        skipped++;
                    } else {
                        AtomicFiles.write(dest, Files.readAllBytes(p));
                        added++;
                    }
                }
            } catch (IOException e) {
                throw new StorageException(I18n.t("backup_service.falha_ao_mesclar_o_backup"), e);
            }
        }
        return new RestoreResult(summary, safety, added, skipped);
    }

    // -------------------------------------------------------------- exclusão

    /** Perfis com histórico e a quantidade de snapshots de cada um. */
    public Map<Long, Integer> profilesWithHistory() {
        var repo = new JsonSnapshotRepository(paths.historyDir());
        Map<Long, Integer> m = new LinkedHashMap<>();
        for (long id : repo.profileIds()) m.put(id, repo.list(id).items().size());
        return m;
    }

    /** Exclui o histórico de um perfil depois de gravar uma cópia de segurança. Retorna o arquivo de segurança. */
    public Path deleteProfileHistory(long profileId) {
        Path dir = paths.historyDir().resolve(Long.toString(profileId));
        if (!Files.isDirectory(dir)) throw new StorageException(I18n.t("backup_service.nao_ha_historico_para_este"));
        Path safety = safety("pre-delete-");
        deleteTree(dir);
        return safety;
    }

    public Path deleteAllHistory() {
        Path safety = safety("pre-delete-");
        deleteTree(paths.historyDir());
        return safety;
    }

    private Path safety(String prefix) {
        try {
            Files.createDirectories(backupsDir());
        } catch (IOException e) {
            throw new StorageException(I18n.t("backup_service.nao_foi_possivel_criar_a"), e);
        }
        return create(backupsDir().resolve(prefix + clock.instant().toEpochMilli() + ".zip"));
    }

    // ------------------------------------------------------------- utilitários

    private static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : s.toList()) {
                Path d = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) Files.createDirectories(d);
                else {
                    Files.createDirectories(d.getParent());
                    Files.copy(p, d);
                }
            }
        }
    }

    static void deleteTree(Path dir) {
        if (dir == null || !Files.exists(dir)) return;
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    LOG.warn("Não foi possível remover {}", p.getFileName());
                }
            });
        } catch (IOException e) {
            LOG.warn("Não foi possível remover a pasta temporária");
        }
    }
}
