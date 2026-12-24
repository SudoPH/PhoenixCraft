package com.phoenix.craft.gui;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Optional GUI icon-pack bridge (v1.3.0). Assigns {@code custom-model-data}
 * values from the PhoenixCraft reserved range (60000–60999) to GUI buttons
 * and tabs. The values are ignored by vanilla clients and by clients without
 * the pack, so the pack stays fully optional; the combined resource pack
 * (merged into PhoenixFish's pack) maps them to pixel-art icons.
 *
 * <p>Toggle with {@code features.gui.icon-pack.enabled} or
 * {@code resource-pack.gui-icons.enabled}. Individual CMD overrides:
 * {@code resource-pack.gui-icons.custom-model-data.<icon-key>}.</p>
 *
 * @since 1.3.0
 */
public final class GuiIconPack {

    public static final int RANGE_MIN = 60000;
    public static final int RANGE_MAX = 60999;

    private record Def(int defaultCmd, Material[] materials) {}

    private static final Map<String, Def> ICONS = new LinkedHashMap<>();

    private static void reg(String key, int cmd, Material... materials) {
        ICONS.put(key, new Def(cmd, materials));
    }

    static {
        reg("nav_prev", 60001, Material.ARROW);
        reg("nav_next", 60002, Material.ARROW);
        reg("nav_back", 60003, Material.ARROW);
        reg("search", 60004, Material.COMPASS);
        reg("filter", 60005, Material.HOPPER, Material.LIME_DYE, Material.RED_DYE);
        reg("sort", 60006, Material.PAPER, Material.EXPERIENCE_BOTTLE,
                Material.GOLD_INGOT, Material.DIAMOND);
        reg("favorites", 60062, Material.NETHER_STAR);
        reg("favorite_on", 60060, Material.NETHER_STAR);
        reg("favorite_off", 60061, Material.NETHER_STAR);
        reg("tab_rod", 60010, Material.FISHING_ROD);
        reg("tab_bait", 60011, Material.STICK);
        reg("tab_category", 60012, Material.PAPER);
        reg("orders", 60020, Material.WRITABLE_BOOK);
        reg("spec", 60021, Material.EXPERIENCE_BOTTLE);
        reg("research", 60022, Material.SPYGLASS);
        reg("stats", 60023, Material.BOOK);
        reg("achievements", 60024, Material.GOLDEN_APPLE);
        reg("recipes", 60025, Material.WRITTEN_BOOK);
        reg("queue", 60026, Material.HOPPER);
        reg("table", 60027, Material.CRAFTING_TABLE);
        reg("coop", 60028, Material.AMETHYST_SHARD);
        reg("craft", 60050, Material.LIME_CONCRETE, Material.CRAFTING_TABLE);
        reg("craft_close", 60051, Material.GREEN_CONCRETE);
        reg("craft_max", 60052, Material.YELLOW_CONCRETE);
        reg("craft_disabled", 60053, Material.RED_CONCRETE);
        reg("batch_preview", 60054, Material.CHEST);
        reg("queue_add", 60055, Material.HOPPER);
        reg("queue_pause", 60080, Material.GRAY_DYE);
        reg("queue_resume", 60081, Material.LIME_DYE);
        reg("queue_repeat_off", 60083, Material.GRAY_DYE);
        reg("queue_repeat_on", 60082, Material.LIME_DYE);
        reg("table_picker", 60090, Material.BOOK);
        reg("table_autofill", 60091, Material.HOPPER);
        reg("table_clear", 60092, Material.BUCKET);
        reg("spec_rodsmith", 60100, Material.FISHING_ROD);
        reg("spec_baitmaster", 60101, Material.TRIPWIRE_HOOK);
        reg("spec_artisan", 60102, Material.EXPERIENCE_BOTTLE);
        reg("research_track_on", 60110, Material.LIME_DYE);
        reg("research_track_off", 60111, Material.GRAY_DYE);
        reg("research_discovery", 60112, Material.BOOK);
        // v1.3.0 audit batch — remaining GUIs (achievements, recipes, stats, orders, research, table, batch)
        reg("ach_locked", 60120, Material.GRAY_DYE);
        reg("ach_bronze", 60121, Material.GOLD_INGOT);
        reg("ach_silver", 60122, Material.GOLD_INGOT);
        reg("ach_gold", 60123, Material.GOLD_INGOT);
        reg("ach_diamond", 60124, Material.GOLD_INGOT);
        reg("ach_unlocked", 60125, Material.GOLD_INGOT);
        reg("info", 60130, Material.CRAFTING_TABLE);
        reg("recipe_locked", 60140, Material.WRITTEN_BOOK);
        reg("recipe_learned", 60141, Material.KNOWLEDGE_BOOK);
        reg("ingredients", 60142, Material.BOOK);
        reg("leaderboard", 60143, Material.GOLDEN_APPLE);
        reg("queue_empty", 60150, Material.HOPPER);
        reg("order_daily", 60151, Material.PAPER);
        reg("order_weekly", 60152, Material.MAP);
        reg("order_ready", 60153, Material.PAPER, Material.MAP);
        reg("order_claimed", 60154, Material.LIME_DYE);
        reg("research_cond_met", 60160, Material.LIME_DYE);
        reg("research_cond_unmet", 60161, Material.RED_DYE);
        reg("research_no_node", 60162, Material.PAPER);
        reg("table_empty", 60163, Material.PAPER);
        reg("batch_summary", 60164, Material.BOOK);
        reg("batch_status", 60165, Material.EXPERIENCE_BOTTLE);
        reg("batch_confirm", 60166, Material.LIME_CONCRETE);
        // v1.4.0 — seasons / commissions / crafting events
        reg("seasons", 60170, Material.CLOCK);
        reg("commissions", 60171, Material.EMERALD);
        reg("events", 60172, Material.FIREWORK_ROCKET);
        reg("event_frenzy", 60173, Material.BLAZE_POWDER);
        reg("season_metric", 60174, Material.COMPASS);
        reg("seasons_empty", 60175, Material.PAPER);
        reg("commissions_empty", 60176, Material.PAPER);
        reg("events_empty", 60177, Material.PAPER);
    }

    private GuiIconPack() {}

    public static Map<String, Integer> defaultCommands() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Def> e : ICONS.entrySet()) out.put(e.getKey(), e.getValue().defaultCmd());
        return Collections.unmodifiableMap(out);
    }

    public static boolean isEnabled(PhoenixCraft plugin) {
        if (plugin == null) return false;
        return FeatureFlags.isGuiEnabled(plugin, "icon-pack")
                && plugin.getConfig().getBoolean("resource-pack.gui-icons.enabled", true);
    }

    /** Resolve the effective CMD for an icon key (config override or default). */
    public static Integer resolveCmd(PhoenixCraft plugin, String key) {
        Def def = ICONS.get(key);
        if (def == null) return null;
        int cmd = plugin.getConfig().getInt(
                "resource-pack.gui-icons.custom-model-data." + key, def.defaultCmd());
        if (cmd < RANGE_MIN || cmd > RANGE_MAX) return def.defaultCmd();
        return cmd;
    }

    /**
     * Apply the icon for {@code iconKey} to the item/meta when enabled, the
     * material matches the icon's expected material, and the key is known.
     */
    public static boolean apply(PhoenixCraft plugin, ItemStack item, ItemMeta meta, String iconKey) {
        if (item == null || meta == null || iconKey == null || !isEnabled(plugin)) return false;
        Def def = ICONS.get(iconKey);
        if (def == null) return false;
        boolean materialOk = false;
        for (Material m : def.materials()) {
            if (m == item.getType()) { materialOk = true; break; }
        }
        if (!materialOk) return false;
        Integer cmd = resolveCmd(plugin, iconKey);
        if (cmd == null) return false;
        meta.setCustomModelData(cmd);
        return true;
    }

    /**
     * Resolve an icon key from the standard button action/value/nameKey
     * triplet and apply it. Returns true when an icon was applied.
     */
    public static boolean applyByAction(PhoenixCraft plugin, ItemStack item, ItemMeta meta,
                                        String action, String value, String nameKey) {
        String key = resolveKey(action, value, nameKey);
        if (key == null) return false;
        return apply(plugin, item, meta, key);
    }

    /** Map GUI action/value/nameKey to a logical icon key (or null). */
    public static String resolveKey(String action, String value, String nameKey) {
        if (nameKey != null) {
            if (nameKey.startsWith("queue-")) {
                if (nameKey.contains("resume")) return "queue_resume";
                if (nameKey.contains("pause")) return "queue_pause";
                if (nameKey.contains("repeat-on")) return "queue_repeat_on";
                if (nameKey.contains("repeat-off")) return "queue_repeat_off";
            }
            if (nameKey.startsWith("research-back")) return "nav_back";
            if (nameKey.equals("research-track-on-name")) return "research_track_on";
            if (nameKey.equals("research-track-off-name")) return "research_track_off";
        }
        if (action == null) return null;
        return switch (action.toLowerCase(Locale.ROOT)) {
            case "paginate_prev" -> "nav_prev";
            case "paginate_next" -> "nav_next";
            case "main", "back_to_category" -> "nav_back";
            case "category" -> {
                String v = value == null ? "" : value.toLowerCase(Locale.ROOT);
                if (v.equals("rod") || v.equals("rods")) yield "tab_rod";
                if (v.equals("bait") || v.equals("baits")) yield "tab_bait";
                yield "tab_category";
            }
            case "search" -> "search";
            case "cycle_filter" -> "filter";
            case "cycle_sort" -> "sort";
            case "open_stats" -> "stats";
            case "open_achievements" -> "achievements";
            case "open_recipes" -> "recipes";
            case "open_favorites" -> "favorites";
            case "open_table" -> "table";
            case "open_queue" -> "queue";
            case "open_coop" -> "coop";
            case "open_orders" -> "orders";
            case "open_specializations" -> "spec";
            case "open_research" -> "research";
            case "open_seasons" -> "seasons";
            case "open_commissions" -> "commissions";
            case "open_events" -> "events";
            case "seasons_metric" -> "season_metric";
            case "craft" -> "craft";
            case "craft_and_close" -> "craft_close";
            case "craft_max" -> "craft_max";
            case "craft_disabled" -> "craft_disabled";
            case "batch_preview" -> "batch_preview";
            case "queue_add" -> "queue_add";
            case "table_picker" -> "table_picker";
            case "table_autofill" -> "table_autofill";
            case "table_clear" -> "table_clear";
            case "table_craft" -> "craft";
            default -> null;
        };
    }
}
