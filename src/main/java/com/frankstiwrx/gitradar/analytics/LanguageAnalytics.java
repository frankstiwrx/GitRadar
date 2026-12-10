package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.LanguageBreakdown;
import com.frankstiwrx.gitradar.model.RepoInfo;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Distribuições de linguagens. Três conceitos distintos:
 * (1) repositórios por linguagem PRINCIPAL; (2) bytes por linguagem segundo a API (não são linhas de código);
 * (3) percentual de bytes. Nenhum deles mede competência técnica.
 */
public final class LanguageAnalytics {

    private LanguageAnalytics() {
    }

    /** @param withoutLanguage repositórios sem linguagem principal detectada */
    public record PrimaryDistribution(Map<String, Integer> counts, int withoutLanguage, int total) {
    }

    /**
     * @param bytes           bytes por linguagem, em ordem decrescente
     * @param reposRequested  repositórios do escopo que deveriam ser analisados
     * @param reposAnalyzed   repositórios do escopo com dados de linguagens
     */
    public record BytesDistribution(Map<String, Long> bytes, long totalBytes, int reposRequested, int reposAnalyzed) {
        public boolean complete() {
            return reposAnalyzed >= reposRequested;
        }
    }

    public static PrimaryDistribution primary(List<RepoInfo> repos) {
        Map<String, Integer> counts = new HashMap<>();
        int none = 0;
        for (RepoInfo r : repos) {
            if (r.language() == null || r.language().isBlank()) {
                none++;
            } else {
                counts.merge(r.language(), 1, Integer::sum);
            }
        }
        Map<String, Integer> sorted = counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
        return new PrimaryDistribution(Collections.unmodifiableMap(sorted), none, repos.size());
    }

    /** Soma os bytes dos repositórios do escopo que possuem análise; os demais contam como não analisados. */
    public static BytesDistribution bytes(List<RepoInfo> scoped, Map<Long, LanguageBreakdown> perRepo) {
        Map<String, Long> sum = new HashMap<>();
        int analyzed = 0;
        for (RepoInfo r : scoped) {
            LanguageBreakdown lb = perRepo.get(r.id());
            if (lb == null) {
                continue;
            }
            analyzed++;
            lb.bytesByLanguage().forEach((l, b) -> sum.merge(l, b == null ? 0L : b, Long::sum));
        }
        Map<String, Long> sorted = sum.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));
        long total = sorted.values().stream().mapToLong(Long::longValue).sum();
        return new BytesDistribution(Collections.unmodifiableMap(sorted), total, scoped.size(), analyzed);
    }

    /** Percentual (0–100); vazio quando o total é zero (evita divisão por zero). */
    public static OptionalDouble percent(long part, long total) {
        return total <= 0 ? OptionalDouble.empty() : OptionalDouble.of(part * 100.0 / total);
    }

    /** Repositórios cujo detalhamento de bytes inclui a linguagem (para o filtro por linguagem). */
    public static List<RepoInfo> reposUsing(String language, List<RepoInfo> scoped, Map<Long, LanguageBreakdown> perRepo) {
        return scoped.stream().filter(r -> {
            LanguageBreakdown lb = perRepo.get(r.id());
            return lb != null ? lb.bytesByLanguage().containsKey(language) : language.equals(r.language());
        }).toList();
    }
}
