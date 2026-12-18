package com.frankstiwrx.gitradar.app;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.exception.GitRadarException;
import com.frankstiwrx.gitradar.model.GitHubUser;

import java.io.PrintStream;
import java.util.List;

/** Comandos de diagnóstico pelo terminal (não dependem da interface gráfica). */
public final class CliRunner {

    private CliRunner() {
    }

    public static String help() {
        return I18n.t("cli.help");
    }

    public static boolean isCliCommand(List<String> args) {
        return args.contains("--version") || args.contains("--help") || args.contains("--user")
                || args.contains("--diagnose");
    }

    public static int run(List<String> args, AppContext ctx, PrintStream out, PrintStream err) {
        if (args.contains("--help")) {
            out.print(help());
            return 0;
        }
        if (args.contains("--diagnose")) {
            out.println(AppInfo.display());
            out.println(I18n.t("cli.data", ctx.paths().dataDir()));
            out.println(I18n.t("cli.api", ctx.config().githubBaseUrl()));
            out.println(I18n.t("cli.auth", ctx.config().token().isPresent() ? I18n.t("cli.auth_token") : I18n.t("cli.auth_none")));
            return 0;
        }
        int i = args.indexOf("--user");
        if (i < 0 || i + 1 >= args.size()) {
            err.println(I18n.t("cli.need_login"));
            return 2;
        }
        try {
            GitHubUser u = ctx.github().getUser(args.get(i + 1), CancellationToken.create());
            out.println(I18n.t("cli.profile", u.login(), u.name() != null ? " (" + u.name() + ")" : ""));
            out.println(I18n.t("cli.counts", fmt(u.followers()), fmt(u.following()), fmt(u.publicRepos())));
            ctx.github().rateLimits().core().ifPresent(rl -> out.println(I18n.t("cli.limit", rl.remaining(), rl.limit(), rl.resetAt())));
            return 0;
        } catch (IllegalArgumentException | GitRadarException e) {
            err.println(I18n.t("app.error", e.getMessage()));
            return 1;
        }
    }

    private static String fmt(Integer v) {
        return v == null ? I18n.t("cli.unavailable") : v.toString();
    }
}
