package com.phoenix.craft.commissions;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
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
 * Player Commission Board (v1.4.0).
 *
 * <p>Players post crafting commissions paying the reward into escrow from
 * their PhoenixFish balance. Another player claims the commission and then
 * fulfils it through the normal crafting workflow (GUI, bulk craft, queue or
 * table): every successful craft of the requested recipe advances their
 * claimed commission. On completion the escrow pays the fulfiller minus the
 * configured commission fee. Unclaimed commissions can be cancelled by the
 * poster; expired commissions refund the escrow.</p>
 *
 * <p>Storage: {@code plugins/PhoenixCraft/commissions.yml}</p>
 *
 * @since 1.4.0
 */
public class CommissionManager {

    public static final class Commission {
        public final UUID id;
        public final UUID posterUuid;
        public final String posterName;
        public final String recipeId;
        public final int count;
        public final double reward;
        public UUID claimedBy;
        public String claimedByName;
        public int progress;
        public final long createdAt;
        public final long expiresAt;

        public Commission(UUID id, UUID posterUuid, String posterName, String recipeId,
                          int count, double reward, long createdAt, long expiresAt) {
            this.id = id;
            this.posterUuid = posterUuid;
            this.posterName = posterName;
            this.recipeId = recipeId;
            this.count = count;
            this.reward = reward;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
        }

        public boolean isClaimed() { return claimedBy != null; }

        public boolean isExpired(long now) { return now >= expiresAt; }
    }

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final Map<UUID, Commission> commissions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastPostMillis = new ConcurrentHashMap<>();
    private volatile boolean dirty = false;
    private BukkitTask expiryTask;

    public CommissionManager(PhoenixCraft plugin, Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        load();
        startExpiryTask();
        plugin.getLogger().info("CommissionManager enabled — " + commissions.size() + " active commissions.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "commissions")
                && plugin.getConfig().getBoolean("commissions.enabled", true);
    }

    public double getCommissionPercent() {
        return Math.max(0.0, Math.min(100.0,
                plugin.getConfig().getDouble("commissions.commission-percent", 5.0)));
    }

    public double getPayout(double reward) {
        return Math.max(0.0, reward * (1.0 - getCommissionPercent() / 100.0));
    }

    // =====================================================================
    //  Posting / claiming / cancelling
    // =====================================================================

    /**
     * Post a new commission, withdrawing the reward into escrow.
     *
     * @return null on success or a message key on failure
     */
    public String post(Player poster, String recipeId, int count, double reward) {
        if (!isEnabled()) return "commissions-disabled";
        if (poster == null || recipeId == null) return "commissions-invalid-recipe";
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return "commissions-no-api";
        recipeId = recipeId.toLowerCase(Locale.ROOT);
        CraftRecipe recipe = api.getCraftingRecipe(recipeId);
        if (recipe == null) return "commissions-invalid-recipe";

        int maxCount = Math.max(1, plugin.getConfig().getInt("commissions.max-count", 64));
        if (count < 1 || count > maxCount) return "commissions-invalid-count";

        double minReward = plugin.getConfig().getDouble("commissions.min-reward", 10.0);
        double maxReward = plugin.getConfig().getDouble("commissions.max-reward", 100000.0);
        if (!Double.isFinite(reward) || reward < minReward || (maxReward > 0 && reward > maxReward)) {
            return "commissions-invalid-reward";
        }

        long now = System.currentTimeMillis();
        long cooldownMs = Math.max(0L, plugin.getConfig().getLong("commissions.post-cooldown-seconds", 10)) * 1000L;
        Long last = lastPostMillis.get(poster.getUniqueId());
        if (last != null && now - last < cooldownMs) return "commissions-cooldown";

        int maxOpen = plugin.getConfig().getInt("commissions.max-open-per-player", 5);
        if (maxOpen > 0 && countPostedBy(poster.getUniqueId()) >= maxOpen) return "commissions-max-open";

        double balance = api.getBalance(poster.getUniqueId());
        if (balance < reward) return "commissions-insufficient-funds";
        if (!api.withdrawPlayer(poster.getUniqueId(), reward)) return "commissions-insufficient-funds";

        long expireMinutes = Math.max(1, plugin.getConfig().getLong("commissions.expire-minutes", 1440));
        UUID id = UUID.randomUUID();
        Commission c = new Commission(id, poster.getUniqueId(), poster.getName(), recipeId,
                count, reward, now, now + expireMinutes * 60_000L);
        commissions.put(id, c);
        lastPostMillis.put(poster.getUniqueId(), now);
        dirty = true;
        saveAsync();
        return null;
    }

    private int countPostedBy(UUID poster) {
        int n = 0;
        for (Commission c : commissions.values()) if (c.posterUuid.equals(poster)) n++;
        return n;
    }

    private int countActiveClaims(UUID claimer) {
        int n = 0;
        long now = System.currentTimeMillis();
        for (Commission c : commissions.values()) {
            if (claimer.equals(c.claimedBy) && !c.isExpired(now)) n++;
        }
        return n;
    }

    private boolean hasActiveClaimForRecipe(UUID claimer, String recipeId) {
        long now = System.currentTimeMillis();
        for (Commission c : commissions.values()) {
            if (claimer.equals(c.claimedBy) && !c.isExpired(now) && c.recipeId.equalsIgnoreCase(recipeId)) {
                return true;
            }
        }
        return false;
    }

    /** Claim an open commission so your crafts of its recipe count toward it. */
    public String claim(Player claimer, UUID id) {
        if (!isEnabled()) return "commissions-disabled";
        if (claimer == null || id == null) return "commissions-not-found";
        Commission c = commissions.get(id);
        if (c == null) return "commissions-not-found";
        long now = System.currentTimeMillis();
        if (c.isExpired(now)) return "commissions-not-found";
        if (c.posterUuid.equals(claimer.getUniqueId())) return "commissions-own";
        if (c.claimedBy != null) return "commissions-already-claimed";
        int maxClaims = plugin.getConfig().getInt("commissions.max-active-claims-per-player", 3);
        if (maxClaims > 0 && countActiveClaims(claimer.getUniqueId()) >= maxClaims) {
            return "commissions-max-claims";
        }
        if (hasActiveClaimForRecipe(claimer.getUniqueId(), c.recipeId)) {
            return "commissions-already-claimed-recipe";
        }
        c.claimedBy = claimer.getUniqueId();
        c.claimedByName = claimer.getName();
        c.progress = 0;
        dirty = true;
        saveAsync();
        return null;
    }

    /** Give up a claimed commission (it becomes open again). */
    public String abandon(Player claimer, UUID id) {
        if (!isEnabled()) return "commissions-disabled";
        if (claimer == null || id == null) return "commissions-not-found";
        Commission c = commissions.get(id);
        if (c == null) return "commissions-not-found";
        if (!claimer.getUniqueId().equals(c.claimedBy)) return "commissions-not-claimer";
        c.claimedBy = null;
        c.claimedByName = null;
        c.progress = 0;
        dirty = true;
        saveAsync();
        return null;
    }

    /** Cancel an unclaimed commission and refund the escrow to the poster. */
    public String cancel(Player poster, UUID id) {
        if (!isEnabled()) return "commissions-disabled";
        if (poster == null || id == null) return "commissions-not-found";
        Commission c = commissions.get(id);
        if (c == null) return "commissions-not-found";
        if (!poster.getUniqueId().equals(c.posterUuid)) return "commissions-not-poster";
        if (c.claimedBy != null) return "commissions-claimed-cannot-cancel";
        commissions.remove(id);
        refund(c.posterUuid, c.reward);
        dirty = true;
        saveAsync();
        return null;
    }

    private void refund(UUID uuid, double amount) {
        if (amount <= 0) return;
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null || !api.depositPlayer(uuid, amount)) {
            plugin.getLogger().warning("Failed to refund commission escrow ("
                    + String.format(Locale.US, "%.2f", amount) + ") to " + uuid);
        }
    }

    // =====================================================================
    //  Fulfilment through the crafting workflow
    // =====================================================================

    /** Called on every successful craft; advances/completes claimed commissions. */
    public void recordCraft(Player player, CraftRecipe recipe, int craftedCount) {
        if (!isEnabled() || player == null || recipe == null || craftedCount <= 0) return;
        boolean changed = false;
        for (Commission c : new ArrayList<>(commissions.values())) {
            if (!player.getUniqueId().equals(c.claimedBy)) continue;
            if (c.recipeId == null || recipe.id() == null
                    || !c.recipeId.equalsIgnoreCase(recipe.id())) continue;
            c.progress += craftedCount;
            changed = true;
            if (c.progress >= c.count) {
                commissions.remove(c.id);
                double payout = getPayout(c.reward);
                PhoenixFishAPI api = fishApiSupplier.get();
                boolean paid = payout <= 0 || (api != null && api.depositPlayer(player.getUniqueId(), payout));
                if (!paid) {
                    plugin.getLogger().warning("Failed to pay commission " + c.id + " payout "
                            + String.format(Locale.US, "%.2f", payout) + " to " + player.getName());
                }
                Map<String, String> ph = new HashMap<>();
                ph.put("%commission%", c.id.toString());
                ph.put("%recipe%", c.recipeId);
                ph.put("%payout%", String.format(Locale.US, "%.2f", payout));
                ph.put("%reward%", String.format(Locale.US, "%.2f", c.reward));
                player.sendMessage(plugin.getMessageManager().getMessage(
                        "commissions-complete-claimer", true, ph));
                Player poster = Bukkit.getPlayer(c.posterUuid);
                if (poster != null && poster.isOnline()) {
                    poster.sendMessage(plugin.getMessageManager().getMessage(
                            "commissions-complete-poster", true,
                            Map.of("%commission%", c.id.toString(),
                                   "%recipe%", c.recipeId,
                                   "%player%", player.getName())));
                }
                try {
                    player.playSound(player, org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
                } catch (Throwable ignored) {
                }
            }
        }
        if (changed) {
            dirty = true;
            saveAsync();
        }
    }

    // =====================================================================
    //  Expiry
    // =====================================================================

    private void startExpiryTask() {
        long sec = Math.max(5, plugin.getConfig().getLong("commissions.check-interval-seconds", 60));
        long ticks = Math.max(100L, sec * 20L);
        expiryTask = Bukkit.getScheduler().runTaskTimer(plugin, this::expire, ticks, ticks);
    }

    public void expire() {
        if (!isEnabled()) return;
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Commission c : new ArrayList<>(commissions.values())) {
            if (!c.isExpired(now)) continue;
            commissions.remove(c.id);
            changed = true;
            refund(c.posterUuid, c.reward);
            Map<String, String> ph = Map.of("%commission%", c.id.toString(), "%recipe%", c.recipeId);
            Player poster = Bukkit.getPlayer(c.posterUuid);
            if (poster != null && poster.isOnline()) {
                poster.sendMessage(plugin.getMessageManager().getMessage(
                        "commissions-expired-poster", true, ph));
            } else {
                sendToUuid(c.posterUuid, "commissions-expired-poster", ph);
            }
            if (c.claimedBy != null) {
                Player claimer = Bukkit.getPlayer(c.claimedBy);
                if (claimer != null && claimer.isOnline()) {
                    claimer.sendMessage(plugin.getMessageManager().getMessage(
                            "commissions-expired-claimer", true, ph));
                } else {
                    sendToUuid(c.claimedBy, "commissions-expired-claimer", ph);
                }
            }
        }
        if (changed) {
            dirty = true;
            saveAsync();
        }
    }

    private void sendToUuid(UUID uuid, String key, Map<String, String> ph) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && p.isOnline()) {
            p.sendMessage(plugin.getMessageManager().getMessage(key, true, ph));
        }
    }

    // =====================================================================
    //  Queries
    // =====================================================================

    public Commission get(UUID id) {
        return id == null ? null : commissions.get(id);
    }

    /** All active commissions, newest first. */
    public List<Commission> getAll() {
        List<Commission> list = new ArrayList<>(commissions.values());
        list.sort(Comparator.comparingLong((Commission c) -> c.createdAt).reversed());
        return list;
    }

    public int getOpenCount() {
        int n = 0;
        long now = System.currentTimeMillis();
        for (Commission c : commissions.values()) if (!c.isExpired(now)) n++;
        return n;
    }

    public int getActiveClaimCount(UUID uuid) {
        return uuid == null ? 0 : countActiveClaims(uuid);
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() {
        return new File(plugin.getDataFolder(), "commissions.yml");
    }

    private void load() {
        File file = getFile();
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = cfg.getConfigurationSection("commissions");
        if (sec == null) return;
        for (String idStr : sec.getKeys(false)) {
            try {
                UUID id = UUID.fromString(idStr);
                ConfigurationSection s = sec.getConfigurationSection(idStr);
                if (s == null) continue;
                UUID poster = UUID.fromString(s.getString("poster-uuid"));
                String recipeId = s.getString("recipe-id");
                if (recipeId == null || recipeId.isBlank()) continue;
                Commission c = new Commission(id, poster,
                        s.getString("poster-name", "???"), recipeId.toLowerCase(Locale.ROOT),
                        Math.max(1, s.getInt("count", 1)),
                        Math.max(0.0, s.getDouble("reward", 0.0)),
                        s.getLong("created-at", System.currentTimeMillis()),
                        s.getLong("expires-at", System.currentTimeMillis() + 86_400_000L));
                String claimed = s.getString("claimed-by", null);
                if (claimed != null && !claimed.isBlank()) {
                    c.claimedBy = UUID.fromString(claimed);
                    c.claimedByName = s.getString("claimed-by-name", "???");
                    c.progress = Math.max(0, s.getInt("progress", 0));
                }
                commissions.put(id, c);
            } catch (Exception ignored) {
            }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = new YamlConfiguration();
        for (Commission c : commissions.values()) {
            String base = "commissions." + c.id;
            cfg.set(base + ".poster-uuid", c.posterUuid.toString());
            cfg.set(base + ".poster-name", c.posterName);
            cfg.set(base + ".recipe-id", c.recipeId);
            cfg.set(base + ".count", c.count);
            cfg.set(base + ".reward", c.reward);
            if (c.claimedBy != null) {
                cfg.set(base + ".claimed-by", c.claimedBy.toString());
                cfg.set(base + ".claimed-by-name", c.claimedByName);
                cfg.set(base + ".progress", c.progress);
            }
            cfg.set(base + ".created-at", c.createdAt);
            cfg.set(base + ".expires-at", c.expiresAt);
        }
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Failed to save commissions.yml: " + ex.getMessage());
        }
    }

    public void saveAsync() {
        if (dirty) save();
    }

    public void reload() {
        if (expiryTask != null) {
            expiryTask.cancel();
            expiryTask = null;
        }
        startExpiryTask();
    }

    public void shutdown() {
        if (expiryTask != null) {
            expiryTask.cancel();
            expiryTask = null;
        }
        save();
    }
}
