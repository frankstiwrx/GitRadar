package com.frankstiwrx.gitradar.storage;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.exception.CorruptDataException;
import com.frankstiwrx.gitradar.model.AccountEntry;
import com.frankstiwrx.gitradar.model.DataStatus;
import com.frankstiwrx.gitradar.model.Snapshot;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Valida um snapshot lido do disco antes de qualquer uso. */
public final class SnapshotValidator {

    private SnapshotValidator() {
    }

    public static void validate(Snapshot s, long expectedProfileId) {
        if (s == null) fail(I18n.t("snapshot_validator.conteudo_vazio"));
        if (s.schemaVersion() < 1 || s.schemaVersion() > Snapshot.CURRENT_SCHEMA) {
            fail(I18n.t("snapshot_validator.schema", s.schemaVersion()));
        }
        if (s.id() == null || s.id().isBlank()) fail(I18n.t("snapshot_validator.id_ausente"));
        if (s.profileId() <= 0) fail(I18n.t("snapshot_validator.id_do_perfil_ausente"));
        if (s.profileId() != expectedProfileId) fail(I18n.t("snapshot_validator.snapshot_pertence_a_outro_perfil"));
        if (!s.id().equals(Snapshot.idFor(s.startedAt() == null ? java.time.Instant.EPOCH : s.startedAt(), s.profileId()))) fail(I18n.t("snapshot_validator.id_mismatch"));
        if (s.username() == null || s.username().isBlank()) fail(I18n.t("snapshot_validator.username_ausente"));
        if (s.startedAt() == null || s.completedAt() == null || s.completedAt().isBefore(s.startedAt())) fail(I18n.t("snapshot_validator.datas_invalidas"));
        for (DataStatus st : new DataStatus[]{s.profileStatus(), s.followersStatus(), s.followingStatus(),
                s.repositoriesStatus(), s.languagesStatus()}) {
            if (st == null) fail(I18n.t("snapshot_validator.estado_de_completude_ausente"));
        }
        accounts(s.followers(), s.followersStatus(), I18n.t("stage.seguidores"));
        accounts(s.following(), s.followingStatus(), I18n.t("stage.seguindo"));
        if (s.repositories() == null) fail(I18n.t("snapshot_validator.repositorios_ausentes"));
        if (!s.repositoriesStatus().usable() && !s.repositories().isEmpty()) fail(I18n.t("snapshot_validator.repositorios_presentes_em_coleta_nao"));
        if (s.languageBytes() == null) fail(I18n.t("snapshot_validator.linguagens_ausentes"));
        if (!s.languagesStatus().usable() && !s.languageBytes().isEmpty()) fail(I18n.t("snapshot_validator.linguagens_presentes_em_coleta_nao"));
        Set<Long> repoIds = new HashSet<>();
        s.repositories().forEach(r -> {
            if (r == null || r.name() == null || !repoIds.add(r.id())) fail(I18n.t("snapshot_validator.repositorio_invalido_ou_duplicado"));
        });
    }

    private static void accounts(List<AccountEntry> list, DataStatus status, String what) {
        if (list == null) fail(I18n.t("snapshot_validator.list_missing", what));
        if (!status.usable() && !list.isEmpty()) fail(I18n.t("snapshot_validator.list_unusable", what));
        Set<Long> ids = new HashSet<>();
        for (AccountEntry a : list) {
            if (a == null || a.login() == null || !ids.add(a.id())) fail(I18n.t("snapshot_validator.bad_account", what));
        }
    }

    private static void fail(String why) {
        throw new CorruptDataException(I18n.t("snapshot_validator.invalid", why));
    }
}
