package com.phoenix.craft.steps;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.attributes.RecipeAttributesManager;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Multi-step crafting sequences (F6). A recipe may declare an ordered list
 * of prerequisite "step" recipes that must be completed in sequence before
 * the final recipe can be crafted.
 *
 * <p>Progress is tracked per-player: player → (finalRecipeId → completed
 * step count), persisted in {@code steps_progress.yml}. The GUI shows
 * "Step 2/3" in the recipe detail lore and blocks crafting until every step
 * is completed.</p>
 *
 * @since 1.0.7 (feature #6)
 */
public class MultiStepManager {

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final RecipeAttributesManager attributes;
    /** playerUuid → (finalRecipeId → completed step count) */
    private final Map<UUID, Map<String, Integer>> progress = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    public MultiStepManager(PhoenixCraft plugin,
                              Supplier<PhoenixFishAPI> fishApiSupplier,
                              RecipeAttributesManager attributes) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        this.attributes = attributes;
        load();
        plugin.getLogger().info("MultiStepManager enabled — tracking "
                + progress.size() + " players' step progress.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "multi-step");
    }

    /** Returns the ordered list of step recipe IDs for a final recipe. */
    public List<String> getSteps(String recipeId) {
        if (recipeId == null) return List.of();
        return attributes.getSteps(recipeId);
    }

    public boolean hasSteps(String recipeId) {
        return recipeId != null && attributes.hasSteps(recipeId);
    }

    /** Returns the player's completed step count (0 = not started). */
    public int getCurrentStep(UUID uuid, String recipeId) {
        if (uuid == null || recipeId == null) return 0;
        Map<String, Integer> m = progress.get(uuid);
        if (m == null) return 0;
        return m.getOrDefault(recipeId.toLowerCase(Locale.ROOT), 0);
    }

    /** Returns the total number of steps (NOT counting the final recipe itself). */
    public int getTotalSteps(String recipeId) {
        return getSteps(recipeId).size();
    }

    /**
     * Initialize progress tracking for a final recipe (e.g. on detail view).
     */
    public void ensureTracking(UUID uuid, String recipeId) {
        if (uuid == null || recipeId == null || !attributes.hasSteps(recipeId)) return;
        progress.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>())
                .putIfAbsent(recipeId.toLowerCase(Locale.ROOT), 0);
    }

    /** Reset progress for a final recipe (e.g. on admin reset). */
    public void resetProgress(UUID uuid, String recipeId) {
        if (uuid == null || recipeId == null) return;
        Map<String, Integer> m = progress.get(uuid);
        if (m != null && m.remove(recipeId.toLowerCase(Locale.ROOT)) != null) {
            dirty = true;
            saveAsync();
        }
    }

    /**
     * Check if the player has completed all steps required for the final
     * recipe. Returns true when the recipe has no steps configured.
     */
    public boolean isUnlocked(UUID uuid, String recipeId) {
        if (!attributes.hasSteps(recipeId)) return true;
        return getCurrentStep(uuid, recipeId) >= getTotalSteps(recipeId);
    }

    /**
     * Advance progress after a successful craft of {@code craftedRecipeId}.
     * Checks every candidate final recipe (those with configured steps): if
     * the next expected step of a final recipe equals the crafted recipe,
     * its progress is incremented.
     *
     * @return true if at least one final recipe's progress advanced
     */
    public boolean onCraftSuccess(UUID uuid, String craftedRecipeId,
                                    Collection<String> candidateFinals) {
        if (uuid == null || craftedRecipeId == null || candidateFinals == null) return false;
        String crafted = craftedRecipeId.toLowerCase(Locale.ROOT);
        Map<String, Integer> m = progress.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
        boolean advanced = false;
        for (String finalId : candidateFinals) {
            if (finalId == null || finalId.isBlank()) continue;
            String fkey = finalId.toLowerCase(Locale.ROOT);
            if (!attributes.hasSteps(fkey)) continue;
            List<String> steps = attributes.getSteps(fkey);
            int current = m.getOrDefault(fkey, 0);
            if (current >= steps.size()) continue;
            if (steps.get(current) != null && steps.get(current).equalsIgnoreCase(crafted)) {
                m.put(fkey, current + 1);
                advanced = true;
            }
        }
        if (advanced) {
            dirty = true;
            saveAsync();
        }
        return advanced;
    }

    /** Legacy entry point — advances tracked finals only. */
    public boolean recordStepCraft(UUID uuid, String stepRecipeId) {
        if (uuid == null || stepRecipeId == null) return false;
        Map<String, Integer> m = progress.get(uuid);
        if (m == null) return false;
        return onCraftSuccess(uuid, stepRecipeId, new ArrayList<>(m.keySet()));
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "steps_progress.yml");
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
                ConfigurationSection rec = players.getConfigurationSection(uuidStr);
                if (rec == null) continue;
                Map<String, Integer> m = new ConcurrentHashMap<>();
                for (String rId : rec.getKeys(false)) {
                    m.put(rId.toLowerCase(Locale.ROOT), rec.getInt(rId, 0));
                }
                progress.put(uuid, m);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, Integer>> e : progress.entrySet()) {
            for (Map.Entry<String, Integer> pe : e.getValue().entrySet()) {
                cfg.set("players." + e.getKey() + "." + pe.getKey(), pe.getValue());
            }
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save steps_progress.yml: " + e.getMessage());
        }
    }

    public void saveAsync() {
        if (!dirty) return;
        final FileConfiguration snapshot = new YamlConfiguration();
        synchronized (this) {
            if (!dirty) return;
            for (Map.Entry<UUID, Map<String, Integer>> e : progress.entrySet()) {
                for (Map.Entry<String, Integer> pe : e.getValue().entrySet()) {
                    snapshot.set("players." + e.getKey() + "." + pe.getKey(), pe.getValue());
                }
            }
            dirty = false;
        }
        try {
            snapshot.save(getFile());
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save steps_progress.yml (async): " + e.getMessage());
            dirty = true;
        }
    }

    public void shutdown() {
        save();
    }
}
