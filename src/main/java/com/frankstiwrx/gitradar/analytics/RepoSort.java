package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.RepoInfo;

import java.time.Instant;
import java.util.Comparator;
import java.util.function.Function;

/** Critérios de ordenação de repositórios. Valores ausentes ficam sempre no final. */
public enum RepoSort {
    STARS("Estrelas"), FORKS("Forks"), NAME("Nome"), CREATED("Criação"), UPDATED("Atualização"), PUSHED("Último push");

    private final String label;

    RepoSort(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public Comparator<RepoInfo> comparator(boolean descending) {
        return switch (this) {
            case STARS -> nullsLast(RepoInfo::stars, descending);
            case FORKS -> nullsLast(RepoInfo::forks, descending);
            case CREATED -> nullsLast(RepoInfo::createdAt, descending);
            case UPDATED -> nullsLast(RepoInfo::updatedAt, descending);
            case PUSHED -> nullsLast(RepoInfo::pushedAt, descending);
            case NAME -> {
                Comparator<RepoInfo> c = Comparator.comparing(r -> r.name().toLowerCase(java.util.Locale.ROOT));
                yield descending ? c.reversed() : c;
            }
        };
    }

    private static <V extends Comparable<V>> Comparator<RepoInfo> nullsLast(Function<RepoInfo, V> key, boolean desc) {
        Comparator<V> base = desc ? Comparator.<V>naturalOrder().reversed() : Comparator.<V>naturalOrder();
        return Comparator.comparing(key, Comparator.nullsLast(base))
                .thenComparing(r -> r.name().toLowerCase(java.util.Locale.ROOT));
    }
}
