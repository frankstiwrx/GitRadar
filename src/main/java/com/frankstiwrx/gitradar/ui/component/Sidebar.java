package com.frankstiwrx.gitradar.ui.component;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.app.AppInfo;
import com.frankstiwrx.gitradar.ui.navigation.Route;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Menu lateral: marca, itens de navegação, módulos futuros (desabilitados) e limite da API. */
public final class Sidebar extends VBox {

    private final Map<String, Button> buttons = new HashMap<>();

    public Sidebar(List<Route> routes, Consumer<Route> onSelect, ApiLimitPanel apiPanel) {
        getStyleClass().add("sidebar");

        VBox names = new VBox(0);
        Label name = new Label("GitRadar");
        name.getStyleClass().add("brand-name");
        Label version = new Label("v" + AppInfo.version());
        version.getStyleClass().add("brand-version");
        names.getChildren().addAll(name, version);
        HBox brand = new HBox(10, new RadarLogo(36), names);
        brand.getStyleClass().add("sidebar-brand");
        getChildren().add(brand);

        VBox nav = new VBox(0);
        boolean futureHeader = false;
        for (Route route : routes) {
            if (!route.implemented() && !futureHeader) {
                Label section = new Label(I18n.t("sidebar.em_breve"));
                section.getStyleClass().addAll("text-section", "sidebar-section");
                nav.getChildren().add(section);
                futureHeader = true;
            }
            Button b = new Button(route.label());
            b.getStyleClass().add("nav-item");
            b.setMaxWidth(Double.MAX_VALUE);
            if (route.implemented()) {
                b.setOnAction(e -> onSelect.accept(route));
            } else {
                b.setDisable(true);
                b.setTooltip(new Tooltip(I18n.t("sidebar.disponivel_em_uma_versao_futura")));
            }
            buttons.put(route.id(), b);
            nav.getChildren().add(b);
        }

        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(nav);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
        scroll.setFocusTraversable(false);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().addAll(scroll, apiPanel);
        setPadding(new Insets(18, 12, 14, 12));
    }

    public void select(Route route) {
        buttons.forEach((id, b) -> {
            b.getStyleClass().remove("selected");
            if (id.equals(route.id())) {
                b.getStyleClass().add("selected");
            }
        });
    }
}
