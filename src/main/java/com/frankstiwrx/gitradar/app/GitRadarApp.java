package com.frankstiwrx.gitradar.app;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.config.AppConfig;
import com.frankstiwrx.gitradar.config.AppPaths;
import com.frankstiwrx.gitradar.config.ConfigLoader;
import com.frankstiwrx.gitradar.exception.GitRadarException;
import com.frankstiwrx.gitradar.exception.GlobalExceptionHandler;
import com.frankstiwrx.gitradar.ui.UiLauncher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Inicialização da aplicação: caminhos, logs, tratamento de exceções, configuração e comandos. */
public final class GitRadarApp {

    private GitRadarApp() {
    }

    /** @return código de saída do processo (0 = sucesso). */
    public static int run(String[] argv) {
        List<String> args = List.of(argv);
        if (args.contains("--version")) {
            System.out.println(AppInfo.display());
            return 0;
        }
        AppPaths paths = AppPaths.resolve(System.getenv());
        I18n.setLanguage(com.frankstiwrx.gitradar.i18n.Language.parse(
                new com.frankstiwrx.gitradar.config.UserConfig(paths.configFile()).get("ui.language", null)).orElse(com.frankstiwrx.gitradar.i18n.Language.DEFAULT));
        LoggingSetup.configure(paths.logsDir());
        // Logger criado somente após a configuração do diretório de logs.
        Logger log = LoggerFactory.getLogger(GitRadarApp.class);
        GlobalExceptionHandler.install();

        try {
            AppConfig config = ConfigLoader.load(paths, System.getenv());
            log.info("{} iniciado", AppInfo.display());
            log.info("Configuração: {}", config);
            AppContext ctx = AppContext.create(paths, config);

            if (CliRunner.isCliCommand(args)) {
                return CliRunner.run(args, ctx, System.out, System.err);
            }
            UiLauncher.launch(ctx);
            return 0;
        } catch (GitRadarException e) {
            log.error("Falha ao iniciar: {}", e.getMessage(), e);
            System.err.println(I18n.t("app.error", e.getMessage()));
            return 1;
        }
    }
}
