package com.frankstiwrx.gitradar.model;

import java.time.Instant;

/** Perfil público. {@code id} é o identificador numérico estável. Contadores nulos = não informados. */
public record GitHubUser(long id, String login, String name, String avatarUrl, String htmlUrl, String bio,
                         String company, String location, String blog, String type, Instant createdAt,
                         Instant updatedAt, Integer followers, Integer following, Integer publicRepos) {
}
