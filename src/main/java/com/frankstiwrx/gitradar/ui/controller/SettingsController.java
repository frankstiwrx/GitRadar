package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.config.AppPaths;
import com.frankstiwrx.gitradar.config.UserConfig;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.service.*;
import com.frankstiwrx.gitradar.storage.BackupService;
import com.frankstiwrx.gitradar.ui.view.SettingsView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.FileChooser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executor;

/** Configurações e manutenção dos dados. Operações de disco rodam fora da thread gráfica; exclusões pedem confirmação. */
public final class SettingsController {

    private final AppPaths paths;
    private final UserConfig userConfig;
    private final GitHubService github;
    private final ProfileDataHub hub;
    private final LanguageCollector languages;
    private final BackupService backups;
    private final MonitorService monitor;
    private final ProfileContext context;
    private final Executor worker;
    private final boolean envToken;
    private final SettingsView view;
    private boolean sessionToken;
    private String message;

    public SettingsController(AppPaths paths, UserConfig userConfig, GitHubService github, ProfileDataHub hub, LanguageCollector languages,
                              BackupService backups, MonitorService monitor, ProfileContext context, Executor worker, boolean envToken) {
        this.paths = paths;
        this.userConfig = userConfig;
        this.github = github;
        this.hub = hub;
        this.languages = languages;
        this.backups = backups;
        this.monitor = monitor;
        this.context = context;
        this.worker = worker;
        this.envToken = envToken;
        this.view = new SettingsView(new Handler());
    }

    public Node root() {
        return view;
    }

    public void onShow() {
        refresh();
    }

    private void refresh() {
        worker.execute(() -> {
            Object[] data = new Object[2];
            try {
                data[0] = backups.profilesWithHistory();
                var l = new java.util.ArrayList<String>();
                for (Path p : backups.autoBackups()) l.add(p.getFileName().toString());
                if (Files.isDirectory(backups.backupsDir())) {
                    try (var s = Files.list(backups.backupsDir())) {
                        s.filter(p -> p.getFileName().toString().startsWith("pre-")).forEach(p -> l.add(p.getFileName().toString()));
                    }
                }
                data[1] = l;
            } catch (Exception e) {
                data[0] = java.util.Map.<Long, Integer>of();
                data[1] = List.<String>of();
            }
            @SuppressWarnings("unchecked") var hist = (java.util.Map<Long, Integer>) data[0];
            @SuppressWarnings("unchecked") var bk = (List<String>) data[1];
            Platform.runLater(() -> {
                var rl = github.rateLimits().core();
                String api = rl.map(r -> "Limite da API: " + r.remaining() + " de " + r.limit() + " restantes (renova em " + r.resetAt() + ").").orElse("Limite da API: ainda não consultado.");
                var ms = monitor.settings();
                String iv = "Monitoramento: " + (ms.paused() ? "pausado" : "ativo") + ", intervalo de " + ms.intervalMinutes() + " minuto(s), "
                        + ms.profiles().size() + " perfil(is) e " + ms.repos().size() + " repositório(s) monitorado(s).";
                view.render(new SettingsView.State(paths.dataDir().toString(), authText(), sessionToken, userConfig.get("github.defaultUsername", ""),
                        userConfig.getBoolean("backup.auto", true), iv, api, hist, bk, message));
                message = null;
            });
        });
    }

    private String authText() {
        if (sessionToken) return "token da sessão em uso (somente em memória)";
        if (envToken) return "autenticado via variável GITHUB_TOKEN";
        return "sem autenticação (modo público, limite menor da API)";
    }

    private boolean confirm(String text) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        a.setHeaderText("Confirmação");
        return a.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    private void info(String m) {
        message = m;
        refresh();
    }

    private final class Handler implements SettingsView.Actions {
        public void useToken(String token) {
            if (token == null || token.isBlank()) {
                info("Informe um token ou deixe o aplicativo sem autenticação.");
                return;
            }
            github.setSessionToken(token);
            sessionToken = true;
            info("Token aplicado somente a esta sessão. A cota da API foi atualizada nas próximas consultas.");
        }

        public void clearToken() {
            github.setSessionToken(null);
            sessionToken = false;
            info("Token da sessão removido." + (envToken ? " A variável GITHUB_TOKEN continua valendo após reiniciar." : ""));
        }

        public void saveDefaultUser(String login) {
            if (!login.isEmpty() && !MonitorSettings.validLogin(login)) {
                info("Username inválido.");
                return;
            }
            try {
                userConfig.set("github.defaultUsername", login);
                info("Perfil padrão salvo.");
            } catch (RuntimeException e) {
                info("Não foi possível salvar: " + e.getMessage());
            }
        }

        public void clearCache() {
            github.clearCache();
            hub.invalidateAll();
            languages.clearCache();
            info("Cache de consultas limpo. O histórico salvo não foi alterado.");
        }

        public void toggleAutoBackup(boolean enabled) {
            userConfig.set("backup.auto", String.valueOf(enabled));
            info("Backup automático " + (enabled ? "ativado" : "desativado") + ".");
        }

        public void createBackup() {
            FileChooser fc = new FileChooser();
            fc.setTitle("Salvar backup");
            fc.setInitialFileName("gitradar-backup.zip");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Backup ZIP", "*.zip"));
            File f = fc.showSaveDialog(view.getScene().getWindow());
            if (f == null) return;
            run("Backup criado em " + f, () -> backups.create(f.toPath()));
        }

        public void restoreBackup() {
            File f = open("Restaurar backup");
            if (f == null) return;
            worker.execute(() -> {
                try {
                    var sum = backups.validate(f.toPath());
                    Platform.runLater(() -> {
                        if (!confirm("O backup é válido (" + sum.profiles() + " perfil(is), " + sum.snapshots() + " snapshot(s)). "
                                + "Restaurar SUBSTITUI o histórico e o monitoramento atuais. Uma cópia dos dados atuais será guardada em backups/. Continuar?")) return;
                        run(null, () -> {
                            var r = backups.restore(f.toPath(), BackupService.Mode.REPLACE);
                            monitor.reload();
                            hub.invalidateAll();
                            return r.safetyCopy() == null ? null : r.safetyCopy();
                        }, "Backup restaurado. Cópia de segurança dos dados anteriores guardada em backups/.");
                    });
                } catch (RuntimeException e) {
                    Platform.runLater(() -> info("Backup recusado: " + e.getMessage()));
                }
            });
        }

        public void importBackup() {
            File f = open("Importar dados de um backup");
            if (f == null) return;
            run(null, () -> {
                var r = backups.restore(f.toPath(), BackupService.Mode.MERGE);
                return r.safetyCopy();
            }, "Importação concluída: somente dados inexistentes foram acrescentados; nada foi sobrescrito.");
        }

        public void deleteProfile(long id) {
            if (!confirm("Excluir o histórico do perfil id " + id + "? Um backup de segurança será criado em backups/ antes da exclusão.")) return;
            run(null, () -> backups.deleteProfileHistory(id), "Histórico excluído. Backup de segurança criado em backups/.");
        }

        public void deleteAll() {
            if (!confirm("Excluir TODO o histórico armazenado? Um backup de segurança será criado em backups/ antes da exclusão.")) return;
            run(null, backups::deleteAllHistory, "Todo o histórico foi excluído. Backup de segurança criado em backups/.");
        }
    }

    private File open(String title) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Backup ZIP", "*.zip"));
        return fc.showOpenDialog(view.getScene().getWindow());
    }

    private void run(String okMessage, java.util.concurrent.Callable<Object> job) {
        run(okMessage, job, okMessage);
    }

    private void run(String ignored, java.util.concurrent.Callable<Object> job, String okMessage) {
        worker.execute(() -> {
            String msg;
            try {
                job.call();
                msg = okMessage;
            } catch (Exception e) {
                msg = "Operação não concluída: " + e.getMessage() + " (os dados anteriores foram preservados).";
            }
            String m = msg;
            Platform.runLater(() -> info(m));
        });
    }
}
