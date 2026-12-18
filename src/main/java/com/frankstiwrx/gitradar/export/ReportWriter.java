package com.frankstiwrx.gitradar.export;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.frankstiwrx.gitradar.exception.StorageException;
import com.frankstiwrx.gitradar.storage.AtomicFiles;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

/**
 * Renderização única de relatórios. Todos os formatos usam UTF-8. CSV neutraliza fórmulas e trata delimitadores,
 * aspas e quebras de linha; Markdown escapa barras verticais e quebras de linha. Não há dependência de configurações
 * ou credenciais: apenas o conteúdo do {@link Report} é escrito.
 */
public final class ReportWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private static final String BOM = "﻿";

    private ReportWriter() {
    }

    public static String render(Report r, ReportFormat f) {
        try {
            return switch (f) {
                case CSV -> csv(r);
                case JSON -> json(r);
                case TXT -> txt(r);
                case MARKDOWN -> markdown(r);
            };
        } catch (IOException e) {
            throw new StorageException(I18n.t("report_writer.nao_foi_possivel_gerar_o"), e);
        }
    }

    /** Grava de forma atômica, em UTF-8. */
    public static void write(Path file, Report r, ReportFormat f) {
        AtomicFiles.write(file, render(r, f).getBytes(StandardCharsets.UTF_8));
    }

    static String csv(Report r) {
        if (r.sections().size() == 1) {
            var s = r.sections().get(0);
            return BOM + CsvWriter.toCsv(s.columns(), s.rows());
        }
        StringBuilder sb = new StringBuilder(BOM);
        for (var s : r.sections()) {
            sb.append(CsvWriter.escape(s.title())).append("\r\n");
            sb.append(CsvWriter.toCsv(s.columns(), s.rows())).append("\r\n");
        }
        return sb.toString();
    }

    static String json(Report r) throws IOException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("titulo", r.title());
        root.put("observacoes", r.notes());
        List<Object> secs = new ArrayList<>();
        for (var s : r.sections()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("titulo", s.title());
            m.put("total", s.rows().size());
            List<Object> rows = new ArrayList<>();
            for (var row : s.rows()) {
                Map<String, Object> o = new LinkedHashMap<>();
                for (int i = 0; i < s.keys().size(); i++) o.put(s.keys().get(i), i < row.size() ? row.get(i) : "");
                rows.add(o);
            }
            m.put("registros", rows);
            secs.add(m);
        }
        root.put("secoes", secs);
        return MAPPER.writeValueAsString(root);
    }

    static String txt(Report r) {
        StringBuilder sb = new StringBuilder(r.title()).append("\n").append("=".repeat(Math.max(3, r.title().length()))).append("\n");
        r.notes().forEach(n -> sb.append(n).append("\n"));
        for (var s : r.sections()) {
            sb.append("\n").append(s.title()).append("\n").append("-".repeat(Math.max(3, s.title().length()))).append("\n");
            if (s.rows().isEmpty()) {
                sb.append(I18n.t("report_writer.sem_registros"));
                continue;
            }
            int[] w = new int[s.columns().size()];
            for (int i = 0; i < w.length; i++) {
                w[i] = oneLine(s.columns().get(i)).length();
                for (var row : s.rows()) if (i < row.size()) w[i] = Math.min(48, Math.max(w[i], oneLine(row.get(i)).length()));
            }
            line(sb, s.columns(), w);
            for (var row : s.rows()) line(sb, row, w);
        }
        return sb.toString();
    }

    private static void line(StringBuilder sb, List<String> cells, int[] w) {
        for (int i = 0; i < w.length; i++) {
            String c = i < cells.size() ? oneLine(cells.get(i)) : "";
            if (c.length() > 48) c = c.substring(0, 45) + "...";
            sb.append(c).append(" ".repeat(Math.max(0, w[i] - c.length())));
            if (i < w.length - 1) sb.append("  ");
        }
        sb.append("\n");
    }

    static String markdown(Report r) {
        StringBuilder sb = new StringBuilder("# ").append(md(r.title())).append("\n\n");
        r.notes().forEach(n -> sb.append("> ").append(md(oneLine(n))).append("\n>\n"));
        if (!r.notes().isEmpty()) sb.append("\n");
        for (var s : r.sections()) {
            sb.append("## ").append(md(s.title())).append("\n\n");
            if (s.rows().isEmpty()) {
                sb.append(I18n.t("report_writer.sem_registros_2"));
                continue;
            }
            sb.append("| ").append(String.join(" | ", s.columns().stream().map(c -> md(oneLine(c))).toList())).append(" |\n");
            sb.append("|").append(" --- |".repeat(s.columns().size())).append("\n");
            for (var row : s.rows()) {
                List<String> cells = new ArrayList<>();
                for (int i = 0; i < s.columns().size(); i++) cells.add(md(oneLine(i < row.size() ? row.get(i) : "")));
                sb.append("| ").append(String.join(" | ", cells)).append(" |\n");
            }
            sb.append("\n");
        }
        return sb.toString();
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
    }

    private static String md(String s) {
        return (s == null ? "" : s).replace("\\", "\\\\").replace("|", "\\|").replace("<", "&lt;").replace(">", "&gt;")
                .replace("*", "\\*").replace("_", "\\_").replace("`", "\\`");
    }
}
