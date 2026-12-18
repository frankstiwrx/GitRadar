package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.i18n.I18n;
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

    private static final Map<String, String> LABELS /* tipo da API -> chave de tradução */ = Map.ofEntries(
            Map.entry("PushEvent", "activity_analytics.push_de_commits"), Map.entry("CreateEvent", "activity_analytics.criacao_de_branch_tag_repositorio"),
            Map.entry("DeleteEvent", "activity_analytics.remocao_de_branch_tag"), Map.entry("WatchEvent", "activity_analytics.repositorio_marcado_com_estrela"),
            Map.entry("ForkEvent", "activity_analytics.fork_de_repositorio"), Map.entry("IssuesEvent", "activity_analytics.issue"),
            Map.entry("IssueCommentEvent", "activity_analytics.comentario_em_issue"), Map.entry("PullRequestEvent", "activity_analytics.pull_request"),
            Map.entry("PullRequestReviewEvent", "activity_analytics.revisao_de_pull_request"),
            Map.entry("PullRequestReviewCommentEvent", "activity_analytics.comentario_em_revisao"), Map.entry("ReleaseEvent", "activity_analytics.release"),
            Map.entry("PublicEvent", "activity_analytics.repositorio_tornado_publico"), Map.entry("MemberEvent", "activity_analytics.colaborador"),
            Map.entry("CommitCommentEvent", "activity_analytics.comentario_em_commit"), Map.entry("GollumEvent", "activity_analytics.wiki"));

    public static String label(String type) {
        if (type == null || type.isBlank()) return I18n.t("activity_analytics.tipo_desconhecido");
        String key = LABELS.get(type);
        return key == null ? type : I18n.t(key);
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
