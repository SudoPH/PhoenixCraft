package com.phoenix.craft.seasons;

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
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Crafting Seasons / weekly &amp; monthly leaderboards (v1.4.0).
 *
 * <p>Tracks per-season craft XP, crafts and critical successes, exposes sorted
 * leaderboards and distributes rank + participation rewards when the season
 * rolls over (weekly ISO week or calendar month, configurable timezone).
 * Rewards are stored as pending deliveries so offline players receive theirs
 * on next join.</p>
 *
 * <p>Storage: {@code plugins/PhoenixCraft/seasons.yml}</p>
 *
 * @since 1.4.0
 */
public class SeasonManager {

    public static final class SeasonStats {
        public int xp = 0;
        public int crafts = 0;
        public int criticals = 0;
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

    public static final class Reward {
        public int xp = 0;
        public double money = 0.0;
        public final List<ItemReward> items = new ArrayList<>();

        public boolean isEmpty() {
            return xp <= 0 && money <= 0 && items.isEmpty();
        }
    }

    static final class PendingReward {
        String season;
        int xp;
        double money;
        final List<ItemReward> items = new ArrayList<>();
    }

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final Map<UUID, SeasonStats> stats = new ConcurrentHashMap<>();
    private final Map<UUID, PendingReward> pending = new ConcurrentHashMap<>();
    private volatile String seasonKey;
    private volatile boolean dirty = false;
    private BukkitTask rolloverTask;

    public SeasonManager(PhoenixCraft plugin, Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        load();
        String current = currentSeasonKey();
        if (seasonKey == null) {
            seasonKey = current;
            dirty = true;
        } else if (!seasonKey.equals(current)) {
            finalizeSeason(seasonKey);
            stats.clear();
            seasonKey = current;
            dirty = true;
            deliverPendingOnline();
            broadcastNewSeason();
            save();
        }
        startTask();
        plugin.getLogger().info("SeasonManager enabled — season " + seasonKey
                + " (" + getMode() + "), " + stats.size() + " ranked players, "
                + pending.size() + " pending rewards.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "seasons")
                && plugin.getConfig().getBoolean("seasons.enabled", true);
    }

    // =====================================================================
    //  Period helpers (pure / testable)
    // =====================================================================

    private ZoneId zone() {
        String z = plugin.getConfig().getString("seasons.timezone", "UTC");
        try {
            return ZoneId.of(z == null ? "UTC" : z);
        } catch (Throwable t) {
            return ZoneId.of("UTC");
        }
    }

    private String mode() {
        String m = plugin.getConfig().getString("seasons.mode", "weekly");
        return "monthly".equalsIgnoreCase(m) ? "monthly" : "weekly";
    }

    public String getMode() { return mode(); }

    public static String weeklyKey(LocalDate date) {
        int week = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = date.get(IsoFields.WEEK_BASED_YEAR);
        return String.format(Locale.ROOT, "%d-W%02d", year, week);
    }

    public static String monthlyKey(LocalDate date) {
        return String.format(Locale.ROOT, "%d-%02d", date.getYear(), date.getMonthValue());
    }

    public String currentSeasonKey() {
        LocalDate today = LocalDate.now(zone());
        return "monthly".equals(mode()) ? monthlyKey(today) : weeklyKey(today);
    }

    public String getSeasonKey() { return seasonKey; }

    /** Seconds until the next weekly (Monday 00:00) or monthly (1st 00:00) reset. */
    public long getSecondsUntilReset() {
        ZoneId z = zone();
        ZonedDateTime now = ZonedDateTime.now(z);
        ZonedDateTime target;
        if ("monthly".equals(mode())) {
            LocalDate firstNext = now.toLocalDate().withDayOfMonth(1).plusMonths(1);
            target = firstNext.atStartOfDay(z);
        } else {
            LocalDate nextMonday = now.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            target = nextMonday.atStartOfDay(z);
        }
        long secs = Duration.between(now, target).getSeconds();
        return Math.max(0L, secs);
    }

    public String getRankingMetric() {
        String m = plugin.getConfig().getString("seasons.ranking-metric", "xp");
        if (m == null) return "xp";
        m = m.trim().toLowerCase(Locale.ROOT);
        return switch (m) {
            case "crafts", "criticals" -> m;
            default -> "xp";
        };
    }

    // =====================================================================
    //  Recording / reading stats
    // =====================================================================

    public void recordCraft(Player player, CraftRecipe recipe, int craftedCount,
                            int xpAwarded, boolean critical) {
        if (!isEnabled() || player == null || craftedCount <= 0) return;
        checkRollover();
        SeasonStats s = stats.computeIfAbsent(player.getUniqueId(), k -> new SeasonStats());
        if (xpAwarded > 0) s.xp += xpAwarded;
        s.crafts += craftedCount;
        if (critical) s.criticals += 1;
        dirty = true;
    }

    public SeasonStats getStats(UUID uuid) {
        if (uuid == null) return new SeasonStats();
        return stats.getOrDefault(uuid, new SeasonStats());
    }

    public int getValue(SeasonStats s, String metric) {
        if (s == null) return 0;
        return switch (metric == null ? "xp" : metric.toLowerCase(Locale.ROOT)) {
            case "crafts" -> s.crafts;
            case "criticals" -> s.criticals;
            default -> s.xp;
        };
    }

    public List<UUID> getTopUuids(String metric, int limit) {
        if (limit <= 0) return List.of();
        List<Map.Entry<UUID, SeasonStats>> list = new ArrayList<>(stats.entrySet());
        list.sort(Comparator
                .<Map.Entry<UUID, SeasonStats>>comparingInt(e -> getValue(e.getValue(), metric)).reversed()
                .thenComparing(e -> e.getKey().toString()));
        List<UUID> out = new ArrayList<>(Math.min(limit, list.size()));
        for (int i = 0; i < list.size() && i < limit; i++) out.add(list.get(i).getKey());
        return out;
    }

    /** 1-based rank, or 0 when the player has no recorded stats this season. */
    public int getPlayerRank(UUID uuid, String metric) {
        if (uuid == null) return 0;
        SeasonStats mine = stats.get(uuid);
        if (mine == null) return 0;
        int myVal = getValue(mine, metric);
        if (myVal <= 0) return 0;
        int rank = 1;
        for (Map.Entry<UUID, SeasonStats> e : stats.entrySet()) {
            if (e.getKey().equals(uuid)) continue;
            int v = getValue(e.getValue(), metric);
            if (v > myVal || (v == myVal && e.getKey().toString().compareTo(uuid.toString()) < 0)) rank++;
        }
        return rank;
    }

    public int getRankedPlayerCount() {
        return (int) stats.values().stream().filter(s -> s.xp > 0 || s.crafts > 0 || s.criticals > 0).count();
    }

    // =====================================================================
    //  Rollover & rewards
    // =====================================================================

    private void startTask() {
        long sec = Math.max(5, plugin.getConfig().getLong("seasons.check-interval-seconds", 300));
        long ticks = Math.max(100L, sec * 20L);
        rolloverTask = Bukkit.getScheduler().runTaskTimer(plugin, this::checkRollover, ticks, ticks);
    }

    public void checkRollover() {
        if (!isEnabled()) return;
        String current = currentSeasonKey();
        if (seasonKey == null) {
            seasonKey = current;
            return;
        }
        if (seasonKey.equals(current)) return;
        String old = seasonKey;
        finalizeSeason(old);
        stats.clear();
        seasonKey = current;
        dirty = true;
        deliverPendingOnline();
        broadcastNewSeason();
        save();
    }

    private void broadcastNewSeason() {
        if (!plugin.getConfig().getBoolean("seasons.broadcast-new-season", true)) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.sendMessage(plugin.getMessageManager().getMessage("seasons-new-season-broadcast", true,
                    Map.of("%season%", String.valueOf(seasonKey))));
        }
    }

    private void finalizeSeason(String oldSeason) {
        if (stats.isEmpty()) return;
        String metric = getRankingMetric();

        // Rank rewards: seasons.rewards.<rank>.xp / .money / .items
        ConfigurationSection rewardSec = plugin.getConfig().getConfigurationSection("seasons.rewards");
        List<Integer> ranks = new ArrayList<>();
        if (rewardSec != null) {
            for (String key : rewardSec.getKeys(false)) {
                try {
                    ranks.add(Integer.parseInt(key));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        ranks.sort(Integer::compareTo);

        List<Map.Entry<UUID, SeasonStats>> ranked = new ArrayList<>(stats.entrySet());
        ranked.sort(Comparator
                .<Map.Entry<UUID, SeasonStats>>comparingInt(e -> getValue(e.getValue(), metric)).reversed()
                .thenComparing(e -> e.getKey().toString()));

        for (int i = 0; i < ranks.size() && i < ranked.size(); i++) {
            Map.Entry<UUID, SeasonStats> entry = ranked.get(i);
            if (getValue(entry.getValue(), metric) <= 0) continue;
            ConfigurationSection sec = rewardSec.getConfigurationSection(String.valueOf(ranks.get(i)));
            Reward reward = parseReward(sec);
            if (!reward.isEmpty()) mergePending(entry.getKey(), oldSeason, reward);
        }

        // Participation reward: seasons.participation-reward (min-crafts + reward fields)
        int minCrafts = plugin.getConfig().getInt("seasons.participation-reward.min-crafts", 1);
        Reward participation = parseReward(plugin.getConfig()
                .getConfigurationSection("seasons.participation-reward"));
        if (!participation.isEmpty()) {
            for (Map.Entry<UUID, SeasonStats> entry : stats.entrySet()) {
                if (entry.getValue().crafts >= minCrafts) {
                    mergePending(entry.getKey(), oldSeason, participation);
                }
            }
        }
        dirty = true;
        save();
    }

    private Reward parseReward(ConfigurationSection sec) {
        Reward r = new Reward();
        if (sec == null) return r;
        r.xp = Math.max(0, sec.getInt("xp", 0));
        r.money = Math.max(0.0, sec.getDouble("money", 0.0));
        List<Map<?, ?>> rawItems;
        try {
            rawItems = sec.getMapList("items");
        } catch (Throwable t) {
            rawItems = List.of();
        }
        for (Map<?, ?> im : rawItems) {
            if (im == null) continue;
            String matName = str(im, "material", "");
            Material mat = Material.matchMaterial(matName.toUpperCase(Locale.ROOT));
            if (mat == null) continue;
            int amount = parseInt(im.get("amount"), 1);
            String name = im.get("name") instanceof String s ? s : null;
            int cmd = parseInt(im.get("custom-model-data"), 0);
            r.items.add(new ItemReward(mat, amount, name, cmd));
        }
        return r;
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

    private void mergePending(UUID uuid, String season, Reward reward) {
        PendingReward pr = pending.computeIfAbsent(uuid, k -> new PendingReward());
        pr.season = season;
        pr.xp += reward.xp;
        pr.money += reward.money;
        pr.items.addAll(reward.items);
    }

    private void deliverPendingOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) deliverPending(p);
    }

    /** Deliver any pending season reward to an online player (called on join + rollover). */
    public void deliverPending(Player player) {
        if (player == null) return;
        PendingReward pr = pending.get(player.getUniqueId());
        if (pr == null) return;
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return;
        pending.remove(player.getUniqueId(), pr);
        if (pr.xp > 0) api.addCraftingXp(player, pr.xp);
        if (pr.money > 0) api.depositPlayer(player.getUniqueId(), pr.money);
        for (ItemReward reward : pr.items) {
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
        Map<String, String> ph = new HashMap<>();
        ph.put("%season%", pr.season == null ? "" : pr.season);
        ph.put("%xp%", String.valueOf(pr.xp));
        ph.put("%money%", String.format(Locale.US, "%.2f", pr.money));
        player.sendMessage(plugin.getMessageManager().getMessage("seasons-reward-received", true, ph));
        try {
            player.playSound(player, org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
        } catch (Throwable ignored) {
        }
        dirty = true;
        saveAsync();
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "seasons.yml");
    }

    private void load() {
        File file = getFile();
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        seasonKey = cfg.getString("season", null);
        ConfigurationSection statsSec = cfg.getConfigurationSection("stats");
        if (statsSec != null) {
            for (String uuidStr : statsSec.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(uuidStr);
                    ConfigurationSection sec = statsSec.getConfigurationSection(uuidStr);
                    if (sec == null) continue;
                    SeasonStats ss = new SeasonStats();
                    ss.xp = sec.getInt("xp", 0);
                    ss.crafts = sec.getInt("crafts", 0);
                    ss.criticals = sec.getInt("criticals", 0);
                    stats.put(uuid, ss);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        ConfigurationSection pendingSec = cfg.getConfigurationSection("pending");
        if (pendingSec != null) {
            for (String uuidStr : pendingSec.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(uuidStr);
                    ConfigurationSection sec = pendingSec.getConfigurationSection(uuidStr);
                    if (sec == null) continue;
                    PendingReward pr = new PendingReward();
                    pr.season = sec.getString("season", "");
                    pr.xp = sec.getInt("xp", 0);
                    pr.money = sec.getDouble("money", 0.0);
                    for (Map<?, ?> im : sec.getMapList("items")) {
                        if (im == null) continue;
                        Material mat = Material.matchMaterial(str(im, "material", "").toUpperCase(Locale.ROOT));
                        if (mat == null) continue;
                        pr.items.add(new ItemReward(mat, parseInt(im.get("amount"), 1),
                                im.get("name") instanceof String s ? s : null,
                                parseInt(im.get("custom-model-data"), 0)));
                    }
                    pending.put(uuid, pr);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    private static List<Map<String, Object>> itemMaps(List<ItemReward> items) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (ItemReward r : items) {
            Map<String, Object> m = new HashMap<>();
            m.put("material", r.material.name());
            m.put("amount", r.amount);
            if (r.displayName != null) m.put("name", r.displayName);
            if (r.customModelData != 0) m.put("custom-model-data", r.customModelData);
            out.add(m);
        }
        return out;
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        cfg.set("season", seasonKey);
        for (Map.Entry<UUID, SeasonStats> e : stats.entrySet()) {
            String base = "stats." + e.getKey();
            cfg.set(base + ".xp", e.getValue().xp);
            cfg.set(base + ".crafts", e.getValue().crafts);
            cfg.set(base + ".criticals", e.getValue().criticals);
        }
        for (Map.Entry<UUID, PendingReward> e : pending.entrySet()) {
            String base = "pending." + e.getKey();
            cfg.set(base + ".season", e.getValue().season);
            cfg.set(base + ".xp", e.getValue().xp);
            cfg.set(base + ".money", e.getValue().money);
            cfg.set(base + ".items", itemMaps(e.getValue().items));
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save seasons.yml: " + ex.getMessage());
        }
    }

    public void saveAsync() {
        if (dirty) save();
    }

    public void reload() {
        checkRollover();
        if (rolloverTask != null) {
            rolloverTask.cancel();
            startTask();
        }
    }

    public void shutdown() {
        if (rolloverTask != null) {
            rolloverTask.cancel();
            rolloverTask = null;
        }
        save();
    }
}
