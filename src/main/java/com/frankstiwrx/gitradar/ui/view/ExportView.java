package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.GrowthAnalyzer;
import com.frankstiwrx.gitradar.ui.component.*;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

import java.time.Instant;
import java.util.function.Consumer;

/** Central de relatórios: escolhe o conjunto de dados, o período e salva ou copia. */
public final class ExportView extends ScreenFrame {

    public enum Dataset {
        SUMMARY("export_view.resumo_do_perfil", false), PROFILE("export_view.informacoes_do_perfil", false), REPOS("export_view.lista_de_repositorios", false),
        LANGUAGES("export_view.distribuicao_de_linguagens_principal", false), FOLLOWERS("export_view.seguidores_consulta_todas_as_paginas", false),
        FOLLOWING("export_view.contas_seguidas_consulta_todas_as", false), MUTUAL("common.conexoes_mutuas", false),
        NOT_FOLLOWING_BACK("export_view.contas_seguidas_que_nao_seguem", false), NOT_RECIPROCATED("export_view.seguidores_nao_retribuidos", false),
        EVENTS("export_view.alteracoes_de_conexoes_eventos", true), GROWTH("export_view.metricas_de_crescimento", true), SNAPSHOTS("common.snapshots", true);

        private final String label;
        private final boolean usesPeriod;

        Dataset(String label, boolean usesPeriod) {
            this.label = label;
            this.usesPeriod = usesPeriod;
        }

        public String label() { return I18n.t(label); }

        public boolean usesPeriod() { return usesPeriod; }
    }

    public record Request(Dataset dataset, GrowthAnalyzer.Period period, boolean copy) {
    }

    private final ComboBox<Dataset> dataset = new ComboBox<>(FXCollections.observableArrayList(Dataset.values()));
    private final ComboBox<GrowthAnalyzer.Period> period = new ComboBox<>();
    private final Label status = new Label();
    private final Button save = new Button(I18n.t("export_view.salvar_arquivo"));
    private final Button copy = new Button(I18n.t("export_view.copiar_como_texto"));

    public ExportView(Consumer<Request> action) {
        super(I18n.t("export_view.exportar_relatorios"));
        dataset.setConverter(new StringConverter<>() {
            public String toString(Dataset d) { return d == null ? "" : d.label(); }
            public Dataset fromString(String s) { return null; }
        });
        dataset.setValue(Dataset.SUMMARY);
        period.setConverter(new StringConverter<>() {
            public String toString(GrowthAnalyzer.Period p) { return p == null ? "" : p.label(); }
            public GrowthAnalyzer.Period fromString(String s) { return null; }
        });
        period.getItems().addAll(GrowthAnalyzer.presets(Instant.now()));
        period.setValue(period.getItems().get(5));
        period.setDisable(true);
        dataset.valueProperty().addListener((o, a, b) -> period.setDisable(b == null || !b.usesPeriod()));
        save.getStyleClass().add("button-primary");
        save.setMinWidth(Region.USE_PREF_SIZE);
        copy.setMinWidth(Region.USE_PREF_SIZE);
        save.setOnAction(e -> action.accept(request(false)));
        copy.setOnAction(e -> action.accept(request(true)));
        status.getStyleClass().add("note");
        status.setWrapText(true);
        Label n = new Label(I18n.t("export_view.note"));
        n.setWrapText(true);
        n.getStyleClass().add("note");
        javafx.scene.layout.FlowPane row = new javafx.scene.layout.FlowPane(8, 8, new Label(I18n.t("export_view.conjunto")), dataset, new Label(I18n.t("common.periodo")), period);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        row.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(10, row, new HBox(8, save, copy), status, n);
        ScrollPane sp = new ScrollPane(new SectionCard(I18n.t("export_view.gerar_relatorio"), box));
        sp.setFitToWidth(true);
        showContent(sp);
    }

    private Request request(boolean copy) {
        var p = period.getValue();
        return new Request(dataset.getValue(), p == null ? GrowthAnalyzer.Period.all(Instant.now()) : GrowthAnalyzer.presets(Instant.now()).get(period.getItems().indexOf(p)), copy);
    }

    public void setBusy(boolean busy, String text) {
        save.setDisable(busy);
        copy.setDisable(busy);
        status.setText(text == null ? "" : text);
    }

    public void setSubtitleLogin(String login) {
        setSubtitle(login == null ? I18n.t("common.nenhum_perfil_selecionado") : "@" + login);
    }
}
