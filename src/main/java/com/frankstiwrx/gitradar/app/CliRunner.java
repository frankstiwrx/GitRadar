package com.frankstiwrx.gitradar.app;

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
        return """
                Uso: GitRadar [opção]
                  --version          exibe a versão
                  --help             exibe esta ajuda
                  --user <login>     consulta um perfil público e exibe os limites da API
                  --diagnose         exibe diretórios, configuração e estado da autenticação
                """;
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
            out.println("Dados: " + ctx.paths().dataDir());
            out.println("API: " + ctx.config().githubBaseUrl());
            out.println("Autenticação: " + (ctx.config().token().isPresent() ? "token configurado" : "sem token (limite reduzido)"));
            return 0;
        }
        int i = args.indexOf("--user");
        if (i < 0 || i + 1 >= args.size()) {
            err.println("Informe o login: --user <login>");
            return 2;
        }
        try {
            GitHubUser u = ctx.github().getUser(args.get(i + 1), CancellationToken.create());
            out.println("Perfil: " + u.login() + (u.name() != null ? " (" + u.name() + ")" : ""));
            out.println("Seguidores: " + fmt(u.followers()) + " | Seguindo: " + fmt(u.following())
                    + " | Repositórios públicos: " + fmt(u.publicRepos()));
            ctx.github().rateLimits().core().ifPresent(rl -> out.println("Limite da API: "
                    + rl.remaining() + "/" + rl.limit() + " (renova em " + rl.resetAt() + ")"));
            return 0;
        } catch (IllegalArgumentException | GitRadarException e) {
            err.println("Erro: " + e.getMessage());
            return 1;
        }
    }

    private static String fmt(Integer v) {
        return v == null ? "indisponível" : v.toString();
    }
}
