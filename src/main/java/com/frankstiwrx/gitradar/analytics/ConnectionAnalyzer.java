package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.i18n.I18n;
import com.frankstiwrx.gitradar.model.AccountRef;

import java.util.*;

/** Operações de conjuntos O(n) sobre ids estáveis; mudança de username não altera nenhuma categoria. */
public final class ConnectionAnalyzer {

    private static final Comparator<AccountRef> BY_LOGIN =
            Comparator.comparing((AccountRef a) -> a.login().toLowerCase(Locale.ROOT)).thenComparingLong(AccountRef::id);

    private ConnectionAnalyzer() {
    }

    public static ConnectionAnalysis analyze(List<AccountRef> followers, boolean followersComplete,
                                             List<AccountRef> following, boolean followingComplete) {
        Map<Long, AccountRef> f = byId(followers);
        Map<Long, AccountRef> g = byId(following);
        boolean definitive = followersComplete && followingComplete;
        List<AccountRef> mutual = List.of(), notBack = List.of(), notRecip = List.of();
        if (definitive) {
            List<AccountRef> m = new ArrayList<>(), nb = new ArrayList<>(), nr = new ArrayList<>();
            for (AccountRef a : f.values()) {
                (g.containsKey(a.id()) ? m : nr).add(a);
            }
            for (AccountRef a : g.values()) {
                if (!f.containsKey(a.id())) {
                    nb.add(a);
                }
            }
            mutual = sorted(m);
            notBack = sorted(nb);
            notRecip = sorted(nr);
        }
        return new ConnectionAnalysis(definitive, sorted(f.values()), sorted(g.values()), mutual, notBack, notRecip);
    }

    private static Map<Long, AccountRef> byId(List<AccountRef> list) {
        Map<Long, AccountRef> m = new LinkedHashMap<>();
        for (AccountRef a : list) {
            m.putIfAbsent(a.id(), a);   // duplicatas pelo mesmo id são ignoradas
        }
        return m;
    }

    private static List<AccountRef> sorted(Collection<AccountRef> c) {
        return c.stream().sorted(BY_LOGIN).toList();
    }

    /** Busca por trecho do username (sem diferenciar maiúsculas). */
    public static List<AccountRef> search(List<AccountRef> accounts, String query) {
        if (query == null || query.isBlank()) {
            return accounts;
        }
        String q = query.strip().toLowerCase(Locale.ROOT);
        return accounts.stream().filter(a -> a.login().toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    public enum Order {
        LOGIN_ASC("connection_analyzer.username_az"), LOGIN_DESC("connection_analyzer.username_za"), ID_ASC("connection_analyzer.conta_mais_antiga_primeiro"), ID_DESC("connection_analyzer.conta_mais_recente_primeiro");

        private final String label;

        Order(String label) {
            this.label = label;
        }

        public String label() {
            return I18n.t(label);
        }
    }

    /** O id numérico cresce com a criação da conta; serve apenas como ordenação aproximada. */
    public static List<AccountRef> order(List<AccountRef> accounts, Order order) {
        Comparator<AccountRef> c = switch (order) {
            case LOGIN_ASC -> BY_LOGIN;
            case LOGIN_DESC -> BY_LOGIN.reversed();
            case ID_ASC -> Comparator.comparingLong(AccountRef::id);
            case ID_DESC -> Comparator.comparingLong(AccountRef::id).reversed();
        };
        return accounts.stream().sorted(c).toList();
    }
}
