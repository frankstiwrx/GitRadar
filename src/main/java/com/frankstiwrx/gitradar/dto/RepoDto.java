package com.frankstiwrx.gitradar.dto;

import java.time.Instant;

/** Repositório conforme GET /users/{u}/repos e GET /repos/{o}/{r}. */
public record RepoDto(Long id, String name, String fullName, SimpleUserDto owner, String description,
                      String language, Boolean fork, Boolean archived, String visibility,
                      Integer stargazersCount, Integer forksCount, Integer openIssuesCount,
                      Instant createdAt, Instant updatedAt, Instant pushedAt, LicenseDto license,
                      String htmlUrl, String defaultBranch) {

    public record LicenseDto(String key, String name, String spdxId) {
    }
}
