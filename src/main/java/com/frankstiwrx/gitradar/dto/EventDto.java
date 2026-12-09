package com.frankstiwrx.gitradar.dto;

import java.time.Instant;

/** Evento público conforme GET /users/{u}/events/public. */
public record EventDto(String id, String type, Actor actor, Repo repo, Instant createdAt) {

    public record Actor(Long id, String login) {
    }

    public record Repo(Long id, String name) {
    }
}
