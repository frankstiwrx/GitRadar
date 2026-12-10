package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.AccountRef;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.model.Snapshot;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Comparação objetiva entre perfis com critérios equivalentes. Não cria ranking nem nota. Dados ausentes ficam
 * nulos ("indisponível"), nunca zero. Aceita dois ou mais perfis.
 */
public final class ProfileComparator {

    private ProfileComparator() {
    }

    /**
     * Dados de um perfil. {@code repos}, {@code followers} e {@code following} são nulos quando não foram coletados;
     * os indicadores {@code *Complete} dizem se a coleta terminou. {@code snapshots} pode ser vazio.
     */
    public record ProfileData(GitHubUser user, List<RepoInfo> repos, boolean reposComplete,
                              List<AccountRef> followers, boolean followersComplete,
                              List<AccountRef> following, boolean followingComplete, List<Snapshot> snapshots) {
    }

    /** @param value valor numérico (nulo = indisponível); {@code text} é o texto de exibição */
    public record Cell(Long value, String text) {
        static Cell of(Long v) {
            return new Cell(v, v == null ? "indisponível" : String.valueOf(v));
        }

        static Cell text(String t) {
            return new Cell(null, t == null ? "indisponível" : t);
        }
    }

    public record Row(String key, String label, boolean numeric, List<Cell> cells) {
    }

    /** Contas em comum entre dois perfis; contagens nulas quando alguma lista não está completa. */
    public record Common(String a, String b, Integer followers, Integer following, List<String> followerLogins, List<String> followingLogins) {
    }

    public record Result(List<String> logins, List<Row> rows, List<Common> common, List<String> notes) {
    }

    public static Result compare(List<ProfileData> profiles, Instant now) {
        if (profiles.size() < 2) throw new IllegalArgumentException("A comparação exige ao menos dois perfis.");
        Set<Long> seen = new HashSet<>();
        for (ProfileData p : profiles) {
            if (!seen.add(p.user().id())) throw new IllegalArgumentException("O mesmo perfil foi informado mais de uma vez.");
        }
        List<String> logins = profiles.stream().map(p -> p.user().login()).toList();
        List<Row> rows = new ArrayList<>();
        rows.add(row("followers", "Seguidores (informado pelo perfil)", profiles, p -> Cell.of(longOf(p.user().followers()))));
        rows.add(row("following", "Seguindo (informado pelo perfil)", profiles, p -> Cell.of(longOf(p.user().following()))));
        rows.add(row("publicRepos", "Repositórios públicos (informado pelo perfil)", profiles, p -> Cell.of(longOf(p.user().publicRepos()))));
        rows.add(row("collectedRepos", "Repositórios coletados", profiles, p -> Cell.of(p.repos() == null ? null : (long) p.repos().size())));
        rows.add(row("stars", "Estrelas dos repositórios originais", profiles,
                p -> Cell.of(p.repos() == null ? null : RepoAnalytics.stats(p.repos(), false, true).starsOriginals())));
        rows.add(row("forks", "Forks recebidos pelos repositórios originais", profiles,
                p -> Cell.of(p.repos() == null ? null : RepoAnalytics.stats(p.repos(), false, true).forksReceivedOriginals())));
        rows.add(new Row("language", "Linguagem principal predominante (por nº de repositórios originais)", false,
                profiles.stream().map(ProfileComparator::topLanguage).toList()));
        rows.add(row("ageDays", "Idade da conta (dias)", profiles, p -> Cell.of(p.user().createdAt() == null ? null
                : Math.max(0, Duration.between(p.user().createdAt(), now).toDays()))));
        rows.add(row("growth", "Variação da contagem de seguidores no histórico local", profiles, ProfileComparator::growth));

        List<Common> common = new ArrayList<>();
        for (int i = 0; i < profiles.size(); i++) {
            for (int j = i + 1; j < profiles.size(); j++) {
                common.add(common(profiles.get(i), profiles.get(j)));
            }
        }
        return new Result(logins, rows, common, notes(profiles));
    }

    private static Row row(String key, String label, List<ProfileData> ps, java.util.function.Function<ProfileData, Cell> f) {
        return new Row(key, label, true, ps.stream().map(f).toList());
    }

    private static Long longOf(Integer i) {
        return i == null ? null : i.longValue();
    }

    private static Cell topLanguage(ProfileData p) {
        if (p.repos() == null) return Cell.text(null);
        var originals = RepoAnalytics.scope(p.repos(), false, true);
        var dist = LanguageAnalytics.primary(originals);
        return dist.counts().entrySet().stream().max(Map.Entry.<String, Integer>comparingByValue().thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder())))
                .map(e -> Cell.text(e.getKey() + " (" + e.getValue() + " de " + dist.total() + ")"))
                .orElse(Cell.text("nenhuma linguagem informada"));
    }

    private static Cell growth(ProfileData p) {
        if (p.snapshots() == null || p.snapshots().isEmpty()) return Cell.text("sem histórico local");
        var g = GrowthAnalyzer.growth(p.snapshots(), GrowthAnalyzer.Metric.FOLLOWERS, GrowthAnalyzer.Period.all(Instant.now()));
        if (g.absolute() == null) return Cell.text("apenas 1 coleta; sem variação");
        return new Cell(g.absolute(), (g.absolute() > 0 ? "+" : "") + g.absolute()
                + (g.percent() == null ? "" : String.format(Locale.forLanguageTag("pt-BR"), " (%+.1f%%)", g.percent())));
    }

    private static Common common(ProfileData a, ProfileData b) {
        List<String> fl = null, gl = null;
        if (usable(a.followers(), a.followersComplete()) && usable(b.followers(), b.followersComplete())) fl = intersect(a.followers(), b.followers());
        if (usable(a.following(), a.followingComplete()) && usable(b.following(), b.followingComplete())) gl = intersect(a.following(), b.following());
        return new Common(a.user().login(), b.user().login(), fl == null ? null : fl.size(), gl == null ? null : gl.size(),
                fl == null ? List.of() : fl, gl == null ? List.of() : gl);
    }

    private static boolean usable(List<AccountRef> l, boolean complete) {
        return l != null && complete;
    }

    private static List<String> intersect(List<AccountRef> x, List<AccountRef> y) {
        Set<Long> ids = x.stream().map(AccountRef::id).collect(Collectors.toSet());
        return y.stream().filter(a -> ids.contains(a.id())).map(AccountRef::login).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    private static List<String> notes(List<ProfileData> ps) {
        List<String> n = new ArrayList<>();
        for (ProfileData p : ps) {
            String l = "@" + p.user().login();
            if (p.repos() == null) n.add(l + ": repositórios não coletados; estrelas, forks e linguagem indisponíveis.");
            else if (!p.reposComplete()) n.add(l + ": coleta de repositórios parcial; estrelas, forks e linguagem podem estar subestimados.");
            if (p.snapshots() == null || p.snapshots().isEmpty()) n.add(l + ": sem histórico local; crescimento indisponível.");
            if (p.followers() == null || p.following() == null) n.add(l + ": listas de conexões não coletadas (conexões em comum indisponíveis).");
            else if (!p.followersComplete() || !p.followingComplete()) n.add(l + ": listas de conexões incompletas (conexões em comum indisponíveis).");
        }
        n.add("Estrelas e forks consideram apenas repositórios originais (sem forks) coletados; o critério é o mesmo para todos os perfis. "
                + "A comparação não mede qualidade nem competência profissional.");
        return n;
    }
}
