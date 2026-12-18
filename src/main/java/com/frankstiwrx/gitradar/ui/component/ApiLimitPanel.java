package com.frankstiwrx.gitradar.ui.component;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.api.RateLimit;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.VBox;

import java.time.ZoneId;

/** Indicador do limite de requisições da API e do modo de autenticação. */
public final class ApiLimitPanel extends VBox {

    private final Label value = new Label(I18n.t("api_limit_panel.nenhuma_consulta_ainda"));
    private final Label detail = new Label();
    private final ProgressBar bar = new ProgressBar(0);

    public ApiLimitPanel(boolean authenticated) {
        getStyleClass().add("api-panel");
        Label title = new Label(I18n.t("api_limit_panel.api_do_github"));
        title.getStyleClass().add("api-title");
        value.getStyleClass().add("api-value");
        detail.getStyleClass().add("api-detail");
        detail.setWrapText(true);
        bar.getStyleClass().add("api-bar");
        bar.setMaxWidth(Double.MAX_VALUE);
        Label auth = new Label(authenticated ? I18n.t("api_limit_panel.autenticado_token_por_variavel_de")
                : I18n.t("api_limit_panel.sem_token_limite_reduzido"));
        auth.getStyleClass().add("api-detail");
        auth.setWrapText(true);
        getChildren().addAll(title, value, bar, detail, auth);
    }

    /** Deve ser chamado na thread da interface. */
    public void update(RateLimit rl) {
        value.setText(I18n.t("api_limit_panel.remaining", Formatters.count(rl.remaining()), Formatters.count(rl.limit())));
        double fraction = rl.limit() <= 0 ? 0 : (double) rl.remaining() / rl.limit();
        bar.setProgress(fraction);
        bar.getStyleClass().removeAll("api-warn", "api-error");
        if (rl.remaining() <= 0) {
            bar.getStyleClass().add("api-error");
        } else if (fraction < 0.2) {
            bar.getStyleClass().add("api-warn");
        }
        detail.setText(I18n.t("api_limit_panel.resets", Formatters.time(rl.resetAt(), ZoneId.systemDefault())));
    }
}
