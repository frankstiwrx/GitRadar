package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.fasterxml.jackson.core.type.TypeReference;
import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.exception.StorageException;
import com.frankstiwrx.gitradar.model.ConnectionEvent;
import com.frankstiwrx.gitradar.repository.EventRepository;
import com.frankstiwrx.gitradar.repository.LoadResult;
import com.frankstiwrx.gitradar.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Um arquivo {@code <raiz>/<profileId>/events.json} por perfil, regravado de forma atômica. */
public final class JsonEventRepository implements EventRepository {

    public record Document(int schemaVersion, long profileId, List<ConnectionEvent> events) {
    }

    private static final int SCHEMA = 1;
    private final Path root;

    public JsonEventRepository(Path root) {
        this.root = root;
    }

    private Path file(long profileId) {
        return root.resolve(Long.toString(profileId)).resolve("events.json");
    }

    @Override
    public synchronized LoadResult<ConnectionEvent> load(long profileId) {
        try {
            return new LoadResult<>(read(profileId), List.of());
        } catch (CorruptDataException e) {
            return new LoadResult<>(List.of(), List.of("events.json: " + e.getMessage()));
        }
    }

    private List<ConnectionEvent> read(long profileId) {
        Path f = file(profileId);
        if (!Files.exists(f)) {
            return List.of();
        }
        try {
            Document d = Json.storage().readValue(Files.readAllBytes(f), new TypeReference<Document>() { });
            if (d == null || d.schemaVersion() < 1 || d.schemaVersion() > SCHEMA || d.profileId() != profileId || d.events() == null) {
                throw new CorruptDataException(I18n.t("json_event_repository.documento_de_eventos_invalido_ou"));
            }
            Set<String> ids = new HashSet<>();
            for (ConnectionEvent e : d.events()) {
                if (e == null || e.id() == null || e.type() == null || e.detectedAt() == null || e.login() == null
                        || e.profileId() != profileId || !ids.add(e.id())) {
                    throw new CorruptDataException(I18n.t("json_event_repository.evento_invalido_ou_duplicado"));
                }
            }
            List<ConnectionEvent> sorted = new ArrayList<>(d.events());
            sorted.sort(Comparator.comparing(ConnectionEvent::detectedAt).thenComparing(e -> e.type().ordinal())
                    .thenComparing(ConnectionEvent::id));
            return List.copyOf(sorted);
        } catch (IOException e) {
            throw new CorruptDataException(I18n.t("json_event_repository.nao_foi_possivel_ler_os"), e);
        }
    }

    @Override
    public synchronized int append(long profileId, List<ConnectionEvent> events) {
        List<ConnectionEvent> current = read(profileId);   // lança se inválido: nada é sobrescrito
        Set<String> ids = new HashSet<>();
        current.forEach(e -> ids.add(e.id()));
        List<ConnectionEvent> added = events.stream().filter(e -> e.profileId() == profileId && ids.add(e.id())).toList();
        if (added.isEmpty()) {
            return 0;
        }
        List<ConnectionEvent> merged = new ArrayList<>(current);
        merged.addAll(added);
        try {
            AtomicFiles.write(file(profileId), Json.storage().writeValueAsBytes(new Document(SCHEMA, profileId, merged)));
        } catch (IOException e) {
            throw new StorageException(I18n.t("json_event_repository.nao_foi_possivel_gravar_os"), e);
        }
        return added.size();
    }
}
