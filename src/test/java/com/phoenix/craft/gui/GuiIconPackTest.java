package com.phoenix.craft.gui;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * v1.3.0 — keeps {@link GuiIconPack} (Java runtime) and the generated
 * resource-pack fragment ({@code tools/iconpack/generate.py}) in sync, and
 * verifies icon-key resolution for actions/buttons.
 */
class GuiIconPackTest {

    @Test
    void resolveKeyCoversCoreButtons() {
        assertEquals("nav_prev", GuiIconPack.resolveKey("paginate_prev", null, null));
        assertEquals("nav_next", GuiIconPack.resolveKey("paginate_next", null, null));
        assertEquals("nav_back", GuiIconPack.resolveKey("main", "none", "category-back-to-main"));
        assertEquals("nav_back", GuiIconPack.resolveKey("open_research", "none", "research-back-name"));
        assertEquals("research", GuiIconPack.resolveKey("open_research", "none", "main-menu-research-name"));
        assertEquals("tab_rod", GuiIconPack.resolveKey("category", "rod", "main-menu-rods-name"));
        assertEquals("tab_bait", GuiIconPack.resolveKey("category", "bait", "main-menu-baits-name"));
        assertEquals("queue_resume", GuiIconPack.resolveKey("queue_toggle_pause", "none", "queue-resume-btn-name"));
        assertEquals("queue_pause", GuiIconPack.resolveKey("queue_toggle_pause", "none", "queue-pause-btn-name"));
        assertEquals("queue_repeat_on", GuiIconPack.resolveKey("queue_toggle_repeat", "none", "queue-repeat-on-btn-name"));
        assertEquals("queue_repeat_off", GuiIconPack.resolveKey("queue_toggle_repeat", "none", "queue-repeat-off-btn-name"));
        assertEquals("research_track_on", GuiIconPack.resolveKey("research_track", "x", "research-track-on-name"));
        assertEquals("research_track_off", GuiIconPack.resolveKey("research_track", "x", "research-track-off-name"));
        assertEquals("craft", GuiIconPack.resolveKey("table_craft", "none", null));
        assertEquals("table_picker", GuiIconPack.resolveKey("table_picker", "none", null));
        assertNull(GuiIconPack.resolveKey("none", "none", "some-info"));
    }

    @Test
    void defaultCommandsStayInsideReservedRangeAndAreUnique() {
        Map<String, Integer> cmds = GuiIconPack.defaultCommands();
        assertTrue(cmds.size() >= 30);
        Set<Integer> used = new HashSet<>();
        for (Map.Entry<String, Integer> e : cmds.entrySet()) {
            int cmd = e.getValue();
            assertTrue(cmd >= GuiIconPack.RANGE_MIN && cmd <= GuiIconPack.RANGE_MAX,
                    e.getKey() + " cmd out of range: " + cmd);
            assertTrue(used.add(cmd), "duplicate CMD " + cmd + " for " + e.getKey());
        }
    }

    @Test
    void generatedFragmentMatchesJavaRegistry() throws Exception {
        Path manifest = Path.of("resourcepack", "fragment", "dispatcher_entries.json");
        assertTrue(Files.exists(manifest), "Run python3 tools/iconpack/generate.py first");
        String json = Files.readString(manifest);
        Map<String, Integer> javaCmds = GuiIconPack.defaultCommands();

        // Extract every model ref "phoenixcraft:item/gui_<key>" together with
        // its threshold from the compact manifest.
        Pattern entry = Pattern.compile(
                "\"threshold\":\\s*(\\d+),\\s*\"model\":\\s*\"phoenixcraft:item/gui_([a-z0-9_]+)\"");
        Matcher m = entry.matcher(json);
        Map<String, Integer> fragmentCmds = new HashMap<>();
        while (m.find()) {
            int cmd = Integer.parseInt(m.group(1));
            String key = m.group(2);
            Integer prev = fragmentCmds.put(key, cmd);
            if (prev != null) assertEquals(prev.intValue(), cmd, "inconsistent CMD for icon " + key);
        }
        assertEquals(javaCmds, fragmentCmds);
    }
}
