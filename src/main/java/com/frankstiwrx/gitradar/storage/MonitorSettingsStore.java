package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.exception.StorageException;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.util.Json;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;

/** Leitura e gravação atômica de {@code monitor.json}. Arquivo inválido é preservado como {@code .corrupt-<instante>}. */
public final class MonitorSettingsStore {

    public record Loaded(MonitorSettings settings, String problem) {
    }

    private final Path file;

    public MonitorSettingsStore(Path file) {
        this.file = file;
    }

    public synchronized Loaded load() {
        if (!Files.exists(file)) return new Loaded(MonitorSettings.defaults(), null);
        try {
            MonitorSettings s = Json.storage().readValue(Files.readAllBytes(file), MonitorSettings.class);
            validate(s);
            return new Loaded(s, null);
        } catch (IOException | CorruptDataException e) {
            return new Loaded(MonitorSettings.defaults(), "As configurações de monitoramento estavam inválidas e foram ignoradas (arquivo preservado).");
        }
    }

    private static void validate(MonitorSettings s) {
        if (s == null || s.schemaVersion() < 1 || s.schemaVersion() > MonitorSettings.SCHEMA || s.profiles() == null || s.repos() == null
                || s.intervalMinutes() < MonitorSettings.MIN_INTERVAL || s.intervalMinutes() > MonitorSettings.MAX_INTERVAL) {
            throw new CorruptDataException("configurações de monitoramento inválidas");
        }
        for (var p : s.profiles()) if (p == null || !MonitorSettings.validLogin(p.login())) throw new CorruptDataException("perfil inválido");
        for (var r : s.repos()) if (r == null || !MonitorSettings.validRepo(r.fullName())) throw new CorruptDataException("repositório inválido");
    }

    public synchronized void save(MonitorSettings s) {
        validate(s);
        try {
            if (Files.exists(file) && load().problem() != null) {   // não destrói o arquivo inválido
                Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt-" + Instant.now().toEpochMilli()), StandardCopyOption.REPLACE_EXISTING);
            }
            AtomicFiles.write(file, Json.storage().writeValueAsBytes(s));
        } catch (IOException e) {
            throw new StorageException("Não foi possível gravar as configurações de monitoramento.", e);
        }
    }
}
