package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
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
        Button syncBtn = new Button(syncing ? I18n.t("recent_changes_card.sincronizando") : I18n.t("common.sincronizar_agora"));
        syncBtn.getStyleClass().add("button-primary");
        syncBtn.setDisable(syncing);
        syncBtn.setOnAction(e -> sync.run());
        Button hist = new Button(I18n.t("recent_changes_card.ver_historico"));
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
            body.getChildren().add(note(I18n.t("recent_changes_card.none")));
        } else if (!o.enoughData()) {
            body.getChildren().add(note(I18n.t("recent_changes_card.reference", Formatters.dateTime(o.lastComplete(), ZoneId.systemDefault()))));
        } else {
            EventSummary sum = EventSummary.since(o.events(), Instant.now().minus(Duration.ofDays(30)));
            FlowPane flow = new FlowPane(10, 10);
            flow.getChildren().addAll(
                    card(I18n.t("recent_changes_card.novos_seguidores"), sum.count(ChangeType.NEW_FOLLOWER), "metric-green"),
                    card(I18n.t("recent_changes_card.removidos_da_lista"), sum.count(ChangeType.FOLLOWER_REMOVED), "metric-blue"),
                    card(I18n.t("recent_changes_card.novas_conexoes_reciprocas"), sum.count(ChangeType.BECAME_MUTUAL), "metric-green"),
                    card(I18n.t("common.reciprocidade_interrompida"), sum.count(ChangeType.MUTUAL_BROKEN), "metric-blue"),
                    card(I18n.t("recent_changes_card.possiveis_padroes"), sum.count(ChangeType.POSSIBLE_PATTERN), "metric-blue"));
            if (o.followers30() != null && o.followers30().absolute() != null) {
                body.getChildren().add(note(I18n.t("recent_changes_card.followers30", (o.followers30().absolute() > 0 ? "+" : "") + o.followers30().absolute(), o.followers30().first(), o.followers30().last())));
            }
            body.getChildren().addAll(flow, note(I18n.t("recent_changes_card.last30", Formatters.dateTime(o.lastComplete(), ZoneId.systemDefault()))));
        }
        body.getChildren().add(footer);
        getChildren().add(new SectionCard(I18n.t("recent_changes_card.alteracoes_recentes_de_conexoes"), body));
    }

    private static MetricCard card(String title, int value, String accent) {
        MetricCard c = new MetricCard(title, accent);
        c.set(String.valueOf(value), true, I18n.t("recent_changes_card.detectadas_entre_coletas"));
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
