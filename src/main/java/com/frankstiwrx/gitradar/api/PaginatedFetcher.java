package com.frankstiwrx.gitradar.api;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.frankstiwrx.gitradar.exception.GitHubApiException;
import com.frankstiwrx.gitradar.exception.InvalidResponseException;
import com.frankstiwrx.gitradar.exception.OperationCancelledException;
import com.frankstiwrx.gitradar.util.Json;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Percorre todas as páginas de uma consulta seguindo o cabeçalho Link (rel="next").
 *
 * <p>Falha na primeira página lança exceção. Falha em página posterior devolve um
 * {@link PagedResult} marcado como incompleto - nunca como se fosse completo.
 * Cancelamento sempre lança {@link OperationCancelledException}.
 */
public final class PaginatedFetcher {

    /** Teto de páginas para evitar laços infinitos (500 × 100 itens). */
    public static final int DEFAULT_MAX_PAGES = 500;

    private final GitHubHttpClient client;

    public PaginatedFetcher(GitHubHttpClient client) {
        this.client = client;
    }

    public <D, T> PagedResult<T> fetchAll(URI first, TypeReference<List<D>> type, Function<D, T> mapper,
                                          Function<T, Object> key, int maxPages, CancellationToken cancel) {
        List<T> items = new ArrayList<>();
        Set<Object> seenKeys = new HashSet<>();
        Set<URI> visited = new HashSet<>();
        int duplicates = 0;
        int pages = 0;
        URI next = first;
        while (next != null) {
            if (!visited.add(next)) {
                return partial(items, pages, duplicates, I18n.t("paginated_fetcher.a_paginacao_repetiu_uma_pagina"), null);
            }
            if (pages >= maxPages) {
                return partial(items, pages, duplicates, I18n.t("paginated_fetcher.page_limit", maxPages), null);
            }
            try {
                HttpResult res = client.get(next, cancel);
                List<D> dtos = parse(res.body(), type);
                for (D dto : dtos) {
                    T item = mapper.apply(dto);
                    if (seenKeys.add(key.apply(item))) {
                        items.add(item);
                    } else {
                        duplicates++;
                    }
                }
                pages++;
                next = LinkHeader.next(res.header("link")).orElse(null);
            } catch (OperationCancelledException e) {
                throw e;
            } catch (GitHubApiException e) {
                if (pages == 0) {
                    throw e;
                }
                return partial(items, pages, duplicates,
                        I18n.t("paginated_fetcher.page_failed", pages + 1, e.getMessage()), e);
            }
        }
        return new PagedResult<>(items, true, pages, duplicates, null, null);
    }

    private static <D> List<D> parse(String body, TypeReference<List<D>> type) {
        try {
            List<D> list = Json.mapper().readValue(body, type);
            if (list == null) {
                throw new InvalidResponseException(I18n.t("paginated_fetcher.resposta_vazia_onde_se_esperava"));
            }
            return list;
        } catch (JsonProcessingException e) {
            throw new InvalidResponseException(I18n.t("paginated_fetcher.resposta_da_api_nao_e"), e);
        }
    }

    private static <T> PagedResult<T> partial(List<T> items, int pages, int dups, String reason, Throwable cause) {
        return new PagedResult<>(items, false, pages, dups, reason, cause);
    }
}
