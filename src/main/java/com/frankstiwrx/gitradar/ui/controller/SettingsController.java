package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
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
    private final java.util.function.Consumer<com.frankstiwrx.gitradar.i18n.Language> languageChanged;
    private final SettingsView view;
    private boolean sessionToken;
    private String message;

    public SettingsController(AppPaths paths, UserConfig userConfig, GitHubService github, ProfileDataHub hub, LanguageCollector languages,
                              BackupService backups, MonitorService monitor, ProfileContext context, Executor worker, boolean envToken,
                              java.util.function.Consumer<com.frankstiwrx.gitradar.i18n.Language> languageChanged) {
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
        this.languageChanged = languageChanged;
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
                String api = rl.map(r -> I18n.t("settings_controller.api_limit", r.remaining(), r.limit(), r.resetAt())).orElse(I18n.t("settings_controller.limite_da_api_ainda_nao"));
                var ms = monitor.settings();
                String iv = I18n.t("settings_controller.monitor_state", ms.paused() ? I18n.t("settings_controller.paused") : I18n.t("settings_controller.active"),
                        ms.intervalMinutes(), ms.profiles().size(), ms.repos().size());
                view.render(new SettingsView.State(paths.dataDir().toString(), authText(), sessionToken, userConfig.get("github.defaultUsername", ""),
                        userConfig.getBoolean("backup.auto", true), iv, api, hist, bk, message));
                message = null;
            });
        });
    }

    private String authText() {
        if (sessionToken) return I18n.t("settings_controller.token_da_sessao_em_uso");
        if (envToken) return I18n.t("settings_controller.autenticado_via_variavel_github_token");
        return I18n.t("settings_controller.sem_autenticacao_modo_publico_limite");
    }

    private boolean confirm(String text) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        a.setHeaderText(I18n.t("settings_controller.confirmacao"));
        return a.showAndWait().filter(b -> b == ButtonType.OK).isPresent();
    }

    private void info(String m) {
        message = m;
        refresh();
    }

    private final class Handler implements SettingsView.Actions {
        public void changeLanguage(com.frankstiwrx.gitradar.i18n.Language language) {
            try {
                userConfig.set("ui.language", language.code());
            } catch (RuntimeException e) {
                info(I18n.t("language.save_failed", e.getMessage()));
                return;
            }
            languageChanged.accept(language);
        }

        public void useToken(String token) {
            if (token == null || token.isBlank()) {
                info(I18n.t("settings_controller.informe_um_token_ou_deixe"));
                return;
            }
            github.setSessionToken(token);
            sessionToken = true;
            info(I18n.t("settings_controller.token_aplicado_somente_a_esta"));
        }

        public void clearToken() {
            github.setSessionToken(null);
            sessionToken = false;
            info(I18n.t("settings_controller.token_removed", envToken ? I18n.t("settings_controller.a_variavel_github_token_continua") : ""));
        }

        public void saveDefaultUser(String login) {
            if (!login.isEmpty() && !MonitorSettings.validLogin(login)) {
                info(I18n.t("common.username_invalido"));
                return;
            }
            try {
                userConfig.set("github.defaultUsername", login);
                info(I18n.t("settings_controller.perfil_padrao_salvo"));
            } catch (RuntimeException e) {
                info(I18n.t("settings_controller.save_failed", e.getMessage()));
            }
        }

        public void clearCache() {
            github.clearCache();
            hub.invalidateAll();
            languages.clearCache();
            info(I18n.t("settings_controller.cache_de_consultas_limpo_o"));
        }

        public void toggleAutoBackup(boolean enabled) {
            userConfig.set("backup.auto", String.valueOf(enabled));
            info(I18n.t(enabled ? "settings_controller.auto_backup_on" : "settings_controller.auto_backup_off"));
        }

        public void createBackup() {
            FileChooser fc = new FileChooser();
            fc.setTitle(I18n.t("settings_controller.salvar_backup"));
            fc.setInitialFileName("gitradar-backup.zip");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(I18n.t("settings_controller.backup_zip"), "*.zip"));
            File f = fc.showSaveDialog(view.getScene().getWindow());
            if (f == null) return;
            run(I18n.t("settings_controller.backup_created", f), () -> backups.create(f.toPath()));
        }

        public void restoreBackup() {
            File f = open(I18n.t("settings_controller.restaurar_backup"));
            if (f == null) return;
            worker.execute(() -> {
                try {
                    var sum = backups.validate(f.toPath());
                    Platform.runLater(() -> {
                        if (!confirm(I18n.t("settings_controller.restore_confirm", sum.profiles(), sum.snapshots()))) return;
                        run(null, () -> {
                            var r = backups.restore(f.toPath(), BackupService.Mode.REPLACE);
                            monitor.reload();
                            hub.invalidateAll();
                            return r.safetyCopy() == null ? null : r.safetyCopy();
                        }, I18n.t("settings_controller.backup_restaurado_copia_de_seguranca"));
                    });
                } catch (RuntimeException e) {
                    Platform.runLater(() -> info(I18n.t("settings_controller.backup_refused", e.getMessage())));
                }
            });
        }

        public void importBackup() {
            File f = open(I18n.t("settings_controller.importar_dados_de_um_backup"));
            if (f == null) return;
            run(null, () -> {
                var r = backups.restore(f.toPath(), BackupService.Mode.MERGE);
                return r.safetyCopy();
            }, I18n.t("settings_controller.importacao_concluida_somente_dados_inexistentes"));
        }

        public void deleteProfile(long id) {
            if (!confirm(I18n.t("settings_controller.delete_profile_confirm", id))) return;
            run(null, () -> backups.deleteProfileHistory(id), I18n.t("settings_controller.historico_excluido_backup_de_seguranca"));
        }

        public void deleteAll() {
            if (!confirm(I18n.t("settings_controller.excluir_todo_o_historico_armazenado"))) return;
            run(null, backups::deleteAllHistory, I18n.t("settings_controller.todo_o_historico_foi_excluido"));
        }
    }

    private File open(String title) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(I18n.t("settings_controller.backup_zip"), "*.zip"));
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
                msg = I18n.t("settings_controller.op_failed", e.getMessage());
            }
            String m = msg;
            Platform.runLater(() -> info(m));
        });
    }
}
