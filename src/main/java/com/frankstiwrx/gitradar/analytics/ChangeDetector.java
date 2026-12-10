package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Detecta alterações de conexões comparando coletas completas consecutivas, sempre por id numérico (mudança de
 * username não é alteração de relação). Coletas parciais, suspeitas ou com falha são ignoradas: a linha de base
 * é a coleta completa anterior mais recente. A primeira coleta completa é apenas a referência inicial.
 * O resultado é determinístico: reprocessar os mesmos snapshots gera os mesmos eventos (mesmos ids).
 */
public final class ChangeDetector {

    private ChangeDetector() {
    }

    public static List<ConnectionEvent> detectAll(List<Snapshot> chronological) {
        List<Snapshot> usable = chronological.stream().filter(Snapshot::connectionsUsable)
                .sorted(Comparator.comparing(Snapshot::startedAt).thenComparing(Snapshot::id)).toList();
        List<ConnectionEvent> all = new ArrayList<>();
        for (int i = 1; i < usable.size(); i++) {
            if (usable.get(i).profileId() != usable.get(0).profileId()) {
                throw new IllegalArgumentException("Snapshots de perfis diferentes.");
            }
            all.addAll(step(usable, i, all));
        }
        return all;
    }

    private static List<ConnectionEvent> step(List<Snapshot> usable, int i, List<ConnectionEvent> earlier) {
        Snapshot prev = usable.get(i - 1), cur = usable.get(i);
        Map<Long, String> f0 = names(prev.followers()), f1 = names(cur.followers());
        Map<Long, String> g0 = names(prev.following()), g1 = names(cur.following());
        Set<Long> seenFollower = new HashSet<>(), seenFollowing = new HashSet<>();
        for (int k = 0; k < i - 1; k++) {
            usable.get(k).followers().forEach(a -> seenFollower.add(a.id()));
            usable.get(k).following().forEach(a -> seenFollowing.add(a.id()));
        }
        List<ConnectionEvent> out = new ArrayList<>();
        Maker m = new Maker(prev, cur);
        for (var e : f1.entrySet()) {
            if (!f0.containsKey(e.getKey())) {
                out.add(seenFollower.contains(e.getKey())
                        ? m.make(ChangeType.CONNECTION_RESTORED, e.getKey(), e.getValue(), "seguidor")
                        : m.make(ChangeType.NEW_FOLLOWER, e.getKey(), e.getValue(), null));
            }
        }
        for (var e : f0.entrySet()) {
            if (!f1.containsKey(e.getKey())) {
                out.add(m.make(ChangeType.FOLLOWER_REMOVED, e.getKey(), e.getValue(), null));
            }
        }
        for (var e : g1.entrySet()) {
            if (!g0.containsKey(e.getKey())) {
                out.add(seenFollowing.contains(e.getKey())
                        ? m.make(ChangeType.CONNECTION_RESTORED, e.getKey(), e.getValue(), "seguindo")
                        : m.make(ChangeType.NEW_FOLLOWING, e.getKey(), e.getValue(), null));
            }
        }
        for (var e : g0.entrySet()) {
            if (!g1.containsKey(e.getKey())) {
                out.add(m.make(ChangeType.UNFOLLOWED, e.getKey(), e.getValue(), null));
            }
        }
        for (var e : f1.entrySet()) {
            if (g1.containsKey(e.getKey()) && !(f0.containsKey(e.getKey()) && g0.containsKey(e.getKey()))) {
                out.add(m.make(ChangeType.BECAME_MUTUAL, e.getKey(), e.getValue(), null));
            }
        }
        for (var e : f0.entrySet()) {
            if (g0.containsKey(e.getKey()) && !(f1.containsKey(e.getKey()) && g1.containsKey(e.getKey()))) {
                out.add(m.make(ChangeType.MUTUAL_BROKEN, e.getKey(), e.getValue(), null));
            }
        }
        // padrão: exige a sequência completa registrada, com a conta ainda seguida pelo perfil
        for (ConnectionEvent removed : List.copyOf(out)) {
            if (removed.type() == ChangeType.FOLLOWER_REMOVED && g1.containsKey(removed.accountId())) {
                pattern(earlier, removed).ifPresent(out::add);
            }
        }
        out.sort(Comparator.comparing((ConnectionEvent e) -> e.type().ordinal()).thenComparing(ConnectionEvent::login, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private static Optional<ConnectionEvent> pattern(List<ConnectionEvent> earlier, ConnectionEvent removed) {
        List<ConnectionEvent> mine = earlier.stream().filter(e -> e.accountId() == removed.accountId())
                .sorted(Comparator.comparing(ConnectionEvent::detectedAt)).toList();
        int start = 0;
        for (int i = 0; i < mine.size(); i++) {
            ChangeType t = mine.get(i).type();
            if (t == ChangeType.FOLLOWER_REMOVED || t == ChangeType.UNFOLLOWED) start = i + 1;
        }
        List<ConnectionEvent> window = mine.subList(start, mine.size());
        ConnectionEvent e1 = null, e2 = null, e3 = null;
        for (ConnectionEvent e : window) {
            if (e.type() == ChangeType.NEW_FOLLOWER && e2 == null) e1 = e;
            else if (e.type() == ChangeType.NEW_FOLLOWING && e1 != null && e2 == null && e.detectedAt().isAfter(e1.detectedAt())) e2 = e;
            else if (e.type() == ChangeType.BECAME_MUTUAL && e2 != null && e3 == null && !e.detectedAt().isBefore(e2.detectedAt())) e3 = e;
        }
        if (e1 == null || e2 == null || e3 == null) {
            return Optional.empty();
        }
        String detail = "Sequência registrada nas coletas: a conta passou a aparecer como seguidora (" + e1.detectedAt()
                + "), o perfil passou a seguir a conta (" + e2.detectedAt() + "), a conexão se tornou recíproca ("
                + e3.detectedAt() + "), a conta deixou de aparecer entre os seguidores (" + removed.detectedAt()
                + ") e o perfil continua seguindo. Os horários são os das coletas, não dos fatos. Nenhuma intenção é inferida.";
        return Optional.of(new Maker(removed).make(ChangeType.POSSIBLE_PATTERN, removed.accountId(), removed.login(), detail));
    }

    private static Map<Long, String> names(List<AccountEntry> l) {
        return l.stream().collect(Collectors.toMap(AccountEntry::id, AccountEntry::login, (a, b) -> a, LinkedHashMap::new));
    }

    private record Maker(long profileId, Instant detectedAt, Instant prevAt, String snapId, String prevSnapId) {
        Maker(Snapshot prev, Snapshot cur) {
            this(cur.profileId(), cur.completedAt(), prev.completedAt(), cur.id(), prev.id());
        }

        Maker(ConnectionEvent base) {
            this(base.profileId(), base.detectedAt(), base.previousObservedAt(), base.snapshotId(), base.previousSnapshotId());
        }

        ConnectionEvent make(ChangeType type, long accountId, String login, String detail) {
            return new ConnectionEvent(id(type, accountId, detail), profileId, type, accountId, login, detectedAt, prevAt,
                    snapId, prevSnapId, detail);
        }

        private String id(ChangeType type, long accountId, String detail) {
            String key = profileId + "|" + snapId + "|" + type + "|" + accountId + "|" + (type == ChangeType.POSSIBLE_PATTERN ? "" : detail == null ? "" : detail);
            try {
                byte[] h = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
                return HexFormat.of().formatHex(h, 0, 16);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
