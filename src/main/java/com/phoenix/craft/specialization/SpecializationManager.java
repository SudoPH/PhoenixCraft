package com.phoenix.craft.specialization;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Crafting specializations (v1.3.0): Rodsmith, Baitmaster and Artisan.
 *
 * <p>Each player picks one specialization from the selection GUI
 * ({@code /pcraft spec}). Switching from one specialization to another costs
 * PhoenixFish balance (the first selection is free).</p>
 *
 * <p>Storage: {@code plugins/PhoenixCraft/specializations.yml}</p>
 *
 * @since 1.3.0
 */
public class SpecializationManager {

    public enum Spec {
        RODSMITH("rodsmith"),
        BAITMASTER("baitmaster"),
        ARTISAN("artisan");

        private final String configKey;

        Spec(String configKey) { this.configKey = configKey; }

        public String configKey() { return configKey; }

        public static Spec parse(String raw) {
            if (raw == null) return null;
            String s = raw.trim().toLowerCase(Locale.ROOT);
            for (Spec spec : values()) {
                if (spec.name().toLowerCase(Locale.ROOT).equals(s) || spec.configKey.equals(s)) return spec;
            }
            return null;
        }
    }

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final Map<UUID, Spec> selected = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    public SpecializationManager(PhoenixCraft plugin, Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        load();
        plugin.getLogger().info("SpecializationManager enabled — " + selected.size() + " players specialized.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "specializations")
                && plugin.getConfig().getBoolean("specializations.enabled", true);
    }

    public Spec get(UUID uuid) {
        return uuid == null ? null : selected.get(uuid);
    }

    public double getSwitchCost() {
        return Math.max(0.0, plugin.getConfig().getDouble("specializations.switch-cost", 100.0));
    }

    /**
     * Select (or switch to) a specialization. First selection is free;
     * switching costs {@code specializations.switch-cost} from the player's
     * PhoenixFish balance.
     *
     * @return null on success, or a message key on failure
     */
    public String select(Player player, Spec spec) {
        if (!isEnabled()) return "spec-disabled";
        if (player == null || spec == null) return "spec-invalid";
        UUID uuid = player.getUniqueId();
        Spec current = selected.get(uuid);
        if (current == spec) return "spec-same";
        if (current != null) {
            double cost = getSwitchCost();
            if (cost > 0) {
                PhoenixFishAPI api = fishApiSupplier.get();
                if (api == null) return "spec-insufficient-funds";
                if (api.getBalance(uuid) < cost) return "spec-insufficient-funds";
                if (!api.withdrawPlayer(uuid, cost)) return "spec-insufficient-funds";
            }
        }
        selected.put(uuid, spec);
        dirty = true;
        saveAsync();
        return null;
    }

    // =====================================================================
    //  Effect helpers (called from the craft pipeline)
    // =====================================================================

    private boolean isRod(CraftRecipe recipe) {
        return recipe != null && recipe.category() != null && "rod".equalsIgnoreCase(recipe.category());
    }

    private boolean isBait(CraftRecipe recipe) {
        return recipe != null && recipe.category() != null && "bait".equalsIgnoreCase(recipe.category());
    }

    /** Extra crit chance for Rodsmith on rod recipes (0.0 otherwise). */
    public double critBonus(UUID uuid, CraftRecipe recipe) {
        if (!isEnabled() || get(uuid) != Spec.RODSMITH || !isRod(recipe)) return 0.0;
        double bonus = plugin.getConfig().getDouble("specializations.rodsmith.crit-bonus", 0.05);
        return Math.max(0.0, Math.min(1.0, bonus));
    }

    /** Bonus XP for Rodsmith on rod recipes, given the base XP. */
    public int xpBonus(UUID uuid, CraftRecipe recipe, int baseXp) {
        if (!isEnabled() || baseXp <= 0 || get(uuid) != Spec.RODSMITH || !isRod(recipe)) return 0;
        double pct = plugin.getConfig().getDouble("specializations.rodsmith.xp-bonus-percent", 10.0);
        if (pct <= 0) return 0;
        return (int) Math.round(baseXp * (pct / 100.0));
    }

    /** Absolute success-chance bonus for Artisan (reduces failure chance). */
    public double failureReduction(UUID uuid, CraftRecipe recipe) {
        if (!isEnabled() || get(uuid) != Spec.ARTISAN) return 0.0;
        double r = plugin.getConfig().getDouble("specializations.artisan.failure-reduction", 0.10);
        return Math.max(0.0, Math.min(1.0, r));
    }

    /** Crafting fee discount percent for Artisan (0-100). */
    public double feeDiscountPercent(UUID uuid) {
        if (!isEnabled() || get(uuid) != Spec.ARTISAN) return 0.0;
        double pct = plugin.getConfig().getDouble("specializations.artisan.fee-discount-percent", 15.0);
        return Math.max(0.0, Math.min(100.0, pct));
    }

    /** Roll Baitmaster's extra-yield chance on bait recipes. */
    public boolean rollBaitExtraYield(UUID uuid, CraftRecipe recipe) {
        if (!isEnabled() || get(uuid) != Spec.BAITMASTER || !isBait(recipe)) return false;
        double chance = plugin.getConfig().getDouble("specializations.baitmaster.extra-yield-chance", 0.25);
        if (chance <= 0) return false;
        if (chance >= 1.0) return true;
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    public int baitExtraYieldAmount() {
        return Math.max(1, plugin.getConfig().getInt("specializations.baitmaster.extra-yield-amount", 1));
    }

    /** Roll Baitmaster's material-save chance on bait recipes. */
    public boolean rollBaitMaterialSave(UUID uuid, CraftRecipe recipe) {
        if (!isEnabled() || get(uuid) != Spec.BAITMASTER || !isBait(recipe)) return false;
        double chance = plugin.getConfig().getDouble("specializations.baitmaster.material-save-chance", 0.25);
        if (chance <= 0) return false;
        if (chance >= 1.0) return true;
        return ThreadLocalRandom.current().nextDouble() < chance;
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "specializations.yml");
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
                Spec spec = Spec.parse(players.getString(uuidStr));
                if (spec != null) selected.put(uuid, spec);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Spec> e : selected.entrySet()) {
            cfg.set("players." + e.getKey(), e.getValue().configKey());
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save specializations.yml: " + ex.getMessage());
        }
    }

    public void saveAsync() {
        if (dirty) save();
    }

    public void shutdown() {
        save();
    }
}
