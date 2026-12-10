package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.PublicEvent;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Análise dos eventos públicos. Não representa todas as contribuições: a API pública retorna apenas
 * uma janela recente e limitada de eventos.
 */
public final class ActivityAnalytics {

    private ActivityAnalytics() {
    }

    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("PushEvent", "Push de commits"), Map.entry("CreateEvent", "Criação de branch/tag/repositório"),
            Map.entry("DeleteEvent", "Remoção de branch/tag"), Map.entry("WatchEvent", "Repositório marcado com estrela"),
            Map.entry("ForkEvent", "Fork de repositório"), Map.entry("IssuesEvent", "Issue"),
            Map.entry("IssueCommentEvent", "Comentário em issue"), Map.entry("PullRequestEvent", "Pull request"),
            Map.entry("PullRequestReviewEvent", "Revisão de pull request"),
            Map.entry("PullRequestReviewCommentEvent", "Comentário em revisão"), Map.entry("ReleaseEvent", "Release"),
            Map.entry("PublicEvent", "Repositório tornado público"), Map.entry("MemberEvent", "Colaborador"),
            Map.entry("CommitCommentEvent", "Comentário em commit"), Map.entry("GollumEvent", "Wiki"));

    public static String label(String type) {
        if (type == null || type.isBlank()) return "Tipo desconhecido";
        return LABELS.getOrDefault(type, type);
    }

    public record Filter(String type, String repoQuery, Instant from, Instant to) {
        public static final Filter NONE = new Filter(null, null, null, null);
    }

    public static List<PublicEvent> filter(List<PublicEvent> events, Filter f) {
        String q = f.repoQuery() == null ? "" : f.repoQuery().trim().toLowerCase(Locale.ROOT);
        return events.stream()
                .filter(e -> f.type() == null || f.type().equals(e.type()))
                .filter(e -> q.isEmpty() || e.repoName() != null && e.repoName().toLowerCase(Locale.ROOT).contains(q))
                .filter(e -> f.from() == null || e.createdAt() != null && !e.createdAt().isBefore(f.from()))
                .filter(e -> f.to() == null || e.createdAt() != null && !e.createdAt().isAfter(f.to()))
                .sorted(Comparator.comparing(PublicEvent::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    /** Contagem por tipo, do mais frequente ao menos frequente (empate: ordem alfabética do tipo). */
    public static List<Map.Entry<String, Long>> countByType(List<PublicEvent> events) {
        return events.stream().collect(Collectors.groupingBy(e -> e.type() == null ? "" : e.type(), Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .toList();
    }

    public static List<Map.Entry<String, Long>> countByRepo(List<PublicEvent> events) {
        return events.stream().filter(e -> e.repoName() != null)
                .collect(Collectors.groupingBy(PublicEvent::repoName, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .toList();
    }

    /** Nome "dono/repo" válido para montar link; nulo caso contrário. */
    public static String repoUrl(String repoName) {
        if (repoName == null || !repoName.matches("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}")) return null;
        return "https://github.com/" + repoName;
    }
}
