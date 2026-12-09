package com.frankstiwrx.gitradar.dto;

import java.time.Instant;

/** Resposta de GET /users/{username}. Contadores nulos = campo ausente (diferente de zero). */
public record UserDto(Long id, String login, String name, String avatarUrl, String htmlUrl, String bio,
                      String company, String location, String blog, String type, Instant createdAt,
                      Instant updatedAt, Integer followers, Integer following, Integer publicRepos) {
}
