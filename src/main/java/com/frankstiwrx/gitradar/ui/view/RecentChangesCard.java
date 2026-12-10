package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.analytics.EventSummary;
import com.frankstiwrx.gitradar.model.ChangeType;
import com.frankstiwrx.gitradar.service.EventService;
import com.frankstiwrx.gitradar.ui.component.MetricCard;
import com.frankstiwrx.gitradar.ui.component.SectionCard;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** Indicadores de alterações recentes de conexões; sem histórico suficiente, mostra apenas o estado vazio. */
public final class RecentChangesCard extends VBox {

    public RecentChangesCard(EventService.Overview o, Runnable sync, Runnable openHistory, boolean syncing, String syncMessage) {
        setSpacing(10);
        VBox body = new VBox(10);
        Button syncBtn = new Button(syncing ? "Sincronizando…" : "Sincronizar agora");
        syncBtn.getStyleClass().add("button-primary");
        syncBtn.setDisable(syncing);
        syncBtn.setOnAction(e -> sync.run());
        Button hist = new Button("Ver histórico");
        hist.setOnAction(e -> openHistory.run());
        syncBtn.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        hist.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        HBox actions = new HBox(8, syncBtn, hist);
        VBox footer = new VBox(8, actions);
        if (syncMessage != null) {
            Label m = new Label(syncMessage);
            m.setWrapText(true);
            m.getStyleClass().add("note");
            footer.getChildren().add(m);
        }
        if (o.problem() != null) {
            Label p = new Label(o.problem());
            p.getStyleClass().add("text-danger");
            body.getChildren().add(p);
        }
        if (o.completeSnapshots() == 0) {
            body.getChildren().add(note("Nenhuma sincronização completa registrada. A primeira sincronização será a referência inicial; "
                    + "as alterações serão detectadas a partir das próximas."));
        } else if (!o.enoughData()) {
            body.getChildren().add(note("Referência inicial registrada em " + Formatters.dateTime(o.lastComplete(), ZoneId.systemDefault())
                    + ". O histórico será construído a partir das próximas sincronizações."));
        } else {
            EventSummary sum = EventSummary.since(o.events(), Instant.now().minus(Duration.ofDays(30)));
            FlowPane flow = new FlowPane(10, 10);
            flow.getChildren().addAll(
                    card("Novos seguidores", sum.count(ChangeType.NEW_FOLLOWER), "metric-green"),
                    card("Removidos da lista", sum.count(ChangeType.FOLLOWER_REMOVED), "metric-blue"),
                    card("Novas conexões recíprocas", sum.count(ChangeType.BECAME_MUTUAL), "metric-green"),
                    card("Reciprocidade interrompida", sum.count(ChangeType.MUTUAL_BROKEN), "metric-blue"),
                    card("Possíveis padrões", sum.count(ChangeType.POSSIBLE_PATTERN), "metric-blue"));
            if (o.followers30() != null && o.followers30().absolute() != null) {
                body.getChildren().add(note("Contagem de seguidores nos últimos 30 dias: " + (o.followers30().absolute() > 0 ? "+" : "") + o.followers30().absolute() + " (" + o.followers30().first() + " → " + o.followers30().last() + ")."));
            }
            body.getChildren().addAll(flow, note("Últimos 30 dias. Última coleta completa: "
                    + Formatters.dateTime(o.lastComplete(), ZoneId.systemDefault())
                    + ". As alterações são detectadas ao comparar coletas e não indicam o momento nem o motivo."));
        }
        body.getChildren().add(footer);
        getChildren().add(new SectionCard("Alterações recentes de conexões", body));
    }

    private static MetricCard card(String title, int value, String accent) {
        MetricCard c = new MetricCard(title, accent);
        c.set(String.valueOf(value), true, "detectadas entre coletas");
        c.setPrefWidth(200);
        return c;
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.setWrapText(true);
        l.getStyleClass().add("note");
        return l;
    }
}
