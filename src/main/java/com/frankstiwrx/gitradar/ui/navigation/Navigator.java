package com.frankstiwrx.gitradar.ui.navigation;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Troca a tela exibida na área de conteúdo. Telas são criadas sob demanda e mantidas em memória. */
public final class Navigator {

    private final StackPane host = new StackPane();
    private final Map<String, Supplier<Node>> factories = new LinkedHashMap<>();
    private final Map<String, Node> created = new LinkedHashMap<>();
    private final Map<String, Runnable> onShow = new LinkedHashMap<>();
    private Consumer<Route> onChange = r -> { };

    public StackPane host() {
        return host;
    }

    public void register(Route route, Supplier<Node> factory) {
        factories.put(route.id(), factory);
    }

    /** Registra uma tela e uma ação executada toda vez que ela é exibida. */
    public void register(Route route, Supplier<Node> factory, Runnable shown) {
        register(route, factory);
        onShow.put(route.id(), shown);
    }

    public void onChange(Consumer<Route> listener) {
        this.onChange = listener;
    }

    public void navigate(Route route) {
        Supplier<Node> f = factories.get(route.id());
        if (f == null) {
            return;   // rota sem tela implementada: ignorada
        }
        Node view = created.computeIfAbsent(route.id(), k -> f.get());
        host.getChildren().setAll(view);
        onChange.accept(route);
        Runnable r = onShow.get(route.id());
        if (r != null) {
            r.run();
        }
    }
}
