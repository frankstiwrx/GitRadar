package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.export.*;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.storage.TempDirs;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReportWriterTest {

    static final Report R = Report.of("Título | com <tag>", List.of("nota 1", "nota\ncom quebra"),
            Report.table("Seção", List.of("a", "b"), List.of(
                    List.of("=SOMA(1)", "x,y"), List.of("linha\nnova", "aspas \"duplas\""), List.of("|pipe|", "ação ✓ ç"), List.of("só uma"))));

    @Test
    void csvEscapesFormulasDelimitersQuotesAndNewlines() {
        String csv = ReportWriter.render(R, ReportFormat.CSV);
        assertTrue(csv.startsWith("﻿a,b\r\n"));
        assertTrue(csv.contains("'=SOMA(1),\"x,y\""));
        assertTrue(csv.contains("\"linha\nnova\",\"aspas \"\"duplas\"\"\""));
        assertTrue(csv.contains("ação ✓ ç"));
        assertTrue(csv.contains("só uma\r\n"));
    }

    @Test
    void csvWithSeveralSectionsKeepsTitles() {
        var r = Report.of("T", List.of(), Report.table("S1", List.of("x"), List.of(List.of("1"))), Report.table("S2", List.of("y"), List.of(List.of("2"))));
        String csv = ReportWriter.render(r, ReportFormat.CSV);
        assertTrue(csv.contains("S1\r\nx\r\n1\r\n"));
        assertTrue(csv.contains("S2\r\ny\r\n2\r\n"));
    }

    @Test
    void jsonKeepsStructureAndMissingCells() throws Exception {
        String json = ReportWriter.render(R, ReportFormat.JSON);
        var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
        assertEquals("Título | com <tag>", node.get("titulo").asText());
        assertEquals(4, node.get("secoes").get(0).get("total").asInt());
        assertEquals("", node.get("secoes").get(0).get("registros").get(3).get("b").asText());
        assertEquals("x,y", node.get("secoes").get(0).get("registros").get(0).get("b").asText());
    }

    @Test
    void txtAndMarkdown() {
        String txt = ReportWriter.render(R, ReportFormat.TXT);
        assertTrue(txt.contains("Seção"));
        assertTrue(txt.contains("linha nova"));
        String md = ReportWriter.render(R, ReportFormat.MARKDOWN);
        assertTrue(md.startsWith("# Título \\| com &lt;tag&gt;"));
        assertTrue(md.contains("| a | b |"));
        assertTrue(md.contains("\\|pipe\\|"));
        assertFalse(md.contains("linha\nnova"));
        assertTrue(md.contains("linha nova"));
    }

    @Test
    void emptyReportsRenderInEveryFormat() {
        var empty = Report.of("Vazio", List.of(), Report.table("S", List.of("a"), List.of()));
        assertTrue(empty.isEmpty());
        for (ReportFormat f : ReportFormat.values()) assertFalse(ReportWriter.render(empty, f).isBlank(), f.name());
        assertTrue(ReportWriter.render(empty, ReportFormat.MARKDOWN).contains("Sem registros"));
        assertTrue(ReportWriter.render(empty, ReportFormat.TXT).contains("(sem registros)"));
    }

    @Test
    void writesUtf8AtomicallyAndFormatFromName() throws Exception {
        Path dir = TempDirs.create();
        try {
            Path f = dir.resolve("r.md");
            ReportWriter.write(f, R, ReportFormat.MARKDOWN);
            assertEquals(ReportWriter.render(R, ReportFormat.MARKDOWN), new String(Files.readAllBytes(f), StandardCharsets.UTF_8));
            assertEquals(ReportFormat.JSON, ReportFormat.fromFileName("X.JSON").orElseThrow());
            assertEquals(ReportFormat.MARKDOWN, ReportFormat.fromFileName("a.md").orElseThrow());
            assertTrue(ReportFormat.fromFileName("a.exe").isEmpty());
        } finally {
            TempDirs.cleanup(dir);
        }
    }

    @Test
    void reportBuildersHandleMissingFieldsAndContainNoSecrets() {
        var u = new GitHubUser(1, "ana", null, null, null, null, null, null, null, null, null, null, null, null, null);
        var rep = Reports.profile(u);
        String all = ReportWriter.render(rep, ReportFormat.JSON);
        assertTrue(all.contains("\"seguidores\"") || all.contains("seguidores"));
        assertFalse(all.toLowerCase().contains("token"));
        var repo = new RepoInfo(1, "r", "ana/r", 1, "ana", null, null, false, false, "public", null, null, null, null, null, Instant.parse("2025-01-01T00:00:00Z"), null, null, "main");
        String csv = ReportWriter.render(Reports.repositories("ana", List.of(repo), false), ReportFormat.CSV);
        assertTrue(csv.contains("r,,,,original,não,2025-01-01T00:00:00Z,"));
        assertTrue(ReportWriter.render(Reports.repositories("ana", List.of(repo), false), ReportFormat.TXT).contains("parcial"));
        var langs = Reports.languages("ana", List.of(repo), true);
        assertTrue(ReportWriter.render(langs, ReportFormat.CSV).contains("sem linguagem principal"));
        var summary = Reports.summary(u, null, false, 0, null);
        String sTxt = ReportWriter.render(summary, ReportFormat.TXT);
        assertTrue(sTxt.contains("nenhuma"));
        assertTrue(sTxt.contains("Repositórios não coletados"));
    }
}
