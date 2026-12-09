package com.frankstiwrx.gitradar.model;

import java.time.Instant;

/** Evento público observado (a API não cobre todo o histórico nem todas as contribuições). */
public record PublicEvent(String id, String type, long actorId, String actorLogin, Long repoId,
                          String repoName, Instant createdAt) {
}
