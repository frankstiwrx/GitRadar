package com.frankstiwrx.gitradar.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.frankstiwrx.gitradar.analytics.ProfileComparator.Result;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exportação da comparação de perfis (CSV e JSON). */
public final class ComparisonExporter {

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private ComparisonExporter() {
    }

    public static String csv(Result r) {
        List<String> header = new ArrayList<>();
        header.add("metrica");
        r.logins().forEach(header::add);
        List<List<String>> rows = new ArrayList<>();
        r.rows().forEach(row -> {
            List<String> cells = new ArrayList<>();
            cells.add(row.label());
            row.cells().forEach(c -> cells.add(c.text()));
            rows.add(cells);
        });
        r.common().forEach(c -> rows.add(List.of("Seguidores em comum (@" + c.a() + " e @" + c.b() + ")", c.followers() == null ? "indisponível" : String.valueOf(c.followers()))));
        r.common().forEach(c -> rows.add(List.of("Contas seguidas em comum (@" + c.a() + " e @" + c.b() + ")", c.following() == null ? "indisponível" : String.valueOf(c.following()))));
        return "﻿" + CsvWriter.toCsv(header, rows);
    }

    public static String json(Result r) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("perfis", r.logins());
        List<Object> rows = new ArrayList<>();
        r.rows().forEach(row -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("metrica", row.label());
            m.put("valores", row.cells().stream().map(c -> c.value() != null ? (Object) c.value() : c.text()).toList());
            rows.add(m);
        });
        root.put("linhas", rows);
        root.put("emComum", r.common().stream().map(c -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("a", c.a());
            m.put("b", c.b());
            m.put("seguidores", c.followers());
            m.put("seguindo", c.following());
            return m;
        }).toList());
        root.put("observacoes", r.notes());
        return MAPPER.writeValueAsString(root);
    }
}
