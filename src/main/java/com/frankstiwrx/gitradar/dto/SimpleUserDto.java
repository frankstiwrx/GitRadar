package com.frankstiwrx.gitradar.dto;

/** Item das listas de seguidores e contas seguidas. */
public record SimpleUserDto(Long id, String login, String avatarUrl, String htmlUrl, String type) {
}
