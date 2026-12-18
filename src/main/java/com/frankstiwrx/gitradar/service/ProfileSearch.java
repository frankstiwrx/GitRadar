package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.exception.*;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.service.ProfileState.FailureKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Executa consultas de perfil fora da thread da interface e garante que apenas a pesquisa mais
 * recente entregue resultado: uma nova pesquisa cancela a anterior e invalida respostas atrasadas.
 */
public final class ProfileSearch {

    private static final Logger LOG = LoggerFactory.getLogger(ProfileSearch.class);

    private final GitHubService github;
    private final Executor worker;
    private final Executor callbacks;
    private final Clock clock;
    private final AtomicLong generation = new AtomicLong();
    private CancellationToken current;

    /**
     * @param worker    executor das operações de rede
     * @param callbacks executor onde os ouvintes são chamados (ex.: {@code Platform::runLater})
     */
    public ProfileSearch(GitHubService github, Executor worker, Executor callbacks, Clock clock) {
        this.github = github;
        this.worker = worker;
        this.callbacks = callbacks;
        this.clock = clock;
    }

    public synchronized void search(String rawUsername, Consumer<ProfileState> listener) {
        String username = rawUsername == null ? "" : rawUsername.trim();
        long gen = generation.incrementAndGet();
        if (current != null) {
            current.cancel();
        }
        CancellationToken token = CancellationToken.create();
        current = token;

        if (username.isEmpty()) {
            deliver(gen, listener, new ProfileState.Failed("", FailureKind.INVALID_INPUT, I18n.t("profile_search.digite_um_username_do_github")));
            return;
        }
        deliver(gen, listener, new ProfileState.Loading(username));
        worker.execute(() -> {
            try {
                GitHubUser user = github.getUser(username, token);
                deliver(gen, listener, new ProfileState.Loaded(user, clock.instant()));
            } catch (OperationCancelledException e) {
                LOG.debug("Consulta de {} cancelada (substituída)", username);
            } catch (IllegalArgumentException e) {
                deliver(gen, listener, new ProfileState.Failed(username, FailureKind.INVALID_INPUT, e.getMessage()));
            } catch (GitRadarException e) {
                LOG.warn("Falha ao consultar {}: {}", username, e.getMessage());
                deliver(gen, listener, new ProfileState.Failed(username, kindOf(e), e.getMessage()));
            } catch (RuntimeException e) {
                LOG.error("Erro inesperado ao consultar {}", username, e);
                deliver(gen, listener, new ProfileState.Failed(username, FailureKind.OTHER,
                        I18n.t("profile_search.erro_inesperado_ao_consultar_o")));
            }
        });
    }

    /** Cancela a consulta em andamento e descarta qualquer resposta pendente. */
    public synchronized void cancel() {
        generation.incrementAndGet();
        if (current != null) {
            current.cancel();
        }
    }

    private void deliver(long gen, Consumer<ProfileState> listener, ProfileState state) {
        callbacks.execute(() -> {
            if (generation.get() == gen) {
                listener.accept(state);
            }
        });
    }

    static FailureKind kindOf(GitRadarException e) {
        if (e instanceof NotFoundException) return FailureKind.NOT_FOUND;
        if (e instanceof RateLimitException) return FailureKind.RATE_LIMIT;
        if (e instanceof AuthenticationException) return FailureKind.AUTHENTICATION;
        if (e instanceof NetworkException) return FailureKind.NETWORK;
        if (e instanceof InvalidResponseException) return FailureKind.INVALID_RESPONSE;
        return FailureKind.OTHER;
    }
}
