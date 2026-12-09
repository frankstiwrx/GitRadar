package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.model.GitHubUser;

import java.time.Instant;

/** Estados possíveis de uma consulta de perfil (independentes da interface gráfica). */
public sealed interface ProfileState {

    enum FailureKind { INVALID_INPUT, NOT_FOUND, RATE_LIMIT, AUTHENTICATION, NETWORK, INVALID_RESPONSE, OTHER }

    record Loading(String username) implements ProfileState {
    }

    record Loaded(GitHubUser user, Instant syncedAt) implements ProfileState {
    }

    record Failed(String username, FailureKind kind, String message) implements ProfileState {
    }
}
