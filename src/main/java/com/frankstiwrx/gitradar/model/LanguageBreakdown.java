package com.frankstiwrx.gitradar.model;

import java.util.Map;

/** Bytes de código por linguagem, conforme a API. Bytes NÃO são linhas de código. */
public record LanguageBreakdown(Map<String, Long> bytesByLanguage) {

    public LanguageBreakdown {
        bytesByLanguage = Map.copyOf(bytesByLanguage);
    }

    public long totalBytes() {
        return bytesByLanguage.values().stream().mapToLong(Long::longValue).sum();
    }
}
