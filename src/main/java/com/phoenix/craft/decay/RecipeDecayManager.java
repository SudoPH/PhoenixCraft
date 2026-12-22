package com.phoenix.craft.decay;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.craft.recipes.RecipeManager;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Recipe decay / skill drift (F12). If a player hasn't crafted a recipe in
 * N days (config: {@code features.recipe-decay.days-until-forgotten},
 * default 30), they "forget" it — the learned state is removed from
 * {@link RecipeManager} and they must re-learn it via a recipe book.
 *
 * <p>Storage: {@code plugins/PhoenixCraft/recipe_decay.yml} —
 * {@code players.<uuid>.<recipeId> = lastCraftEpochMillis}.</p>
 *
 * @since 1.0.7 (feature #12)
 */
public class RecipeDecayManager {

    private final PhoenixCraft plugin;
    private final RecipeManager recipeManager;
    /** playerUuid → (recipeId → last craft epoch millis) */
    private final Map<UUID, Map<String, Long>> lastCraft = new ConcurrentHashMap<>();
    private volatile BukkitTask decayTask;
    private volatile boolean dirty = false;

    public RecipeDecayManager(PhoenixCraft plugin, RecipeManager recipeManager) {
        this.plugin = plugin;
        this.recipeManager = recipeManager;
        load();
        startDailyTask();
        plugin.getLogger().info("RecipeDecayManager enabled — threshold="
                + getDecayDays() + " days.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "recipe-decay")
                && plugin.getConfig().getBoolean("features.recipe-decay.enabled", false);
    }

    private long getDecayDays() {
        return Math.max(1L, plugin.getConfig().getLong(
                "features.recipe-decay.days-until-forgotten", 30));
    }

    private long getDecayMs() {
        return getDecayDays() * 86_400_000L;
    }

    // =====================================================================
    //  Tracking — called from CraftingGUIManager after a successful craft
    // =====================================================================

    public void recordCraft(UUID uuid, String recipeId) {
        if (!isEnabled() || uuid == null || recipeId == null) return;
        lastCraft.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>())
                .put(recipeId.toLowerCase(Locale.ROOT), System.currentTimeMillis());
        dirty = true;
    }

    // =====================================================================
    //  Daily decay task
    // =====================================================================

    private void startDailyTask() {
        if (!isEnabled()) return;
        // Every 24h (1_728_000 ticks), first sweep after 5 minutes.
        decayTask = Bukkit.getScheduler().runTaskTimer(plugin, this::runDecaySweep,
                6000L, 1_728_000L);
    }

    private void runDecaySweep() {
        if (!isEnabled() || recipeManager == null) return;
        long threshold = System.currentTimeMillis() - getDecayMs();
        boolean changed = false;

        for (Map.Entry<UUID, Map<String, Long>> playerEntry : lastCraft.entrySet()) {
            UUID uuid = playerEntry.getKey();
            Map<String, Long> recipes = playerEntry.getValue();
            List<String> forgotten = new ArrayList<>();
            Iterator<Map.Entry<String, Long>> it = recipes.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, Long> re = it.next();
                if (re.getValue() == null || re.getValue() >= threshold) continue;
                String recipeId = re.getKey();
                if (recipeManager.forgetPlayerRecipe(uuid, recipeId)) {
                    forgotten.add(recipeId);
                }
                it.remove();
                changed = true;
            }
            if (!forgotten.isEmpty()) {
                Player online = Bukkit.getPlayer(uuid);
                if (online != null && online.isOnline()) {
                    for (String recipeId : forgotten) {
                        online.sendMessage(plugin.getMessageManager().getMessage(
                                "recipe-decay-forgotten", true,
                                Map.of("%recipe%", recipeId)));
                    }
                }
            }
        }
        if (changed) {
            dirty = true;
            saveAsync();
        }
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "recipe_decay.yml");
    }

    private void load() {
        File file = getFile();
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = cfg.getConfigurationSection("players");
        if (players == null) return;
        for (String uuidStr : players.getKeys(false)) {
            UUID playerUuid;
            try {
                playerUuid = UUID.fromString(uuidStr);
            } catch (IllegalArgumentException e) {
                continue;
            }
            ConfigurationSection recipes = players.getConfigurationSection(uuidStr);
            if (recipes == null) continue;
            Map<String, Long> map = new ConcurrentHashMap<>();
            for (String recipeId : recipes.getKeys(false)) {
                long ts = recipes.getLong(recipeId, 0L);
                if (ts > 0) map.put(recipeId.toLowerCase(Locale.ROOT), ts);
            }
            if (!map.isEmpty()) lastCraft.put(playerUuid, map);
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Long>> e : lastCraft.entrySet()) {
            for (Map.Entry<String, Long> re : e.getValue().entrySet()) {
                cfg.set("players." + e.getKey() + "." + re.getKey(), re.getValue());
            }
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save recipe_decay.yml: " + e.getMessage());
        }
    }

    public void saveAsync() {
        if (!dirty) return;
        final FileConfiguration snapshot = new YamlConfiguration();
        synchronized (this) {
            if (!dirty) return;
            for (Map.Entry<UUID, Map<String, Long>> e : lastCraft.entrySet()) {
                for (Map.Entry<String, Long> re : e.getValue().entrySet()) {
                    snapshot.set("players." + e.getKey() + "." + re.getKey(), re.getValue());
                }
            }
            dirty = false;
        }
        try {
            snapshot.save(getFile());
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save recipe_decay.yml (async): " + e.getMessage());
            dirty = true;
        }
    }

    public void shutdown() {
        if (decayTask != null) {
            decayTask.cancel();
            decayTask = null;
        }
        save();
    }
}
