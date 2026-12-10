package com.frankstiwrx.gitradar.export;

import java.util.List;

/** Geração de CSV (RFC 4180) com proteção contra injeção de fórmulas em planilhas. */
public final class CsvWriter {

    private CsvWriter() {
    }

    public static String toCsv(List<String> header, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        line(sb, header);
        rows.forEach(r -> line(sb, r));
        return sb.toString();
    }

    private static void line(StringBuilder sb, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(escape(cells.get(i)));
        }
        sb.append("\r\n");
    }

    /** Neutraliza células iniciadas por = + - @ TAB CR (fórmulas) e aplica aspas quando necessário. */
    public static String escape(String value) {
        String v = value == null ? "" : value;
        if (!v.isEmpty()) {
            char c = v.charAt(0);
            if (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') {
                v = "'" + v;
            }
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            v = "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }
}
