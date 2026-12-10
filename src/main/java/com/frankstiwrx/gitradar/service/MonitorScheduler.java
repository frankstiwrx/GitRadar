package com.frankstiwrx.gitradar.service;

import com.frankstiwrx.gitradar.api.CancellationToken;
import com.frankstiwrx.gitradar.api.RateLimit;
import com.frankstiwrx.gitradar.model.MonitorSettings;
import com.frankstiwrx.gitradar.model.MonitorSettings.WatchedProfile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * Agenda sincronizações periódicas enquanto o aplicativo está em execução. Reutiliza {@link SyncService}
 * (snapshots + detecção de alterações); não há segundo mecanismo. Uma sincronização por vez, sem sobreposição;
 * respeita o orçamento de requisições, o horário de renovação do limite e desiste após falhas consecutivas.
 */
public final class MonitorScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(MonitorScheduler.class);

    public static final int MAX_CONSECUTIVE_FAILURES = 3;
    /** Requisições que nunca serão consumidas pelo monitoramento automático (reserva para uso manual). */
    public static final int RESERVE = 15;
    /** Fração máxima do limite total que o monitoramento pode usar por ciclo. */
    public static final double MAX_SHARE = 0.5;

    public enum State { STOPPED, PAUSED, IDLE, RUNNING, WAITING_LIMIT }

    public record ProfileStatus(String login, Instant lastSync, Instant nextSync, String lastResult, int failures) {
    }

    @FunctionalInterface
    public interface Runner {
        SyncService.Outcome sync(String login, CancellationToken token);
    }

    private static final class Track {
        Instant last;
        Instant next;
        String result = "ainda não sincronizado";
        int failures;
        int lastCost = 4;
    }

    private final Supplier<MonitorSettings> settings;
    private final Runner runner;
    private final Supplier<Optional<RateLimit>> limit;
    private final NotificationCenter notifications;
    private final Clock clock;
    private final Map<String, Track> tracks = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile CancellationToken currentToken;
    private volatile String currentLogin;
    private volatile boolean started;
    private volatile Instant waitUntil;
    private ScheduledExecutorService executor;
    private final Duration tickEvery;

    public MonitorScheduler(Supplier<MonitorSettings> settings, Runner runner, Supplier<Optional<RateLimit>> limit,
                            NotificationCenter notifications, Clock clock, Duration tickEvery) {
        this.settings = settings;
        this.runner = runner;
        this.limit = limit;
        this.notifications = notifications;
        this.clock = clock;
        this.tickEvery = tickEvery;
    }

    public synchronized void start() {
        if (started) return;
        started = true;
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "gitradar-monitor");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleWithFixedDelay(() -> {
            try {
                tick();
            } catch (RuntimeException e) {
                LOG.error("Erro inesperado no agendador", e);
            }
        }, tickEvery.toMillis(), tickEvery.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Encerra o agendador, cancelando a sincronização em andamento. */
    public synchronized void stop() {
        started = false;
        CancellationToken t = currentToken;
        if (t != null) t.cancel();
        if (executor != null) {
            executor.shutdownNow();
            try {
                executor.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            executor = null;
        }
    }

    public boolean isStarted() {
        return started;
    }

    public void cancelCurrent() {
        CancellationToken t = currentToken;
        if (t != null) t.cancel();
    }

    public State state() {
        if (!started) return State.STOPPED;
        if (running.get()) return State.RUNNING;
        if (settings.get().paused()) return State.PAUSED;
        if (waitUntil != null && clock.instant().isBefore(waitUntil)) return State.WAITING_LIMIT;
        return State.IDLE;
    }

    public String currentLogin() {
        return currentLogin;
    }

    public Instant waitingUntil() {
        return waitUntil;
    }

    public List<ProfileStatus> statuses() {
        List<ProfileStatus> out = new ArrayList<>();
        for (WatchedProfile p : settings.get().profiles()) {
            Track t = tracks.get(MonitorSettings.norm(p.login()));
            out.add(t == null ? new ProfileStatus(p.login(), null, null, "ainda não sincronizado", 0)
                    : new ProfileStatus(p.login(), t.last, t.next, t.result, t.failures));
        }
        return out;
    }

    /** Horário previsto da próxima sincronização automática (nulo se pausado ou sem perfis). */
    public Instant nextSync() {
        if (settings.get().paused() || !started) return null;
        return statuses().stream().map(ProfileStatus::nextSync).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
    }

    /** Executa uma verificação: sincroniza no máximo um perfil vencido. Público para testes. */
    public void tick() {
        MonitorSettings s = settings.get();
        Instant now = clock.instant();
        if (!started || s.paused() || s.profiles().isEmpty()) return;
        if (!running.compareAndSet(false, true)) return;   // sem sobreposição
        try {
            Duration interval = Duration.ofMinutes(s.intervalMinutes());
            WatchedProfile due = null;
            Instant dueAt = null;
            for (WatchedProfile p : s.profiles()) {
                Track t = tracks.computeIfAbsent(MonitorSettings.norm(p.login()), k -> new Track());
                if (t.next == null) t.next = now.plus(Duration.ofMinutes(1));   // primeira execução pouco depois da abertura
                if (!now.isBefore(t.next) && (dueAt == null || t.next.isBefore(dueAt) || p.primary() && t.next.equals(dueAt))) {
                    due = p;
                    dueAt = t.next;
                }
            }
            if (due == null) return;
            Track track = tracks.get(MonitorSettings.norm(due.login()));
            Instant resume = budgetBlockedUntil(s, track, now);
            if (resume != null) {
                if (waitUntil == null || !waitUntil.equals(resume)) {
                    notifications.post(NotificationCenter.Level.WARN, "Monitoramento adiado até " + resume
                            + " para preservar o limite de requisições da API.");
                }
                waitUntil = resume;
                track.next = resume;
                return;
            }
            waitUntil = null;
            run(due, track, interval, now);
        } finally {
            running.set(false);
            currentLogin = null;
            currentToken = null;
        }
    }

    private Instant budgetBlockedUntil(MonitorSettings s, Track track, Instant now) {
        Optional<RateLimit> rl = limit.get();
        if (rl.isEmpty()) return null;
        RateLimit r = rl.get();
        if (r.resetAt() != null && !r.resetAt().isAfter(now)) return null;   // janela já renovada
        int cost = Math.max(track.lastCost, 4);
        int budget = Math.min(r.remaining() - RESERVE, (int) (r.limit() * MAX_SHARE));
        if (budget >= cost) return null;
        return (r.resetAt() == null ? now.plus(Duration.ofMinutes(15)) : r.resetAt()).plusSeconds(5);
    }

    private void run(WatchedProfile p, Track t, Duration interval, Instant now) {
        CancellationToken token = CancellationToken.create();
        currentToken = token;
        currentLogin = p.login();
        SyncService.Outcome o;
        try {
            o = runner.sync(p.login(), token);
        } catch (RuntimeException e) {
            o = new SyncService.Outcome(null, false, List.of(String.valueOf(e.getMessage())));
        }
        Instant end = clock.instant();
        if (o.cancelled()) {
            t.result = "cancelada";
            t.next = end.plus(interval);
            notifications.post(NotificationCenter.Level.INFO, "Sincronização de @" + p.login() + " cancelada.");
            return;
        }
        if (!o.saved()) {
            t.failures++;
            t.result = "falhou: " + String.join("; ", o.problems());
            if (t.failures >= MAX_CONSECUTIVE_FAILURES) {
                notifications.post(NotificationCenter.Level.ERROR, "@" + p.login() + ": " + t.failures
                        + " falhas seguidas. O monitoramento automático foi pausado; retome manualmente após verificar o problema.");
                t.next = end.plus(interval);
                if (onPauseRequest != null) onPauseRequest.run();
            } else {
                // recuo progressivo: 2^falhas minutos, nunca acima do intervalo configurado
                Duration back = Duration.ofMinutes(Math.min(interval.toMinutes(), 1L << Math.min(t.failures, 10)));
                t.next = end.plus(back);
                notifications.post(NotificationCenter.Level.WARN, "Falha ao sincronizar @" + p.login() + " (" + t.failures
                        + "/" + MAX_CONSECUTIVE_FAILURES + "): " + String.join("; ", o.problems()) + ". Nova tentativa em " + back.toMinutes() + " min.");
            }
            return;
        }
        t.failures = 0;
        t.last = end;
        t.next = end.plus(interval);
        var snap = o.snapshot();
        t.lastCost = 1 + pages(snap.followersCount()) + pages(snap.followingCount()) + pages(snap.publicRepos());
        boolean ok = o.problems().isEmpty();
        t.result = ok ? "concluída" : "concluída com ressalvas: " + String.join("; ", o.problems());
        notifications.post(ok ? NotificationCenter.Level.INFO : NotificationCenter.Level.WARN,
                "Sincronização de @" + p.login() + (ok ? " concluída." : " concluída com ressalvas: " + String.join("; ", o.problems())));
    }

    private volatile Runnable onPauseRequest;

    /** Chamado quando falhas consecutivas exigem pausar o monitoramento automático. */
    public void setOnPauseRequest(Runnable r) {
        this.onPauseRequest = r;
    }

    private static int pages(Integer count) {
        return count == null ? 1 : Math.max(1, (count + 99) / 100);
    }
}
