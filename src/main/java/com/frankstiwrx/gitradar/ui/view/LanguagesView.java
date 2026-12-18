package com.frankstiwrx.gitradar.ui.view;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.analytics.LanguageAnalytics;
import com.frankstiwrx.gitradar.analytics.LanguageAnalytics.BytesDistribution;
import com.frankstiwrx.gitradar.analytics.LanguageAnalytics.PrimaryDistribution;
import com.frankstiwrx.gitradar.model.LanguageBreakdown;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.service.LanguageCollector;
import com.frankstiwrx.gitradar.ui.component.*;
import com.frankstiwrx.gitradar.util.Formatters;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.Node;
import javafx.scene.chart.PieChart;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.*;
import java.util.function.Function;

/** Tela de linguagens. Distingue: nº de repositórios por linguagem principal, bytes e percentual de bytes. */
public final class LanguagesView extends ScreenFrame {

    /** Estado necessário para exibir a análise (fornecido pelo controller). */
    public record Model(String login, List<RepoInfo> repos, boolean reposComplete, String reposIncompleteReason,
                        Map<Long, LanguageBreakdown> perRepo, LanguageCollector.Result lastRun,
                        int estimatedRequests, Integer remainingApi) {
    }

    public record Actions(java.util.function.BiConsumer<Boolean, Boolean> startDetailed, Runnable cancel, Runnable refresh) {
    }

    private final String all = I18n.t("languages_view.all");

    private final Actions actions;
    private final CheckBox includeForks = new CheckBox(I18n.t("languages_view.incluir_forks"));
    private final CheckBox includeArchived = new CheckBox(I18n.t("languages_view.incluir_arquivados"));
    private final ComboBox<String> filter = new ComboBox<>();
    private final VBox content = new VBox(16);
    private final ScrollPane scroll = new ScrollPane(content);
    private final VBox progressHost = new VBox();
    private ProgressPanel progress;
    private Model model;
    private boolean updating;

    public LanguagesView(Actions actions) {
        super(I18n.t("common.linguagens"));
        this.actions = actions;
        includeForks.setSelected(false);
        includeArchived.setSelected(true);
        includeForks.setOnAction(e -> render());
        includeArchived.setOnAction(e -> render());
        filter.setPrefWidth(200);
        filter.valueProperty().addListener((o, a, b) -> {
            if (!updating) {
                render();
            }
        });
        Button refresh = new Button(I18n.t("languages_view.atualizar_repositorios"));
        refresh.setOnAction(e -> actions.refresh().run());
        actions().getChildren().add(refresh);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        showNoProfile();
    }

    public void showNoProfile() {
        setSubtitle("");
        showEmpty(I18n.t("common.nenhum_perfil_selecionado"), I18n.t("languages_view.consulte_um_perfil_no_dashboard"));
    }

    public void showFailure(String title, String text) {
        showError(Banner.Level.ERROR, title, text);
    }

    public void showModel(Model m) {
        this.model = m;
        setSubtitle("@" + m.login());
        updating = true;
        String current = filter.getValue();
        List<String> opts = new ArrayList<>();
        opts.add(all);
        Set<String> langs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        m.repos().forEach(r -> {
            if (r.language() != null && !r.language().isBlank()) langs.add(r.language());
            LanguageBreakdown lb = m.perRepo().get(r.id());
            if (lb != null) langs.addAll(lb.bytesByLanguage().keySet());
        });
        opts.addAll(langs);
        filter.setItems(FXCollections.observableArrayList(opts));
        filter.setValue(current != null && opts.contains(current) ? current : all);
        updating = false;
        render();
        showContent(scroll);
    }

    /** Atualiza o progresso (thread da interface). Null remove o painel. */
    public void showProgress(Integer done, Integer total, String message, Runnable onCancel) {
        progressHost.getChildren().clear();
        if (done == null) {
            progress = null;
            return;
        }
        progress = new ProgressPanel(I18n.t("languages_view.analise_detalhada_em_andamento"), onCancel);
        progress.update(done, total, message);
        progressHost.getChildren().add(progress);
    }

    public void updateProgress(int done, int total, String message) {
        if (progress != null) {
            progress.update(done, total, message);
        }
    }

    private void render() {
        if (model == null) {
            return;
        }
        Model m = model;
        List<RepoInfo> scoped = com.frankstiwrx.gitradar.analytics.RepoAnalytics.scope(m.repos(),
                includeForks.isSelected(), includeArchived.isSelected());
        content.getChildren().clear();
        if (!m.reposComplete()) {
            content.getChildren().add(new Banner(Banner.Level.WARN, I18n.t("languages_view.lista_de_repositorios_incompleta"),
                    I18n.t("languages_view.partial_note", m.reposIncompleteReason() == null ? "" : m.reposIncompleteReason())));
        }
        HBox toggles = new HBox(16, includeForks, includeArchived, new Label(I18n.t("languages_view.filtrar_por_linguagem")), filter);
        toggles.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        content.getChildren().add(toggles);

        // (1) Repositórios por linguagem principal
        PrimaryDistribution pd = LanguageAnalytics.primary(scoped);
        content.getChildren().add(primarySection(pd));

        // (2) e (3) Bytes e percentual de bytes
        content.getChildren().add(progressHost);
        content.getChildren().add(bytesSection(m, scoped));

        // Detalhamento por repositório
        content.getChildren().add(detailTable(m, scoped));
    }

    private Node primarySection(PrimaryDistribution pd) {
        VBox box = new VBox(10);
        Label note = new Label(I18n.t("languages_view.conta_repositorios_cuja_linguagem_principal"));
        note.getStyleClass().add("note");
        box.getChildren().add(note);
        if (pd.total() == 0) {
            box.getChildren().add(note(I18n.t("languages_view.nenhum_repositorio_no_escopo_selecionado")));
            return new SectionCard(I18n.t("languages_view.1_repositorios_por_linguagem_principal"), box);
        }
        List<BarList.Row> rows = new ArrayList<>();
        pd.counts().forEach((l, c) -> rows.add(new BarList.Row(l, c, I18n.t("languages_view.repo_count_pct", c, pct(c, pd.total())))));
        if (pd.withoutLanguage() > 0) {
            rows.add(new BarList.Row(I18n.t("common.sem_linguagem_detectada"), pd.withoutLanguage(),
                    I18n.t("languages_view.repo_count_pct", pd.withoutLanguage(), pct(pd.withoutLanguage(), pd.total()))));
        }
        BarList bars = new BarList(rows.stream().limit(15).toList(), "bar-blue");
        PieChart pie = pie(pd.counts(), v -> (double) v, pd.withoutLanguage());
        HBox row = new HBox(24, bars, pie);
        HBox.setHgrow(bars, Priority.ALWAYS);
        box.getChildren().add(row);
        if (rows.size() > 15) {
            box.getChildren().add(note(I18n.t("languages_view.showing_top15", rows.size())));
        }
        return new SectionCard(I18n.t("languages_view.1_repositorios_por_linguagem_principal"), box);
    }

    private Node bytesSection(Model m, List<RepoInfo> scoped) {
        VBox box = new VBox(10);
        Label warn = new Label(I18n.t("languages_view.bytes_warn"));
        warn.getStyleClass().add("note");
        warn.setWrapText(true);
        box.getChildren().add(warn);

        BytesDistribution bd = LanguageAnalytics.bytes(scoped, m.perRepo());
        int toFetch = (int) scoped.stream().filter(r -> !m.perRepo().containsKey(r.id())).count();
        if (bd.reposAnalyzed() == 0) {
            String rem = m.remainingApi() == null ? I18n.t("languages_view.limite_restante_desconhecido_nenhuma_consulta")
                    : I18n.t("languages_view.remaining_requests", m.remainingApi());
            box.getChildren().add(note(I18n.t("languages_view.detail_needs", m.estimatedRequests(), rem)));
        } else {
            StatusChip chip = bd.complete()
                    ? new StatusChip(I18n.t("languages_view.chip_complete", bd.reposAnalyzed()), StatusChip.Kind.OK)
                    : new StatusChip(I18n.t("languages_view.chip_partial", bd.reposAnalyzed(), bd.reposRequested()), StatusChip.Kind.WARN);
            box.getChildren().add(chip);
            if (!bd.complete()) {
                String why = "";
                if (m.lastRun() != null) {
                    why = switch (m.lastRun().stopReason()) {
                        case RATE_LIMIT -> I18n.t("languages_view.interrompida_limite_de_requisicoes_da");
                        case CANCELLED -> I18n.t("languages_view.interrompida_cancelada");
                        case ERRORS -> I18n.t("languages_view.interrompida_erros_consecutivos");
                        case NONE -> "";
                    };
                }
                box.getChildren().add(note(I18n.t("languages_view.partial_totals", why,
                        m.lastRun() != null && !m.lastRun().failed().isEmpty() ? I18n.t("languages_view.failed_list", String.join(", ", m.lastRun().failed())) : "")));
            }
            if (bd.totalBytes() == 0) {
                box.getChildren().add(note(I18n.t("languages_view.nenhum_byte_de_linguagem_detectado")));
            } else {
                List<BarList.Row> rows = bd.bytes().entrySet().stream().limit(15)
                        .map(e -> new BarList.Row(e.getKey(), e.getValue(), human(e.getValue()) + " · " + pct(e.getValue(), bd.totalBytes()))).toList();
                BarList bars = new BarList(rows, "bar-green");
                PieChart pie = pie(bd.bytes(), v -> (double) v, 0);
                HBox row = new HBox(24, bars, pie);
                HBox.setHgrow(bars, Priority.ALWAYS);
                box.getChildren().addAll(row, note(I18n.t("languages_view.total_analyzed", human(bd.totalBytes()))));
            }
        }
        if (toFetch > 0) {
            Button start = new Button(bd.reposAnalyzed() == 0 ? I18n.t("languages_view.iniciar_analise_detalhada") : I18n.t("languages_view.continuar_analise_detalhada"));
            start.getStyleClass().add("button-primary");
            start.setOnAction(e -> actions.startDetailed().accept(includeForks.isSelected(), includeArchived.isSelected()));
            box.getChildren().add(start);
        }
        return new SectionCard(I18n.t("languages_view.2_bytes_por_linguagem_3"), box);
    }

    private Node detailTable(Model m, List<RepoInfo> scoped) {
        String lang = filter.getValue();
        List<RepoInfo> repos = lang == null || lang.equals(all) ? scoped : LanguageAnalytics.reposUsing(lang, scoped, m.perRepo());
        TableView<RepoInfo> table = new TableView<>(FXCollections.observableArrayList(repos));
        table.setPlaceholder(new Label(I18n.t("languages_view.nenhum_repositorio_para_exibir")));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col(I18n.t("common.repositorio"), 200, r -> r.name() + (r.fork() ? I18n.t("languages_view.fork") : "") + (r.archived() ? I18n.t("languages_view.arquivado") : "")));
        table.getColumns().add(col(I18n.t("languages_view.linguagem_principal"), 150, r -> r.language() == null || r.language().isBlank() ? I18n.t("common.sem_linguagem_detectada") : r.language()));
        table.getColumns().add(col(I18n.t("languages_view.bytes_por_linguagem_api"), 400, r -> {
            LanguageBreakdown lb = m.perRepo().get(r.id());
            if (lb == null) return I18n.t("languages_view.nao_analisado");
            if (lb.bytesByLanguage().isEmpty()) return I18n.t("languages_view.nenhuma_linguagem_detectada");
            long total = lb.totalBytes();
            return lb.bytesByLanguage().entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(4)
                    .map(e -> e.getKey() + " " + pct(e.getValue(), total)).reduce((a, b) -> a + " · " + b).orElse("");
        }));
        table.setPrefHeight(Math.min(420, 60 + 34.0 * Math.max(1, repos.size())));
        VBox box = new VBox(8, note(lang == null || lang.equals(all) ? I18n.t("languages_view.showing_repos", repos.size()) : I18n.t("languages_view.showing_repos_lang", repos.size(), lang)), table);
        return new SectionCard(I18n.t("languages_view.detalhamento_por_repositorio"), box);
    }

    private static TableColumn<RepoInfo, String> col(String title, double w, Function<RepoInfo, String> f) {
        TableColumn<RepoInfo, String> c = new TableColumn<>(title);
        c.setPrefWidth(w);
        c.setSortable(false);
        c.setCellValueFactory(cd -> new javafx.beans.property.ReadOnlyStringWrapper(f.apply(cd.getValue())));
        return c;
    }

    private static <V extends Number> PieChart pie(Map<String, V> values, Function<V, Double> num, int none) {
        ObservableList<PieChart.Data> data = FXCollections.observableArrayList();
        int i = 0;
        double others = 0;
        for (var e : values.entrySet()) {
            if (i++ < 7) data.add(new PieChart.Data(e.getKey(), num.apply(e.getValue())));
            else others += num.apply(e.getValue());
        }
        if (none > 0) others += none;
        if (others > 0) data.add(new PieChart.Data(none > 0 && i <= 7 ? I18n.t("languages_view.sem_linguagem") : I18n.t("languages_view.outras"), others));
        PieChart pie = new PieChart(data);
        pie.setLegendVisible(false);
        pie.setLabelsVisible(false);
        pie.setPrefSize(190, 190);
        pie.setMinSize(190, 190);
        pie.setMaxSize(190, 190);
        return pie;
    }

    private static String pct(long part, long total) {
        var p = LanguageAnalytics.percent(part, total);
        return p.isPresent() ? Formatters.percent(p.getAsDouble(), 1, false) : "-";
    }

    static String human(long bytes) {
        return bytes < 1024 ? bytes + " B" : Formatters.bytes(bytes);
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("note");
        l.setWrapText(true);
        return l;
    }
}
