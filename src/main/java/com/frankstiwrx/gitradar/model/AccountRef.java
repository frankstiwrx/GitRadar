package com.frankstiwrx.gitradar.model;

/** Referência a uma conta em listas de conexões. A identidade é o {@code id}, não o username. */
public record AccountRef(long id, String login, String avatarUrl, String htmlUrl, String type) {
}
