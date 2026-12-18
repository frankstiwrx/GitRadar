package com.frankstiwrx.gitradar.i18n;

import com.frankstiwrx.gitradar.export.*;
import com.frankstiwrx.gitradar.model.GitHubUser;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReportsI18nTest {

    static final GitHubUser U = new GitHubUser(1, "ana", null, null, null, null, null, null, null, null, null, null, null, null, null);
    static final RepoInfo REPO = new RepoInfo(1, "r", "ana/r", 1, "ana", null, null, false, false, "public", null, null, null, null, null,
            Instant.parse("2025-01-01T00:00:00Z"), null, null, "main");
    static final ObjectMapper M = new ObjectMapper();

    @AfterEach
    void reset() {
        I18n.setLanguage(Language.PT_BR);
    }

    static String render(Language l, ReportFormat f) {
        I18n.setLanguage(l);
        return ReportWriter.render(Reports.repositories("ana", List.of(REPO), false), f);
    }

    @Test
    void titlesAndHeadersFollowTheLanguage() {
        String pt = render(Language.PT_BR, ReportFormat.MARKDOWN);
        String en = render(Language.EN, ReportFormat.MARKDOWN);
        String es = render(Language.ES, ReportFormat.MARKDOWN);
        assertNotEquals(pt, en);
        assertNotEquals(en, es);
        assertTrue(pt.toLowerCase().contains("repositórios"));
        assertTrue(en.toLowerCase().contains("repositories"));
        assertTrue(es.toLowerCase().contains("repositorios"));
        assertFalse(en.toLowerCase().contains("repositórios"));
    }

    @Test
    void csvHeadersAreTranslated() {
        String pt = render(Language.PT_BR, ReportFormat.CSV);
        String en = render(Language.EN, ReportFormat.CSV);
        assertNotEquals(pt.lines().skip(1).findFirst(), en.lines().skip(1).findFirst());
        assertTrue(en.contains("Name") || en.contains("name"));
    }

    @Test
    void jsonStructureAndTechnicalKeysAreIdenticalInEveryLanguage() throws Exception {
        List<List<String>> shapes = new ArrayList<>();
        for (Language l : Language.values()) {
            JsonNode n = M.readTree(render(l, ReportFormat.JSON));
            List<String> keys = new ArrayList<>();
            n.fieldNames().forEachRemaining(keys::add);
            n.path("secoes").forEach(s -> {
                s.fieldNames().forEachRemaining(keys::add);
                JsonNode first = s.path("registros").path(0);
                first.fieldNames().forEachRemaining(keys::add);
            });
            shapes.add(keys);
        }
        assertFalse(shapes.get(0).isEmpty());
        assertEquals(shapes.get(0), shapes.get(1));
        assertEquals(shapes.get(0), shapes.get(2));
        assertTrue(shapes.get(0).contains("secoes"));
    }

    @Test
    void profileReportKeepsStableRecordFieldsInJson() throws Exception {
        I18n.setLanguage(Language.EN);
        String json = ReportWriter.render(Reports.profile(U), ReportFormat.JSON);
        JsonNode rows = M.readTree(json).path("secoes").path(0).path("registros");
        assertTrue(rows.size() > 3);
        for (JsonNode r : rows) {
            assertTrue(r.has("campo"), "chave técnica 'campo' preservada");
            assertTrue(r.has("valor"), "chave técnica 'valor' preservada");
        }
    }

    @Test
    void numbersInStructuredFormatsDoNotDependOnTheLanguage() throws Exception {
        I18n.setLanguage(Language.PT_BR);
        String a = ReportWriter.render(Reports.profile(U), ReportFormat.JSON);
        I18n.setLanguage(Language.EN);
        String b = ReportWriter.render(Reports.profile(U), ReportFormat.JSON);
        assertEquals(M.readTree(a).path("secoes").path(0).path("registros").path(0).path("campo").asText().isEmpty(),
                M.readTree(b).path("secoes").path(0).path("registros").path(0).path("campo").asText().isEmpty());
        assertFalse(b.contains("1,234"));
    }

    @Test
    void everyFormatRendersInEveryLanguage() {
        for (Language l : Language.values()) {
            for (ReportFormat f : ReportFormat.values()) {
                assertFalse(render(l, f).isBlank(), l + "/" + f);
            }
        }
    }
}
