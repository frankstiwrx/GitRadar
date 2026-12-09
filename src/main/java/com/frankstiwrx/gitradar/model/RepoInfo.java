package com.frankstiwrx.gitradar.model;

import java.time.Instant;

/** Repositório público. {@code license} é o nome/SPDX quando disponível. */
public record RepoInfo(long id, String name, String fullName, long ownerId, String ownerLogin,
                       String description, String language, boolean fork, boolean archived, String visibility,
                       Integer stars, Integer forks, Integer openIssues, Instant createdAt, Instant updatedAt,
                       Instant pushedAt, String license, String htmlUrl, String defaultBranch) {
}
