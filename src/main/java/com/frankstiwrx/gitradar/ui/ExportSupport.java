package com.frankstiwrx.gitradar.ui;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.export.Report;
import com.frankstiwrx.gitradar.export.ReportFormat;
import com.frankstiwrx.gitradar.export.ReportWriter;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.concurrent.Executor;

/** Diálogo único de salvar/copiar relatórios (CSV, JSON, TXT e Markdown). Nada é enviado a serviços externos. */
public final class ExportSupport {

    private ExportSupport() {
    }

    public static void save(Window owner, String baseName, Report report, Executor worker) {
        FileChooser fc = new FileChooser();
        fc.setTitle(I18n.t("export_support.exportar_relatorio"));
        fc.setInitialFileName(baseName + ".csv");
        for (ReportFormat f : ReportFormat.values()) {
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(f.label() + " (*." + f.extension() + ")", "*." + f.extension()));
        }
        File file = fc.showSaveDialog(owner);
        if (file == null) return;
        ReportFormat format = ReportFormat.fromFileName(file.getName()).orElseGet(() -> {
            String d = fc.getSelectedExtensionFilter() == null ? "" : fc.getSelectedExtensionFilter().getDescription();
            for (ReportFormat f : ReportFormat.values()) if (d.contains("*." + f.extension())) return f;
            return ReportFormat.CSV;
        });
        File target = ReportFormat.fromFileName(file.getName()).isPresent() ? file : new File(file.getPath() + "." + format.extension());
        worker.execute(() -> {
            try {
                ReportWriter.write(target.toPath(), report, format);
                Platform.runLater(() -> alert(Alert.AlertType.INFORMATION, owner, I18n.t("export_support.saved", target)));
            } catch (RuntimeException e) {
                Platform.runLater(() -> alert(Alert.AlertType.ERROR, owner, I18n.t("export_support.failed", e.getMessage())));
            }
        });
    }

    public static void copy(Window owner, Report report) {
        ClipboardContent c = new ClipboardContent();
        c.putString(ReportWriter.render(report, ReportFormat.TXT));
        Clipboard.getSystemClipboard().setContent(c);
        alert(Alert.AlertType.INFORMATION, owner, I18n.t("export_support.resumo_copiado_para_a_area"));
    }

    private static void alert(Alert.AlertType type, Window owner, String text) {
        Alert a = new Alert(type, text);
        if (owner != null) a.initOwner(owner);
        a.showAndWait();
    }
}
