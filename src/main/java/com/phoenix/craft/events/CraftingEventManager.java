package com.phoenix.craft.events;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.craft.recipes.RecipeManager;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Scheduled crafting events (v1.4.0) — e.g. "Artisan Frenzy": recurring
 * time-window events that grant bonus XP, extra crit chance, crafting fee
 * discounts and rare blueprint drops while active.
 *
 * <p>Schedule is computed from epoch minutes:
 * {@code active = floorMod(minutes - offset, interval) < duration}.</p>
 *
 * @since 1.4.0
 */
public class CraftingEventManager {

    public static final class EventDef {
        public final String id;
        public final String displayName;
        public final Material material;
        public final int intervalMinutes;
        public final int durationMinutes;
        public final int offsetMinutes;
        public final double xpBonusPercent;
        public final double critBonus;
        public final double feeDiscountPercent;
        public final double blueprintDropChance;
        public final List<String> blueprintPool;

        EventDef(String id, String displayName, Material material, int intervalMinutes,
                 int durationMinutes, int offsetMinutes, double xpBonusPercent,
                 double critBonus, double feeDiscountPercent, double blueprintDropChance,
                 List<String> blueprintPool) {
            this.id = id;
            this.displayName = displayName;
            this.material = material;
            this.intervalMinutes = Math.max(1, intervalMinutes);
            this.durationMinutes = Math.max(1, Math.min(Math.max(1, intervalMinutes), durationMinutes));
            this.offsetMinutes = offsetMinutes;
            this.xpBonusPercent = Math.max(0.0, xpBonusPercent);
            this.critBonus = Math.max(0.0, Math.min(1.0, critBonus));
            this.feeDiscountPercent = Math.max(0.0, Math.min(100.0, feeDiscountPercent));
            this.blueprintDropChance = Math.max(0.0, Math.min(1.0, blueprintDropChance));
            this.blueprintPool = blueprintPool;
        }
    }

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private volatile List<EventDef> defs = new ArrayList<>();
    private final Set<String> activeIds = new HashSet<>();
    private BukkitTask task;

    public CraftingEventManager(PhoenixCraft plugin, Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        reloadDefs();
        long now = System.currentTimeMillis();
        for (EventDef def : defs) {
            if (isActive(def, now)) activeIds.add(def.id);
        }
        startTask();
        plugin.getLogger().info("CraftingEventManager enabled — " + defs.size()
                + " scheduled event(s), " + activeIds.size() + " active.");
        warnIfBlueprintDropsInactive();
    }

    /**
     * Blueprint drops are PhoenixFish recipe-book items (recipe-sharing).
     * If an event configures a blueprint drop chance while recipe-sharing is
     * disabled, the drop is meaningless — warn once so admins know why.
     */
    private void warnIfBlueprintDropsInactive() {
        boolean configured = false;
        for (EventDef def : defs) {
            if (def.blueprintDropChance > 0 && !def.blueprintPool.isEmpty()) {
                configured = true;
                break;
            }
        }
        if (!configured) return;
        RecipeManager rm = plugin.getRecipeManager();
        if (rm == null || !rm.isEnabled()) {
            plugin.getLogger().warning("CraftingEventManager: blueprint drops are configured, "
                    + "but recipe-sharing is disabled (features.recipe-sharing.enabled=false / "
                    + "recipe-sharing.enabled=false) — blueprint drops are skipped until recipe-sharing is enabled.");
        }
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "crafting-events")
                && plugin.getConfig().getBoolean("crafting-events.enabled", true);
    }

    // =====================================================================
    //  Schedule helpers
    // =====================================================================

    /** Pure active-window check based on epoch minutes. */
    public static boolean isActiveAt(long epochMillis, int intervalMinutes,
                                     int durationMinutes, int offsetMinutes) {
        if (intervalMinutes <= 0 || durationMinutes <= 0) return false;
        long minutes = Math.floorDiv(epochMillis, 60_000L);
        long mod = Math.floorMod(minutes - offsetMinutes, (long) intervalMinutes);
        return mod < durationMinutes;
    }

    public boolean isActive(EventDef def, long nowMillis) {
        return def != null && isActiveAt(nowMillis, def.intervalMinutes, def.durationMinutes, def.offsetMinutes);
    }

    public long getTimeUntilEndMillis(EventDef def, long nowMillis) {
        if (def == null) return 0L;
        long minutes = Math.floorDiv(nowMillis, 60_000L);
        long msPart = Math.floorMod(nowMillis, 60_000L);
        long mod = Math.floorMod(minutes - def.offsetMinutes, (long) def.intervalMinutes);
        if (mod >= def.durationMinutes) return 0L;
        return Math.max(0L, ((def.durationMinutes - mod) * 60_000L) - msPart);
    }

    public long getTimeUntilStartMillis(EventDef def, long nowMillis) {
        if (def == null) return 0L;
        long minutes = Math.floorDiv(nowMillis, 60_000L);
        long msPart = Math.floorMod(nowMillis, 60_000L);
        long mod = Math.floorMod(minutes - def.offsetMinutes, (long) def.intervalMinutes);
        if (mod < def.durationMinutes) return 0L;
        return Math.max(0L, ((def.intervalMinutes - mod) * 60_000L) - msPart);
    }

    // =====================================================================
    //  Effects
    // =====================================================================

    public List<EventDef> getEvents() {
        return List.copyOf(defs);
    }

    public List<EventDef> getActiveEvents() {
        long now = System.currentTimeMillis();
        List<EventDef> out = new ArrayList<>();
        for (EventDef def : defs) if (isActive(def, now)) out.add(def);
        return out;
    }

    public double getActiveXpBonusPercent() {
        double sum = 0.0;
        for (EventDef def : getActiveEvents()) sum += def.xpBonusPercent;
        return sum;
    }

    public double getActiveCritBonus() {
        double sum = 0.0;
        for (EventDef def : getActiveEvents()) sum += def.critBonus;
        return Math.min(1.0, sum);
    }

    public double getActiveFeeDiscountPercent() {
        double sum = 0.0;
        for (EventDef def : getActiveEvents()) sum += def.feeDiscountPercent;
        return Math.min(100.0, sum);
    }

    /** Roll active events' rare blueprint drops after a successful craft. */
    public void tryBlueprintDrop(Player player) {
        if (!isEnabled() || player == null) return;
        for (EventDef def : getActiveEvents()) {
            if (def.blueprintDropChance <= 0 || def.blueprintPool.isEmpty()) continue;
            if (ThreadLocalRandom.current().nextDouble() >= def.blueprintDropChance) continue;
            RecipeManager rm = plugin.getRecipeManager();
            if (rm == null || !rm.isEnabled()) continue;
            PhoenixFishAPI api = fishApiSupplier.get();
            if (api == null) continue;
            List<String> candidates = new ArrayList<>();
            for (String rid : def.blueprintPool) {
                if (rid == null || rid.isBlank()) continue;
                CraftRecipe recipe = api.getCraftingRecipe(rid.toLowerCase(Locale.ROOT));
                if (recipe != null) candidates.add(recipe.id());
            }
            if (candidates.isEmpty()) continue;
            String pick = candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
            ItemStack book = rm.createRecipeBook(pick);
            if (book == null) continue;
            var overflow = player.getInventory().addItem(book);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            Map<String, String> ph = Map.of("%event%", def.displayName, "%recipe%", pick);
            player.sendMessage(plugin.getMessageManager().getMessageRaw("events-blueprint-drop", true, ph));
            try {
                player.playSound(player, Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.1f);
            } catch (Throwable ignored) {
            }
            break;
        }
    }

    // =====================================================================
    //  Schedule task / broadcasting / config reload
    // =====================================================================

    private void startTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        long sec = Math.max(5, plugin.getConfig().getLong("crafting-events.check-interval-seconds", 30));
        long ticks = Math.max(100L, sec * 20L);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::checkTransitions, ticks, ticks);
    }

    public void checkTransitions() {
        if (!isEnabled()) return;
        long now = System.currentTimeMillis();
        Set<String> nowActive = new LinkedHashSet<>();
        for (EventDef def : defs) if (isActive(def, now)) nowActive.add(def.id);

        if (plugin.getConfig().getBoolean("crafting-events.broadcast", true)) {
            for (EventDef def : defs) {
                if (nowActive.contains(def.id) && !activeIds.contains(def.id)) {
                    broadcast("events-start-broadcast", def);
                } else if (!nowActive.contains(def.id) && activeIds.contains(def.id)) {
                    broadcast("events-end-broadcast", def);
                }
            }
        }
        activeIds.clear();
        activeIds.addAll(nowActive);
    }

    private void broadcast(String key, EventDef def) {
        Map<String, String> ph = Map.of("%event%", def.displayName, "%id%", def.id);
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(plugin.getMessageManager().getMessageRaw(key, true, ph));
            try {
                p.playSound(p, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.6f, 1.2f);
            } catch (Throwable ignored) {
            }
        }
    }

    private void reloadDefs() {
        List<EventDef> parsed = new ArrayList<>();
        List<Map<?, ?>> raw;
        try {
            raw = plugin.getConfig().getMapList("crafting-events.events");
        } catch (Throwable t) {
            plugin.getLogger().warning("crafting-events.events could not be read: " + t.getMessage());
            raw = List.of();
        }
        Set<String> seen = new HashSet<>();
        for (Map<?, ?> m : raw) {
            if (m == null) continue;
            try {
                String id = str(m, "id", "").trim().toLowerCase(Locale.ROOT);
                if (id.isEmpty() || !seen.add(id)) continue;
                String display = str(m, "display-name", id);
                Material mat = Material.matchMaterial(str(m, "material", "FIREWORK_ROCKET").toUpperCase(Locale.ROOT));
                if (mat == null) mat = Material.FIREWORK_ROCKET;
                int interval = Math.max(1, parseInt(m.get("interval-minutes"), 120));
                int duration = Math.max(1, parseInt(m.get("duration-minutes"), 15));
                int offset = parseInt(m.get("offset-minutes"), 0);
                double xp = parseDouble(m.get("xp-bonus-percent"), 0.0);
                double crit = parseDouble(m.get("crit-bonus"), 0.0);
                double fee = parseDouble(m.get("fee-discount-percent"), 0.0);
                double blueprint = parseDouble(m.get("blueprint-drop-chance"), 0.0);
                List<String> pool = new ArrayList<>();
                Object poolObj = m.get("blueprint-pool");
                if (poolObj instanceof List<?> list) {
                    for (Object o : list) {
                        if (o != null) {
                            String rid = String.valueOf(o).trim().toLowerCase(Locale.ROOT);
                            if (!rid.isEmpty()) pool.add(rid);
                        }
                    }
                }
                parsed.add(new EventDef(id, display, mat, interval, duration, offset,
                        xp, crit, fee, blueprint, pool));
            } catch (Throwable t) {
                plugin.getLogger().warning("Skipping malformed crafting event: " + t.getMessage());
            }
        }
        this.defs = parsed;
    }

    private static String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    private static int parseInt(Object o, int def) {
        if (o instanceof Number n) return n.intValue();
        try {
            return o != null ? Integer.parseInt(String.valueOf(o).trim()) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static double parseDouble(Object o, double def) {
        if (o instanceof Number n) return n.doubleValue();
        try {
            return o != null ? Double.parseDouble(String.valueOf(o).trim()) : def;
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** Refresh definitions + schedule after /pcraft reload (keeps current activity baseline silent). */
    public void reload() {
        reloadDefs();
        long now = System.currentTimeMillis();
        activeIds.clear();
        for (EventDef def : defs) if (isActive(def, now)) activeIds.add(def.id);
        startTask();
        warnIfBlueprintDropsInactive();
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }
}
