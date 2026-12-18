package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.service.MonitorScheduler;
import com.frankstiwrx.gitradar.service.NotificationCenter;
import com.frankstiwrx.gitradar.ui.component.*;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Painel do monitoramento periódico: estado, perfis e repositórios monitorados, intervalo e notificações. */
public final class MonitorView extends ScreenFrame {

    public interface Actions {
        void toggle();

        void syncNow(String login);

        void cancel();

        void addProfile(String login);

        void removeProfile(String login);

        void favoriteProfile(String login, boolean fav);

        void primary(String login);

        void addRepo(String name);

        void removeRepo(String name);

        void favoriteRepo(String name, boolean fav);

        void interval(int minutes);

        void clearNotifications();
    }

    private final Actions actions;
    private final ZoneId zone = ZoneId.systemDefault();
    private final VBox body = new VBox(14);
    private final TextField profileField = new TextField();
    private final TextField repoField = new TextField();
    private final TextField customMinutes = new TextField();
    private boolean updating;

    public MonitorView(Actions actions) {
        super(I18n.t("common.monitoramento"));
        this.actions = actions;
        profileField.setPromptText("username");
        repoField.setPromptText(I18n.t("monitor_view.dono_repositorio"));
        customMinutes.setPromptText("min");
        customMinutes.setPrefWidth(70);
        ScrollPane s = new ScrollPane(body);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        showContent(s);
    }

    public void render(MonitorSettings st, MonitorScheduler sc, List<NotificationCenter.Notification> notes) {
        // não reconstrói a tela enquanto o usuário digita
        if (updating || profileField.isFocused() || repoField.isFocused() || customMinutes.isFocused()) return;
        body.getChildren().clear();
        MonitorScheduler.State state = sc.state();
        Label stateLabel = new Label(I18n.t("monitor_view.state", stateText(state, sc)));
        stateLabel.getStyleClass().add("section-title");
        Label info = note(I18n.t("monitor_view.info"));
        Button toggle = new Button(st.paused() ? I18n.t("monitor_view.retomar_monitoramento") : I18n.t("monitor_view.pausar_monitoramento"));
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        toggle.getStyleClass().add(st.paused() ? "button-primary" : "button");
        toggle.setOnAction(e -> actions.toggle());
        Button cancel = new Button(I18n.t("monitor_view.cancelar_sincronizacao_em_andamento"));
        cancel.setDisable(state != MonitorScheduler.State.RUNNING);
        cancel.setMinWidth(Region.USE_PREF_SIZE);
        cancel.setOnAction(e -> actions.cancel());
        Instant next = sc.nextSync();
        Label nextL = note(I18n.t("monitor_view.next_sync", next == null ? "-" : Formatters.dateTime(next, zone)));
        body.getChildren().add(new SectionCard(I18n.t("monitor_view.estado_atual"), new VBox(8, stateLabel, nextL, new HBox(8, toggle, cancel), info)));

        // intervalo
        ComboBox<Integer> iv = new ComboBox<>(FXCollections.observableArrayList(MonitorSettings.PRESETS));
        iv.setConverter(new StringConverter<>() {
            public String toString(Integer m) { return m == null ? "" : m < 60 ? I18n.t("monitor_view.minutes", m) : m % 60 == 0 ? (m / 60 == 1 ? I18n.t("monitor_view.hours_1") : I18n.t("monitor_view.hours_n", m / 60)) : I18n.t("monitor_view.minutes", m); }
            public Integer fromString(String s) { return null; }
        });
        if (MonitorSettings.PRESETS.contains(st.intervalMinutes())) iv.setValue(st.intervalMinutes());
        iv.setPromptText(I18n.t("monitor_view.custom_prompt", st.intervalMinutes()));
        iv.setOnAction(e -> { if (iv.getValue() != null && !updating) actions.interval(iv.getValue()); });
        Button apply = new Button(I18n.t("monitor_view.aplicar_personalizado"));
        apply.setMinWidth(Region.USE_PREF_SIZE);
        apply.setOnAction(e -> {
            try {
                actions.interval(Integer.parseInt(customMinutes.getText().trim()));
            } catch (NumberFormatException ex) {
                error(I18n.t("monitor_view.informe_um_numero_inteiro_de"));
            }
        });
        body.getChildren().add(new SectionCard(I18n.t("monitor_view.intervalo_entre_sincronizacoes"),
                new VBox(8, new HBox(8, iv, new Label(I18n.t("monitor_view.or")), customMinutes, apply),
                        note(I18n.t("monitor_view.limits_note")))));

        // perfis
        VBox pr = new VBox(6);
        var statuses = sc.statuses();
        for (var p : st.profiles()) {
            var ps = statuses.stream().filter(x -> x.login().equalsIgnoreCase(p.login())).findFirst().orElse(null);
            Label name = new Label("@" + p.login() + (p.primary() ? I18n.t("monitor_view.principal") : "") + (p.favorite() ? "  ★" : ""));
            name.setMinWidth(Region.USE_PREF_SIZE);
            Label detail = note(ps == null ? "" : I18n.t("monitor_view.profile_detail", ps.lastSync() == null ? "-" : Formatters.dateTime(ps.lastSync(), zone),
                    ps.nextSync() == null || st.paused() ? "-" : Formatters.dateTime(ps.nextSync(), zone), ps.lastResult()));
            detail.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(detail, Priority.ALWAYS);
            Button now = small(I18n.t("monitor_view.sincronizar"), () -> actions.syncNow(p.login()));
            Button fav = small(p.favorite() ? I18n.t("monitor_view.desfavoritar") : I18n.t("monitor_view.favoritar"), () -> actions.favoriteProfile(p.login(), !p.favorite()));
            Button pri = small(I18n.t("monitor_view.principal_2"), () -> actions.primary(p.login()));
            pri.setDisable(p.primary());
            Button rm = small(I18n.t("monitor_view.remover"), () -> actions.removeProfile(p.login()));
            HBox row = new HBox(8, name, detail, now, fav, pri, rm);
            row.setAlignment(Pos.CENTER_LEFT);
            pr.getChildren().add(row);
        }
        if (st.profiles().isEmpty()) pr.getChildren().add(note(I18n.t("monitor_view.nenhum_perfil_monitorado_o_primeiro")));
        Button addP = new Button(I18n.t("monitor_view.adicionar_perfil"));
        addP.setMinWidth(Region.USE_PREF_SIZE);
        addP.setOnAction(e -> actions.addProfile(profileField.getText().trim()));
        pr.getChildren().add(new HBox(8, profileField, addP));
        body.getChildren().add(new SectionCard(I18n.t("monitor_view.perfis_monitorados"), pr));

        // repositórios
        VBox rp = new VBox(6);
        for (var r : st.repos()) {
            Label n = new Label(r.fullName() + (r.favorite() ? "  ★" : ""));
            Region grow = new Region();
            HBox.setHgrow(grow, Priority.ALWAYS);
            HBox row = new HBox(8, n, grow, small(r.favorite() ? I18n.t("monitor_view.desfavoritar") : I18n.t("monitor_view.favoritar"), () -> actions.favoriteRepo(r.fullName(), !r.favorite())),
                    small(I18n.t("monitor_view.remover"), () -> actions.removeRepo(r.fullName())));
            row.setAlignment(Pos.CENTER_LEFT);
            rp.getChildren().add(row);
        }
        if (st.repos().isEmpty()) rp.getChildren().add(note(I18n.t("monitor_view.nenhum_repositorio_monitorado_estrelas_e")));
        Button addR = new Button(I18n.t("monitor_view.adicionar_repositorio"));
        addR.setMinWidth(Region.USE_PREF_SIZE);
        addR.setOnAction(e -> actions.addRepo(repoField.getText().trim()));
        rp.getChildren().add(new HBox(8, repoField, addR));
        body.getChildren().add(new SectionCard(I18n.t("monitor_view.repositorios_monitorados"), rp));

        // notificações
        VBox nt = new VBox(4);
        notes.stream().limit(30).forEach(n -> {
            Label l = note(Formatters.dateTime(n.at(), zone) + " · " + n.message());
            if (n.level() == NotificationCenter.Level.ERROR) l.getStyleClass().add("text-danger");
            nt.getChildren().add(l);
        });
        if (notes.isEmpty()) nt.getChildren().add(note(I18n.t("monitor_view.sem_notificacoes")));
        else nt.getChildren().add(small(I18n.t("monitor_view.limpar_notificacoes"), actions::clearNotifications));
        body.getChildren().add(new SectionCard(I18n.t("monitor_view.notificacoes_internas"), nt));
    }

    private String stateText(MonitorScheduler.State s, MonitorScheduler sc) {
        return switch (s) {
            case STOPPED -> I18n.t("monitor_view.state_stopped");
            case PAUSED -> I18n.t("monitor_view.state_paused");
            case IDLE -> I18n.t("monitor_view.ativo_aguardando_o_proximo_horario");
            case RUNNING -> I18n.t("monitor_view.state_running", sc.currentLogin());
            case WAITING_LIMIT -> I18n.t("monitor_view.state_waiting", sc.waitingUntil() == null ? "-" : Formatters.dateTime(sc.waitingUntil(), zone));
        };
    }

    public void error(String msg) {
        Alert a = new Alert(Alert.AlertType.WARNING, msg);
        a.showAndWait();
    }

    private static Button small(String text, Runnable r) {
        Button b = new Button(text);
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
