package com.phoenix.craft.blackmarket;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.Locale;

/**
 * Rotating shop where random recipe books appear for purchase.
 *
 * <p>The black market refreshes on a configurable timer (or manually via
 * admin command). Each refresh picks a random selection of recipes from
 * the pool and assigns them random prices. Players buy recipe books with
 * PhoenixFish balance.</p>
 *
 * <p>Storage: {@code plugins/PhoenixCraft/blackmarket.yml} — stores current
 * stock, prices, per-player purchase counts, and last refresh timestamp.</p>
 *
 * <p>Modularity: disabled when {@code blackmarket.enabled: false} in config.yml.</p>
 *
 * @since 0.6.0
 */
public class BlackMarketManager {

    private final PhoenixCraft plugin;
    private final PhoenixFishAPI fishApi;
    /** Cached for the constructor's initial boot decision only — reload picks
     *  up the live value via {@link #isEnabled()}. */
    private final boolean enabledAtBoot;

    /** Current stock: recipeId → price. */
    private final Map<String, Double> stock = new LinkedHashMap<>();

    /** Per-player purchase count this refresh cycle. */
    private final Map<UUID, Integer> purchasesThisCycle = new HashMap<>();

    /** Last refresh timestamp (epoch millis). */
    private long lastRefresh;

    /** Scheduled task ID for auto-refresh. */
    private int refreshTaskId = -1;

    public BlackMarketManager(PhoenixCraft plugin, PhoenixFishAPI fishApi) {
        this.plugin = plugin;
        this.fishApi = fishApi;
        this.enabledAtBoot = com.phoenix.craft.config.FeatureFlags.isEnabled(plugin, "blackmarket");

        if (enabledAtBoot) {
            load();
            scheduleRefresh();
            plugin.getLogger().info("BlackMarketManager enabled — "
                    + stock.size() + " items in stock.");
        } else {
            plugin.getLogger().info("BlackMarketManager disabled (blackmarket.enabled=false).");
        }
    }

    /**
     * Live check against the current config — picks up /pcraft reload
     * changes immediately. If the admin disables the black market mid-runtime,
     * the existing stock + scheduled task are left in place (the scheduler
     * task will just no-op on its next run since isEnabled() returns false);
     * the next /pcraft blackmarket command will be rejected by the GUI layer.
     */
    public boolean isEnabled() {
        return com.phoenix.craft.config.FeatureFlags.isEnabled(plugin, "blackmarket")
                && plugin.getConfig().getBoolean("blackmarket.enabled", false);
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "blackmarket.yml");
    }

    private void load() {
        File file = getFile();
        if (!file.exists()) {
            // First time — generate stock immediately
            refreshStock(false);
            return;
        }

        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        lastRefresh = cfg.getLong("last-refresh", 0L);

        ConfigurationSection stockSec = cfg.getConfigurationSection("stock");
        if (stockSec != null) {
            for (String recipeId : stockSec.getKeys(false)) {
                stock.put(recipeId.toLowerCase(Locale.ROOT), stockSec.getDouble(recipeId, 0.0));
            }
        }

        ConfigurationSection purchasesSec = cfg.getConfigurationSection("purchases");
        if (purchasesSec != null) {
            for (String uuidStr : purchasesSec.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(uuidStr);
                    purchasesThisCycle.put(uuid, purchasesSec.getInt(uuidStr, 0));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        // Check if a refresh is overdue
        long intervalMs = getRefreshIntervalMs();
        if (intervalMs > 0 && System.currentTimeMillis() - lastRefresh >= intervalMs) {
            refreshStock(false);
        }
    }

    public synchronized void save() {
        File file = getFile();
        FileConfiguration cfg = new YamlConfiguration();

        cfg.set("last-refresh", lastRefresh);

        for (Map.Entry<String, Double> entry : stock.entrySet()) {
            cfg.set("stock." + entry.getKey(), entry.getValue());
        }

        for (Map.Entry<UUID, Integer> entry : purchasesThisCycle.entrySet()) {
            cfg.set("purchases." + entry.getKey().toString(), entry.getValue());
        }

        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save blackmarket.yml: " + e.getMessage());
        }
    }

    public void shutdown() {
        if (refreshTaskId != -1) {
            Bukkit.getScheduler().cancelTask(refreshTaskId);
        }
        save();
    }

    // =====================================================================
    //  Stock Management
    // =====================================================================

    /**
     * Generate new random stock. Clears old stock and purchase counts.
     *
     * @param announce whether to broadcast a refresh announcement
     */
    public void refreshStock(boolean announce) {
        if (!isEnabled()) return;
        stock.clear();
        purchasesThisCycle.clear();
        lastRefresh = System.currentTimeMillis();

        // Get the recipe pool
        List<CraftRecipe> pool = getRecipePool();
        if (pool.isEmpty()) {
            plugin.getLogger().warning("Black market recipe pool is empty — no stock generated.");
            save();
            return;
        }

        // Shuffle and pick stock-count recipes.
        // IMPORTANT: getRecipePool() may return an IMMUTABLE list (Java 16+
        // Stream.toList() and PhoenixFish's getCraftingRecipes() both return
        // immutable copies). Collections.shuffle() mutates the list in place
        // via set(), which throws UnsupportedOperationException on an
        // immutable list. Wrap it in a mutable ArrayList first.
        List<CraftRecipe> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled);
        int stockCount = plugin.getConfig().getInt("blackmarket.stock-count", 5);
        int count = Math.min(stockCount, shuffled.size());

        double minPrice = plugin.getConfig().getDouble("blackmarket.min-price", 50);
        double maxPrice = plugin.getConfig().getDouble("blackmarket.max-price", 500);
        Random random = new Random();

        for (int i = 0; i < count; i++) {
            CraftRecipe recipe = shuffled.get(i);
            double price = minPrice + (maxPrice - minPrice) * random.nextDouble();
            price = Math.round(price * 100.0) / 100.0; // round to 2 decimals
            stock.put(recipe.id().toLowerCase(Locale.ROOT), price);
        }

        save();

        plugin.getLogger().info("Black market refreshed — " + stock.size() + " items in stock.");

        if (announce && plugin.getConfig().getBoolean("blackmarket.announce-refresh", true)) {
            Bukkit.broadcast(net.kyori.adventure.text.minimessage.MiniMessage.miniMessage()
                    .deserialize(plugin.getMessageManager().getPlainMessage("blackmarket-refresh-announce")));
        }
    }

    /**
     * Get the list of recipes that can appear in the black market.
     */
    private List<CraftRecipe> getRecipePool() {
        Object poolObj = plugin.getConfig().get("blackmarket.pool");
        // v1.1.2 — NPE guard: PhoenixFish may return null during a reload
        // race. Treat null as an empty pool so refreshStock() no-ops cleanly
        // instead of NPEing inside the stream pipeline below.
        List<CraftRecipe> allRecipes = fishApi.getCraftingRecipes();
        if (allRecipes == null) allRecipes = java.util.List.of();

        // If pool is a string (ALL, ROD, BAIT)
        if (poolObj instanceof String) {
            String poolStr = ((String) poolObj).toUpperCase(Locale.ROOT);
            return switch (poolStr) {
                case "ROD" -> allRecipes.stream()
                        .filter(r -> "rod".equalsIgnoreCase(r.category()))
                        .toList();
                case "BAIT" -> allRecipes.stream()
                        .filter(r -> "bait".equalsIgnoreCase(r.category()))
                        .toList();
                default -> allRecipes; // ALL
            };
        }

        // If pool is a list of recipe IDs (case-insensitive match)
        if (poolObj instanceof List<?> poolList) {
            java.util.Set<String> wanted = new java.util.HashSet<>();
            for (Object o : poolList) {
                if (o != null) wanted.add(String.valueOf(o).toLowerCase(Locale.ROOT));
            }
            List<CraftRecipe> filtered = new ArrayList<>();
            for (CraftRecipe r : allRecipes) {
                if (r != null && r.id() != null
                        && wanted.contains(r.id().toLowerCase(Locale.ROOT))) {
                    filtered.add(r);
                }
            }
            return filtered;
        }

        return allRecipes; // fallback: all
    }

    // =====================================================================
    //  Queries
    // =====================================================================

    public Map<String, Double> getStock() {
        return Collections.unmodifiableMap(stock);
    }

    public Double getPrice(String recipeId) {
        if (recipeId == null) return null;
        return stock.get(recipeId.toLowerCase(Locale.ROOT));
    }

    public boolean isInStock(String recipeId) {
        if (recipeId == null) return false;
        return stock.containsKey(recipeId.toLowerCase(Locale.ROOT));
    }

    public int getPurchaseCount(UUID uuid) {
        return purchasesThisCycle.getOrDefault(uuid, 0);
    }

    public int getPurchaseLimit() {
        return plugin.getConfig().getInt("blackmarket.purchase-limit-per-refresh", 0);
    }

    public boolean canPurchase(UUID uuid) {
        int limit = getPurchaseLimit();
        if (limit <= 0) return true; // no limit
        return getPurchaseCount(uuid) < limit;
    }

    public void recordPurchase(UUID uuid) {
        purchasesThisCycle.merge(uuid, 1, Integer::sum);
        save();
    }

    public long getLastRefresh() {
        return lastRefresh;
    }

    public long getRefreshIntervalMs() {
        long minutes = plugin.getConfig().getLong("blackmarket.refresh-interval-minutes", 360);
        if (minutes <= 0) return 0; // manual only
        return minutes * 60 * 1000L;
    }

    /**
     * Get milliseconds until next refresh. Returns 0 if manual-only or overdue.
     */
    public long getTimeUntilRefresh() {
        long interval = getRefreshIntervalMs();
        if (interval <= 0) return 0;
        long elapsed = System.currentTimeMillis() - lastRefresh;
        long remaining = interval - elapsed;
        return Math.max(0, remaining);
    }

    // =====================================================================
    //  Auto-Refresh Scheduler
    // =====================================================================

    private void scheduleRefresh() {
        long interval = getRefreshIntervalMs();
        if (interval <= 0) return; // manual only

        long intervalTicks = interval / 50; // ms → ticks (50ms per tick)
        refreshTaskId = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            refreshStock(true);
        }, intervalTicks, intervalTicks).getTaskId();
    }
}
