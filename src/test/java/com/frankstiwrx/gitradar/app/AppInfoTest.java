package com.frankstiwrx.gitradar.app;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AppInfoTest {

    @Test
    void versionIsResolvedFromMaven() {
        assertFalse(AppInfo.version().startsWith("${"));
        assertTrue(AppInfo.version().matches("\\d+\\.\\d+\\.\\d+.*"), AppInfo.version());
    }

    @Test
    void displayContainsNameAndVersion() {
        assertTrue(AppInfo.display().startsWith("GitRadar v"));
    }
}
