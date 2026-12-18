package com.frankstiwrx.gitradar.export;

import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer;
import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.LanguageAnalytics;
import com.frankstiwrx.gitradar.analytics.ProfileComparator;
import com.frankstiwrx.gitradar.analytics.RepoAnalytics;
import com.frankstiwrx.gitradar.model.*;

import java.text.Normalizer;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;


/**
 * Construtores de relatórios a partir de dados já coletados. Contêm apenas dados públicos e estatísticas locais.
 * Títulos, notas e cabeçalhos seguem o idioma da interface; as chaves técnicas do JSON permanecem estáveis.
 */
public final class Reports {

    private Reports() {
    }

    private static String n(Number v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static String t(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static String scope() {
        return I18n.t("reports.scope");
    }

    private static String partial(boolean complete) {
        return I18n.t(complete ? "reports.complete" : "reports.partial");
    }

    /** Identificador de tradução de um nome técnico de campo. */
    static String norm(String key) {
        String a = Normalizer.normalize(key, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(java.util.Locale.ROOT);
        return a.replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    /** Rótulo de apresentação de um campo técnico. */
    private static String f(String key) {
        return I18n.t("reports.f." + norm(key));
    }

    private static Report.Section table(String title, List<String> keys, List<List<String>> rows) {
        return Report.table(title, keys, keys.stream().map(Reports::f).toList(), rows);
    }

    private static List<String> row(String fieldKey, String value) {
        return List.of(f(fieldKey), value);
    }

    public static Report profile(GitHubUser u) {
        return Report.of(I18n.t("reports.title.profile", u.login()), List.of(scope(), I18n.t("reports.profile_note")),
                table(I18n.t("reports.section.profile"), List.of("campo", "valor"), List.of(
                        row("id", n(u.id())), row("username", u.login()), row("nome", t(u.name())),
                        row("tipo", t(u.type())), row("empresa", t(u.company())), row("local", t(u.location())),
                        row("site", t(u.blog())), row("biografia", t(u.bio())), row("url", t(u.htmlUrl())),
                        row("conta criada em", t(u.createdAt())), row("seguidores", n(u.followers())),
                        row("seguindo", n(u.following())), row("repositórios públicos", n(u.publicRepos())))));
    }

    public static Report repositories(String login, List<RepoInfo> repos, boolean complete) {
        List<List<String>> rows = repos.stream().map(r -> List.of(r.name(), t(r.language()), n(r.stars()), n(r.forks()),
                r.fork() ? "fork" : "original", I18n.t(r.archived() ? "reports.yes" : "reports.no"), t(r.pushedAt()), t(r.htmlUrl()))).toList();
        return Report.of(I18n.t("reports.title.repositories", login), List.of(scope(), partial(complete)),
                table(I18n.t("reports.section.repositories"), List.of("nome", "linguagem principal", "estrelas", "forks", "tipo", "arquivado", "último push", "url"), rows));
    }

    public static Report languages(String login, List<RepoInfo> repos, boolean complete) {
        var d = LanguageAnalytics.primary(RepoAnalytics.scope(repos, false, true));
        List<List<String>> rows = new ArrayList<>();
        d.counts().forEach((k, v) -> rows.add(List.of(k, String.valueOf(v))));
        if (d.withoutLanguage() > 0) rows.add(List.of(I18n.t("reports.no_primary_language"), String.valueOf(d.withoutLanguage())));
        return Report.of(I18n.t("reports.title.languages", login), List.of(scope(), partial(complete), I18n.t("reports.languages_note")),
                table(I18n.t("reports.section.languages"), List.of("linguagem", "repositórios"), rows));
    }

    public static Report languageBytes(String login, Map<String, Long> bytes, boolean complete) {
        long total = bytes.values().stream().mapToLong(Long::longValue).sum();
        List<List<String>> rows = bytes.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> List.of(e.getKey(), String.valueOf(e.getValue()), total == 0 ? "" : String.format(java.util.Locale.ROOT, "%.1f", e.getValue() * 100.0 / total))).toList();
        return Report.of(I18n.t("reports.title.bytes", login), List.of(scope(), partial(complete), I18n.t("reports.bytes_note")),
                table(I18n.t("reports.section.bytes"), List.of("linguagem", "bytes", "percentual dos bytes"), rows));
    }

    public static Report accounts(String login, String category, List<AccountRef> accounts, boolean complete) {
        List<List<String>> rows = accounts.stream().map(a -> List.of(n(a.id()), a.login(),
                a.htmlUrl() == null ? "https://github.com/" + a.login() : a.htmlUrl(), t(a.type()))).toList();
        return Report.of(I18n.t("reports.title.accounts", category, login), List.of(scope(), partial(complete)),
                table(category, List.of("id", "username", "url", "tipo"), rows));
    }

    public static Report events(String login, List<ConnectionEvent> events) {
        List<List<String>> rows = events.stream().map(e -> List.of(e.id(), t(e.detectedAt()), t(e.previousObservedAt()),
                e.type().label(), n(e.accountId()), e.login(), t(e.detail()))).toList();
        return Report.of(I18n.t("reports.title.events", login), List.of(scope(), I18n.t("reports.events_note")),
                table(I18n.t("reports.section.events"), List.of("id_evento", "detectado_em", "observacao_anterior_em", "classificacao", "id_conta", "username", "detalhe"), rows));
    }

    public static Report growth(String login, String period, List<GrowthAnalyzer.Growth> growth) {
        List<List<String>> rows = growth.stream().map(g -> List.of(g.metric().label(), n(g.first()), n(g.last()), n(g.absolute()),
                g.percent() == null ? "" : String.format(java.util.Locale.ROOT, "%.2f", g.percent()), String.valueOf(g.points()))).toList();
        return Report.of(I18n.t("reports.title.growth", login, period), List.of(scope(), I18n.t("reports.growth_note")),
                table(I18n.t("reports.section.growth"), List.of("metrica", "inicial", "final", "variacao_absoluta", "variacao_percentual", "coletas"), rows));
    }

    public static Report snapshots(String login, List<Snapshot> snaps) {
        List<List<String>> rows = snaps.stream().map(s -> List.of(s.id(), t(s.startedAt()), t(s.completedAt()), n(s.followersCount()),
                n(s.followingCount()), n(s.publicRepos()), s.followersStatus().name(), s.followingStatus().name(),
                s.repositoriesStatus().name(), s.languagesStatus().name(), n(s.starsTotal()), n(s.forksTotal()))).toList();
        return Report.of(I18n.t("reports.title.snapshots", login), List.of(scope(), I18n.t("reports.snapshots_note")),
                table(I18n.t("reports.section.snapshots"), List.of("id", "inicio_coleta", "fim_coleta", "seguidores", "seguindo", "repos", "lista_seguidores",
                        "lista_seguindo", "repositorios", "linguagens", "estrelas", "forks"), rows));
    }

    public static Report comparison(ProfileComparator.Result r) {
        List<String> keys = new ArrayList<>();
        keys.add("metrica");
        keys.addAll(r.logins());
        List<String> header = new ArrayList<>();
        header.add(f("metrica"));
        header.addAll(r.logins());
        List<List<String>> rows = new ArrayList<>();
        r.rows().forEach(row -> {
            List<String> c = new ArrayList<>();
            c.add(row.label());
            row.cells().forEach(x -> c.add(x.text()));
            rows.add(c);
        });
        List<List<String>> common = new ArrayList<>();
        r.common().forEach(c -> common.add(List.of(I18n.t("reports.pair", c.a(), c.b()),
                c.followers() == null ? I18n.t("common.indisponivel") : String.valueOf(c.followers()),
                c.following() == null ? I18n.t("common.indisponivel") : String.valueOf(c.following()))));
        List<String> notes = new ArrayList<>(r.notes());
        notes.add(0, scope());
        return new Report(I18n.t("reports.title.comparison"), notes, List.of(Report.table(I18n.t("reports.section.comparison"), keys, header, rows),
                table(I18n.t("common.conexoes_em_comum"), List.of("perfis", "seguidores em comum", "seguindo em comum"), common)));
    }

    /** Resumo curto, adequado para copiar para a área de transferência. */
    public static Report summary(GitHubUser u, List<RepoInfo> repos, boolean reposComplete, int events30d, Instant lastSync) {
        List<List<String>> rows = new ArrayList<>();
        rows.add(row("seguidores", n(u.followers())));
        rows.add(row("seguindo", n(u.following())));
        rows.add(row("repositórios públicos", n(u.publicRepos())));
        if (repos != null) {
            var s = RepoAnalytics.stats(repos, false, true);
            rows.add(row("estrelas (repositórios originais coletados)", String.valueOf(s.starsOriginals())));
            rows.add(row("forks recebidos (repositórios originais coletados)", String.valueOf(s.forksReceivedOriginals())));
        }
        rows.add(row("alterações de conexões nos últimos 30 dias", String.valueOf(events30d)));
        rows.add(row("última coleta completa", lastSync == null ? I18n.t("reports.none") : lastSync.toString()));
        return Report.of(I18n.t("reports.title.summary", u.login()), List.of(scope(), repos == null ? I18n.t("reports.repos_not_collected") : partial(reposComplete)),
                table(I18n.t("reports.section.summary"), List.of("indicador", "valor"), rows));
    }
}
