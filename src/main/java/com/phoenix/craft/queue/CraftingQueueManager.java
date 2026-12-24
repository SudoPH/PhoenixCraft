package com.phoenix.craft.queue;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.api.event.QueueCraftEvent;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.CraftResult;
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
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * Persistent crafting queue (F10 + v1.3.0 improvements). Players queue up to N
 * crafts; a 1-tick interval executor drains one craft at a time, surviving
 * player disconnect (state persists in {@code queue.yml}).
 *
 * <p>v1.3.0 additions: per-entry cancel, pause/resume, reorder, action-bar
 * progress, completion notifications and auto-repeat while materials last.</p>
 *
 * @since 1.0.7 (feature #10)
 */
public class CraftingQueueManager {

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final ConcurrentLinkedQueue<QueuedCraft> queue = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Integer> perPlayerCount = new ConcurrentHashMap<>();
    private final Set<UUID> pausedPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> autoRepeatPlayers = ConcurrentHashMap.newKeySet();
    private volatile BukkitTask executorTask;
    private volatile boolean dirty = false;
    private int unsavedDrains = 0;

    public record QueuedCraft(UUID playerUuid, String recipeId, long queuedAt) {}

    /** Executes one queued craft on the main thread. Returns null on success or a failure reason. */
    public interface CraftExecutor {
        String execute(Player player, CraftRecipe recipe);
    }

    private volatile CraftExecutor executor;

    public CraftingQueueManager(PhoenixCraft plugin,
                                 Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        load();
        startExecutor();
        plugin.getLogger().info("CraftingQueueManager enabled — "
                + queue.size() + " queued crafts restored.");
    }

    public boolean isEnabled() {
        return FeatureFlags.isEnabled(plugin, "crafting-queue");
    }

    public void setExecutor(CraftExecutor executor) {
        this.executor = executor;
    }

    public int getMaxQueueSize() {
        return Math.max(1, plugin.getConfig().getInt("features.crafting-queue.max-per-player", 100));
    }

    // =====================================================================
    //  Public API
    // =====================================================================

    /**
     * Enqueue a craft. Returns null on success, or an error key on failure:
     * <ul>
     *   <li>{@code queue-full} — player hit their per-player cap</li>
     *   <li>{@code queue-recipe-unknown} — recipe ID not in PhoenixFish</li>
     * </ul>
     */
    public synchronized String enqueue(Player player, String recipeId) {
        if (!isEnabled()) return "queue-disabled";
        if (player == null || recipeId == null) return "queue-recipe-unknown";
        recipeId = recipeId.toLowerCase(Locale.ROOT);

        int current = perPlayerCount.getOrDefault(player.getUniqueId(), 0);
        if (current >= getMaxQueueSize()) return "queue-full";

        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return "queue-no-api";
        if (api.getCraftingRecipe(recipeId) == null) return "queue-recipe-unknown";

        long queuedAt = System.currentTimeMillis();
        queue.add(new QueuedCraft(player.getUniqueId(), recipeId, queuedAt));
        perPlayerCount.merge(player.getUniqueId(), 1, Integer::sum);
        dirty = true;
        saveAsync();
        try {
            Bukkit.getPluginManager().callEvent(
                    new QueueCraftEvent(player, recipeId, queue.size(), queuedAt));
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** Cancel all queued crafts for a player. Returns the count removed. */
    public synchronized int cancelAll(UUID uuid) {
        if (uuid == null) return 0;
        int removed = 0;
        Iterator<QueuedCraft> it = queue.iterator();
        while (it.hasNext()) {
            QueuedCraft qc = it.next();
            if (qc.playerUuid.equals(uuid)) {
                it.remove();
                removed++;
            }
        }
        perPlayerCount.remove(uuid);
        if (removed > 0) { dirty = true; saveAsync(); }
        return removed;
    }

    /**
     * v1.3.0 — cancel one entry by its 0-based position in the player's own
     * queue. Returns true when an entry was removed.
     */
    public synchronized boolean cancelEntry(UUID uuid, int playerIndex) {
        if (uuid == null || playerIndex < 0) return false;
        int count = 0;
        Iterator<QueuedCraft> it = queue.iterator();
        while (it.hasNext()) {
            QueuedCraft qc = it.next();
            if (!qc.playerUuid.equals(uuid)) continue;
            if (count == playerIndex) {
                it.remove();
                perPlayerCount.computeIfPresent(uuid, (k, v) -> v <= 1 ? null : v - 1);
                dirty = true;
                saveAsync();
                return true;
            }
            count++;
        }
        return false;
    }

    /**
     * v1.3.0 — reorder the player's own entries by moving {@code fromIndex}
     * to {@code toIndex} (0-based within that player's queue).
     */
    public synchronized boolean moveEntry(UUID uuid, int fromIndex, int toIndex) {
        if (uuid == null || fromIndex == toIndex) return false;
        List<QueuedCraft> all = new ArrayList<>(queue);
        List<Integer> positions = new ArrayList<>();
        List<QueuedCraft> mine = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).playerUuid.equals(uuid)) {
                positions.add(i);
                mine.add(all.get(i));
            }
        }
        if (fromIndex < 0 || fromIndex >= mine.size() || toIndex < 0 || toIndex >= mine.size()) return false;
        QueuedCraft moved = mine.remove(fromIndex);
        mine.add(toIndex, moved);
        for (int i = 0; i < positions.size(); i++) all.set(positions.get(i), mine.get(i));
        queue.clear();
        queue.addAll(all);
        dirty = true;
        saveAsync();
        return true;
    }

    public int getQueuedCount(UUID uuid) {
        if (uuid == null) return 0;
        return perPlayerCount.getOrDefault(uuid, 0);
    }

    public int getTotalQueued() { return queue.size(); }

    public List<QueuedCraft> snapshot() {
        return Collections.unmodifiableList(new ArrayList<>(queue));
    }

    /** v1.3.0 — the player's entries in execution order. */
    public List<QueuedCraft> getPlayerEntries(UUID uuid) {
        List<QueuedCraft> out = new ArrayList<>();
        if (uuid == null) return out;
        for (QueuedCraft qc : queue) if (qc.playerUuid.equals(uuid)) out.add(qc);
        return out;
    }

    // =====================================================================
    //  v1.3.0 — pause / resume / auto-repeat
    // =====================================================================

    public boolean isPaused(UUID uuid) {
        return uuid != null && pausedPlayers.contains(uuid);
    }

    public boolean setPaused(UUID uuid, boolean paused) {
        if (uuid == null) return false;
        boolean changed = paused ? pausedPlayers.add(uuid) : pausedPlayers.remove(uuid);
        if (changed) { dirty = true; saveAsync(); }
        return paused;
    }

    public boolean togglePaused(UUID uuid) {
        return setPaused(uuid, !isPaused(uuid));
    }

    public boolean isAutoRepeat(UUID uuid) {
        return uuid != null && autoRepeatPlayers.contains(uuid);
    }

    public boolean toggleAutoRepeat(UUID uuid) {
        if (uuid == null) return false;
        boolean now;
        if (autoRepeatPlayers.contains(uuid)) {
            autoRepeatPlayers.remove(uuid);
            now = false;
        } else {
            autoRepeatPlayers.add(uuid);
            now = true;
        }
        dirty = true;
        saveAsync();
        return now;
    }

    // =====================================================================
    //  Executor — drains one craft per tick
    // =====================================================================

    private void startExecutor() {
        long intervalTicks = plugin.getConfig().getLong("features.crafting-queue.tick-interval", 1L);
        if (intervalTicks < 1L) intervalTicks = 1L;
        executorTask = Bukkit.getScheduler().runTaskTimer(plugin, this::drainOne,
                intervalTicks, intervalTicks);
    }

    /** Find the first entry whose player is online and not paused (keeps order). */
    private synchronized QueuedCraft pollNextEligible() {
        Iterator<QueuedCraft> it = queue.iterator();
        while (it.hasNext()) {
            QueuedCraft qc = it.next();
            if (pausedPlayers.contains(qc.playerUuid)) continue;
            Player p = Bukkit.getPlayer(qc.playerUuid);
            if (p == null || !p.isOnline()) continue;
            it.remove();
            perPlayerCount.computeIfPresent(qc.playerUuid, (k, v) -> v <= 1 ? null : v - 1);
            return qc;
        }
        return null;
    }

    /** Re-add a craft at the end of the queue (auto-repeat). */
    private synchronized void requeue(QueuedCraft qc) {
        queue.add(new QueuedCraft(qc.playerUuid, qc.recipeId, System.currentTimeMillis()));
        perPlayerCount.merge(qc.playerUuid, 1, Integer::sum);
        dirty = true;
    }

    private void drainOne() {
        if (!isEnabled()) return;
        QueuedCraft qc = pollNextEligible();
        if (qc == null) return;
        // The queue changed — mark dirty immediately so shutdown saves the
        // post-poll state. Periodic flush every 10 drains (or when empty)
        // keeps the on-disk queue close to reality so a crash cannot replay
        // already-completed crafts.
        dirty = true;
        unsavedDrains++;
        try {
            Player player = Bukkit.getPlayer(qc.playerUuid);
            if (player == null || !player.isOnline()) {
                requeue(qc);
                return;
            }

            PhoenixFishAPI api = fishApiSupplier.get();
            if (api == null) {
                requeue(qc);
                return;
            }
            CraftRecipe recipe = api.getCraftingRecipe(qc.recipeId);
            if (recipe == null) return; // recipe was removed — drop from queue

            try {
                CraftExecutor exec = executor;
                String failureReason = null;
                if (exec != null) {
                    failureReason = exec.execute(player, recipe);
                } else {
                    CraftResult result = api.craft(player, recipe);
                    if (result != CraftResult.SUCCESS) {
                        failureReason = result.name().toLowerCase(Locale.ROOT);
                    }
                }
                if (failureReason != null) {
                    // Stop processing this player's queue — they can't craft anymore.
                    autoRepeatPlayers.remove(qc.playerUuid);
                    cancelAll(qc.playerUuid);
                    if (player.isOnline()) {
                        player.sendMessage(plugin.getMessageManager().getMessage(
                                "queue-stopped", true,
                                Map.of("%reason%", failureReason,
                                       "%recipe%", qc.recipeId)));
                    }
                } else {
                    handleQueuedSuccess(player, qc, recipe);
                }
            } catch (Throwable t) {
                plugin.getLogger().warning("Queue craft failed for " + player.getName()
                        + " recipe=" + qc.recipeId + ": " + t.getMessage());
            }
        } finally {
            if (queue.isEmpty() || unsavedDrains >= 10) {
                unsavedDrains = 0;
                saveAsync();
            }
        }
    }

    /** v1.3.0 — auto-repeat, action-bar progress and completion notification. */
    private void handleQueuedSuccess(Player player, QueuedCraft qc, CraftRecipe recipe) {
        UUID uuid = qc.playerUuid;

        // Auto-repeat while materials last: append the same recipe to the end
        // of the player's queue. When materials run out the next attempt fails
        // with missing-materials and stops the queue automatically.
        if (autoRepeatPlayers.contains(uuid)) {
            int current = perPlayerCount.getOrDefault(uuid, 0);
            if (current < getMaxQueueSize()) {
                requeue(qc);
            }
        }

        int remaining = getQueuedCount(uuid);
        if (plugin.getConfig().getBoolean("features.crafting-queue.action-bar", true)
                && player.isOnline()) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%remaining%", String.valueOf(remaining));
            ph.put("%recipe%", recipe.id());
            try {
                player.sendActionBar(plugin.getMessageManager()
                        .getMessageRaw("queue-actionbar", false, ph));
            } catch (Throwable ignored) {
            }
        }

        if (remaining == 0 && player.isOnline()) {
            player.sendMessage(plugin.getMessageManager().getMessage("queue-complete", true));
        }
    }

    // =====================================================================
    //  Persistence
    // =====================================================================

    private File getFile() { return new File(plugin.getDataFolder(), "queue.yml"); }

    private List<QueueCodec.Entry> exportEntries() {
        List<QueueCodec.Entry> out = new ArrayList<>(queue.size());
        for (QueuedCraft qc : queue) {
            out.add(new QueueCodec.Entry(qc.playerUuid, qc.recipeId, qc.queuedAt));
        }
        return out;
    }

    private void restoreEntry(QueueCodec.Entry e) {
        if (e == null) return;
        queue.add(new QueuedCraft(e.playerUuid(), e.recipeId(), e.queuedAt()));
        perPlayerCount.merge(e.playerUuid(), 1, Integer::sum);
    }

    private void load() {
        File file = getFile();
        if (!file.exists()) return;
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);

        // v1.2.1 — compact line format handled by QueueCodec.
        String data = cfg.getString("queue-data", null);
        if (data != null) {
            for (QueueCodec.Entry e : QueueCodec.decode(data)) restoreEntry(e);
        } else {
            // Legacy (<= 1.2.0) queue.<n>.player/recipe/queued-at layout.
            ConfigurationSection list = cfg.getConfigurationSection("queue");
            if (list != null) {
                for (String idx : list.getKeys(false)) {
                    ConfigurationSection s = list.getConfigurationSection(idx);
                    if (s == null) continue;
                    String player = s.getString("player");
                    String recipe = s.getString("recipe", "");
                    long queuedAt = s.getLong("queued-at", System.currentTimeMillis());
                    restoreEntry(QueueCodec.parse(player, recipe, queuedAt));
                }
            }
        }

        // v1.3.0 — per-player flags
        for (String s : cfg.getStringList("paused-players")) {
            try { pausedPlayers.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
        }
        for (String s : cfg.getStringList("auto-repeat-players")) {
            try { autoRepeatPlayers.add(UUID.fromString(s)); } catch (IllegalArgumentException ignored) {}
        }
    }

    private FileConfiguration snapshotConfig() {
        FileConfiguration cfg = new YamlConfiguration();
        cfg.set("queue-data", QueueCodec.encode(exportEntries()));
        List<String> paused = new ArrayList<>();
        for (UUID u : pausedPlayers) paused.add(u.toString());
        cfg.set("paused-players", paused);
        List<String> repeats = new ArrayList<>();
        for (UUID u : autoRepeatPlayers) repeats.add(u.toString());
        cfg.set("auto-repeat-players", repeats);
        return cfg;
    }

    public synchronized void save() {
        if (!dirty) return;
        FileConfiguration cfg = snapshotConfig();
        try {
            cfg.save(getFile());
            dirty = false;
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save queue.yml: " + e.getMessage());
        }
    }

    public void saveAsync() {
        if (!dirty) return;
        synchronized (this) {
            if (!dirty) return;
            FileConfiguration snapshot = snapshotConfig();
            try {
                snapshot.save(getFile());
                dirty = false;
            } catch (IOException e) {
                plugin.getLogger().severe("Failed to save queue.yml (async): " + e.getMessage());
                dirty = true;
            }
        }
    }

    public void shutdown() {
        if (executorTask != null) executorTask.cancel();
        save();
    }

    public void cancelTasks() {
        if (executorTask != null) {
            executorTask.cancel();
            executorTask = null;
        }
    }
}
