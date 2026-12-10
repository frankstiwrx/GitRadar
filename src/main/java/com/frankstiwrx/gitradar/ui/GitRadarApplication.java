package com.frankstiwrx.gitradar.ui;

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

    public static List<String> stylesheetUrls() {
        return STYLESHEETS.stream()
                .map(n -> GitRadarApplication.class.getResource("/css/" + n + ".css"))
                .map(java.net.URL::toExternalForm)
                .toList();
    }

    @Override
    public void start(Stage stage) {
        AppContext ctx = context;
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

        ApiLimitPanel apiPanel = new ApiLimitPanel(ctx.config().token().isPresent());
        ctx.github().rateLimits().addListener(rl -> Platform.runLater(() -> apiPanel.update(rl)));

        ProfileSearch search = new ProfileSearch(ctx.github(), worker, Platform::runLater, Clock.systemUTC());
        ProfileContext profileContext = new ProfileContext();
        ProfileDataHub hub = new ProfileDataHub(ctx.github(), worker, Clock.systemUTC());
        LanguageCollector languageCollector = new LanguageCollector(ctx.github());
        JsonSnapshotRepository snapshots = new JsonSnapshotRepository(ctx.paths().historyDir());
        SyncService syncService = new SyncService(ctx.github(), hub, languageCollector, snapshots, Clock.systemUTC());
        JsonEventRepository eventRepository = new JsonEventRepository(ctx.paths().historyDir());
        EventService eventService = new EventService(snapshots, eventRepository);
        syncService.addAfterSave(snap -> {
            try {
                eventService.process(snap.profileId());
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(GitRadarApplication.class).error("Falha ao derivar eventos", e);
            }
        });
        SyncController syncController = new SyncController(syncService, syncWorker);
        dashboard = new DashboardController(search, getHostServices(), ctx.config().defaultUsername(), profileContext,
                eventService, syncController, worker, () -> gotoHistory.run());
        LanguagesController languages = new LanguagesController(profileContext, hub, languageCollector, worker,
                () -> ctx.github().rateLimits().core().map(rl -> rl.remaining()).orElse(null), getHostServices());
        ConnectionsController connections = new ConnectionsController(profileContext, hub, worker, getHostServices());
        HistoryController history = new HistoryController(profileContext, snapshots, syncController, worker, getHostServices(), eventService);
        com.frankstiwrx.gitradar.ui.controller.ActivityController activity = new com.frankstiwrx.gitradar.ui.controller.ActivityController(profileContext, hub, snapshots, worker, getHostServices());
        com.frankstiwrx.gitradar.ui.controller.CompareController compare = new com.frankstiwrx.gitradar.ui.controller.CompareController(
                new com.frankstiwrx.gitradar.service.ComparisonService(ctx.github(), hub, snapshots), profileContext, worker);
        monitorService = new com.frankstiwrx.gitradar.service.MonitorService(
                new com.frankstiwrx.gitradar.storage.MonitorSettingsStore(ctx.paths().monitorFile()), syncService, ctx.github(),
                new com.frankstiwrx.gitradar.service.NotificationCenter(Clock.systemUTC()), Clock.systemUTC(), java.time.Duration.ofSeconds(30));
        monitorController = new com.frankstiwrx.gitradar.ui.controller.MonitorController(monitorService, syncWorker);
        com.frankstiwrx.gitradar.ui.controller.ExportController exports = new com.frankstiwrx.gitradar.ui.controller.ExportController(
                profileContext, hub, snapshots, eventService, worker);
        com.frankstiwrx.gitradar.storage.BackupService backupService = new com.frankstiwrx.gitradar.storage.BackupService(ctx.paths(), Clock.systemUTC());
        com.frankstiwrx.gitradar.config.UserConfig userConfig = new com.frankstiwrx.gitradar.config.UserConfig(ctx.paths().configFile());
        com.frankstiwrx.gitradar.ui.controller.SettingsController settings = new com.frankstiwrx.gitradar.ui.controller.SettingsController(
                ctx.paths(), userConfig, ctx.github(), hub, languageCollector, backupService, monitorService, profileContext, worker,
                ctx.config().token().isPresent());
        if (userConfig.getBoolean("backup.auto", true)) {
            worker.execute(() -> {
                try {
                    backupService.createAutoIfDue();
                } catch (RuntimeException e) {
                    org.slf4j.LoggerFactory.getLogger(GitRadarApplication.class).warn("Backup automático não realizado: {}", e.getMessage());
                }
            });
        }
        RepositoriesController repositories = new RepositoriesController(profileContext, hub, getHostServices());

        Route dashboardRoute = new Route("dashboard", "Dashboard", true);
        List<Route> routes = List.of(dashboardRoute,
                new Route("repos", "Repositórios", true),
                new Route("languages", "Linguagens", true),
                new Route("connections", "Conexões", true),
                new Route("history", "Histórico", true),
                new Route("activity", "Atividades", true),
                new Route("compare", "Comparar", true),
                new Route("monitor", "Monitoramento", true),
                new Route("export", "Relatórios", true),
                new Route("settings", "Configurações", true));

        Navigator navigator = new Navigator();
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

        Scene scene = new Scene(root, 1180, 760);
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
