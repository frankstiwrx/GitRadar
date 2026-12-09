package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.dto.EventDto;
import com.frankstiwrx.gitradar.dto.RepoDto;
import com.frankstiwrx.gitradar.dto.SimpleUserDto;
import com.frankstiwrx.gitradar.dto.UserDto;
import com.frankstiwrx.gitradar.exception.InvalidResponseException;
import com.frankstiwrx.gitradar.model.*;

import java.util.Map;

/** Converte DTOs em modelos de domínio, validando campos obrigatórios. */
public final class GitHubMapper {

    private GitHubMapper() {
    }

    public static GitHubUser user(UserDto d) {
        require(d != null, "usuário nulo");
        requireText(d.login(), "login");
        require(d.id() != null, "id do usuário ausente");
        return new GitHubUser(d.id(), d.login(), d.name(), d.avatarUrl(), d.htmlUrl(), d.bio(), d.company(),
                d.location(), d.blog(), d.type(), d.createdAt(), d.updatedAt(), d.followers(), d.following(),
                d.publicRepos());
    }

    public static AccountRef account(SimpleUserDto d) {
        require(d != null, "conta nula");
        requireText(d.login(), "login");
        require(d.id() != null, "id da conta ausente");
        return new AccountRef(d.id(), d.login(), d.avatarUrl(), d.htmlUrl(), d.type());
    }

    public static RepoInfo repo(RepoDto d) {
        require(d != null, "repositório nulo");
        require(d.id() != null, "id do repositório ausente");
        requireText(d.name(), "nome do repositório");
        require(d.owner() != null && d.owner().id() != null && d.owner().login() != null, "dono do repositório ausente");
        String license = null;
        if (d.license() != null) {
            license = d.license().spdxId() != null && !"NOASSERTION".equals(d.license().spdxId())
                    ? d.license().spdxId() : d.license().name();
        }
        String full = d.fullName() != null ? d.fullName() : d.owner().login() + "/" + d.name();
        return new RepoInfo(d.id(), d.name(), full, d.owner().id(), d.owner().login(), d.description(),
                d.language(), Boolean.TRUE.equals(d.fork()), Boolean.TRUE.equals(d.archived()), d.visibility(),
                d.stargazersCount(), d.forksCount(), d.openIssuesCount(), d.createdAt(), d.updatedAt(),
                d.pushedAt(), license, d.htmlUrl(), d.defaultBranch());
    }

    public static PublicEvent event(EventDto d) {
        require(d != null, "evento nulo");
        requireText(d.id(), "id do evento");
        requireText(d.type(), "tipo do evento");
        require(d.actor() != null && d.actor().id() != null && d.actor().login() != null, "ator do evento ausente");
        return new PublicEvent(d.id(), d.type(), d.actor().id(), d.actor().login(),
                d.repo() == null ? null : d.repo().id(), d.repo() == null ? null : d.repo().name(), d.createdAt());
    }

    public static LanguageBreakdown languages(Map<String, Long> raw) {
        require(raw != null, "mapa de linguagens ausente");
        for (var e : raw.entrySet()) {
            require(e.getKey() != null && e.getValue() != null && e.getValue() >= 0, "valor de linguagem inválido");
        }
        return new LanguageBreakdown(raw);
    }

    private static void require(boolean ok, String what) {
        if (!ok) {
            throw new InvalidResponseException("Resposta inválida da API: " + what + ".");
        }
    }

    private static void requireText(String s, String what) {
        require(s != null && !s.isBlank(), what + " ausente");
    }
}
