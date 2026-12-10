package com.frankstiwrx.gitradar.model;

import java.time.Instant;

/**
 * Alteração observada entre duas coletas completas consecutivas. {@code detectedAt} é o momento da coleta que
 * revelou a alteração (não o momento real em que ela ocorreu, que é desconhecido); o intervalo de incerteza vai
 * de {@code previousObservedAt} a {@code detectedAt}.
 */
public record ConnectionEvent(String id, long profileId, ChangeType type, long accountId, String login,
                              Instant detectedAt, Instant previousObservedAt,
                              String snapshotId, String previousSnapshotId, String detail) {
}
