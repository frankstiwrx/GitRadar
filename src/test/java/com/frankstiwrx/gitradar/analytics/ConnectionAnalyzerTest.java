package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.analytics.ConnectionAnalysis.Category;
import com.frankstiwrx.gitradar.model.AccountRef;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConnectionAnalyzerTest {

    static AccountRef a(long id, String login) {
        return new AccountRef(id, login, null, "https://github.com/" + login, "User");
    }

    List<String> logins(List<AccountRef> l) {
        return l.stream().map(AccountRef::login).toList();
    }

    @Test
    void setOperationsFollowRequiredRules() {
        var followers = List.of(a(1, "ana"), a(2, "bia"), a(3, "caio"));
        var following = List.of(a(2, "bia"), a(3, "caio"), a(4, "davi"));
        var r = ConnectionAnalyzer.analyze(followers, true, following, true);
        assertTrue(r.definitive());
        assertEquals(List.of("bia", "caio"), logins(r.mutual()));            // F ∩ G
        assertEquals(List.of("davi"), logins(r.notFollowingBack()));         // G − F
        assertEquals(List.of("ana"), logins(r.notReciprocated()));           // F − G
        assertEquals(3, r.followers().size());
        assertEquals(3, r.following().size());
        assertEquals(r.followers(), r.of(Category.FOLLOWERS));
    }

    @Test
    void emptyListsAndSets() {
        var r = ConnectionAnalyzer.analyze(List.of(), true, List.of(), true);
        assertTrue(r.definitive());
        assertTrue(r.mutual().isEmpty() && r.notFollowingBack().isEmpty() && r.notReciprocated().isEmpty());
        var onlyFollowers = ConnectionAnalyzer.analyze(List.of(a(1, "ana")), true, List.of(), true);
        assertEquals(List.of("ana"), logins(onlyFollowers.notReciprocated()));
        assertTrue(onlyFollowers.notFollowingBack().isEmpty());
    }

    @Test
    void duplicatesBySameIdAreIgnored() {
        var r = ConnectionAnalyzer.analyze(List.of(a(1, "ana"), a(1, "ana"), a(2, "bia")), true,
                List.of(a(1, "ana"), a(1, "ana")), true);
        assertEquals(2, r.followers().size());
        assertEquals(1, r.following().size());
        assertEquals(List.of("ana"), logins(r.mutual()));
    }

    @Test
    void usernameChangeKeepsRelationshipByStableId() {
        // mesma conta (id 1) aparece com usernames diferentes nas duas listas
        var r = ConnectionAnalyzer.analyze(List.of(a(1, "ana-nova")), true, List.of(a(1, "ana-antiga")), true);
        assertEquals(1, r.mutual().size());
        assertTrue(r.notFollowingBack().isEmpty());
        assertTrue(r.notReciprocated().isEmpty());
        assertEquals("ana-nova", r.mutual().get(0).login());   // usa o username da lista de seguidores
    }

    @Test
    void sameLoginDifferentIdAreDifferentAccounts() {
        var r = ConnectionAnalyzer.analyze(List.of(a(1, "x")), true, List.of(a(2, "x")), true);
        assertTrue(r.mutual().isEmpty());
    }

    @Test
    void incompleteListsProduceNoDefinitiveCategories() {
        var inc1 = ConnectionAnalyzer.analyze(List.of(a(1, "ana")), false, List.of(a(2, "bia")), true);
        assertFalse(inc1.definitive());
        assertTrue(inc1.mutual().isEmpty() && inc1.notFollowingBack().isEmpty() && inc1.notReciprocated().isEmpty());
        assertEquals(1, inc1.followers().size());   // listas brutas continuam disponíveis
        var inc2 = ConnectionAnalyzer.analyze(List.of(a(1, "ana")), true, List.of(a(2, "bia")), false);
        assertFalse(inc2.definitive());
    }

    @Test
    void searchAndOrdering() {
        var l = List.of(a(30, "Zed"), a(10, "ana"), a(20, "Bia"));
        assertEquals(List.of("ana", "Bia", "Zed"), logins(ConnectionAnalyzer.order(l, ConnectionAnalyzer.Order.LOGIN_ASC)));
        assertEquals(List.of("Zed", "Bia", "ana"), logins(ConnectionAnalyzer.order(l, ConnectionAnalyzer.Order.LOGIN_DESC)));
        assertEquals(List.of("ana", "Bia", "Zed"), logins(ConnectionAnalyzer.order(l, ConnectionAnalyzer.Order.ID_ASC)));
        assertEquals(List.of("Zed", "Bia", "ana"), logins(ConnectionAnalyzer.order(l, ConnectionAnalyzer.Order.ID_DESC)));
        assertEquals(List.of("Bia"), logins(ConnectionAnalyzer.search(l, " BI ")));
        assertEquals(3, ConnectionAnalyzer.search(l, "").size());
    }

    @Test
    void largeListsRunInLinearTime() {
        List<AccountRef> f = new java.util.ArrayList<>(), g = new java.util.ArrayList<>();
        for (int i = 0; i < 200_000; i++) { f.add(a(i, "u" + i)); g.add(a(i + 100_000, "u" + (i + 100_000))); }
        long t0 = System.nanoTime();
        var r = ConnectionAnalyzer.analyze(f, true, g, true);
        assertEquals(100_000, r.mutual().size());
        assertTrue((System.nanoTime() - t0) / 1_000_000 < 5000);
    }
}
