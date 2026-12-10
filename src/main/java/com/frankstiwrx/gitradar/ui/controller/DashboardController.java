package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileSearch;
import com.frankstiwrx.gitradar.service.ProfileState;
import com.frankstiwrx.gitradar.ui.view.DashboardView;
import com.frankstiwrx.gitradar.util.SafeUrl;
import javafx.application.HostServices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Liga a tela do dashboard às consultas. Todas as respostas chegam já na thread da interface. */
public final class DashboardController {

    private static final Logger LOG = LoggerFactory.getLogger(DashboardController.class);

    private final ProfileSearch search;
    private final HostServices hostServices;
    private final DashboardView view;
    private final ProfileContext context;
    private String lastQuery;
    private GitHubUser shown;

    public DashboardController(ProfileSearch search, HostServices hostServices, String prefill, ProfileContext context) {
        this.context = context;
        this.search = search;
        this.hostServices = hostServices;
        this.view = new DashboardView(new DashboardView.Actions(this::search, this::refresh, this::openProfile), prefill);
    }

    public DashboardView view() {
        return view;
    }

    private void search(String username) {
        lastQuery = username == null ? "" : username.trim();
        search.search(lastQuery, this::onState);
    }

    private void refresh() {
        if (lastQuery != null && !lastQuery.isEmpty()) {
            search.search(lastQuery, this::onState);
        }
    }

    private void onState(ProfileState state) {
        shown = state instanceof ProfileState.Loaded l ? l.user() : null;
        if (shown != null) {
            context.set(shown);
        }
        view.render(state);
    }

    private void openProfile() {
        if (shown == null) {
            return;
        }
        SafeUrl.profile(shown.htmlUrl(), shown.login()).ifPresentOrElse(
                uri -> hostServices.showDocument(uri.toString()),
                () -> LOG.warn("URL de perfil recusada pela validação"));
    }

    public void shutdown() {
        search.cancel();
    }
}
