package com.frankstiwrx.gitradar.api;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.exception.IncompleteResultException;

import java.util.List;

/**
 * Resultado de uma consulta paginada. Uma lista vazia com {@code complete == true} significa
 * "nenhum item"; {@code complete == false} significa que a coleta foi interrompida e os itens são parciais.
 *
 * @param duplicatesDropped itens repetidos entre páginas (descartados pelo identificador estável)
 * @param incompleteReason  motivo da interrupção; nulo quando completo
 * @param failure           causa da interrupção; nulo quando completo
 */
public record PagedResult<T>(List<T> items, boolean complete, int pagesFetched, int duplicatesDropped,
                             String incompleteReason, Throwable failure) {

    public PagedResult {
        items = List.copyOf(items);
    }

    /** Retorna os itens somente se a coleta foi completa; caso contrário lança exceção. */
    public List<T> requireComplete() {
        if (!complete) {
            throw new IncompleteResultException(I18n.t("paged_result.incomplete", incompleteReason), failure);
        }
        return items;
    }
}
