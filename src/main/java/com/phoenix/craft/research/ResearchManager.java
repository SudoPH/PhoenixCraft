package com.phoenix.craft.research;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Persists the recipes a player is tracking from the Research / Recipe Tree
 * GUI ({@code /pcraft tree}). Tracked recipes are highlighted in the research
 * list so players can keep an eye on dependency or discovery progress.
 *
 * <p>Storage: {@code plugins/PhoenixCraft/research_tracking.yml}</p>
 *
 * @since 1.3.0
 */
public class ResearchManager {

    private final PhoenixCraft plugin;
    private final Map<UUID, Set<String>> tracked = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    public ResearchManager(PhoenixCraft plugin) {
        this.plugin = plugin;
        load();
        plugin.getLogger().info("ResearchManager enabled — tracking " + tracked.size() + " players' research.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "research-tree")
                && plugin.getConfig().getBoolean("research-tree.enabled", true);
    }

    public boolean isTracked(UUID uuid, String recipeId) {
        if (uuid == null || recipeId == null) return false;
        Set<String> set = tracked.get(uuid);
        return set != null && set.contains(recipeId.toLowerCase(Locale.ROOT));
    }

    public List<String> getTracked(UUID uuid) {
        if (uuid == null) return List.of();
        Set<String> set = tracked.get(uuid);
        if (set == null) return List.of();
        synchronized (set) {
            return List.copyOf(set);
        }
    }

    /** Toggle tracking; returns the new state (true = now tracked). */
    public boolean toggleTracked(UUID uuid, String recipeId) {
        if (uuid == null || recipeId == null) return false;
        Set<String> set = tracked.computeIfAbsent(uuid, k -> Collections.synchronizedSet(new LinkedHashSet<>()));
        String id = recipeId.toLowerCase(Locale.ROOT);
        boolean now;
        synchronized (set) {
            if (set.contains(id)) {
                set.remove(id);
                now = false;
            } else {
                set.add(id);
                now = true;
            }
        }
        dirty = true;
        saveAsync();
        return now;
    }

    private File getFile() {
        return new File(plugin.getDataFolder(), "research_tracking.yml");
    }

    private void load() {
        File file = getFile();
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = cfg.getConfigurationSection("players");
        if (players == null) return;
        for (String uuidStr : players.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                List<String> ids = players.getStringList(uuidStr);
                Set<String> set = Collections.synchronizedSet(new LinkedHashSet<>());
                for (String id : ids) if (id != null && !id.isBlank()) set.add(id.toLowerCase(Locale.ROOT));
                if (!set.isEmpty()) tracked.put(uuid, set);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Set<String>> e : tracked.entrySet()) {
            synchronized (e.getValue()) {
                cfg.set("players." + e.getKey(), new ArrayList<>(e.getValue()));
            }
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save research_tracking.yml: " + ex.getMessage());
        }
    }

    public void saveAsync() {
        if (dirty) save();
    }

    public void shutdown() {
        save();
    }
}
