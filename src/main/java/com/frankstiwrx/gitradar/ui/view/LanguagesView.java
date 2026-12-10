package com.frankstiwrx.gitradar.ui.view;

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

    private static final String ALL = "Todas as linguagens";

    private final Actions actions;
    private final CheckBox includeForks = new CheckBox("Incluir forks");
    private final CheckBox includeArchived = new CheckBox("Incluir arquivados");
    private final ComboBox<String> filter = new ComboBox<>();
    private final VBox content = new VBox(16);
    private final ScrollPane scroll = new ScrollPane(content);
    private final VBox progressHost = new VBox();
    private ProgressPanel progress;
    private Model model;
    private boolean updating;

    public LanguagesView(Actions actions) {
        super("Linguagens");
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
        Button refresh = new Button("Atualizar repositórios");
        refresh.setOnAction(e -> actions.refresh().run());
        actions().getChildren().add(refresh);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        showNoProfile();
    }

    public void showNoProfile() {
        setSubtitle("");
        showEmpty("Nenhum perfil selecionado", "Consulte um perfil no Dashboard para analisar suas linguagens.");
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
        opts.add(ALL);
        Set<String> langs = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        m.repos().forEach(r -> {
            if (r.language() != null && !r.language().isBlank()) langs.add(r.language());
            LanguageBreakdown lb = m.perRepo().get(r.id());
            if (lb != null) langs.addAll(lb.bytesByLanguage().keySet());
        });
        opts.addAll(langs);
        filter.setItems(FXCollections.observableArrayList(opts));
        filter.setValue(current != null && opts.contains(current) ? current : ALL);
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
        progress = new ProgressPanel("Análise detalhada em andamento", onCancel);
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
            content.getChildren().add(new Banner(Banner.Level.WARN, "Lista de repositórios incompleta",
                    "As distribuições abaixo são parciais. " + (m.reposIncompleteReason() == null ? "" : m.reposIncompleteReason())));
        }
        HBox toggles = new HBox(16, includeForks, includeArchived, new Label("Filtrar por linguagem:"), filter);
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
        Label note = new Label("Conta repositórios cuja linguagem PRINCIPAL é a indicada. Não considera bytes.");
        note.getStyleClass().add("note");
        box.getChildren().add(note);
        if (pd.total() == 0) {
            box.getChildren().add(note("Nenhum repositório no escopo selecionado."));
            return new SectionCard("1 · Repositórios por linguagem principal", box);
        }
        List<BarList.Row> rows = new ArrayList<>();
        pd.counts().forEach((l, c) -> rows.add(new BarList.Row(l, c, c + " repo(s) · " + pct(c, pd.total()))));
        if (pd.withoutLanguage() > 0) {
            rows.add(new BarList.Row("Sem linguagem detectada", pd.withoutLanguage(),
                    pd.withoutLanguage() + " repo(s) · " + pct(pd.withoutLanguage(), pd.total())));
        }
        BarList bars = new BarList(rows.stream().limit(15).toList(), "bar-blue");
        PieChart pie = pie(pd.counts(), v -> (double) v, pd.withoutLanguage());
        HBox row = new HBox(24, bars, pie);
        HBox.setHgrow(bars, Priority.ALWAYS);
        box.getChildren().add(row);
        if (rows.size() > 15) {
            box.getChildren().add(note("Exibindo as 15 primeiras linguagens de " + rows.size() + "."));
        }
        return new SectionCard("1 · Repositórios por linguagem principal", box);
    }

    private Node bytesSection(Model m, List<RepoInfo> scoped) {
        VBox box = new VBox(10);
        Label warn = new Label("Bytes de código segundo a API do GitHub. Não são linhas de código e não medem "
                + "produtividade nem domínio técnico. O percentual abaixo é a fatia de bytes de cada linguagem.");
        warn.getStyleClass().add("note");
        warn.setWrapText(true);
        box.getChildren().add(warn);

        BytesDistribution bd = LanguageAnalytics.bytes(scoped, m.perRepo());
        int toFetch = (int) scoped.stream().filter(r -> !m.perRepo().containsKey(r.id())).count();
        if (bd.reposAnalyzed() == 0) {
            String rem = m.remainingApi() == null ? "limite restante desconhecido (nenhuma consulta feita ainda)"
                    : m.remainingApi() + " requisições restantes no limite atual";
            box.getChildren().add(note("A análise detalhada exige 1 requisição por repositório: ≈ " + m.estimatedRequests()
                    + " requisição(ões) para o escopo atual; " + rem + ". Ela só inicia quando você pedir."));
        } else {
            StatusChip chip = bd.complete()
                    ? new StatusChip("Completa · " + bd.reposAnalyzed() + " repositório(s)", StatusChip.Kind.OK)
                    : new StatusChip("Parcial · " + bd.reposAnalyzed() + " de " + bd.reposRequested() + " repositório(s)", StatusChip.Kind.WARN);
            box.getChildren().add(chip);
            if (!bd.complete()) {
                String why = "";
                if (m.lastRun() != null) {
                    why = switch (m.lastRun().stopReason()) {
                        case RATE_LIMIT -> " Interrompida: limite de requisições da API.";
                        case CANCELLED -> " Interrompida: cancelada.";
                        case ERRORS -> " Interrompida: erros consecutivos.";
                        case NONE -> "";
                    };
                }
                box.getChildren().add(note("Percentuais e totais são parciais e podem mudar ao concluir a análise." + why
                        + (m.lastRun() != null && !m.lastRun().failed().isEmpty() ? " Falharam: " + String.join(", ", m.lastRun().failed()) + "." : "")));
            }
            if (bd.totalBytes() == 0) {
                box.getChildren().add(note("Nenhum byte de linguagem detectado nos repositórios analisados."));
            } else {
                List<BarList.Row> rows = bd.bytes().entrySet().stream().limit(15)
                        .map(e -> new BarList.Row(e.getKey(), e.getValue(), human(e.getValue()) + " · " + pct(e.getValue(), bd.totalBytes()))).toList();
                BarList bars = new BarList(rows, "bar-green");
                PieChart pie = pie(bd.bytes(), v -> (double) v, 0);
                HBox row = new HBox(24, bars, pie);
                HBox.setHgrow(bars, Priority.ALWAYS);
                box.getChildren().addAll(row, note("Total analisado: " + human(bd.totalBytes()) + " (bytes atribuídos pela API)."));
            }
        }
        if (toFetch > 0) {
            Button start = new Button(bd.reposAnalyzed() == 0 ? "Iniciar análise detalhada" : "Continuar análise detalhada");
            start.getStyleClass().add("button-primary");
            start.setOnAction(e -> actions.startDetailed().accept(includeForks.isSelected(), includeArchived.isSelected()));
            box.getChildren().add(start);
        }
        return new SectionCard("2 · Bytes por linguagem  ·  3 · Percentual de bytes", box);
    }

    private Node detailTable(Model m, List<RepoInfo> scoped) {
        String lang = filter.getValue();
        List<RepoInfo> repos = lang == null || lang.equals(ALL) ? scoped : LanguageAnalytics.reposUsing(lang, scoped, m.perRepo());
        TableView<RepoInfo> table = new TableView<>(FXCollections.observableArrayList(repos));
        table.setPlaceholder(new Label("Nenhum repositório para exibir."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col("Repositório", 200, r -> r.name() + (r.fork() ? " (fork)" : "") + (r.archived() ? " (arquivado)" : "")));
        table.getColumns().add(col("Linguagem principal", 150, r -> r.language() == null || r.language().isBlank() ? "Sem linguagem detectada" : r.language()));
        table.getColumns().add(col("Bytes por linguagem (API)", 400, r -> {
            LanguageBreakdown lb = m.perRepo().get(r.id());
            if (lb == null) return "Não analisado";
            if (lb.bytesByLanguage().isEmpty()) return "Nenhuma linguagem detectada";
            long total = lb.totalBytes();
            return lb.bytesByLanguage().entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(4)
                    .map(e -> e.getKey() + " " + pct(e.getValue(), total)).reduce((a, b) -> a + " · " + b).orElse("");
        }));
        table.setPrefHeight(Math.min(420, 60 + 34.0 * Math.max(1, repos.size())));
        VBox box = new VBox(8, note("Exibindo " + repos.size() + " repositório(s)"
                + (lang == null || lang.equals(ALL) ? "." : " que usam " + lang + ".")), table);
        return new SectionCard("Detalhamento por repositório", box);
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
        if (others > 0) data.add(new PieChart.Data(none > 0 && i <= 7 ? "Sem linguagem" : "Outras", others));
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
        return p.isPresent() ? String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", p.getAsDouble()) : "—";
    }

    static String human(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.forLanguageTag("pt-BR"), "%.1f KB", kb);
        return String.format(Locale.forLanguageTag("pt-BR"), "%.2f MB", kb / 1024.0);
    }

    private static Label note(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("note");
        l.setWrapText(true);
        return l;
    }
}
