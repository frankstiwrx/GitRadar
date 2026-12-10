package com.frankstiwrx.gitradar.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Perfis e repositórios monitorados e preferências de agendamento (persistido em monitor.json). */
public record MonitorSettings(int schemaVersion, List<WatchedProfile> profiles, List<WatchedRepo> repos,
                              int intervalMinutes, boolean paused) {

    public static final int SCHEMA = 1;
    public static final int MIN_INTERVAL = 15;
    public static final int MAX_INTERVAL = 7 * 24 * 60;
    public static final int DEFAULT_INTERVAL = 60;
    /** Intervalos sugeridos, em minutos. */
    public static final List<Integer> PRESETS = List.of(15, 30, 60, 180, 360, 720, 1440);

    /** @param primary perfil principal, monitorado continuamente enquanto o aplicativo estiver em execução */
    public record WatchedProfile(String login, boolean favorite, boolean primary) {
    }

    public record WatchedRepo(String fullName, boolean favorite) {
    }

    public static MonitorSettings defaults() {
        return new MonitorSettings(SCHEMA, List.of(), List.of(), DEFAULT_INTERVAL, true);
    }

    public static int clampInterval(int minutes) {
        return Math.max(MIN_INTERVAL, Math.min(MAX_INTERVAL, minutes));
    }

    public MonitorSettings withInterval(int minutes) {
        return new MonitorSettings(schemaVersion, profiles, repos, clampInterval(minutes), paused);
    }

    public MonitorSettings withPaused(boolean p) {
        return new MonitorSettings(schemaVersion, profiles, repos, intervalMinutes, p);
    }

    public MonitorSettings addProfile(String login) {
        if (profiles.stream().anyMatch(p -> p.login().equalsIgnoreCase(login))) return this;
        List<WatchedProfile> l = new ArrayList<>(profiles);
        l.add(new WatchedProfile(login, false, profiles.isEmpty()));   // o primeiro vira o principal
        return new MonitorSettings(schemaVersion, l, repos, intervalMinutes, paused);
    }

    public MonitorSettings removeProfile(String login) {
        List<WatchedProfile> l = new ArrayList<>(profiles.stream().filter(p -> !p.login().equalsIgnoreCase(login)).toList());
        if (!l.isEmpty() && l.stream().noneMatch(WatchedProfile::primary)) {
            WatchedProfile f = l.get(0);
            l.set(0, new WatchedProfile(f.login(), f.favorite(), true));
        }
        return new MonitorSettings(schemaVersion, l, repos, intervalMinutes, paused);
    }

    public MonitorSettings setFavoriteProfile(String login, boolean fav) {
        return new MonitorSettings(schemaVersion, profiles.stream()
                .map(p -> p.login().equalsIgnoreCase(login) ? new WatchedProfile(p.login(), fav, p.primary()) : p).toList(),
                repos, intervalMinutes, paused);
    }

    public MonitorSettings setPrimary(String login) {
        return new MonitorSettings(schemaVersion, profiles.stream()
                .map(p -> new WatchedProfile(p.login(), p.favorite(), p.login().equalsIgnoreCase(login))).toList(),
                repos, intervalMinutes, paused);
    }

    public MonitorSettings addRepo(String fullName) {
        if (repos.stream().anyMatch(r -> r.fullName().equalsIgnoreCase(fullName))) return this;
        List<WatchedRepo> l = new ArrayList<>(repos);
        l.add(new WatchedRepo(fullName, false));
        return new MonitorSettings(schemaVersion, profiles, l, intervalMinutes, paused);
    }

    public MonitorSettings removeRepo(String fullName) {
        return new MonitorSettings(schemaVersion, profiles, repos.stream().filter(r -> !r.fullName().equalsIgnoreCase(fullName)).toList(),
                intervalMinutes, paused);
    }

    public MonitorSettings setFavoriteRepo(String fullName, boolean fav) {
        return new MonitorSettings(schemaVersion, profiles, repos.stream()
                .map(r -> r.fullName().equalsIgnoreCase(fullName) ? new WatchedRepo(r.fullName(), fav) : r).toList(),
                intervalMinutes, paused);
    }

    /** Login válido do GitHub (1–39 caracteres alfanuméricos ou hífen, sem iniciar por hífen). */
    public static boolean validLogin(String s) {
        return s != null && s.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})");
    }

    public static boolean validRepo(String s) {
        return s != null && s.matches("[A-Za-z0-9](?:[A-Za-z0-9-]{0,38})/[A-Za-z0-9_.-]{1,100}");
    }

    public static String norm(String s) {
        return s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
    }
}
