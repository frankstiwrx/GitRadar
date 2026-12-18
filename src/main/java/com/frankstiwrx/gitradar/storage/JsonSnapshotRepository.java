package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.exception.StorageException;
import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.model.SyncFailure;
import com.frankstiwrx.gitradar.repository.LoadResult;
import com.frankstiwrx.gitradar.repository.SnapshotRepository;
import com.frankstiwrx.gitradar.util.Json;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Persistência em JSON, um arquivo por snapshot: {@code <raiz>/<profileId>/snapshots/<id>.json}.
 * Falhas ficam em {@code <raiz>/failures/<id>.json}. Arquivos inválidos são ignorados e preservados.
 */
public final class JsonSnapshotRepository implements SnapshotRepository {

    private static final Logger LOG = LoggerFactory.getLogger(JsonSnapshotRepository.class);

    private final Path root;

    public JsonSnapshotRepository(Path root) {
        this.root = root;
    }

    private Path snapshotDir(long profileId) {
        return root.resolve(Long.toString(profileId)).resolve("snapshots");
    }

    private Path failuresDir() {
        return root.resolve("failures");
    }

    @Override
    public synchronized SaveResult save(Snapshot s) {
        SnapshotValidator.validate(s, s.profileId());   // nunca grava dados que não passariam na leitura
        Path file = snapshotDir(s.profileId()).resolve(s.id() + ".json");
        if (Files.exists(file)) {
            return SaveResult.ALREADY_EXISTS;
        }
        try {
            AtomicFiles.write(file, Json.storage().writeValueAsBytes(s));
        } catch (IOException e) {
            throw new StorageException(I18n.t("json_snapshot_repository.nao_foi_possivel_serializar_o"), e);
        }
        return SaveResult.SAVED;
    }

    @Override
    public LoadResult<Snapshot> list(long profileId) {
        List<Snapshot> items = new ArrayList<>();
        List<String> corrupt = new ArrayList<>();
        for (Path f : jsonFiles(snapshotDir(profileId))) {
            try {
                Snapshot s = Json.storage().readValue(Files.readAllBytes(f), Snapshot.class);
                SnapshotValidator.validate(s, profileId);
                if (!f.getFileName().toString().equals(s.id() + ".json")) {
                    throw new CorruptDataException(I18n.t("json_snapshot_repository.snapshot_invalido_nome_do_arquivo"));
                }
                items.add(s);
            } catch (IOException | CorruptDataException e) {
                LOG.warn("Arquivo de snapshot ignorado ({}): {}", f.getFileName(), e.getMessage());
                corrupt.add(f.getFileName() + ": " + e.getClass().getSimpleName());
            }
        }
        items.sort(Comparator.comparing(Snapshot::startedAt).thenComparing(Snapshot::id));
        return new LoadResult<>(List.copyOf(items), List.copyOf(corrupt));
    }

    @Override
    public List<Long> profileIds() {
        List<Long> ids = new ArrayList<>();
        if (Files.isDirectory(root)) {
            try (Stream<Path> s = Files.list(root)) {
                s.filter(Files::isDirectory).forEach(d -> {
                    try {
                        long id = Long.parseLong(d.getFileName().toString());
                        if (Files.isDirectory(d.resolve("snapshots"))) ids.add(id);
                    } catch (NumberFormatException ignored) {
                        // diretórios que não são de perfis (ex.: failures)
                    }
                });
            } catch (IOException e) {
                throw new StorageException(I18n.t("json_snapshot_repository.nao_foi_possivel_listar_o"), e);
            }
        }
        Collections.sort(ids);
        return ids;
    }

    @Override
    public synchronized void recordFailure(SyncFailure f) {
        try {
            AtomicFiles.write(failuresDir().resolve(f.id() + ".json"), Json.storage().writeValueAsBytes(f));
        } catch (IOException e) {
            throw new StorageException(I18n.t("json_snapshot_repository.nao_foi_possivel_registrar_a"), e);
        }
    }

    @Override
    public LoadResult<SyncFailure> failures(Long profileId, String username) {
        List<SyncFailure> items = new ArrayList<>();
        List<String> corrupt = new ArrayList<>();
        for (Path f : jsonFiles(failuresDir())) {
            try {
                SyncFailure sf = Json.storage().readValue(Files.readAllBytes(f), SyncFailure.class);
                if (sf == null || sf.id() == null || sf.at() == null || sf.username() == null) {
                    throw new CorruptDataException(I18n.t("json_snapshot_repository.falha_invalida"));
                }
                boolean mine = profileId != null && profileId.equals(sf.profileId())
                        || username != null && sf.username().equalsIgnoreCase(username);
                if (mine) items.add(sf);
            } catch (IOException | CorruptDataException e) {
                corrupt.add(f.getFileName() + ": " + e.getClass().getSimpleName());
            }
        }
        items.sort(Comparator.comparing(SyncFailure::at));
        return new LoadResult<>(List.copyOf(items), List.copyOf(corrupt));
    }

    private static List<Path> jsonFiles(Path dir) {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(p -> p.getFileName().toString().endsWith(".json") && !p.getFileName().toString().startsWith("."))
                    .sorted().toList();
        } catch (IOException e) {
            throw new StorageException(I18n.t("json_snapshot_repository.nao_foi_possivel_ler_o"), e);
        }
    }
}
