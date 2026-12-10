package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.util.SafeUrl;
import javafx.application.HostServices;
import javafx.application.Platform;
import javafx.scene.Node;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Base das telas que dependem do perfil atual: recarrega ao trocar de perfil (apenas se visível),
 * descarta respostas de perfis que já não são o atual e centraliza a abertura segura de links.
 */
public abstract class ProfileScreenController {

    private static final Logger LOG = LoggerFactory.getLogger(ProfileScreenController.class);

    protected final ProfileContext context;
    private final HostServices hostServices;
    private long loadedForId = Long.MIN_VALUE;

    protected ProfileScreenController(ProfileContext context, HostServices hostServices) {
        this.context = context;
        this.hostServices = hostServices;
        context.addListener(u -> {
            loadedForId = Long.MIN_VALUE;
            if (isShowing()) {
                onShow();
            }
        });
    }

    public abstract Node root();

    /** Exibe o estado "sem perfil selecionado". */
    protected abstract void showNoProfile();

    /** Inicia (ou reaproveita, via cache) o carregamento para o perfil. */
    protected abstract void load(GitHubUser user);

    public final void onShow() {
        GitHubUser user = context.current();
        if (user == null) {
            showNoProfile();
        } else if (user.id() != loadedForId) {
            loadedForId = user.id();
            load(user);
        }
    }

    protected final boolean isShowing() {
        return root().getParent() != null;
    }

    protected final boolean isCurrent(GitHubUser user) {
        GitHubUser c = context.current();
        return c != null && c.id() == user.id();
    }

    /** Executa na thread da interface somente se o perfil ainda for o atual. */
    protected final void ifCurrent(GitHubUser user, Runnable action) {
        Platform.runLater(() -> {
            if (isCurrent(user)) {
                action.run();
            }
        });
    }

    protected final void forceReload() {
        loadedForId = Long.MIN_VALUE;
        onShow();
    }

    protected final void openUrl(String htmlUrl, String login) {
        SafeUrl.profile(htmlUrl, login).ifPresentOrElse(u -> hostServices.showDocument(u.toString()),
                () -> LOG.warn("URL recusada pela validação"));
    }

    protected final void openRepo(String htmlUrl) {
        SafeUrl.githubPage(htmlUrl).ifPresentOrElse(u -> hostServices.showDocument(u.toString()),
                () -> LOG.warn("URL de repositório recusada pela validação"));
    }
}
