package com.frankstiwrx.gitradar.ui;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.i18n.Language;
import com.frankstiwrx.gitradar.app.AppContext;
import com.frankstiwrx.gitradar.app.AppInfo;
import com.frankstiwrx.gitradar.service.ProfileContext;
import com.frankstiwrx.gitradar.service.ProfileDataHub;
import com.frankstiwrx.gitradar.service.ProfileSearch;
import com.frankstiwrx.gitradar.service.LanguageCollector;
import com.frankstiwrx.gitradar.service.SyncService;
import com.frankstiwrx.gitradar.service.EventService;
import com.frankstiwrx.gitradar.storage.JsonEventRepository;
import com.frankstiwrx.gitradar.storage.JsonSnapshotRepository;
import com.frankstiwrx.gitradar.ui.controller.HistoryController;
import com.frankstiwrx.gitradar.ui.controller.SyncController;
import com.frankstiwrx.gitradar.ui.controller.ConnectionsController;
import com.frankstiwrx.gitradar.ui.controller.LanguagesController;
import com.frankstiwrx.gitradar.ui.controller.RepositoriesController;
import com.frankstiwrx.gitradar.ui.component.ApiLimitPanel;
import com.frankstiwrx.gitradar.ui.component.Sidebar;
import com.frankstiwrx.gitradar.ui.controller.DashboardController;
import com.frankstiwrx.gitradar.ui.navigation.Navigator;
import com.frankstiwrx.gitradar.ui.navigation.Route;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Janela principal: menu lateral + área de conteúdo. */
public class GitRadarApplication extends Application {

    private static final List<String> STYLESHEETS = List.of("theme", "scrollbars", "layout", "sidebar",
            "cards", "buttons", "inputs", "tables", "charts", "dialogs", "dashboard");

    /** Contexto entregue por {@link UiLauncher} (Application.launch não aceita parâmetros). */
    static volatile AppContext context;

    private ExecutorService worker;
    private ExecutorService syncWorker;
    private DashboardController dashboard;
    private com.frankstiwrx.gitradar.service.MonitorService monitorService;
    private com.frankstiwrx.gitradar.ui.controller.MonitorController monitorController;
    private Runnable gotoHistory = () -> { };
    private AppContext ctx;
    private Stage stage;
    private ProfileDataHub hub;
    private LanguageCollector languageCollector;
    private JsonSnapshotRepository snapshots;
    private SyncService syncService;
    private EventService eventService;
    private com.frankstiwrx.gitradar.storage.BackupService backupService;
    private com.frankstiwrx.gitradar.config.UserConfig userConfig;
    private ApiLimitPanel apiPanel;
    private ProfileContext profileContext;
    private Navigator navigator;
    private Route dashboardRoute;
    private Route settingsRoute;
    private List<Route> routes;

    public static List<String> stylesheetUrls() {
        return STYLESHEETS.stream()
                .map(n -> GitRadarApplication.class.getResource("/css/" + n + ".css"))
                .map(java.net.URL::toExternalForm)
                .toList();
    }

    @Override
    public void start(Stage stage) {
        AppContext ctx = context;
        this.ctx = ctx;
        worker = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "gitradar-worker");
            t.setDaemon(true);
            return t;
        });

        syncWorker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "gitradar-sync");
            t.setDaemon(true);
            return t;
        });

        hub = new ProfileDataHub(ctx.github(), worker, Clock.systemUTC());
        languageCollector = new LanguageCollector(ctx.github());
        snapshots = new JsonSnapshotRepository(ctx.paths().historyDir());
        syncService = new SyncService(ctx.github(), hub, languageCollector, snapshots, Clock.systemUTC());
        JsonEventRepository eventRepository = new JsonEventRepository(ctx.paths().historyDir());
        eventService = new EventService(snapshots, eventRepository);
        syncService.addAfterSave(snap -> {
            try {
                eventService.process(snap.profileId());
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(GitRadarApplication.class).error("Falha ao derivar eventos", e);
            }
        });
        monitorService = new com.frankstiwrx.gitradar.service.MonitorService(
                new com.frankstiwrx.gitradar.storage.MonitorSettingsStore(ctx.paths().monitorFile()), syncService, ctx.github(),
                new com.frankstiwrx.gitradar.service.NotificationCenter(Clock.systemUTC()), Clock.systemUTC(), java.time.Duration.ofSeconds(30));
        backupService = new com.frankstiwrx.gitradar.storage.BackupService(ctx.paths(), Clock.systemUTC());
        userConfig = new com.frankstiwrx.gitradar.config.UserConfig(ctx.paths().configFile());
        ctx.github().rateLimits().addListener(rl -> Platform.runLater(() -> {
            if (apiPanel != null) apiPanel.update(rl);
        }));
        if (userConfig.getBoolean("backup.auto", true)) {
            worker.execute(() -> {
                try {
                    backupService.createAutoIfDue();
                } catch (RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger(GitRadarApplication.class).warn("Backup automático não realizado: {}", e.getMessage());
                }
            });
        }

        this.stage = stage;
        Scene scene = new Scene(buildRoot(null, null), 1180, 760);
        scene.getStylesheets().addAll(stylesheetUrls());
        stage.setTitle(AppInfo.display());
        for (String icon : List.of("gitradar-32", "gitradar-64", "gitradar-256")) {
            var url = GitRadarApplication.class.getResource("/icons/" + icon + ".png");
            if (url != null) {
                stage.getIcons().add(new javafx.scene.image.Image(url.toExternalForm()));
            }
        }
        stage.setMinWidth(900);
        stage.setMinHeight(600);
        stage.setScene(scene);
        navigator.navigate(dashboardRoute);
        stage.show();
        monitorService.start();
    }

    /** Troca o idioma sem reiniciar: serviços e dados em disco são preservados; apenas as telas são recriadas. */
    private void changeLanguage(Language language) {
        String login = profileContext == null || profileContext.current() == null ? null : profileContext.current().login();
        I18n.setLanguage(language);
        if (monitorController != null) monitorController.shutdown();
        if (dashboard != null) dashboard.shutdown();
        stage.getScene().setRoot(buildRoot(login, "settings"));
        navigator.navigate(settingsRoute);
    }

    private BorderPane buildRoot(String reopenLogin, String unused) {
        AppContext ctx = this.ctx;
        apiPanel = new ApiLimitPanel(ctx.config().token().isPresent());
        ctx.github().rateLimits().core().ifPresent(apiPanel::update);
        ProfileSearch search = new ProfileSearch(ctx.github(), worker, Platform::runLater, Clock.systemUTC());
        profileContext = new ProfileContext();
        SyncController syncController = new SyncController(syncService, syncWorker);
        dashboard = new DashboardController(search, getHostServices(), reopenLogin != null ? reopenLogin : ctx.config().defaultUsername(), profileContext,
                eventService, syncController, worker, () -> gotoHistory.run());
        LanguagesController languages = new LanguagesController(profileContext, hub, languageCollector, worker,
                () -> ctx.github().rateLimits().core().map(rl -> rl.remaining()).orElse(null), getHostServices());
        ConnectionsController connections = new ConnectionsController(profileContext, hub, worker, getHostServices());
        HistoryController history = new HistoryController(profileContext, snapshots, syncController, worker, getHostServices(), eventService);
        com.frankstiwrx.gitradar.ui.controller.ActivityController activity = new com.frankstiwrx.gitradar.ui.controller.ActivityController(profileContext, hub, snapshots, worker, getHostServices());
        com.frankstiwrx.gitradar.ui.controller.CompareController compare = new com.frankstiwrx.gitradar.ui.controller.CompareController(
                new com.frankstiwrx.gitradar.service.ComparisonService(ctx.github(), hub, snapshots), profileContext, worker);
        monitorController = new com.frankstiwrx.gitradar.ui.controller.MonitorController(monitorService, syncWorker);
        com.frankstiwrx.gitradar.ui.controller.ExportController exports = new com.frankstiwrx.gitradar.ui.controller.ExportController(
                profileContext, hub, snapshots, eventService, worker);
        com.frankstiwrx.gitradar.ui.controller.SettingsController settings = new com.frankstiwrx.gitradar.ui.controller.SettingsController(
                ctx.paths(), userConfig, ctx.github(), hub, languageCollector, backupService, monitorService, profileContext, worker,
                ctx.config().token().isPresent(), this::changeLanguage);
        RepositoriesController repositories = new RepositoriesController(profileContext, hub, getHostServices());

        dashboardRoute = new Route("dashboard", I18n.t("common.dashboard"), true);
        routes = List.of(dashboardRoute,
                new Route("repos", I18n.t("common.repositorios"), true),
                new Route("languages", I18n.t("common.linguagens"), true),
                new Route("connections", I18n.t("common.conexoes"), true),
                new Route("history", I18n.t("common.historico"), true),
                new Route("activity", I18n.t("git_radar_application.atividades"), true),
                new Route("compare", I18n.t("common.comparar"), true),
                new Route("monitor", I18n.t("common.monitoramento"), true),
                new Route("export", I18n.t("git_radar_application.relatorios"), true),
                new Route("settings", I18n.t("common.configuracoes"), true));
        settingsRoute = routes.get(9);

        navigator = new Navigator();
        navigator.register(dashboardRoute, dashboard::view);
        navigator.register(routes.get(1), repositories::root, repositories::onShow);
        navigator.register(routes.get(2), languages::root, languages::onShow);
        navigator.register(routes.get(3), connections::root, connections::onShow);
        navigator.register(routes.get(4), history::root, history::onShow);
        navigator.register(routes.get(5), activity::root, activity::onShow);
        navigator.register(routes.get(6), compare::root, compare::onShow);
        navigator.register(routes.get(7), monitorController::root, monitorController::onShow);
        navigator.register(routes.get(8), exports::root, exports::onShow);
        navigator.register(routes.get(9), settings::root, settings::onShow);
        gotoHistory = () -> navigator.navigate(routes.get(4));
        Sidebar sidebar = new Sidebar(routes, navigator::navigate, apiPanel);
        navigator.onChange(sidebar::select);

        BorderPane root = new BorderPane();
        root.getStyleClass().add("app-root");
        root.setLeft(sidebar);
        navigator.host().getStyleClass().add("content-area");
        root.setCenter(navigator.host());
        if (reopenLogin != null) dashboard.reopen(reopenLogin);
        return root;
    }

    @Override
    public void stop() {
        if (monitorService != null) {
            monitorService.shutdown();
        }
        if (monitorController != null) {
            monitorController.shutdown();
        }
        if (dashboard != null) {
            dashboard.shutdown();
        }
        if (syncWorker != null) {
            syncWorker.shutdownNow();
        }
        if (worker != null) {
            worker.shutdownNow();
        }
    }
}
