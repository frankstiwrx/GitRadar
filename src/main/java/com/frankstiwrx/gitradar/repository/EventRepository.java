package com.frankstiwrx.gitradar.repository;

import com.frankstiwrx.gitradar.model.ConnectionEvent;

import java.util.List;

/** Eventos de conexões por perfil. Nunca duplica ids e nunca sobrescreve um arquivo inválido. */
public interface EventRepository {

    /** Eventos em ordem cronológica; arquivo inválido é reportado, não alterado. */
    LoadResult<ConnectionEvent> load(long profileId);

    /** Acrescenta eventos com ids ainda inexistentes; devolve quantos foram realmente acrescentados.
     *  @throws com.frankstiwrx.gitradar.exception.CorruptDataException se o arquivo atual é inválido */
    int append(long profileId, List<ConnectionEvent> events);
}
