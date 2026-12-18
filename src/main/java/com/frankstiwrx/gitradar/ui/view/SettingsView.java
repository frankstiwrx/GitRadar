package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.ui.component.*;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.List;
import java.util.Map;

/** Tela de configurações: autenticação, perfil padrão, armazenamento, cache, backups e gerenciamento do histórico. */
public final class SettingsView extends ScreenFrame {

    public interface Actions {
        void useToken(String token);

        void clearToken();

        void saveDefaultUser(String login);

        void clearCache();

        void toggleAutoBackup(boolean enabled);

        void createBackup();

        void restoreBackup();

        void importBackup();

        void deleteProfile(long profileId);

        void deleteAll();

        void changeLanguage(com.frankstiwrx.gitradar.i18n.Language language);
    }

    public record State(String dataDir, String authState, boolean hasSessionToken, String defaultUser, boolean autoBackup,
                        String intervalText, String apiLimit, Map<Long, Integer> history, List<String> backups, String message) {
    }

    private final Actions actions;
    private final VBox body = new VBox(14);
    private final PasswordField tokenField = new PasswordField();
    private final TextField userField = new TextField();

    public SettingsView(Actions actions) {
        super(I18n.t("common.configuracoes"));
        this.actions = actions;
        tokenField.setPromptText(I18n.t("settings_view.token_opcional_somente_nesta_sessao"));
        userField.setPromptText(I18n.t("settings_view.username_padrao"));
        ScrollPane s = new ScrollPane(body);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        showContent(s);
    }

    public void render(State st) {
        if (tokenField.isFocused() || userField.isFocused()) return;
        body.getChildren().clear();
        if (st.message() != null) body.getChildren().add(new Banner(Banner.Level.INFO, I18n.t("settings_view.aviso"), st.message()));

        // idioma
        javafx.scene.control.ComboBox<com.frankstiwrx.gitradar.i18n.Language> lang = new javafx.scene.control.ComboBox<>();
        lang.getItems().addAll(com.frankstiwrx.gitradar.i18n.Language.values());
        lang.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(com.frankstiwrx.gitradar.i18n.Language l) { return l == null ? "" : l.displayName(); }
            @Override public com.frankstiwrx.gitradar.i18n.Language fromString(String t) { return null; }
        });
        lang.setValue(I18n.language());
        lang.setOnAction(e -> {
            var chosen = lang.getValue();
            if (chosen != null && chosen != I18n.language()) actions.changeLanguage(chosen);
        });
        body.getChildren().add(new SectionCard(I18n.t("language.title"), new VBox(8, lang, note(I18n.t("language.note")))));

        // autenticação
        Button use = btn(I18n.t("settings_view.usar_nesta_sessao"), () -> { actions.useToken(tokenField.getText()); tokenField.clear(); });
        Button drop = btn(I18n.t("settings_view.remover_token_da_sessao"), actions::clearToken);
        drop.setDisable(!st.hasSessionToken());
        body.getChildren().add(new SectionCard(I18n.t("settings_view.autenticacao_opcional"), new VBox(8,
                note(I18n.t("settings_view.state", st.authState())),
                tokenRow(use, drop),
                note(I18n.t("settings_view.token_note")))));

        // perfil padrão
        userField.setText(st.defaultUser());
        body.getChildren().add(new SectionCard(I18n.t("settings_view.perfil_padrao"), new VBox(8,
                new HBox(8, userField, btn(I18n.t("settings_view.salvar"), () -> actions.saveDefaultUser(userField.getText().trim()))),
                note(I18n.t("settings_view.preenchido_automaticamente_no_dashboard_ao")))));

        // monitoramento e API
        body.getChildren().add(new SectionCard(I18n.t("settings_view.monitoramento_e_limites_da_api"), new VBox(6, note(st.intervalText()), note(st.apiLimit()),
                note(I18n.t("settings_view.intervalos_e_perfis_monitorados_sao")))));

        // armazenamento + cache
        body.getChildren().add(new SectionCard(I18n.t("settings_view.armazenamento_e_cache"), new VBox(8,
                note(I18n.t("settings_view.data_dir", st.dataDir())),
                new HBox(8, btn(I18n.t("settings_view.limpar_cache_de_consultas"), actions::clearCache)),
                note(I18n.t("settings_view.limpar_o_cache_descarta_apenas")))));

        // backups
        CheckBox auto = new CheckBox(I18n.t("settings_view.backup_automatico_local_no_maximo"));
        auto.setSelected(st.autoBackup());
        auto.setOnAction(e -> actions.toggleAutoBackup(auto.isSelected()));
        VBox bk = new VBox(8, auto,
                new HBox(8, btn(I18n.t("settings_view.criar_exportar_backup"), actions::createBackup), btn(I18n.t("settings_view.restaurar_backup_substitui"), actions::restoreBackup),
                        btn(I18n.t("settings_view.importar_dados_mesclar"), actions::importBackup)),
                note(I18n.t("settings_view.backups_note")));
        if (!st.backups().isEmpty()) {
            bk.getChildren().add(note(I18n.t("settings_view.backups_existing", String.join(", ", st.backups()))));
        }
        body.getChildren().add(new SectionCard(I18n.t("settings_view.backups"), bk));

        // histórico
        VBox hist = new VBox(6);
        if (st.history().isEmpty()) hist.getChildren().add(note(I18n.t("settings_view.nenhum_historico_armazenado")));
        st.history().forEach((id, n) -> {
            Label l = new Label(I18n.t("settings_view.profile_row", id, n));
            Region g = new Region();
            HBox.setHgrow(g, Priority.ALWAYS);
            HBox row = new HBox(8, l, g, btn(I18n.t("settings_view.excluir_este_historico"), () -> actions.deleteProfile(id)));
            row.setAlignment(Pos.CENTER_LEFT);
            hist.getChildren().add(row);
        });
        if (!st.history().isEmpty()) hist.getChildren().add(btn(I18n.t("settings_view.excluir_todo_o_historico"), actions::deleteAll));
        hist.getChildren().add(note(I18n.t("settings_view.toda_exclusao_pede_confirmacao_e")));
        body.getChildren().add(new SectionCard(I18n.t("settings_view.gerenciar_historico"), hist));
    }

    private javafx.scene.layout.Pane tokenRow(Button use, Button drop) {
        tokenField.setPrefWidth(300);
        javafx.scene.layout.FlowPane row = new javafx.scene.layout.FlowPane(8, 8, tokenField, use, drop);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return row;
    }

    private static Button btn(String t, Runnable r) {
        Button b = new Button(t);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setOnAction(e -> r.run());
        return b;
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.getStyleClass().add("note");
        return l;
    }
}
