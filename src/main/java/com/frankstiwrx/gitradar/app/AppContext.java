package com.frankstiwrx.gitradar.app;

import com.frankstiwrx.gitradar.api.GitHubHttpClient;
import com.frankstiwrx.gitradar.api.RateLimitTracker;
import com.frankstiwrx.gitradar.api.RetryPolicy;
import com.frankstiwrx.gitradar.api.Sleeper;
import com.frankstiwrx.gitradar.config.AppConfig;
import com.frankstiwrx.gitradar.config.AppPaths;
import com.frankstiwrx.gitradar.service.GitHubService;
import com.frankstiwrx.gitradar.service.GitHubServiceImpl;

import java.net.URI;

/** Composição dos serviços da aplicação (raiz de dependências). */
public record AppContext(AppPaths paths, AppConfig config, GitHubService github) {

    public static AppContext create(AppPaths paths, AppConfig config) {
        GitHubHttpClient client = new GitHubHttpClient(URI.create(config.githubBaseUrl()),
                config.githubToken(), config.requestTimeout(), RetryPolicy.standard(), Sleeper.REAL,
                new RateLimitTracker());
        return new AppContext(paths, config, new GitHubServiceImpl(client));
    }
}
