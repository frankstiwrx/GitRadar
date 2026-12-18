package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.Snapshot;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

/**
 * Evolução de métricas a partir dos snapshots já armazenados. Nunca inventa dados anteriores à primeira coleta;
 * métrica ausente num snapshot não gera ponto (nem zero). Percentual é nulo quando o valor inicial é zero.
 */
public final class GrowthAnalyzer {

    private GrowthAnalyzer() {
    }

    public enum Metric {
        FOLLOWERS("common.seguidores", s -> s.followersCount() == null ? null : s.followersCount().longValue()),
        FOLLOWING("common.seguindo", s -> s.followingCount() == null ? null : s.followingCount().longValue()),
        REPOS("common.repositorios_publicos", s -> s.publicRepos() == null ? null : s.publicRepos().longValue()),
        STARS("growth_analyzer.estrelas_repositorios_coletados", Snapshot::starsTotal),
        FORKS("growth_analyzer.forks_repositorios_coletados", Snapshot::forksTotal);

        private final String label;
        private final Function<Snapshot, Long> fn;

        Metric(String label, Function<Snapshot, Long> fn) {
            this.label = label;
            this.fn = fn;
        }

        public String label() { return I18n.t(label); }

        public Function<Snapshot, Long> fn() { return fn; }
    }

    public record Period(String label, Instant from, Instant to) {
        public static Period lastDays(String label, int days, Instant now) {
            return new Period(label, now.minus(Duration.ofDays(days)), now);
        }

        public static Period all(Instant now) {
            return new Period(I18n.t("common.todo_o_historico"), null, now);
        }

        public static Period custom(Instant from, Instant to) {
            if (from != null && to != null && to.isBefore(from)) {
                throw new IllegalArgumentException(I18n.t("growth_analyzer.o_fim_do_periodo_e"));
            }
            return new Period(I18n.t("common.periodo_personalizado"), from, to);
        }

        /** Período imediatamente anterior, com a mesma duração; nulo para períodos abertos. */
        public Period previous() {
            if (from == null || to == null) return null;
            Duration d = Duration.between(from, to);
            return new Period(I18n.t("growth_analyzer.periodo_anterior"), from.minus(d), from);
        }

        public boolean contains(Instant t) {
            return (from == null || !t.isBefore(from)) && (to == null || !t.isAfter(to));
        }
    }

    public static List<Period> presets(Instant now) {
        return List.of(Period.lastDays(I18n.t("common.ultimos_7_dias"), 7, now), Period.lastDays(I18n.t("common.ultimos_30_dias"), 30, now),
                Period.lastDays(I18n.t("common.ultimos_90_dias"), 90, now), Period.lastDays(I18n.t("common.ultimos_180_dias"), 180, now),
                Period.lastDays(I18n.t("common.ultimo_ano"), 365, now), Period.all(now));
    }

    /** @param points quantidade de coletas com a métrica disponível; valores nulos quando não há 2 pontos */
    public record Growth(Metric metric, Long first, Long last, Long absolute, Double percent, int points) {
    }

    public static List<Snapshot> inPeriod(List<Snapshot> chronological, Period p) {
        return chronological.stream().filter(s -> p.contains(s.completedAt())).toList();
    }

    public static Growth growth(List<Snapshot> chronological, Metric metric, Period p) {
        List<History.Point> pts = History.series(inPeriod(chronological, p), metric.fn());
        if (pts.isEmpty()) return new Growth(metric, null, null, null, null, 0);
        Long first = pts.get(0).value(), last = pts.get(pts.size() - 1).value();
        if (pts.size() < 2) return new Growth(metric, first, last, null, null, 1);
        SnapshotComparator.Delta d = SnapshotComparator.delta(metric.label(), first, last);
        return new Growth(metric, first, last, d.absolute(), d.percent(), pts.size());
    }

    public static List<Growth> growth(List<Snapshot> chronological, Period p) {
        return Arrays.stream(Metric.values()).map(m -> growth(chronological, m, p)).toList();
    }

    /** Comparação entre dois períodos: variação em cada um. */
    public record PeriodComparison(Metric metric, Growth current, Growth previous) {
        /** Diferença entre as variações absolutas; nula se qualquer uma é indisponível. */
        public Long difference() {
            return current.absolute() == null || previous.absolute() == null ? null : current.absolute() - previous.absolute();
        }
    }

    public static List<PeriodComparison> compare(List<Snapshot> chronological, Period current, Period previous) {
        return Arrays.stream(Metric.values())
                .map(m -> new PeriodComparison(m, growth(chronological, m, current), growth(chronological, m, previous))).toList();
    }

    /** Variação de bytes por linguagem entre a primeira e a última coleta com linguagens completas no período. */
    public record LanguageGrowth(String language, long before, long after) {
        public long absolute() { return after - before; }

        public Double percent() { return before == 0 ? null : absolute() * 100.0 / before; }
    }

    public static List<LanguageGrowth> languages(List<Snapshot> chronological, Period p) {
        List<Snapshot> withLang = inPeriod(chronological, p).stream().filter(s -> s.languagesStatus().usable()).toList();
        if (withLang.size() < 2) return List.of();
        Map<String, Long> a = withLang.get(0).languageBytes(), b = withLang.get(withLang.size() - 1).languageBytes();
        Set<String> names = new TreeSet<>(a.keySet());
        names.addAll(b.keySet());
        return names.stream().map(n -> new LanguageGrowth(n, a.getOrDefault(n, 0L), b.getOrDefault(n, 0L)))
                .sorted(Comparator.comparingLong((LanguageGrowth g) -> Math.abs(g.absolute())).reversed()).toList();
    }
}
