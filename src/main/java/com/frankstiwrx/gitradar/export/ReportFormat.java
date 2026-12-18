package com.frankstiwrx.gitradar.export;

import com.frankstiwrx.gitradar.i18n.I18n;
import java.util.Locale;
import java.util.Optional;

/** Formatos de exportação suportados. */
public enum ReportFormat {
    CSV("csv", "CSV"), JSON("json", "JSON"), TXT("txt", I18n.t("report_format.texto")), MARKDOWN("md", "Markdown");

    private final String extension;
    private final String label;

    ReportFormat(String extension, String label) {
        this.extension = extension;
        this.label = label;
    }

    public String extension() {
        return extension;
    }

    public String label() {
        return label;
    }

    public static Optional<ReportFormat> fromFileName(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        for (ReportFormat f : values()) if (n.endsWith("." + f.extension)) return Optional.of(f);
        return Optional.empty();
    }
}
