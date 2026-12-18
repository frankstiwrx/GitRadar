package com.frankstiwrx.gitradar.config;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.exception.ConfigurationException;
import com.frankstiwrx.gitradar.storage.AtomicFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Leitura e atualização de chaves simples do config.properties do usuário, preservando as demais linhas e
 * comentários. Somente chaves não sensíveis são aceitas: nunca grava tokens ou senhas.
 */
public final class UserConfig {

    private static final java.util.Set<String> ALLOWED = java.util.Set.of("github.defaultUsername", "backup.auto", "ui.language");

    private final Path file;

    public UserConfig(Path file) {
        this.file = file;
    }

    public String get(String key, String fallback) {
        if (!Files.isRegularFile(file)) return fallback;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String t = line.strip();
                if (t.startsWith("#") || t.startsWith("!")) continue;
                int i = t.indexOf('=');
                if (i > 0 && t.substring(0, i).strip().equals(key)) return t.substring(i + 1).strip();
            }
        } catch (IOException e) {
            return fallback;
        }
        return fallback;
    }

    public boolean getBoolean(String key, boolean fallback) {
        String v = get(key, null);
        return v == null ? fallback : Boolean.parseBoolean(v);
    }

    public synchronized void set(String key, String value) {
        if (!ALLOWED.contains(key)) throw new ConfigurationException(I18n.t("user_config.key_not_allowed", key));
        if (value.contains("\n") || value.contains("\r")) throw new ConfigurationException(I18n.t("user_config.valor_invalido"));
        List<String> lines = new ArrayList<>();
        try {
            if (Files.isRegularFile(file)) lines.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ConfigurationException(I18n.t("user_config.nao_foi_possivel_ler_a"), e);
        }
        boolean done = false;
        for (int i = 0; i < lines.size(); i++) {
            String t = lines.get(i).strip();
            int idx = t.indexOf('=');
            if (!t.startsWith("#") && !t.startsWith("!") && idx > 0 && t.substring(0, idx).strip().equals(key)) {
                lines.set(i, key + "=" + value);
                done = true;
                break;
            }
        }
        if (!done) lines.add(key + "=" + value);
        AtomicFiles.write(file, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8));
    }
}
