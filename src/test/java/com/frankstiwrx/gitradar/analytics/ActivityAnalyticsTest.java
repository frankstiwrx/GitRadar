package com.frankstiwrx.gitradar.analytics;

import com.frankstiwrx.gitradar.model.PublicEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ActivityAnalyticsTest {

    static PublicEvent ev(String id, String type, String repo, String at) {
        return new PublicEvent(id, type, 1, "u", repo == null ? null : 1L, repo, at == null ? null : Instant.parse(at));
    }

    final List<PublicEvent> list = List.of(ev("1", "PushEvent", "a/x", "2025-01-02T00:00:00Z"),
            ev("2", "PushEvent", "a/y", "2025-01-03T00:00:00Z"), ev("3", "WatchEvent", "b/Z", "2025-01-01T00:00:00Z"),
            ev("4", "NovoEvent", null, null));

    @Test
    void labelsAndUnknownTypes() {
        assertEquals("Push de commits", ActivityAnalytics.label("PushEvent"));
        assertEquals("NovoEvent", ActivityAnalytics.label("NovoEvent"));
        assertEquals("Tipo desconhecido", ActivityAnalytics.label(null));
    }

    @Test
    void filtersAndOrdering() {
        assertEquals(4, ActivityAnalytics.filter(list, ActivityAnalytics.Filter.NONE).size());
        assertEquals("4", ActivityAnalytics.filter(list, ActivityAnalytics.Filter.NONE).get(3).id());   // sem data por último
        assertEquals(2, ActivityAnalytics.filter(list, new ActivityAnalytics.Filter("PushEvent", null, null, null)).size());
        assertEquals(1, ActivityAnalytics.filter(list, new ActivityAnalytics.Filter(null, "z", null, null)).size());
        assertEquals(2, ActivityAnalytics.filter(list, new ActivityAnalytics.Filter(null, null, Instant.parse("2025-01-02T00:00:00Z"), null)).size());
        assertEquals(1, ActivityAnalytics.filter(list, new ActivityAnalytics.Filter(null, null, null, Instant.parse("2025-01-01T12:00:00Z"))).size());
    }

    @Test
    void counts() {
        var byType = ActivityAnalytics.countByType(list);
        assertEquals("PushEvent", byType.get(0).getKey());
        assertEquals(2, byType.get(0).getValue());
        assertEquals(3, ActivityAnalytics.countByRepo(list).size());
        assertTrue(ActivityAnalytics.countByType(List.of()).isEmpty());
    }

    @Test
    void repoUrlIsValidated() {
        assertEquals("https://github.com/a/x", ActivityAnalytics.repoUrl("a/x"));
        assertNull(ActivityAnalytics.repoUrl("a/x/../../evil"));
        assertNull(ActivityAnalytics.repoUrl("http://evil/x"));
        assertNull(ActivityAnalytics.repoUrl(null));
    }
}
