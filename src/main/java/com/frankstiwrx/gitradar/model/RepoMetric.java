package com.frankstiwrx.gitradar.model;

import java.time.Instant;

/** Métricas de um repositório no momento da coleta. Contadores nulos = não informados. */
public record RepoMetric(long id, String name, boolean fork, boolean archived, String language,
                         Integer stars, Integer forks, Instant pushedAt) {
}
