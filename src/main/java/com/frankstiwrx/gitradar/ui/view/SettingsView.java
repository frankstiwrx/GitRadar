package com.frankstiwrx.gitradar.ui.view;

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
    }

    public record State(String dataDir, String authState, boolean hasSessionToken, String defaultUser, boolean autoBackup,
                        String intervalText, String apiLimit, Map<Long, Integer> history, List<String> backups, String message) {
    }

    private final Actions actions;
    private final VBox body = new VBox(14);
    private final PasswordField tokenField = new PasswordField();
    private final TextField userField = new TextField();

    public SettingsView(Actions actions) {
        super("Configurações");
        this.actions = actions;
        tokenField.setPromptText("Token (opcional, somente nesta sessão)");
        userField.setPromptText("username padrão");
        ScrollPane s = new ScrollPane(body);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        showContent(s);
    }

    public void render(State st) {
        if (tokenField.isFocused() || userField.isFocused()) return;
        body.getChildren().clear();
        if (st.message() != null) body.getChildren().add(new Banner(Banner.Level.INFO, "Aviso", st.message()));

        // autenticação
        Button use = btn("Usar nesta sessão", () -> { actions.useToken(tokenField.getText()); tokenField.clear(); });
        Button drop = btn("Remover token da sessão", actions::clearToken);
        drop.setDisable(!st.hasSessionToken());
        body.getChildren().add(new SectionCard("Autenticação (opcional)", new VBox(8,
                note("Estado: " + st.authState()),
                new HBox(8, tokenField, use, drop),
                note("O GitRadar funciona sem token (limite menor da API). O token digitado aqui vale apenas até fechar o aplicativo: não é gravado em disco, "
                        + "nem em logs ou backups. Para uso persistente, defina a variável de ambiente GITHUB_TOKEN (PowerShell: setx GITHUB_TOKEN \"seu_token\") e reinicie o GitRadar. "
                        + "Use um token somente leitura, sem escopos de escrita: os dados consultados são públicos."))));

        // perfil padrão
        userField.setText(st.defaultUser());
        body.getChildren().add(new SectionCard("Perfil padrão", new VBox(8,
                new HBox(8, userField, btn("Salvar", () -> actions.saveDefaultUser(userField.getText().trim()))),
                note("Preenchido automaticamente no Dashboard ao abrir o aplicativo (vale a partir da próxima abertura)."))));

        // monitoramento e API
        body.getChildren().add(new SectionCard("Monitoramento e limites da API", new VBox(6, note(st.intervalText()), note(st.apiLimit()),
                note("Intervalos e perfis monitorados são configurados na tela Monitoramento."))));

        // armazenamento + cache
        body.getChildren().add(new SectionCard("Armazenamento e cache", new VBox(8,
                note("Pasta de dados: " + st.dataDir() + " (fora do repositório; altere com a variável GITRADAR_HOME)."),
                new HBox(8, btn("Limpar cache de consultas", actions::clearCache)),
                note("Limpar o cache descarta apenas dados em memória e respostas HTTP em cache; o histórico salvo não é alterado."))));

        // backups
        CheckBox auto = new CheckBox("Backup automático local (no máximo um por dia; mantém os 5 mais recentes)");
        auto.setSelected(st.autoBackup());
        auto.setOnAction(e -> actions.toggleAutoBackup(auto.isSelected()));
        VBox bk = new VBox(8, auto,
                new HBox(8, btn("Criar/exportar backup…", actions::createBackup), btn("Restaurar backup (substitui)…", actions::restoreBackup),
                        btn("Importar dados (mesclar)…", actions::importBackup)),
                note("Backups contêm histórico, eventos e configurações de monitoramento; nunca token, logs ou cache. "
                        + "Antes de restaurar, o arquivo é validado por completo e uma cópia dos dados atuais é guardada em backups/."));
        if (!st.backups().isEmpty()) {
            bk.getChildren().add(note("Backups automáticos/de segurança existentes: " + String.join(", ", st.backups())));
        }
        body.getChildren().add(new SectionCard("Backups", bk));

        // histórico
        VBox hist = new VBox(6);
        if (st.history().isEmpty()) hist.getChildren().add(note("Nenhum histórico armazenado."));
        st.history().forEach((id, n) -> {
            Label l = new Label("Perfil id " + id + " — " + n + " snapshot(s)");
            Region g = new Region();
            HBox.setHgrow(g, Priority.ALWAYS);
            HBox row = new HBox(8, l, g, btn("Excluir este histórico…", () -> actions.deleteProfile(id)));
            row.setAlignment(Pos.CENTER_LEFT);
            hist.getChildren().add(row);
        });
        if (!st.history().isEmpty()) hist.getChildren().add(btn("Excluir todo o histórico…", actions::deleteAll));
        hist.getChildren().add(note("Toda exclusão pede confirmação e é precedida de um backup de segurança em backups/."));
        body.getChildren().add(new SectionCard("Gerenciar histórico", hist));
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
