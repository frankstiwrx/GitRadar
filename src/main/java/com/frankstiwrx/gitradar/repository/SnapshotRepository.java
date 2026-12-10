package com.frankstiwrx.gitradar.repository;

import com.frankstiwrx.gitradar.model.Snapshot;
import com.frankstiwrx.gitradar.model.SyncFailure;

import java.util.List;

/** Acesso aos snapshots e falhas. Implementações não podem sobrescrever dados válidos. */
public interface SnapshotRepository {

    enum SaveResult { SAVED, ALREADY_EXISTS }

    /** Idempotente por id: um snapshot já existente não é substituído. */
    SaveResult save(Snapshot snapshot);

    /** Snapshots do perfil em ordem cronológica crescente. */
    LoadResult<Snapshot> list(long profileId);

    /** Perfis que possuem histórico. */
    List<Long> profileIds();

    void recordFailure(SyncFailure failure);

    /** Falhas de um perfil (por id ou, se o perfil não pôde ser obtido, pelo username). */
    LoadResult<SyncFailure> failures(Long profileId, String username);
}
