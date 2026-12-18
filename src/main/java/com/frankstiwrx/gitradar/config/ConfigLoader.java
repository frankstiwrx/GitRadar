package com.frankstiwrx.gitradar.config;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.exception.ConfigurationException;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Properties;

/**
 * Carrega a configuração: padrões embutidos, depois arquivo do usuário (opcional),
 * depois variáveis de ambiente (GITHUB_TOKEN). Nunca grava no arquivo do usuário.
 */
public final class ConfigLoader {

    public static final String TOKEN_ENV = "GITHUB_TOKEN";
    private static final String DEFAULTS = "/config/defaults.properties";

    private ConfigLoader() {
    }

    public static AppConfig load(AppPaths paths, Map<String, String> env) {
        Properties props = new Properties();
        try (InputStream in = ConfigLoader.class.getResourceAsStream(DEFAULTS)) {
            if (in == null) {
                throw new ConfigurationException(I18n.t("config_loader.configuracao_padrao_nao_encontrada_no"));
            }
            props.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new ConfigurationException(I18n.t("config_loader.nao_foi_possivel_ler_a"), e);
        }

        Path userFile = paths.configFile();
        if (Files.isRegularFile(userFile)) {
            try (Reader r = Files.newBufferedReader(userFile, StandardCharsets.UTF_8)) {
                props.load(r);
            } catch (IOException | IllegalArgumentException e) {
                throw new ConfigurationException(I18n.t("config_loader.invalid_file", userFile), e);
            }
        }

        long seconds = parseSeconds(props.getProperty("github.timeoutSeconds"));
        String token = env.get(TOKEN_ENV);
        if (token != null && token.isBlank()) {
            token = null;
        }
        return new AppConfig(
                props.getProperty("github.baseUrl").trim(),
                Duration.ofSeconds(seconds),
                props.getProperty("github.defaultUsername", "").trim(),
                token == null ? null : token.trim());
    }

    private static long parseSeconds(String value) {
        try {
            long s = Long.parseLong(value.trim());
            if (s < 1 || s > 300) {
                throw new ConfigurationException(I18n.t("config_loader.github_timeoutseconds_deve_estar_entre"));
            }
            return s;
        } catch (NumberFormatException | NullPointerException e) {
            throw new ConfigurationException(I18n.t("config_loader.invalid_timeout", value), e);
        }
    }
}
