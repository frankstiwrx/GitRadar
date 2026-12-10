package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.model.RepoInfo;
import com.frankstiwrx.gitradar.storage.MonitorSettingsStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fachada do monitoramento: configurações persistidas, agendador, notificações e verificação de repositórios
 * monitorados. Só funciona enquanto o aplicativo está em execução.
 */
public final class MonitorService {

    private static final Logger LOG = LoggerFactory.getLogger(MonitorService.class);

    private final MonitorSettingsStore store;
    private final SyncService sync;
    private final GitHubService github;
    private final NotificationCenter notifications;
    private final MonitorScheduler scheduler;
    private final Map<String, int[]> lastRepoValues = new ConcurrentHashMap<>();
    private volatile MonitorSettings settings;
    private final String loadProblem;

    public MonitorService(MonitorSettingsStore store, SyncService sync, GitHubService github, NotificationCenter notifications,
                          Clock clock, Duration tick) {
        this.store = store;
        this.sync = sync;
        this.github = github;
        this.notifications = notifications;
        var loaded = store.load();
        this.settings = loaded.settings();
        this.loadProblem = loaded.problem();
        if (loadProblem != null) notifications.post(NotificationCenter.Level.WARN, loadProblem);
        this.scheduler = new MonitorScheduler(() -> settings, this::runOne, () -> github.rateLimits().core(), notifications, clock, tick);
        scheduler.setOnPauseRequest(() -> update(settings.withPaused(true)));
    }

    public MonitorScheduler scheduler() {
        return scheduler;
    }

    public NotificationCenter notifications() {
        return notifications;
    }

    public MonitorSettings settings() {
        return settings;
    }

    /** Recarrega as configurações do disco (ex.: após restaurar um backup). */
    public synchronized void reload() {
        var l = store.load();
        settings = l.settings();
        if (l.problem() != null) notifications.post(NotificationCenter.Level.WARN, l.problem());
    }

    public void start() {
        scheduler.start();
    }

    public void shutdown() {
        scheduler.stop();
    }

    private SyncService.Outcome runOne(String login, CancellationToken token) {
        SyncService.Outcome o = sync.sync(login, token, null);
        if (o.saved()) checkRepos(token);
        return o;
    }

    private void checkRepos(CancellationToken token) {
        for (var r : settings.repos()) {
            if (token.isCancelled()) return;
            String[] parts = r.fullName().split("/", 2);
            try {
                RepoInfo info = github.getRepository(parts[0], parts[1], token);
                int stars = info.stars() == null ? -1 : info.stars(), forks = info.forks() == null ? -1 : info.forks();
                int[] prev = lastRepoValues.put(r.fullName().toLowerCase(Locale.ROOT), new int[]{stars, forks});
                if (prev != null && stars >= 0 && prev[0] >= 0 && (stars != prev[0] || (forks >= 0 && prev[1] >= 0 && forks != prev[1]))) {
                    notifications.post(NotificationCenter.Level.INFO, r.fullName() + ": estrelas " + prev[0] + " → " + stars
                            + (forks >= 0 && prev[1] >= 0 ? ", forks " + prev[1] + " → " + forks : "") + ".");
                }
            } catch (com.frankstiwrx.gitradar.exception.OperationCancelledException e) {
                return;
            } catch (RuntimeException e) {
                notifications.post(NotificationCenter.Level.WARN, "Não foi possível verificar " + r.fullName() + ": " + e.getMessage());
            }
        }
    }

    /** Sincronização manual imediata (bloqueante), usando o mesmo serviço do agendador. */
    public SyncService.Outcome syncNow(String login, CancellationToken token) {
        return runOne(login, token);
    }

    // ----- configurações (cada alteração valida, persiste e só então vale) -----

    private synchronized void update(MonitorSettings next) {
        store.save(next);
        settings = next;
    }

    public void addProfile(String login) {
        if (!MonitorSettings.validLogin(login)) throw new IllegalArgumentException("Username inválido.");
        update(settings.addProfile(login));
    }

    public void removeProfile(String login) {
        update(settings.removeProfile(login));
    }

    public void favoriteProfile(String login, boolean fav) {
        update(settings.setFavoriteProfile(login, fav));
    }

    public void setPrimary(String login) {
        update(settings.setPrimary(login));
    }

    public void addRepo(String fullName) {
        if (!MonitorSettings.validRepo(fullName)) throw new IllegalArgumentException("Use o formato dono/repositório.");
        update(settings.addRepo(fullName));
    }

    public void removeRepo(String fullName) {
        update(settings.removeRepo(fullName));
        lastRepoValues.remove(fullName.toLowerCase(Locale.ROOT));
    }

    public void favoriteRepo(String fullName, boolean fav) {
        update(settings.setFavoriteRepo(fullName, fav));
    }

    public void setInterval(int minutes) {
        if (minutes < MonitorSettings.MIN_INTERVAL || minutes > MonitorSettings.MAX_INTERVAL) {
            throw new IllegalArgumentException("Intervalo fora dos limites (" + MonitorSettings.MIN_INTERVAL + " min a 7 dias).");
        }
        update(settings.withInterval(minutes));
    }

    public void pause() {
        update(settings.withPaused(true));
        scheduler.cancelCurrent();
    }

    public void resume() {
        update(settings.withPaused(false));
    }
}
