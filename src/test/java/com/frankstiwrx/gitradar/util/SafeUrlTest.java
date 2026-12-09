package com.frankstiwrx.gitradar.util;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

class SafeUrlTest {

    @Test
    void acceptsOnlyHttpsGithub() {
        assertTrue(SafeUrl.githubPage("https://github.com/ana").isPresent());
        assertTrue(SafeUrl.githubPage("https://www.github.com/ana").isPresent());
        assertTrue(SafeUrl.githubPage("http://github.com/ana").isEmpty());
        assertTrue(SafeUrl.githubPage("https://github.com.evil.com/ana").isEmpty());
        assertTrue(SafeUrl.githubPage("https://user:pw@github.com/ana").isEmpty());
        assertTrue(SafeUrl.githubPage("file:///c:/windows/system32/calc.exe").isEmpty());
        assertTrue(SafeUrl.githubPage("javascript:alert(1)").isEmpty());
        assertTrue(SafeUrl.githubPage(null).isEmpty());
    }

    @Test
    void avatarMustBeGithubusercontentOverHttps() {
        assertTrue(SafeUrl.avatar("https://avatars.githubusercontent.com/u/1?v=4").isPresent());
        assertTrue(SafeUrl.avatar("https://evil.com/a.png").isEmpty());
        assertTrue(SafeUrl.avatar("http://avatars.githubusercontent.com/u/1").isEmpty());
    }

    @Test
    void profileFallsBackToValidatedLogin() {
        assertEquals("https://github.com/ana", SafeUrl.profile("https://evil.com/x", "ana").orElseThrow().toString());
        assertTrue(SafeUrl.profile(null, "../x").isEmpty());
    }

    @Test
    void formattersDistinguishMissingFromZero() {
        assertEquals("0", Formatters.count(0));
        assertEquals("—", Formatters.count(null));
        assertEquals("1.234", Formatters.count(1234));
        assertEquals("Não informado", Formatters.date(null, ZoneOffset.UTC));
        assertEquals("02/01/2020", Formatters.date(Instant.parse("2020-01-02T03:04:05Z"), ZoneOffset.UTC));
        assertEquals("Não informado", Formatters.orUnavailable("  "));
    }
}
