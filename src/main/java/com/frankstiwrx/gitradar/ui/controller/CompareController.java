package com.frankstiwrx.gitradar.ui.controller;

import com.frankstiwrx.gitradar.analytics.ProfileComparator.Result;
import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.export.ComparisonExporter;
import com.frankstiwrx.gitradar.service.ComparisonService;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.ui.component.Banner;
import com.frankstiwrx.gitradar.ui.view.CompareView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.stage.FileChooser;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.Executor;

/** Coordena a comparação de perfis fora da thread gráfica (uma comparação por vez, cancelável). */
public final class CompareController {

    private final ComparisonService service;
    private final ProfileContext context;
    private final Executor worker;
    private final CompareView view;
    private CancellationToken current;

    public CompareController(ComparisonService service, ProfileContext context, Executor worker) {
        this.service = service;
        this.context = context;
        this.worker = worker;
        this.view = new CompareView(new CompareView.Actions(this::compare, this::cancel, this::export));
    }

    public Node root() {
        return view;
    }

    public void onShow() {
        if (context.current() != null) view.prefill(context.current().login());
    }

    private void cancel() {
        if (current != null) current.cancel();
    }

    private void compare(CompareView.CompareRequest req) {
        if (current != null) return;
        if (req.logins().size() < 2) {
            view.showMessage(Banner.Level.WARN, "Informe ao menos dois perfis", "Preencha os campos Perfil A e Perfil B.");
            return;
        }
        CancellationToken token = CancellationToken.create();
        current = token;
        view.setBusy(true);
        view.showBusy("Consultando perfis" + (req.connections() ? " e listas de conexões" : "") + "…");
        worker.execute(() -> {
            try {
                Result r = service.compare(req.logins(), req.connections(), token);
                Platform.runLater(() -> view.showResult(r));
            } catch (com.frankstiwrx.gitradar.exception.OperationCancelledException e) {
                Platform.runLater(() -> view.showMessage(Banner.Level.INFO, "Comparação cancelada", "Nenhum dado foi alterado."));
            } catch (RuntimeException e) {
                Platform.runLater(() -> view.showMessage(Banner.Level.ERROR, "Não foi possível comparar", String.valueOf(e.getMessage())));
            } finally {
                Platform.runLater(() -> {
                    current = null;
                    view.setBusy(false);
                });
            }
        });
    }

    private void export(String format, Result r) {
        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar comparação");
        fc.setInitialFileName("comparacao." + format);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(format.toUpperCase(), "*." + format));
        var file = fc.showSaveDialog(view.getScene().getWindow());
        if (file == null) return;
        worker.execute(() -> {
            try {
                String content = format.equals("csv") ? ComparisonExporter.csv(r) : ComparisonExporter.json(r);
                Files.writeString(file.toPath(), content, StandardCharsets.UTF_8);
                Platform.runLater(() -> view.showMessage(Banner.Level.INFO, "Exportação concluída", "Arquivo gravado em " + file));
            } catch (Exception e) {
                Platform.runLater(() -> view.showMessage(Banner.Level.ERROR, "Não foi possível exportar", e.getMessage()));
            }
        });
    }
}
