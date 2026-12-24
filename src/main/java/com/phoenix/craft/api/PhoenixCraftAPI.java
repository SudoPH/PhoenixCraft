package com.phoenix.craft.api;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.attributes.RecipeAttributesManager;
import com.phoenix.craft.blackmarket.BlackMarketManager;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.craft.discovery.DiscoveryManager;
import com.phoenix.craft.favorites.FavoritesManager;
import com.phoenix.craft.queue.CraftingQueueManager;
import com.phoenix.craft.rental.RentalManager;
import com.phoenix.craft.stats.StatsManager;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.Bukkit;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Public, read-only service facade for PhoenixCraft. Registered in Bukkit's
 * {@code ServicesManager} while the plugin is enabled so third-party plugins
 * can query crafting progress and side-system state without touching internal
 * managers.
 *
 * <pre>{@code
 * PhoenixCraftAPI api = Bukkit.getServicesManager().load(PhoenixCraftAPI.class);
 * int level = api.getCraftingLevel(player.getUniqueId());
 * }</pre>
 *
 * <p>All methods are null-safe and return zero/empty values when the
 * corresponding feature is disabled.</p>
 *
 * @since 1.2.1
 */
public final class PhoenixCraftAPI {

    private final PhoenixCraft plugin;

    public PhoenixCraftAPI(PhoenixCraft plugin) {
        this.plugin = plugin;
    }

    /** Convenience lookup for the registered service instance (may be null). */
    public static PhoenixCraftAPI getInstance() {
        return Bukkit.getServicesManager().load(PhoenixCraftAPI.class);
    }

    /** The underlying PhoenixFish API instance. */
    public PhoenixFishAPI getPhoenixFishAPI() {
        return plugin.getFishApi();
    }

    // ------------------------------------------------------------------
    //  PhoenixFish progression
    // ------------------------------------------------------------------

    public int getCraftingLevel(UUID uuid) {
        PhoenixFishAPI fish = plugin.getFishApi();
        return fish == null || uuid == null ? 0 : fish.getCraftingLevel(uuid);
    }

    public int getCraftingXp(UUID uuid) {
        PhoenixFishAPI fish = plugin.getFishApi();
        return fish == null || uuid == null ? 0 : fish.getCraftingXp(uuid);
    }

    public int getCraftingXpRequired(UUID uuid) {
        PhoenixFishAPI fish = plugin.getFishApi();
        return fish == null || uuid == null ? 0 : fish.getCraftingXpRequired(uuid);
    }

    // ------------------------------------------------------------------
    //  Stats / discovery / favorites
    // ------------------------------------------------------------------

    public int getTotalCrafts(UUID uuid) {
        StatsManager stats = plugin.getStatsManager();
        if (stats == null || uuid == null) return 0;
        return stats.getStats(uuid).totalCrafts;
    }

    public int getCriticalSuccesses(UUID uuid) {
        StatsManager stats = plugin.getStatsManager();
        if (stats == null || uuid == null) return 0;
        return stats.getStats(uuid).totalCriticals;
    }

    public int getTotalXpEarned(UUID uuid) {
        StatsManager stats = plugin.getStatsManager();
        if (stats == null || uuid == null) return 0;
        return stats.getStats(uuid).totalXpEarned;
    }

    public int getDiscoveredCount(UUID uuid) {
        DiscoveryManager discovery = plugin.getDiscoveryManager();
        if (discovery == null || uuid == null) return 0;
        return discovery.getDiscoveredCount(uuid);
    }

    public Set<String> getDiscoveredRecipes(UUID uuid) {
        DiscoveryManager discovery = plugin.getDiscoveryManager();
        if (discovery == null || uuid == null) return Set.of();
        return discovery.getDiscovered(uuid);
    }

    public int getTotalRecipeCount() {
        PhoenixFishAPI fish = plugin.getFishApi();
        if (fish == null) return 0;
        List<?> recipes = fish.getCraftingRecipes();
        return recipes == null ? 0 : recipes.size();
    }

    public List<String> getFavorites(UUID uuid) {
        FavoritesManager favorites = plugin.getFavoritesManager();
        if (favorites == null || uuid == null) return List.of();
        return favorites.getFavorites(uuid);
    }

    public int getFavoriteCount(UUID uuid) {
        FavoritesManager favorites = plugin.getFavoritesManager();
        if (favorites == null || uuid == null) return 0;
        return favorites.getFavoriteCount(uuid);
    }

    // ------------------------------------------------------------------
    //  Queue
    // ------------------------------------------------------------------

    public int getQueuedCount(UUID uuid) {
        CraftingQueueManager queue = plugin.getQueueManager();
        if (queue == null || uuid == null) return 0;
        return queue.getQueuedCount(uuid);
    }

    public int getTotalQueued() {
        CraftingQueueManager queue = plugin.getQueueManager();
        return queue == null ? 0 : queue.getTotalQueued();
    }

    // ------------------------------------------------------------------
    //  Rentals / black market timers
    // ------------------------------------------------------------------

    public int getActiveRentalCount(UUID uuid) {
        RentalManager rentals = plugin.getRentalManager();
        if (rentals == null || uuid == null) return 0;
        return rentals.getActiveRentals(uuid).size();
    }

    /**
     * Epoch millis when the player's soonest-expiring active rental ends, or
     * {@code 0} when there is no active rental.
     */
    public long getNearestRentalExpiry(UUID uuid) {
        RentalManager rentals = plugin.getRentalManager();
        if (rentals == null || uuid == null) return 0L;
        long nearest = 0L;
        for (RentalManager.Rental r : rentals.getActiveRentals(uuid)) {
            if (nearest == 0L || r.expiresAt < nearest) nearest = r.expiresAt;
        }
        return nearest;
    }

    /**
     * Milliseconds until the next black-market stock refresh, or {@code 0}
     * when the black market is disabled, manual-only, or overdue.
     */
    public long getBlackMarketRefreshRemainingMillis() {
        BlackMarketManager market = plugin.getBlackMarketManager();
        if (market == null) return 0L;
        return market.getTimeUntilRefresh();
    }

    /** Whether a PhoenixCraft feature flag ({@code features.<name>.enabled}) is on. */
    public boolean isFeatureEnabled(String feature) {
        return feature != null && FeatureFlags.isEnabled(plugin, feature);
    }

    /** v1.3.0 — selected specialization key ({@code rodsmith}/{@code baitmaster}/{@code artisan}) or {@code none}. */
    public String getSpecialization(UUID uuid) {
        var manager = plugin.getSpecializationManager();
        if (manager == null || uuid == null) return "none";
        var spec = manager.get(uuid);
        return spec == null ? "none" : spec.configKey();
    }

    /** v1.3.0 — number of active daily + weekly Artisan Board orders. */
    public int getActiveOrderCount() {
        var manager = plugin.getArtisanBoardManager();
        return manager == null ? 0 : manager.getActiveOrders().size();
    }

    /** v1.3.0 — recipes the player is tracking from the research tree. */
    public List<String> getTrackedRecipes(UUID uuid) {
        var manager = plugin.getResearchManager();
        if (manager == null || uuid == null) return List.of();
        return manager.getTracked(uuid);
    }

    // ------------------------------------------------------------------
    //  v1.4.0 — seasons / commissions / events
    // ------------------------------------------------------------------

    public String getSeasonKey() {
        var manager = plugin.getSeasonManager();
        return manager == null ? "none" : String.valueOf(manager.getSeasonKey());
    }

    public int getSeasonRank(UUID uuid) {
        var manager = plugin.getSeasonManager();
        if (manager == null || uuid == null) return 0;
        return manager.getPlayerRank(uuid, manager.getRankingMetric());
    }

    public int getSeasonXp(UUID uuid) {
        var manager = plugin.getSeasonManager();
        return manager == null || uuid == null ? 0 : manager.getStats(uuid).xp;
    }

    public int getSeasonCrafts(UUID uuid) {
        var manager = plugin.getSeasonManager();
        return manager == null || uuid == null ? 0 : manager.getStats(uuid).crafts;
    }

    public int getSeasonCriticals(UUID uuid) {
        var manager = plugin.getSeasonManager();
        return manager == null || uuid == null ? 0 : manager.getStats(uuid).criticals;
    }

    public int getOpenCommissionCount() {
        var manager = plugin.getCommissionManager();
        return manager == null ? 0 : manager.getOpenCount();
    }

    /** Active crafting event IDs (empty when none are running). */
    public List<String> getActiveEventIds() {
        var manager = plugin.getCraftingEventManager();
        if (manager == null) return List.of();
        return manager.getActiveEvents().stream().map(d -> d.id).toList();
    }

    /** Access to the per-recipe extended attributes (success/crit/scale/conditions). */
    public RecipeAttributesManager getRecipeAttributes() {
        return plugin.getAttributesManager();
    }
}
