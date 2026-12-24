package com.phoenix.craft.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ensures every feature/system has a toggle in config.yml and that
 * {@link FeatureFlags} defaults never drift from the shipped config.
 * (v1.4.0 — "every system must be toggleable".)
 */
class FeatureFlagsConfigTest {

    @Test
    void everyFeatureFlagAndGuiFlagMatchesConfigAndHasAnEnabledSwitch() throws Exception {
        List<String> lines = Files.readAllLines(Path.of("src/main/resources", "config.yml"));
        Set<String> featureFlags = new LinkedHashSet<>();
        Set<String> guiFlags = new LinkedHashSet<>();
        Set<String> flagsWithoutEnabled = new LinkedHashSet<>();

        Pattern featureLine = Pattern.compile("^  ([a-z0-9-]+):\\s*$");
        Pattern guiLine = Pattern.compile("^    ([a-z0-9-]+):\\s*$");

        int featuresStart = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).matches("^features:\\s*$")) {
                featuresStart = i;
                break;
            }
        }
        assertTrue(featuresStart >= 0, "features: section missing in config.yml");

        String currentFeature = null;
        String currentGui = null;
        boolean inGui = false;
        for (int i = featuresStart + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank() || line.trim().startsWith("#")) continue;
            if (!line.startsWith(" ")) break; // next top-level section

            Matcher fm = featureLine.matcher(line);
            if (fm.matches()) {
                String name = fm.group(1);
                if ("gui".equals(name)) {
                    inGui = true;
                    currentFeature = null;
                    currentGui = null;
                } else {
                    inGui = false;
                    currentFeature = name;
                    currentGui = null;
                    featureFlags.add(name);
                }
                continue;
            }
            if (inGui) {
                Matcher gm = guiLine.matcher(line);
                if (gm.matches()) {
                    currentGui = gm.group(1);
                    guiFlags.add(currentGui);
                    currentFeature = null;
                } else if (currentGui != null && line.matches("^      enabled:.*")) {
                    // handled below by generic scan
                }
                continue;
            }
            if (currentFeature != null && line.matches("^    enabled:.*")) {
                flagsWithoutEnabled.remove(currentFeature);
            }
        }

        // Every feature/gui block must actually have an `enabled:` key inside it.
        // (Re-scan blocks precisely.)
        Set<String> enabledFound = new LinkedHashSet<>();
        String feature = null;
        String guiFlag = null;
        boolean gui = false;
        for (int i = featuresStart + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank() || line.trim().startsWith("#")) continue;
            if (!line.startsWith(" ")) break;
            Matcher fm = featureLine.matcher(line);
            if (fm.matches()) {
                String name = fm.group(1);
                if ("gui".equals(name)) {
                    gui = true;
                    feature = null;
                } else {
                    gui = false;
                    feature = name;
                    guiFlag = null;
                }
                continue;
            }
            if (gui) {
                Matcher gm = guiLine.matcher(line);
                if (gm.matches()) {
                    guiFlag = gm.group(1);
                    continue;
                }
                if (guiFlag != null && line.matches("^      enabled:.*")) {
                    enabledFound.add(guiFlag);
                }
                continue;
            }
            if (feature != null && line.matches("^    enabled:.*")) {
                enabledFound.add(feature);
            }
        }

        Set<String> missingEnabled = new LinkedHashSet<>();
        missingEnabled.addAll(featureFlags);
        missingEnabled.addAll(guiFlags);
        missingEnabled.removeAll(enabledFound);
        assertTrue(missingEnabled.isEmpty(), "Flags without enabled: key: " + missingEnabled);

        assertEquals(FeatureFlags.DEFAULTS.keySet(), featureFlags,
                "FeatureFlags.DEFAULTS must match features: keys in config.yml");
        assertEquals(FeatureFlags.GUI_DEFAULTS.keySet(), guiFlags,
                "FeatureFlags.GUI_DEFAULTS must match features.gui: keys in config.yml");

        assertFalse(featureFlags.contains("gui"), "gui is a sub-section, not a feature flag");
    }
}
