package com.phoenix.craft.discovery;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.api.event.RecipeDiscoverEvent;
import com.phoenix.craft.util.MessageManager;
import com.phoenix.craft.util.NotificationHelper;
import com.phoenix.fish.api.CraftRecipe;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks first-time recipe crafts and awards bonus XP.
 *
 * <p>When a player crafts a recipe for the very first time, they receive
 * bonus XP (calculated from the recipe's normal XP × a configurable
 * multiplier). This encourages variety — players are rewarded for trying
 * new recipes instead of spamming the same one.</p>
 *
 * <p>Storage: {@code plugins/PhoenixCraft/discovered_recipes.yml}</p>
 *
 * @since 0.6.0
 */
public class DiscoveryManager {

    private final PhoenixCraft plugin;
    private final MessageManager messages;
    /** Cached for the constructor's initial boot decision only — reload picks
     *  up the live value via {@link #isEnabled()}. */
    private final boolean enabledAtBoot;

    private final Map<UUID, Set<String>> discovered = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    public DiscoveryManager(PhoenixCraft plugin, MessageManager messages) {
        this.plugin = plugin;
        this.messages = messages;
        this.enabledAtBoot = com.phoenix.craft.config.FeatureFlags.isEnabled(plugin, "discovery");

        if (enabledAtBoot) {
            load();
            plugin.getLogger().info("DiscoveryManager enabled — tracking "
                    + discovered.size() + " players' discoveries.");
        } else {
            plugin.getLogger().info("DiscoveryManager disabled (discovery.enabled=false).");
        }
    }

    /** Live config read — picks up /pcraft reload changes immediately. */
    public boolean isEnabled() {
        return com.phoenix.craft.config.FeatureFlags.isEnabled(plugin, "discovery")
                && plugin.getConfig().getBoolean("discovery.enabled", true);
    }

    private File getFile() {
        return new File(plugin.getDataFolder(), "discovered_recipes.yml");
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
                discovered.put(uuid, new HashSet<>(players.getStringList(uuidStr)));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        File file = getFile();
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, Set<String>> entry : discovered.entrySet()) {
            cfg.set("players." + entry.getKey().toString(),
                    new java.util.ArrayList<>(entry.getValue()));
        }
        try {
            cfg.save(file);
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save discovered_recipes.yml: " + e.getMessage());
        }
    }

    public void shutdown() {
        save();
    }

    public boolean hasDiscovered(UUID uuid, String recipeId) {
        if (!isEnabled()) return true;
        Set<String> set = discovered.get(uuid);
        return set != null && set.contains(recipeId.toLowerCase(Locale.ROOT));
    }

    public int getDiscoveredCount(UUID uuid) {
        if (!isEnabled()) return 0;
        Set<String> set = discovered.get(uuid);
        return set != null ? set.size() : 0;
    }

    /** Immutable snapshot of the recipe IDs this player has discovered. */
    public Set<String> getDiscovered(UUID uuid) {
        if (!isEnabled() || uuid == null) return Set.of();
        Set<String> set = discovered.get(uuid);
        return set == null ? Set.of() : Set.copyOf(set);
    }

    /**
     * Check if this is the player's first craft of this recipe.
     * If so, return the bonus XP to award and notify the player.
     *
     * @return bonus XP (0 if not first craft or disabled)
     */
    public int checkDiscovery(Player player, CraftRecipe recipe, int craftedCount) {
        if (!isEnabled()) return 0;
        UUID uuid = player.getUniqueId();
        String recipeId = recipe.id().toLowerCase(Locale.ROOT);
        if (hasDiscovered(uuid, recipeId)) return 0;

        Set<String> set = discovered.computeIfAbsent(uuid, k -> new HashSet<>());
        set.add(recipeId);
        dirty = true;
        save();

        int bonusXp = calculateBonusXp(recipe);
        if (bonusXp > 0) notifyDiscovery(player, recipe, bonusXp);
        try {
            Bukkit.getPluginManager().callEvent(new RecipeDiscoverEvent(player, recipe, bonusXp));
        } catch (Throwable ignored) {
        }
        return bonusXp;
    }

    private int calculateBonusXp(CraftRecipe recipe) {
        double multiplier = plugin.getConfig().getDouble("discovery.bonus-xp-multiplier", 4.0);
        int minBonus = plugin.getConfig().getInt("discovery.min-bonus-xp", 10);
        int maxBonus = plugin.getConfig().getInt("discovery.max-bonus-xp", 500);
        int calculated = (int) (recipe.xpReward() * multiplier);
        if (calculated < minBonus) calculated = minBonus;
        if (maxBonus > 0 && calculated > maxBonus) calculated = maxBonus;
        return calculated;
    }

    private void notifyDiscovery(Player player, CraftRecipe recipe, int bonusXp) {
        // v1.1.2 — NPE hardening: recipe.resultItem() can be null if the
        // PhoenixFish recipe definition is corrupted or being reloaded
        // mid-craft. Previously this NPE'd on .hasItemMeta() and silently
        // swallowed the discovery notification (the catch-all try block in
        // checkDiscovery swallowed the NPE, so the player never got told
        // they discovered a new recipe — only the XP was awarded).
        ItemStack resultItem = recipe.resultItem();
        String recipeName;
        if (resultItem == null) {
            recipeName = recipe.id();
        } else if (resultItem.hasItemMeta()
                && resultItem.getItemMeta() != null
                && resultItem.getItemMeta().hasDisplayName()) {
            recipeName = MiniMessage.miniMessage().serialize(resultItem.getItemMeta().displayName());
        } else {
            recipeName = recipe.id();
        }

        Map<String, String> ph = Map.of("%recipe%", recipeName, "%xp%", String.valueOf(bonusXp));

        // 1. Chat (config-driven) — use getMessageRaw because %recipe% may contain MiniMessage tags
        if (NotificationHelper.shouldSendDiscoveryChat(plugin)) {
            player.sendMessage(messages.getMessageRaw("discovery-first-craft", true, ph));
        }

        // 2. Title (config-driven) — same reason
        if (NotificationHelper.shouldShowDiscoveryTitle(plugin)) {
            try {
                Title.Times times = Title.Times.times(
                        java.time.Duration.ofMillis(300),
                        java.time.Duration.ofMillis(3000),
                        java.time.Duration.ofMillis(800));
                Title title = Title.title(
                        messages.getMessageRaw("discovery-title", ph),
                        messages.getMessageRaw("discovery-subtitle", ph), times);
                player.showTitle(title);
            } catch (Exception ignored) {
            }
        }

        // 3. Sound (config-driven)
        if (NotificationHelper.shouldPlayDiscoverySound(plugin)) {
            String soundName = plugin.getConfig().getString("discovery.discovery-sound",
                    "UI_TOAST_CHALLENGE_COMPLETE");
            try {
                Sound sound = Sound.valueOf(soundName.toUpperCase(Locale.ROOT));
                player.playSound(player, sound, 0.7f, 1.0f);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }
}
