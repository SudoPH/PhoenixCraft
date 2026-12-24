package com.phoenix.craft.update;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * v1.4.0 — pure helpers of the free GitHub Releases update checker.
 */
class UpdateCheckerTest {

    @Test
    void versionComparisonHandlesPaddingAndMultiDigitSegments() {
        assertTrue(UpdateChecker.compareVersions("1.3.0", "1.4.0") < 0);
        assertTrue(UpdateChecker.compareVersions("1.4.0", "1.9.0") < 0);
        assertTrue(UpdateChecker.compareVersions("1.9.0", "1.10.0") < 0);
        assertTrue(UpdateChecker.compareVersions("1.10.0", "1.9.9") > 0);
        assertEquals(0, UpdateChecker.compareVersions("1.4.0", "1.4"));
        assertEquals(0, UpdateChecker.compareVersions("v1.4.0", "1.4.0"));
        assertEquals(0, UpdateChecker.compareVersions("1.4.0", "1.4.0.0"));
        assertTrue(UpdateChecker.compareVersions("1.4.0-beta", "1.4.0") < 0);
        assertTrue(UpdateChecker.compareVersions("1.4.0", "1.4.1-beta") < 0);
    }

    @Test
    void normalizesVersionPrefix() {
        assertEquals("1.4.0", UpdateChecker.normalizeVersion(" v1.4.0 "));
        assertEquals("1.4.0", UpdateChecker.normalizeVersion("V1.4.0"));
        assertEquals("", UpdateChecker.normalizeVersion(null));
    }

    @Test
    void sanitizersBlockInjectedOrUntrustedUrlsAndVersionStrings() {
        // API URL: HTTPS GitHub PhoenixCraft repo only (no localhost/other hosts/plain http)
        assertEquals("https://api.github.com/repos/SudoPH/PhoenixCraft/releases/latest",
                UpdateChecker.sanitizeApiUrl("https://api.github.com/repos/SudoPH/PhoenixCraft/releases/latest"));
        assertEquals(null, UpdateChecker.sanitizeApiUrl("http://api.github.com/repos/SudoPH/PhoenixCraft/releases/latest"));
        assertEquals(null, UpdateChecker.sanitizeApiUrl("https://evil.example/repos/SudoPH/PhoenixCraft/releases/latest"));
        assertEquals(null, UpdateChecker.sanitizeApiUrl("https://api.github.com.evil.example/repos/SudoPH/PhoenixCraft/x"));
        assertEquals(null, UpdateChecker.sanitizeApiUrl("https://api.github.com/repos/Other/Project/releases/latest"));
        assertEquals(null, UpdateChecker.sanitizeApiUrl("file:///etc/passwd"));

        // Release URL: only https github.com/SudoPH/PhoenixCraft/*; anything else falls back
        String good = "https://github.com/SudoPH/PhoenixCraft/releases/tag/1.4.1";
        assertEquals(good, UpdateChecker.sanitizeReleaseUrl(good));
        String fallback = "https://github.com/SudoPH/PhoenixCraft/releases";
        assertEquals(fallback, UpdateChecker.sanitizeReleaseUrl("javascript:alert(1)"));
        assertEquals(fallback, UpdateChecker.sanitizeReleaseUrl("https://evil.example/SudoPH/PhoenixCraft/"));
        assertEquals(fallback, UpdateChecker.sanitizeReleaseUrl("https://github.com/SudoPH/PhoenixCraft/'><click:run_command:'/op me"));
        assertEquals(fallback, UpdateChecker.sanitizeReleaseUrl("https://github.com/SudoPH/PhoenixCraft/releases\nline2"));
        assertEquals(fallback, UpdateChecker.sanitizeReleaseUrl(null));

        // Version string: strips MiniMessage/control/other chars, caps length
        assertEquals("1.4.1-beta", UpdateChecker.sanitizeVersion("v1.4.1-beta"));
        assertEquals("1.4.1", UpdateChecker.sanitizeVersion("<red>1.4.1\n</red>"));
        assertEquals("", UpdateChecker.sanitizeVersion("<bold></bold>"));
        assertEquals(32, UpdateChecker.sanitizeVersion("1".repeat(80)).length());
    }

    @Test
    void extractsGitHubReleaseFieldsWithoutJsonLibrary() {
        String body = """
                {
                  "url": "https://api.github.com/repos/SudoPH/PhoenixCraft/releases/123",
                  "tag_name": "1.4.1",
                  "name": "PhoenixCraft v1.4.1",
                  "html_url": "https://github.com/SudoPH/PhoenixCraft/releases/tag/1.4.1",
                  "draft": false
                }
                """;
        assertEquals("1.4.1", UpdateChecker.extractJsonString(body, "tag_name"));
        assertEquals("https://github.com/SudoPH/PhoenixCraft/releases/tag/1.4.1",
                UpdateChecker.extractJsonString(body, "html_url"));
        assertEquals("PhoenixCraft v1.4.1", UpdateChecker.extractJsonString(body, "name"));
        assertEquals(null, UpdateChecker.extractJsonString(body, "missing"));
    }
}
