package com.frankstiwrx.gitradar.export;

import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer;
import com.frankstiwrx.gitradar.analytics.LanguageAnalytics;
import com.frankstiwrx.gitradar.analytics.ProfileComparator;
import com.frankstiwrx.gitradar.analytics.RepoAnalytics;
import com.frankstiwrx.gitradar.model.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.frankstiwrx.gitradar.export.Report.table;

/** Construtores de relatórios a partir de dados já coletados. Contêm apenas dados públicos e estatísticas locais. */
public final class Reports {

    private static final String SCOPE = "Dados públicos obtidos da API do GitHub e do histórico local do GitRadar.";

    private Reports() {
    }

    private static String n(Number v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static String t(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static String partial(boolean complete) {
        return complete ? "Coleta completa." : "ATENÇÃO: coleta parcial; os dados podem estar incompletos.";
    }

    public static Report profile(GitHubUser u) {
        return Report.of("Perfil @" + u.login(), List.of(SCOPE, "Campos vazios = não informado pela API."),
                table("Perfil", List.of("campo", "valor"), List.of(
                        List.of("id", n(u.id())), List.of("username", u.login()), List.of("nome", t(u.name())),
                        List.of("tipo", t(u.type())), List.of("empresa", t(u.company())), List.of("local", t(u.location())),
                        List.of("site", t(u.blog())), List.of("biografia", t(u.bio())), List.of("url", t(u.htmlUrl())),
                        List.of("conta criada em", t(u.createdAt())), List.of("seguidores", n(u.followers())),
                        List.of("seguindo", n(u.following())), List.of("repositórios públicos", n(u.publicRepos())))));
    }

    public static Report repositories(String login, List<RepoInfo> repos, boolean complete) {
        List<List<String>> rows = repos.stream().map(r -> List.of(r.name(), t(r.language()), n(r.stars()), n(r.forks()),
                r.fork() ? "fork" : "original", r.archived() ? "sim" : "não", t(r.pushedAt()), t(r.htmlUrl()))).toList();
        return Report.of("Repositórios de @" + login, List.of(SCOPE, partial(complete)),
                table("Repositórios", List.of("nome", "linguagem principal", "estrelas", "forks", "tipo", "arquivado", "último push", "url"), rows));
    }

    public static Report languages(String login, List<RepoInfo> repos, boolean complete) {
        var d = LanguageAnalytics.primary(RepoAnalytics.scope(repos, false, true));
        List<List<String>> rows = new ArrayList<>();
        d.counts().forEach((k, v) -> rows.add(List.of(k, String.valueOf(v))));
        if (d.withoutLanguage() > 0) rows.add(List.of("(sem linguagem principal)", String.valueOf(d.withoutLanguage())));
        return Report.of("Linguagens principais de @" + login, List.of(SCOPE, partial(complete),
                        "Conta repositórios originais por linguagem PRINCIPAL; não representa bytes nem linhas de código."),
                table("Repositórios por linguagem principal", List.of("linguagem", "repositórios"), rows));
    }

    public static Report languageBytes(String login, Map<String, Long> bytes, boolean complete) {
        long total = bytes.values().stream().mapToLong(Long::longValue).sum();
        List<List<String>> rows = bytes.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> List.of(e.getKey(), String.valueOf(e.getValue()), total == 0 ? "" : String.format(java.util.Locale.ROOT, "%.1f", e.getValue() * 100.0 / total))).toList();
        return Report.of("Bytes por linguagem de @" + login, List.of(SCOPE, partial(complete), "Bytes segundo a API do GitHub; não são linhas de código."),
                table("Bytes por linguagem", List.of("linguagem", "bytes", "percentual dos bytes"), rows));
    }

    public static Report accounts(String login, String category, List<AccountRef> accounts, boolean complete) {
        List<List<String>> rows = accounts.stream().map(a -> List.of(n(a.id()), a.login(),
                a.htmlUrl() == null ? "https://github.com/" + a.login() : a.htmlUrl(), t(a.type()))).toList();
        return Report.of(category + " de @" + login, List.of(SCOPE, partial(complete)),
                table(category, List.of("id", "username", "url", "tipo"), rows));
    }

    public static Report events(String login, List<ConnectionEvent> events) {
        List<List<String>> rows = events.stream().map(e -> List.of(e.id(), t(e.detectedAt()), t(e.previousObservedAt()),
                e.type().label(), n(e.accountId()), e.login(), t(e.detail()))).toList();
        return Report.of("Alterações de conexões de @" + login, List.of(SCOPE,
                        "Os horários são os das coletas que detectaram a alteração, não os dos fatos. Nenhuma intenção é inferida."),
                table("Eventos", List.of("id_evento", "detectado_em", "observacao_anterior_em", "classificacao", "id_conta", "username", "detalhe"), rows));
    }

    public static Report growth(String login, String period, List<GrowthAnalyzer.Growth> growth) {
        List<List<String>> rows = growth.stream().map(g -> List.of(g.metric().label(), n(g.first()), n(g.last()), n(g.absolute()),
                g.percent() == null ? "" : String.format(java.util.Locale.ROOT, "%.2f", g.percent()), String.valueOf(g.points()))).toList();
        return Report.of("Crescimento de @" + login + " — " + period, List.of(SCOPE,
                        "Valores vazios = indisponível (não é zero). Percentual vazio quando o valor inicial é zero ou há menos de 2 coletas."),
                table("Variação no período", List.of("metrica", "inicial", "final", "variacao_absoluta", "variacao_percentual", "coletas"), rows));
    }

    public static Report snapshots(String login, List<Snapshot> snaps) {
        List<List<String>> rows = snaps.stream().map(s -> List.of(s.id(), t(s.startedAt()), t(s.completedAt()), n(s.followersCount()),
                n(s.followingCount()), n(s.publicRepos()), s.followersStatus().name(), s.followingStatus().name(),
                s.repositoriesStatus().name(), s.languagesStatus().name(), n(s.starsTotal()), n(s.forksTotal()))).toList();
        return Report.of("Snapshots de @" + login, List.of(SCOPE, "Estados: COMPLETE, SUSPECT, PARTIAL, FAILED, NOT_COLLECTED."),
                table("Snapshots", List.of("id", "inicio_coleta", "fim_coleta", "seguidores", "seguindo", "repos", "lista_seguidores",
                        "lista_seguindo", "repositorios", "linguagens", "estrelas", "forks"), rows));
    }

    public static Report comparison(ProfileComparator.Result r) {
        List<String> header = new ArrayList<>();
        header.add("metrica");
        header.addAll(r.logins());
        List<List<String>> rows = new ArrayList<>();
        r.rows().forEach(row -> {
            List<String> c = new ArrayList<>();
            c.add(row.label());
            row.cells().forEach(x -> c.add(x.text()));
            rows.add(c);
        });
        List<List<String>> common = new ArrayList<>();
        r.common().forEach(c -> common.add(List.of(c.a() + " e " + c.b(), c.followers() == null ? "indisponível" : String.valueOf(c.followers()),
                c.following() == null ? "indisponível" : String.valueOf(c.following()))));
        List<String> notes = new ArrayList<>(r.notes());
        notes.add(0, SCOPE);
        return new Report("Comparação de perfis", notes, List.of(table("Comparação", header, rows),
                table("Conexões em comum", List.of("perfis", "seguidores em comum", "seguindo em comum"), common)));
    }

    /** Resumo curto, adequado para copiar para a área de transferência. */
    public static Report summary(GitHubUser u, List<RepoInfo> repos, boolean reposComplete, int events30d, Instant lastSync) {
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("seguidores", n(u.followers())));
        rows.add(List.of("seguindo", n(u.following())));
        rows.add(List.of("repositórios públicos", n(u.publicRepos())));
        if (repos != null) {
            var s = RepoAnalytics.stats(repos, false, true);
            rows.add(List.of("estrelas (repositórios originais coletados)", String.valueOf(s.starsOriginals())));
            rows.add(List.of("forks recebidos (repositórios originais coletados)", String.valueOf(s.forksReceivedOriginals())));
        }
        rows.add(List.of("alterações de conexões nos últimos 30 dias", String.valueOf(events30d)));
        rows.add(List.of("última coleta completa", lastSync == null ? "nenhuma" : lastSync.toString()));
        return Report.of("Resumo de @" + u.login(), List.of(SCOPE, repos == null ? "Repositórios não coletados." : partial(reposComplete)),
                table("Resumo", List.of("indicador", "valor"), rows));
    }
}
