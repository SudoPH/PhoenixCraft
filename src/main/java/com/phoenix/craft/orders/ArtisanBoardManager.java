package com.phoenix.craft.orders;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Daily / weekly crafting objectives ("Artisan Board").
 *
 * <p>Orders come from a configurable pool ({@code artisan-board.pool}) and a
 * deterministic subset is active for each day / ISO week. Progress is fed by
 * successful crafts and rewards are claimed from the Artisan Board GUI
 * ({@code /pcraft orders}).</p>
 *
 * <p>Storage: {@code plugins/PhoenixCraft/artisan_orders.yml}</p>
 *
 * @since 1.3.0
 */
public class ArtisanBoardManager {

    public enum Period { DAILY, WEEKLY }

    /** One configurable order definition. */
    public static final class OrderDef {
        public final String id;
        public final Period period;
        public final String type;
        public final String target;
        public final int amount;
        public final int xp;
        public final double money;
        public final List<ItemReward> items;

        OrderDef(String id, Period period, String type, String target, int amount,
                 int xp, double money, List<ItemReward> items) {
            this.id = id;
            this.period = period;
            this.type = type;
            this.target = target == null ? "" : target;
            this.amount = Math.max(1, amount);
            this.xp = Math.max(0, xp);
            this.money = Math.max(0.0, money);
            this.items = items;
        }
    }

    public static final class ItemReward {
        public final Material material;
        public final int amount;
        public final String displayName;
        public final int customModelData;

        ItemReward(Material material, int amount, String displayName, int customModelData) {
            this.material = material;
            this.amount = Math.max(1, amount);
            this.displayName = displayName;
            this.customModelData = customModelData;
        }
    }

    static final class PlayerBoard {
        String dailyKey;
        String weeklyKey;
        final Map<String, Integer> progress = new HashMap<>();
        final Set<String> claimed = new HashSet<>();
    }

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private volatile List<OrderDef> pool = new ArrayList<>();
    private final Map<UUID, PlayerBoard> boards = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;

    public ArtisanBoardManager(PhoenixCraft plugin, Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        reloadPool();
        load();
        plugin.getLogger().info("ArtisanBoardManager enabled — " + pool.size() + " orders in pool, "
                + boards.size() + " players tracked.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "artisan-board")
                && plugin.getConfig().getBoolean("artisan-board.enabled", true);
    }

    /** Re-read the order pool after /pcraft reload. */
    public void reload() {
        reloadPool();
    }

    private void reloadPool() {
        List<OrderDef> parsed = new ArrayList<>();
        List<Map<?, ?>> raw;
        try {
            raw = plugin.getConfig().getMapList("artisan-board.pool");
        } catch (Throwable t) {
            plugin.getLogger().warning("artisan-board.pool could not be read: " + t.getMessage());
            raw = List.of();
        }
        Set<String> seenIds = new HashSet<>();
        for (Map<?, ?> entry : raw) {
            if (entry == null) continue;
            try {
                String id = str(entry, "id", "").trim().toLowerCase(Locale.ROOT);
                if (id.isEmpty() || !seenIds.add(id)) continue;
                String periodStr = str(entry, "period", "daily");
                Period period = "weekly".equalsIgnoreCase(periodStr) ? Period.WEEKLY : Period.DAILY;
                String type = str(entry, "type", "craft-total").trim().toLowerCase(Locale.ROOT);
                String target = str(entry, "target", "").trim();
                int amount = parseInt(entry.get("amount"), 1);
                int xp = parseInt(entry.get("xp"), 0);
                double money = parseDouble(entry.get("money"), 0.0);
                List<ItemReward> items = new ArrayList<>();
                Object itemsObj = entry.get("items");
                if (itemsObj instanceof List<?> itemList) {
                    for (Object o : itemList) {
                        if (!(o instanceof Map<?, ?> im)) continue;
                        String matName = str(im, "material", "");
                        Material mat = Material.matchMaterial(matName.toUpperCase(Locale.ROOT));
                        if (mat == null) continue;
                        int amt = parseInt(im.get("amount"), 1);
                        String name = im.get("name") instanceof String s ? s : null;
                        int cmd = parseInt(im.get("custom-model-data"), 0);
                        items.add(new ItemReward(mat, amt, name, cmd));
                    }
                }
                parsed.add(new OrderDef(id, period, type, target, amount, xp, money, items));
            } catch (Throwable t) {
                plugin.getLogger().warning("Skipping malformed artisan-board order: " + t.getMessage());
            }
        }
        this.pool = parsed;
    }

    private static String str(Map<?, ?> map, String key, String def) {
        Object v = map.get(key);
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

    // =====================================================================
    //  Period helpers (pure)
    // =====================================================================

    private ZoneId zone() {
        String z = plugin.getConfig().getString("artisan-board.timezone", "UTC");
        try {
            return ZoneId.of(z == null ? "UTC" : z);
        } catch (Throwable t) {
            return ZoneId.of("UTC");
        }
    }

    public String currentDailyKey() {
        return dailyKey(LocalDate.now(zone()));
    }

    public String currentWeeklyKey() {
        return weeklyKey(LocalDate.now(zone()));
    }

    /** Daily reset key, e.g. {@code 2026-12-24} (pure, testable). */
    public static String dailyKey(LocalDate date) {
        return date.toString();
    }

    /** ISO week key, e.g. {@code 2026-W52} (pure, testable). */
    public static String weeklyKey(LocalDate date) {
        int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = date.get(IsoFields.WEEK_BASED_YEAR);
        return String.format(Locale.ROOT, "%d-W%02d", year, week);
    }

    // =====================================================================
    //  Active order selection
    // =====================================================================

    /** Currently active orders (daily + weekly) for this moment. */
    public List<OrderDef> getActiveOrders() {
        List<OrderDef> out = new ArrayList<>();
        out.addAll(activeFor(Period.DAILY, currentDailyKey()));
        out.addAll(activeFor(Period.WEEKLY, currentWeeklyKey()));
        return out;
    }

    private List<OrderDef> activeFor(Period period, String periodKey) {
        List<OrderDef> candidates = new ArrayList<>();
        for (OrderDef d : pool) if (d.period == period) candidates.add(d);
        candidates.sort(Comparator.comparingInt(d -> (periodKey + ":" + d.id).hashCode()));

        String key = period == Period.DAILY ? "artisan-board.daily-count" : "artisan-board.weekly-count";
        int count = plugin.getConfig().getInt(key, period == Period.DAILY ? 3 : 2);
        if (count > 0 && count < candidates.size()) {
            return new ArrayList<>(candidates.subList(0, count));
        }
        return candidates;
    }

    public OrderDef findActiveOrder(String orderId) {
        if (orderId == null) return null;
        for (OrderDef d : getActiveOrders()) {
            if (d.id.equalsIgnoreCase(orderId)) return d;
        }
        return null;
    }

    // =====================================================================
    //  Progress
    // =====================================================================

    private PlayerBoard ensurePeriod(UUID uuid) {
        PlayerBoard pb = boards.computeIfAbsent(uuid, k -> new PlayerBoard());
        String day = currentDailyKey();
        String week = currentWeeklyKey();
        boolean changed = false;
        if (pb.dailyKey == null) {
            pb.dailyKey = day;
        } else if (!pb.dailyKey.equals(day)) {
            clearPeriodEntries(pb, Period.DAILY);
            pb.dailyKey = day;
            changed = true;
        }
        if (pb.weeklyKey == null) {
            pb.weeklyKey = week;
        } else if (!pb.weeklyKey.equals(week)) {
            clearPeriodEntries(pb, Period.WEEKLY);
            pb.weeklyKey = week;
            changed = true;
        }
        if (changed) dirty = true;
        return pb;
    }

    private void clearPeriodEntries(PlayerBoard pb, Period period) {
        Set<String> ids = new HashSet<>();
        for (OrderDef d : pool) if (d.period == period) ids.add(d.id);
        for (String id : ids) {
            pb.progress.remove(id);
            pb.claimed.remove(id);
        }
    }

    /**
     * Feed a successful craft into order progress. Called by the GUI pipeline.
     */
    public void recordCraft(Player player, CraftRecipe recipe, int craftedCount, boolean critical) {
        if (!isEnabled() || player == null || recipe == null || craftedCount <= 0) return;
        UUID uuid = player.getUniqueId();
        PlayerBoard pb = ensurePeriod(uuid);
        boolean changed = false;
        for (OrderDef d : getActiveOrders()) {
            int delta = 0;
            switch (d.type) {
                case "craft-total" -> delta = craftedCount;
                case "craft-recipe" -> {
                    if (recipe.id() != null && recipe.id().equalsIgnoreCase(d.target)) delta = craftedCount;
                }
                case "craft-category" -> {
                    if (recipe.category() != null && recipe.category().equalsIgnoreCase(d.target)) delta = craftedCount;
                }
                case "critical" -> {
                    if (critical) delta = 1;
                }
                default -> delta = 0;
            }
            if (delta > 0) {
                pb.progress.merge(d.id, delta, Integer::sum);
                changed = true;
            }
        }
        if (changed) dirty = true;
    }

    public int getProgress(UUID uuid, String orderId) {
        if (uuid == null || orderId == null) return 0;
        PlayerBoard pb = ensurePeriod(uuid);
        return pb.progress.getOrDefault(orderId.toLowerCase(Locale.ROOT), 0);
    }

    public boolean isClaimed(UUID uuid, String orderId) {
        if (uuid == null || orderId == null) return false;
        PlayerBoard pb = ensurePeriod(uuid);
        return pb.claimed.contains(orderId.toLowerCase(Locale.ROOT));
    }

    public boolean isComplete(UUID uuid, OrderDef def) {
        return def != null && getProgress(uuid, def.id) >= def.amount;
    }

    // =====================================================================
    //  Claiming
    // =====================================================================

    /**
     * Claim an order's reward. Returns {@code null} on success or an error
     * message key.
     */
    public String claim(Player player, String orderId) {
        if (!isEnabled()) return "order-disabled";
        if (player == null || orderId == null) return "order-not-found";
        OrderDef def = findActiveOrder(orderId);
        if (def == null) return "order-not-found";
        UUID uuid = player.getUniqueId();
        PlayerBoard pb = ensurePeriod(uuid);
        if (pb.claimed.contains(def.id)) return "order-claimed";
        if (pb.progress.getOrDefault(def.id, 0) < def.amount) return "order-not-complete";

        pb.claimed.add(def.id);
        dirty = true;

        PhoenixFishAPI api = fishApiSupplier.get();
        if (def.xp > 0 && api != null) api.addCraftingXp(player, def.xp);
        if (def.money > 0 && api != null) api.depositPlayer(uuid, def.money);
        for (ItemReward reward : def.items) {
            ItemStack stack = new ItemStack(reward.material, reward.amount);
            ItemMeta meta = stack.getItemMeta();
            if (meta != null && (reward.displayName != null || reward.customModelData != 0)) {
                if (reward.displayName != null) {
                    meta.displayName(MiniMessage.miniMessage().deserialize(reward.displayName));
                }
                if (reward.customModelData != 0) meta.setCustomModelData(reward.customModelData);
                stack.setItemMeta(meta);
            }
            var overflow = player.getInventory().addItem(stack);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
        save();
        return null;
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "artisan_orders.yml");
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
                ConfigurationSection sec = players.getConfigurationSection(uuidStr);
                if (sec == null) continue;
                PlayerBoard pb = new PlayerBoard();
                pb.dailyKey = sec.getString("daily-key");
                pb.weeklyKey = sec.getString("weekly-key");
                ConfigurationSection prog = sec.getConfigurationSection("progress");
                if (prog != null) {
                    for (String id : prog.getKeys(false)) {
                        pb.progress.put(id.toLowerCase(Locale.ROOT), prog.getInt(id, 0));
                    }
                }
                for (String id : sec.getStringList("claimed")) {
                    if (id != null && !id.isBlank()) pb.claimed.add(id.toLowerCase(Locale.ROOT));
                }
                boards.put(uuid, pb);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerBoard> e : boards.entrySet()) {
            String base = "players." + e.getKey();
            PlayerBoard pb = e.getValue();
            cfg.set(base + ".daily-key", pb.dailyKey);
            cfg.set(base + ".weekly-key", pb.weeklyKey);
            for (Map.Entry<String, Integer> pe : pb.progress.entrySet()) {
                cfg.set(base + ".progress." + pe.getKey(), pe.getValue());
            }
            cfg.set(base + ".claimed", new ArrayList<>(pb.claimed));
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save artisan_orders.yml: " + ex.getMessage());
        }
    }

    public void saveAsync() {
        if (!dirty) return;
        save();
    }

    public void shutdown() {
        save();
    }
}
