package com.frankstiwrx.gitradar.model;

import com.frankstiwrx.gitradar.i18n.I18n;

import java.time.Instant;

/** Falha de sincronização registrada separadamente dos snapshots. {@code profileId} é nulo se o perfil não foi obtido. */
public record SyncFailure(String id, Long profileId, String username, Instant at, String stage, String message) {

    /** Rótulo traduzido da etapa; os valores gravados em disco permanecem estáveis. */
    public static String stageLabel(String stage) {
        if (stage == null) return "";
        String key = switch (stage) {
            case "perfil" -> "stage.perfil";
            case "seguidores" -> "stage.seguidores";
            case "seguindo" -> "stage.seguindo";
            case "repositórios" -> "stage.repositorios";
            case "sincronização" -> "stage.sincronizacao";
            default -> null;
        };
        return key == null ? stage : I18n.t(key);
    }
}
