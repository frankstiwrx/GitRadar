package com.frankstiwrx.gitradar.export;

import java.util.List;

/** Relatório neutro (título, observações e tabelas) renderizável em CSV, JSON, TXT e Markdown. */
public record Report(String title, List<String> notes, List<Section> sections) {

    /**
     * Tabela do relatório. {@code keys} são os nomes técnicos estáveis (usados como chaves no JSON);
     * {@code columns} são os rótulos de apresentação (traduzidos) usados em CSV, TXT e Markdown.
     */
    public record Section(String title, List<String> keys, List<String> columns, List<List<String>> rows) {
        public Section(String title, List<String> columns, List<List<String>> rows) {
            this(title, columns, columns, rows);
        }
    }

    public static Report of(String title, List<String> notes, Section... sections) {
        return new Report(title, notes, List.of(sections));
    }

    public static Section table(String title, List<String> columns, List<List<String>> rows) {
        return new Section(title, columns, rows);
    }

    public static Section table(String title, List<String> keys, List<String> columns, List<List<String>> rows) {
        return new Section(title, keys, columns, rows);
    }

    public boolean isEmpty() {
        return sections.stream().allMatch(s -> s.rows().isEmpty());
    }
}
