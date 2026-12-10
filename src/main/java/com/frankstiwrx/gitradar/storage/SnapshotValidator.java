package com.frankstiwrx.gitradar.storage;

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
        if (s == null) fail("conteúdo vazio");
        if (s.schemaVersion() < 1 || s.schemaVersion() > Snapshot.CURRENT_SCHEMA) {
            fail("versão de esquema não suportada: " + s.schemaVersion());
        }
        if (s.id() == null || s.id().isBlank()) fail("id ausente");
        if (s.profileId() <= 0) fail("id do perfil ausente");
        if (s.profileId() != expectedProfileId) fail("snapshot pertence a outro perfil");
        if (!s.id().equals(Snapshot.idFor(s.startedAt() == null ? java.time.Instant.EPOCH : s.startedAt(), s.profileId()))) fail("id inconsistente com a data de início");
        if (s.username() == null || s.username().isBlank()) fail("username ausente");
        if (s.startedAt() == null || s.completedAt() == null || s.completedAt().isBefore(s.startedAt())) fail("datas inválidas");
        for (DataStatus st : new DataStatus[]{s.profileStatus(), s.followersStatus(), s.followingStatus(),
                s.repositoriesStatus(), s.languagesStatus()}) {
            if (st == null) fail("estado de completude ausente");
        }
        accounts(s.followers(), s.followersStatus(), "seguidores");
        accounts(s.following(), s.followingStatus(), "seguindo");
        if (s.repositories() == null) fail("repositórios ausentes");
        if (!s.repositoriesStatus().usable() && !s.repositories().isEmpty()) fail("repositórios presentes em coleta não utilizável");
        if (s.languageBytes() == null) fail("linguagens ausentes");
        if (!s.languagesStatus().usable() && !s.languageBytes().isEmpty()) fail("linguagens presentes em coleta não utilizável");
        Set<Long> repoIds = new HashSet<>();
        s.repositories().forEach(r -> {
            if (r == null || r.name() == null || !repoIds.add(r.id())) fail("repositório inválido ou duplicado");
        });
    }

    private static void accounts(List<AccountEntry> list, DataStatus status, String what) {
        if (list == null) fail("lista de " + what + " ausente");
        if (!status.usable() && !list.isEmpty()) fail("lista de " + what + " presente em coleta não utilizável");
        Set<Long> ids = new HashSet<>();
        for (AccountEntry a : list) {
            if (a == null || a.login() == null || !ids.add(a.id())) fail("conta inválida ou duplicada em " + what);
        }
    }

    private static void fail(String why) {
        throw new CorruptDataException("Snapshot inválido: " + why);
    }
}
