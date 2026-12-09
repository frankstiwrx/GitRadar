package com.frankstiwrx.gitradar.ui.navigation;

/** Destino de navegação. Rotas não implementadas ficam desabilitadas no menu (sem página falsa). */
public record Route(String id, String label, boolean implemented) {
}
