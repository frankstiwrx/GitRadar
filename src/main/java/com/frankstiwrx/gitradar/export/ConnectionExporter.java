package com.frankstiwrx.gitradar.export;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.frankstiwrx.gitradar.model.AccountRef;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exportação de listas de contas em CSV e JSON (UTF-8). Não inclui tokens nem configurações. */
public final class ConnectionExporter {

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final String BOM = "﻿";   // facilita a abertura de acentos no Excel

    private ConnectionExporter() {
    }

    public static String csv(List<AccountRef> accounts) {
        List<List<String>> rows = accounts.stream().map(a -> List.of(String.valueOf(a.id()), a.login(),
                a.htmlUrl() == null ? "https://github.com/" + a.login() : a.htmlUrl(), a.type() == null ? "" : a.type())).toList();
        return BOM + CsvWriter.toCsv(List.of("id", "username", "url", "tipo"), rows);
    }

    public static String json(String profile, String category, List<AccountRef> accounts) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("perfil", profile);
        root.put("categoria", category);
        root.put("total", accounts.size());
        root.put("contas", accounts.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.id());
            m.put("username", a.login());
            m.put("url", a.htmlUrl());
            m.put("tipo", a.type());
            return m;
        }).toList());
        return MAPPER.writeValueAsString(root);
    }

    public static void write(Path file, String content) throws IOException {
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }
}
