package com.frankstiwrx.gitradar.app;

import com.frankstiwrx.gitradar.config.AppConfig;
import com.frankstiwrx.gitradar.config.AppPaths;
import com.frankstiwrx.gitradar.config.ConfigLoader;
import com.frankstiwrx.gitradar.exception.GitRadarException;
import com.frankstiwrx.gitradar.exception.GlobalExceptionHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;

/** Inicialização da aplicação: caminhos, logs, tratamento de exceções e configuração. */
public final class GitRadarApp {

    private GitRadarApp() {
    }

    /** @return código de saída do processo (0 = sucesso). */
    public static int run(String[] args) {
        AppPaths paths = AppPaths.resolve(System.getenv());
        LoggingSetup.configure(paths.logsDir());
        // Logger criado somente após a configuração do diretório de logs.
        Logger log = LoggerFactory.getLogger(GitRadarApp.class);
        GlobalExceptionHandler.install();

        try {
            AppConfig config = ConfigLoader.load(paths, System.getenv());
            log.info("{} iniciado", AppInfo.display());
            log.info("Diretório de dados: {}", paths.dataDir());
            log.info("Configuração: {}", config);

            if (Arrays.asList(args).contains("--version")) {
                System.out.println(AppInfo.display());
                return 0;
            }
            System.out.println(AppInfo.display() + " — fundação do projeto pronta.");
            System.out.println("A interface gráfica será introduzida na entrega v0.3.0.");
            return 0;
        } catch (GitRadarException e) {
            log.error("Falha ao iniciar: {}", e.getMessage(), e);
            System.err.println("Erro: " + e.getMessage());
            return 1;
        }
    }
}
