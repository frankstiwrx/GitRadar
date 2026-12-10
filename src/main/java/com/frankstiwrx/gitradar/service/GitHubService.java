package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.PagedResult;
import com.frankstiwrx.gitradar.api.RateLimitTracker;
import com.frankstiwrx.gitradar.model.*;

/**
 * Consultas somente leitura à API do GitHub. Falhas lançam exceções; listas paginadas
 * indicam explicitamente se estão completas (veja {@link PagedResult}).
 */
public interface GitHubService {

    GitHubUser getUser(String username, CancellationToken cancel);

    PagedResult<RepoInfo> listRepositories(String username, CancellationToken cancel);

    PagedResult<AccountRef> listFollowers(String username, CancellationToken cancel);

    PagedResult<AccountRef> listFollowing(String username, CancellationToken cancel);

    RepoInfo getRepository(String owner, String repo, CancellationToken cancel);

    LanguageBreakdown getLanguages(String owner, String repo, CancellationToken cancel);

    /** Eventos públicos recentes (a API retorna no máximo ~300 eventos dos últimos 30 dias). */
    PagedResult<PublicEvent> listPublicEvents(String username, CancellationToken cancel);

    /** Token somente da sessão (memória); nulo remove. A variável GITHUB_TOKEN continua sendo a opção persistente. */
    default void setSessionToken(String token) {
    }

    default boolean isAuthenticated() {
        return false;
    }

    /** Limpa o cache de respostas HTTP. */
    default void clearCache() {
    }

    /** Limites de requisição observados nas últimas respostas. */
    RateLimitTracker rateLimits();
}
