package com.frankstiwrx.gitradar.repository;

import java.util.List;

/** Itens lidos com sucesso + descrição dos arquivos ignorados por estarem inválidos (que não são alterados). */
public record LoadResult<T>(List<T> items, List<String> corrupt) {
    public boolean hasCorruption() {
        return !corrupt.isEmpty();
    }
}
