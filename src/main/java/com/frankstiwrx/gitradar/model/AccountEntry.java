package com.frankstiwrx.gitradar.model;

/** Conta armazenada em um snapshot: id estável + username observado na coleta. */
public record AccountEntry(long id, String login) {
}
