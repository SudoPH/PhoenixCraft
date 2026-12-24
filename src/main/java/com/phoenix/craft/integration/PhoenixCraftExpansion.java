package com.phoenix.craft.integration;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.blackmarket.BlackMarketManager;
import com.phoenix.craft.discovery.DiscoveryManager;
import com.phoenix.craft.favorites.FavoritesManager;
import com.phoenix.craft.queue.CraftingQueueManager;
import com.phoenix.craft.rental.RentalManager;
import com.phoenix.craft.stats.StatsManager;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * PlaceholderAPI expansion for PhoenixCraft ({@code %phoenixcraft_<key>%}).
 *
 * <p>Every placeholder is resolved live from the currently active managers,
 * so values follow {@code /pcraft reload} changes and return zero when the
 * corresponding feature is disabled.</p>
 *
 * @since 1.2.1
 */
public final class PhoenixCraftExpansion extends PlaceholderExpansion {

    private final PhoenixCraft plugin;

    public PhoenixCraftExpansion(PhoenixCraft plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "phoenixcraft";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Sudo";
    }

    @Override
    public @NotNull String getVersion() {
        try {
            return plugin.getPluginMeta().getVersion();
        } catch (Throwable t) {
            return "1.2.1";
        }
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(OfflinePlayer player, @NotNull String params) {
        String key = params == null ? "" : params.toLowerCase(Locale.ROOT).trim();

        // Black-market timer does not require a player.
        if (key.equals("blackmarket_time") || key.equals("blackmarket_refresh")) {
            return String.valueOf(getBlackMarketRemainingSeconds());
        }
        if (key.equals("blackmarket_time_formatted") || key.equals("blackmarket_refresh_formatted")) {
            return formatClock(getBlackMarketRemainingSeconds());
        }
        // v1.4.0 — global season / commission / event placeholders
        if (key.equals("season") || key.equals("season_key")) {
            var sm = plugin.getSeasonManager();
            return sm == null ? "none" : String.valueOf(sm.getSeasonKey());
        }
        if (key.equals("commissions") || key.equals("commission_count") || key.equals("open_commissions")) {
            var cm = plugin.getCommissionManager();
            return String.valueOf(cm == null ? 0 : cm.getOpenCount());
        }
        if (key.equals("event") || key.equals("active_event")) {
            var em = plugin.getCraftingEventManager();
            if (em == null) return "none";
            var active = em.getActiveEvents();
            return active.isEmpty() ? "none" : active.get(0).id;
        }
        if (key.equals("event_time") || key.equals("active_event_time")) {
            var em = plugin.getCraftingEventManager();
            if (em == null) return "0";
            long now = System.currentTimeMillis();
            for (var def : em.getActiveEvents()) {
                return String.valueOf(em.getTimeUntilEndMillis(def, now) / 1000L);
            }
            return "0";
        }

        if (player == null) return null;
        UUID uuid = player.getUniqueId();

        switch (key) {
            case "level":
                return String.valueOf(getCraftingLevel(uuid));
            case "xp":
                return String.valueOf(getCraftingXp(uuid));
            case "xp_required":
                return String.valueOf(getCraftingXpRequired(uuid));
            case "total_crafts":
                return String.valueOf(getTotalCrafts(uuid));
            case "criticals":
            case "critical_successes":
                return String.valueOf(getCriticalSuccesses(uuid));
            case "discovered":
            case "discovered_count":
                return String.valueOf(getDiscoveredCount(uuid));
            case "discovered_total":
            case "recipes_total":
                return String.valueOf(getTotalRecipes());
            case "favorites":
            case "favorites_count":
                return String.valueOf(getFavoriteCount(uuid));
            case "queue":
            case "queue_length":
            case "queue_count":
                return String.valueOf(getQueueCount(uuid));
            case "rentals":
            case "rentals_count":
            case "active_rentals":
                return String.valueOf(getActiveRentalCount(uuid));
            case "rental_time": {
                long ms = getNearestRentalRemainingMillis(uuid);
                return String.valueOf(Math.max(0L, ms / 1000L));
            }
            case "rental_time_formatted":
                return formatClock(Math.max(0L, getNearestRentalRemainingMillis(uuid) / 1000L));
            case "specialization":
            case "spec": {
                var manager = plugin.getSpecializationManager();
                if (manager == null || manager.get(uuid) == null) return "none";
                return manager.get(uuid).configKey();
            }
            case "tracked":
            case "tracked_recipes": {
                var manager = plugin.getResearchManager();
                return manager == null ? "0" : String.valueOf(manager.getTracked(uuid).size());
            }
            case "orders":
            case "orders_count": {
                var manager = plugin.getArtisanBoardManager();
                return manager == null ? "0" : String.valueOf(manager.getActiveOrders().size());
            }
            case "season_rank": {
                var sm = plugin.getSeasonManager();
                if (sm == null) return "0";
                return String.valueOf(sm.getPlayerRank(player.getUniqueId(), sm.getRankingMetric()));
            }
            case "season_xp": {
                var sm = plugin.getSeasonManager();
                return String.valueOf(sm == null ? 0 : sm.getStats(player.getUniqueId()).xp);
            }
            case "season_crafts": {
                var sm = plugin.getSeasonManager();
                return String.valueOf(sm == null ? 0 : sm.getStats(player.getUniqueId()).crafts);
            }
            case "season_criticals": {
                var sm = plugin.getSeasonManager();
                return String.valueOf(sm == null ? 0 : sm.getStats(player.getUniqueId()).criticals);
            }
            default:
                break;
        }

        // Per-recipe variants.
        if (key.startsWith("has_discovered_")) {
            String recipeId = key.substring("has_discovered_".length());
            DiscoveryManager discovery = plugin.getDiscoveryManager();
            if (discovery == null || recipeId.isEmpty()) return "0";
            return discovery.hasDiscovered(uuid, recipeId) ? "1" : "0";
        }
        if (key.startsWith("favorite_")) {
            String recipeId = key.substring("favorite_".length());
            FavoritesManager favorites = plugin.getFavoritesManager();
            if (favorites == null || recipeId.isEmpty()) return "0";
            return favorites.isFavorite(uuid, recipeId) ? "1" : "0";
        }
        if (key.startsWith("rental_time_")) {
            String recipeId = key.substring("rental_time_".length());
            if (recipeId.isEmpty()) return null;
            long ms = getRentalRemainingMillis(uuid, recipeId);
            return String.valueOf(Math.max(0L, ms / 1000L));
        }

        return null;
    }

    // ------------------------------------------------------------------
    //  Value resolvers (null-safe, feature-aware)
    // ------------------------------------------------------------------

    private int getCraftingLevel(UUID uuid) {
        PhoenixFishAPI fish = plugin.getFishApi();
        return fish == null ? 0 : fish.getCraftingLevel(uuid);
    }

    private int getCraftingXp(UUID uuid) {
        PhoenixFishAPI fish = plugin.getFishApi();
        return fish == null ? 0 : fish.getCraftingXp(uuid);
    }

    private int getCraftingXpRequired(UUID uuid) {
        PhoenixFishAPI fish = plugin.getFishApi();
        return fish == null ? 0 : fish.getCraftingXpRequired(uuid);
    }

    private int getTotalCrafts(UUID uuid) {
        StatsManager stats = plugin.getStatsManager();
        return stats == null ? 0 : stats.getStats(uuid).totalCrafts;
    }

    private int getCriticalSuccesses(UUID uuid) {
        StatsManager stats = plugin.getStatsManager();
        return stats == null ? 0 : stats.getStats(uuid).totalCriticals;
    }

    private int getDiscoveredCount(UUID uuid) {
        DiscoveryManager discovery = plugin.getDiscoveryManager();
        return discovery == null ? 0 : discovery.getDiscoveredCount(uuid);
    }

    private int getTotalRecipes() {
        PhoenixFishAPI fish = plugin.getFishApi();
        if (fish == null) return 0;
        List<CraftRecipe> recipes = fish.getCraftingRecipes();
        return recipes == null ? 0 : recipes.size();
    }

    private int getFavoriteCount(UUID uuid) {
        FavoritesManager favorites = plugin.getFavoritesManager();
        return favorites == null ? 0 : favorites.getFavoriteCount(uuid);
    }

    private int getQueueCount(UUID uuid) {
        CraftingQueueManager queue = plugin.getQueueManager();
        return queue == null ? 0 : queue.getQueuedCount(uuid);
    }

    private int getActiveRentalCount(UUID uuid) {
        RentalManager rentals = plugin.getRentalManager();
        return rentals == null ? 0 : rentals.getActiveRentals(uuid).size();
    }

    private long getNearestRentalRemainingMillis(UUID uuid) {
        RentalManager rentals = plugin.getRentalManager();
        if (rentals == null) return 0L;
        long now = System.currentTimeMillis();
        long best = 0L;
        for (RentalManager.Rental r : rentals.getActiveRentals(uuid)) {
            long remaining = r.expiresAt - now;
            if (remaining <= 0) continue;
            if (best == 0L || remaining < best) best = remaining;
        }
        return best;
    }

    private long getRentalRemainingMillis(UUID uuid, String recipeId) {
        RentalManager rentals = plugin.getRentalManager();
        if (rentals == null) return 0L;
        long now = System.currentTimeMillis();
        long best = 0L;
        for (RentalManager.Rental r : rentals.getActiveRentals(uuid)) {
            if (!r.recipeId.equalsIgnoreCase(recipeId)) continue;
            long remaining = r.expiresAt - now;
            if (remaining <= 0) continue;
            if (best == 0L || remaining < best) best = remaining;
        }
        return best;
    }

    private long getBlackMarketRemainingSeconds() {
        BlackMarketManager market = plugin.getBlackMarketManager();
        if (market == null) return 0L;
        long ms = market.getTimeUntilRefresh();
        return ms <= 0 ? 0L : ms / 1000L;
    }

    /** Format seconds as {@code mm:ss} (or {@code h:mm:ss} when >= 1 hour). */
    public static String formatClock(long totalSeconds) {
        if (totalSeconds < 0) totalSeconds = 0;
        long h = totalSeconds / 3600;
        long m = (totalSeconds % 3600) / 60;
        long s = totalSeconds % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.ROOT, "%d:%02d", m, s);
    }
}
