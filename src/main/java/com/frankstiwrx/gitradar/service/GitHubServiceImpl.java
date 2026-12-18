package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.frankstiwrx.gitradar.api.*;
import com.frankstiwrx.gitradar.dto.EventDto;
import com.frankstiwrx.gitradar.dto.RepoDto;
import com.frankstiwrx.gitradar.dto.SimpleUserDto;
import com.frankstiwrx.gitradar.dto.UserDto;
import com.frankstiwrx.gitradar.exception.InvalidResponseException;
import com.frankstiwrx.gitradar.model.*;
import com.frankstiwrx.gitradar.util.Json;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Implementação de {@link GitHubService} sobre {@link GitHubHttpClient}. */
public final class GitHubServiceImpl implements GitHubService {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})$");
    private static final Pattern REPO_NAME = Pattern.compile("^[A-Za-z0-9._-]{1,100}$");
    /** A API de eventos limita o histórico a 10 páginas de 100. */
    private static final int EVENT_PAGES = 10;

    private final GitHubHttpClient client;
    private final PaginatedFetcher fetcher;

    public GitHubServiceImpl(GitHubHttpClient client) {
        this.client = client;
        this.fetcher = new PaginatedFetcher(client);
    }

    @Override
    public GitHubUser getUser(String username, CancellationToken cancel) {
        UserDto dto = readObject(client.get(url("/users/" + user(username)), cancel), UserDto.class);
        GitHubUser u = GitHubMapper.user(dto);
        return u;
    }

    @Override
    public PagedResult<RepoInfo> listRepositories(String username, CancellationToken cancel) {
        return fetcher.fetchAll(url("/users/" + user(username) + "/repos?per_page=100&type=owner"),
                new TypeReference<List<RepoDto>>() { }, GitHubMapper::repo, RepoInfo::id,
                PaginatedFetcher.DEFAULT_MAX_PAGES, cancel);
    }

    @Override
    public PagedResult<AccountRef> listFollowers(String username, CancellationToken cancel) {
        return connections(username, "followers", cancel);
    }

    @Override
    public PagedResult<AccountRef> listFollowing(String username, CancellationToken cancel) {
        return connections(username, "following", cancel);
    }

    private PagedResult<AccountRef> connections(String username, String kind, CancellationToken cancel) {
        return fetcher.fetchAll(url("/users/" + user(username) + "/" + kind + "?per_page=100"),
                new TypeReference<List<SimpleUserDto>>() { }, GitHubMapper::account, AccountRef::id,
                PaginatedFetcher.DEFAULT_MAX_PAGES, cancel);
    }

    @Override
    public RepoInfo getRepository(String owner, String repo, CancellationToken cancel) {
        return GitHubMapper.repo(readObject(
                client.get(url("/repos/" + user(owner) + "/" + repoName(repo)), cancel), RepoDto.class));
    }

    @Override
    public LanguageBreakdown getLanguages(String owner, String repo, CancellationToken cancel) {
        HttpResult res = client.get(url("/repos/" + user(owner) + "/" + repoName(repo) + "/languages"), cancel);
        try {
            Map<String, Long> raw = Json.mapper().readValue(res.body(), new TypeReference<Map<String, Long>>() { });
            return GitHubMapper.languages(raw);
        } catch (JsonProcessingException e) {
            throw new InvalidResponseException(I18n.t("git_hub_service_impl.resposta_de_linguagens_invalida"), e);
        }
    }

    @Override
    public PagedResult<PublicEvent> listPublicEvents(String username, CancellationToken cancel) {
        return fetcher.fetchAll(url("/users/" + user(username) + "/events/public?per_page=100"),
                new TypeReference<List<EventDto>>() { }, GitHubMapper::event, PublicEvent::id,
                EVENT_PAGES, cancel);
    }

    @Override
    public void setSessionToken(String token) {
        client.setSessionToken(token);
    }

    @Override
    public boolean isAuthenticated() {
        return client.isAuthenticated();
    }

    @Override
    public void clearCache() {
        client.clearCache();
    }

    @Override
    public RateLimitTracker rateLimits() {
        return client.rateLimits();
    }

    private URI url(String pathAndQuery) {
        String base = client.baseUri().toString();
        return URI.create((base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + pathAndQuery);
    }

    private static <T> T readObject(HttpResult res, Class<T> type) {
        try {
            T value = Json.mapper().readValue(res.body(), type);
            if (value == null) {
                throw new InvalidResponseException(I18n.t("git_hub_service_impl.resposta_vazia_da_api"));
            }
            return value;
        } catch (JsonProcessingException e) {
            throw new InvalidResponseException(I18n.t("git_hub_service_impl.resposta_da_api_nao_e"), e);
        }
    }

    private static String user(String name) {
        if (name == null || !USERNAME.matcher(name.trim()).matches()) {
            throw new IllegalArgumentException(I18n.t("git_hub_service_impl.nome_de_usuario_invalido_use"));
        }
        return name.trim();
    }

    private static String repoName(String name) {
        if (name == null || !REPO_NAME.matcher(name.trim()).matches() || name.equals(".") || name.equals("..")) {
            throw new IllegalArgumentException(I18n.t("git_hub_service_impl.nome_de_repositorio_invalido"));
        }
        return name.trim();
    }
}
