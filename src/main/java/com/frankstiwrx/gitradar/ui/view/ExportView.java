package com.frankstiwrx.gitradar.ui.view;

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
        SUMMARY("Resumo do perfil", false), PROFILE("Informações do perfil", false), REPOS("Lista de repositórios", false),
        LANGUAGES("Distribuição de linguagens (principal)", false), FOLLOWERS("Seguidores (consulta todas as páginas)", false),
        FOLLOWING("Contas seguidas (consulta todas as páginas)", false), MUTUAL("Conexões mútuas", false),
        NOT_FOLLOWING_BACK("Contas seguidas que não seguem de volta", false), NOT_RECIPROCATED("Seguidores não retribuídos", false),
        EVENTS("Alterações de conexões (eventos)", true), GROWTH("Métricas de crescimento", true), SNAPSHOTS("Snapshots", true);

        private final String label;
        private final boolean usesPeriod;

        Dataset(String label, boolean usesPeriod) {
            this.label = label;
            this.usesPeriod = usesPeriod;
        }

        public String label() { return label; }

        public boolean usesPeriod() { return usesPeriod; }
    }

    public record Request(Dataset dataset, GrowthAnalyzer.Period period, boolean copy) {
    }

    private final ComboBox<Dataset> dataset = new ComboBox<>(FXCollections.observableArrayList(Dataset.values()));
    private final ComboBox<GrowthAnalyzer.Period> period = new ComboBox<>();
    private final Label status = new Label();
    private final Button save = new Button("Salvar arquivo…");
    private final Button copy = new Button("Copiar como texto");

    public ExportView(Consumer<Request> action) {
        super("Exportar relatórios");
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
        Label n = new Label("Formatos: CSV, JSON, TXT e Markdown (UTF-8). Os relatórios contêm apenas dados públicos e do histórico local; "
                + "nunca incluem token nem configurações, e nada é enviado a serviços externos. Dados parciais são sinalizados no relatório.");
        n.setWrapText(true);
        n.getStyleClass().add("note");
        HBox row = new HBox(8, new Label("Conjunto:"), dataset, new Label("Período:"), period);
        row.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(10, row, new HBox(8, save, copy), status, n);
        ScrollPane sp = new ScrollPane(new SectionCard("Gerar relatório", box));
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
        setSubtitle(login == null ? "Nenhum perfil selecionado" : "@" + login);
    }
}
