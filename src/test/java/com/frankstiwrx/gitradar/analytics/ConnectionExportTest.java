package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.export.ConnectionExporter;
import com.frankstiwrx.gitradar.export.CsvWriter;
import com.frankstiwrx.gitradar.model.AccountRef;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConnectionExportTest {

    @Test
    void csvEscapesAndNeutralizesFormulas() {
        assertEquals("a", CsvWriter.escape("a"));
        assertEquals("\"a,b\"", CsvWriter.escape("a,b"));
        assertEquals("\"he said \"\"hi\"\"\"", CsvWriter.escape("he said \"hi\""));
        assertEquals("\"l1\nl2\"", CsvWriter.escape("l1\nl2"));
        assertEquals("'=CMD()", CsvWriter.escape("=CMD()"));
        assertEquals("'+1", CsvWriter.escape("+1"));
        assertEquals("'@x", CsvWriter.escape("@x"));
        assertEquals("'-1", CsvWriter.escape("-1"));
        assertEquals("", CsvWriter.escape(null));
    }

    @Test
    void connectionCsvAndJson(@TempDir Path dir) throws Exception {
        var list = List.of(new AccountRef(7, "ana", null, "https://github.com/ana", "User"),
                new AccountRef(8, "=bad", null, null, null));
        String csv = ConnectionExporter.csv(list);
        assertTrue(csv.startsWith("﻿id,username,url,tipo\r\n"));
        assertTrue(csv.contains("7,ana,https://github.com/ana,User"));
        assertTrue(csv.contains("8,'=bad,https://github.com/=bad,"));
        String json = ConnectionExporter.json("x", "Seguidores", list);
        assertTrue(json.contains("\"total\" : 2") && json.contains("\"id\" : 7"));
        Path f = dir.resolve("o.csv");
        ConnectionExporter.write(f, csv);
        assertEquals(csv, Files.readString(f));
    }
}
