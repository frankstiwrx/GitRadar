package com.frankstiwrx.gitradar.model;

import java.time.Instant;

/** Falha de sincronização registrada separadamente dos snapshots. {@code profileId} é nulo se o perfil não foi obtido. */
public record SyncFailure(String id, Long profileId, String username, Instant at, String stage, String message) {
}
