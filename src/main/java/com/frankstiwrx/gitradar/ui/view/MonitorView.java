package com.frankstiwrx.gitradar.ui.view;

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
        super("Monitoramento");
        this.actions = actions;
        profileField.setPromptText("username");
        repoField.setPromptText("dono/repositório");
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
        Label stateLabel = new Label("Estado: " + stateText(state, sc));
        stateLabel.getStyleClass().add("section-title");
        Label info = note("O monitoramento funciona somente enquanto o GitRadar estiver aberto. Ao fechar a janela, o aplicativo é encerrado "
                + "e nenhuma sincronização ocorre em segundo plano. Nenhum serviço, tarefa agendada ou inicialização automática é criado.");
        Button toggle = new Button(st.paused() ? "Retomar monitoramento" : "Pausar monitoramento");
        toggle.setMinWidth(Region.USE_PREF_SIZE);
        toggle.getStyleClass().add(st.paused() ? "button-primary" : "button");
        toggle.setOnAction(e -> actions.toggle());
        Button cancel = new Button("Cancelar sincronização em andamento");
        cancel.setDisable(state != MonitorScheduler.State.RUNNING);
        cancel.setMinWidth(Region.USE_PREF_SIZE);
        cancel.setOnAction(e -> actions.cancel());
        Instant next = sc.nextSync();
        Label nextL = note("Próxima sincronização prevista: " + (next == null ? "—" : Formatters.dateTime(next, zone)));
        body.getChildren().add(new SectionCard("Estado atual", new VBox(8, stateLabel, nextL, new HBox(8, toggle, cancel), info)));

        // intervalo
        ComboBox<Integer> iv = new ComboBox<>(FXCollections.observableArrayList(MonitorSettings.PRESETS));
        iv.setConverter(new StringConverter<>() {
            public String toString(Integer m) { return m == null ? "" : m < 60 ? m + " minutos" : m % 60 == 0 ? (m / 60 == 24 ? "24 horas" : m / 60 + (m / 60 == 1 ? " hora" : " horas")) : m + " minutos"; }
            public Integer fromString(String s) { return null; }
        });
        if (MonitorSettings.PRESETS.contains(st.intervalMinutes())) iv.setValue(st.intervalMinutes());
        iv.setPromptText(st.intervalMinutes() + " minutos (personalizado)");
        iv.setOnAction(e -> { if (iv.getValue() != null && !updating) actions.interval(iv.getValue()); });
        Button apply = new Button("Aplicar personalizado");
        apply.setMinWidth(Region.USE_PREF_SIZE);
        apply.setOnAction(e -> {
            try {
                actions.interval(Integer.parseInt(customMinutes.getText().trim()));
            } catch (NumberFormatException ex) {
                error("Informe um número inteiro de minutos (15 a 10080).");
            }
        });
        body.getChildren().add(new SectionCard("Intervalo entre sincronizações",
                new VBox(8, new HBox(8, iv, new Label("ou"), customMinutes, apply),
                        note("Limites seguros: 15 minutos a 7 dias. O agendador respeita o limite restante da API: usa no máximo metade do limite e preserva uma reserva "
                                + "para o uso manual; se o orçamento for insuficiente, adia até a renovação do limite."))));

        // perfis
        VBox pr = new VBox(6);
        var statuses = sc.statuses();
        for (var p : st.profiles()) {
            var ps = statuses.stream().filter(x -> x.login().equalsIgnoreCase(p.login())).findFirst().orElse(null);
            Label name = new Label("@" + p.login() + (p.primary() ? "  (principal)" : "") + (p.favorite() ? "  ★" : ""));
            name.setMinWidth(Region.USE_PREF_SIZE);
            Label detail = note(ps == null ? "" : "Última: " + (ps.lastSync() == null ? "—" : Formatters.dateTime(ps.lastSync(), zone))
                    + " · Próxima: " + (ps.nextSync() == null || st.paused() ? "—" : Formatters.dateTime(ps.nextSync(), zone)) + " · " + ps.lastResult());
            detail.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(detail, Priority.ALWAYS);
            Button now = small("Sincronizar", () -> actions.syncNow(p.login()));
            Button fav = small(p.favorite() ? "Desfavoritar" : "Favoritar", () -> actions.favoriteProfile(p.login(), !p.favorite()));
            Button pri = small("Principal", () -> actions.primary(p.login()));
            pri.setDisable(p.primary());
            Button rm = small("Remover", () -> actions.removeProfile(p.login()));
            HBox row = new HBox(8, name, detail, now, fav, pri, rm);
            row.setAlignment(Pos.CENTER_LEFT);
            pr.getChildren().add(row);
        }
        if (st.profiles().isEmpty()) pr.getChildren().add(note("Nenhum perfil monitorado. O primeiro perfil adicionado torna-se o principal."));
        Button addP = new Button("Adicionar perfil");
        addP.setMinWidth(Region.USE_PREF_SIZE);
        addP.setOnAction(e -> actions.addProfile(profileField.getText().trim()));
        pr.getChildren().add(new HBox(8, profileField, addP));
        body.getChildren().add(new SectionCard("Perfis monitorados", pr));

        // repositórios
        VBox rp = new VBox(6);
        for (var r : st.repos()) {
            Label n = new Label(r.fullName() + (r.favorite() ? "  ★" : ""));
            Region grow = new Region();
            HBox.setHgrow(grow, Priority.ALWAYS);
            HBox row = new HBox(8, n, grow, small(r.favorite() ? "Desfavoritar" : "Favoritar", () -> actions.favoriteRepo(r.fullName(), !r.favorite())),
                    small("Remover", () -> actions.removeRepo(r.fullName())));
            row.setAlignment(Pos.CENTER_LEFT);
            rp.getChildren().add(row);
        }
        if (st.repos().isEmpty()) rp.getChildren().add(note("Nenhum repositório monitorado. Estrelas e forks são verificados a cada sincronização do perfil principal."));
        Button addR = new Button("Adicionar repositório");
        addR.setMinWidth(Region.USE_PREF_SIZE);
        addR.setOnAction(e -> actions.addRepo(repoField.getText().trim()));
        rp.getChildren().add(new HBox(8, repoField, addR));
        body.getChildren().add(new SectionCard("Repositórios monitorados", rp));

        // notificações
        VBox nt = new VBox(4);
        notes.stream().limit(30).forEach(n -> {
            Label l = note(Formatters.dateTime(n.at(), zone) + " · " + n.message());
            if (n.level() == NotificationCenter.Level.ERROR) l.getStyleClass().add("text-danger");
            nt.getChildren().add(l);
        });
        if (notes.isEmpty()) nt.getChildren().add(note("Sem notificações."));
        else nt.getChildren().add(small("Limpar notificações", actions::clearNotifications));
        body.getChildren().add(new SectionCard("Notificações internas", nt));
    }

    private String stateText(MonitorScheduler.State s, MonitorScheduler sc) {
        return switch (s) {
            case STOPPED -> "parado";
            case PAUSED -> "pausado";
            case IDLE -> "ativo (aguardando o próximo horário)";
            case RUNNING -> "sincronizando @" + sc.currentLogin();
            case WAITING_LIMIT -> "adiado até " + (sc.waitingUntil() == null ? "—" : Formatters.dateTime(sc.waitingUntil(), zone)) + " (limite da API)";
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
