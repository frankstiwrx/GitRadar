package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileDataHub;
import com.frankstiwrx.gitradar.ui.view.RepositoriesView;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.scene.Node;

/** Carrega os repositórios do perfil atual (reutilizando o cache compartilhado) e alimenta a tela. */
public final class RepositoriesController extends ProfileScreenController {

    private final ProfileDataHub hub;
    private final RepositoriesView view;

    public RepositoriesController(ProfileContext context, ProfileDataHub hub, HostServices host) {
        super(context, host);
        this.hub = hub;
        this.view = new RepositoriesView(new RepositoriesView.Actions(this::refresh, r -> openRepo(r.htmlUrl())));
    }

    @Override
    public Node root() {
        return view;
    }

    @Override
    protected void showNoProfile() {
        view.showNoProfile();
    }

    private void refresh() {
        GitHubUser u = context.current();
        if (u != null) {
            load(u, true);
        }
    }

    @Override
    protected void load(GitHubUser user) {
        load(user, false);
    }

    private void load(GitHubUser user, boolean refresh) {
        view.showLoading(I18n.t("common.carregando_repositorios"), I18n.t("repositories_controller.querying_all", user.login()));
        hub.repositories(user.login(), refresh).whenComplete((ds, err) -> ifCurrent(user, () -> {
            if (err != null) {
                Throwable cause = err.getCause() != null ? err.getCause() : err;
                view.showFailure(I18n.t("common.nao_foi_possivel_carregar_os"), cause.getMessage());
            } else {
                view.showData(user.login(), ds.result().items(), ds.result().complete(), ds.result().incompleteReason());
            }
        }));
    }
}
