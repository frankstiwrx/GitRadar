package com.frankstiwrx.gitradar.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.frankstiwrx.gitradar.model.ConnectionEvent;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exportação dos eventos em CSV e JSON (sem tokens nem configurações). Horários são os das coletas. */
public final class EventExporter {

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private EventExporter() {
    }

    public static String csv(List<ConnectionEvent> events) {
        List<List<String>> rows = events.stream().map(e -> List.of(e.id(), e.detectedAt().toString(),
                e.previousObservedAt() == null ? "" : e.previousObservedAt().toString(), e.type().label(),
                String.valueOf(e.accountId()), e.login(), e.detail() == null ? "" : e.detail())).toList();
        return "﻿" + CsvWriter.toCsv(List.of("id_evento", "detectado_em", "observacao_anterior_em", "classificacao",
                "id_conta", "username", "detalhe"), rows);
    }

    public static String json(String profile, List<ConnectionEvent> events) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("perfil", profile);
        root.put("total", events.size());
        root.put("observacao", "Horários são os das coletas que detectaram a alteração, não os dos fatos.");
        root.put("eventos", events.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id());
            m.put("detectadoEm", e.detectedAt().toString());
            m.put("observacaoAnteriorEm", e.previousObservedAt() == null ? null : e.previousObservedAt().toString());
            m.put("classificacao", e.type().label());
            m.put("idConta", e.accountId());
            m.put("username", e.login());
            m.put("detalhe", e.detail());
            return m;
        }).toList());
        return MAPPER.writeValueAsString(root);
    }
}
