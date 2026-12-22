package com.phoenix.craft.coop;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Crafting co-ops (F11). Two or more players contribute materials to the
 * same recipe in a shared session. Each contributor gets a fraction of the
 * XP and one copy of the result.
 *
 * <p>Session lifecycle:
 * <ol>
 *   <li>Host runs {@code /pcraft coop host <recipeId>} — creates a session.</li>
 *   <li>Others run {@code /pcraft coop join <hostName>} — added to session.</li>
 *   <li>Each contributor runs {@code /pcraft coop contribute <slot>} to
 *       commit their share of materials.</li>
 *   <li>Host runs {@code /pcraft coop craft} — executes the craft.</li>
 * </ol>
 *
 * <p>This is a simplified server-side implementation (no shared GUI). A
 * future enhancement could open a shared Inventory that all contributors
 * see in real time via packet sync.</p>
 *
 * @since 1.0.7 (feature #11)
 */
public class CoopManager {

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final Map<UUID, CoopSession> sessions = new ConcurrentHashMap<>();
    /** Items owed back to players who were offline when a session was cancelled. */
    private final Map<UUID, List<ItemStack>> pendingRefunds = new ConcurrentHashMap<>();

    public CoopManager(PhoenixCraft plugin, Supplier<PhoenixFishAPI> fishApiSupplier) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
    }

    public static class CoopSession {
        public final UUID sessionId;
        public final UUID hostUuid;
        public final String hostName;
        public final String recipeId;
        public final Set<UUID> contributors = ConcurrentHashMap.newKeySet();
        public final Map<UUID, List<ItemStack>> contributions = new ConcurrentHashMap<>();
        public final long createdAt;

        public CoopSession(UUID sessionId, UUID hostUuid, String hostName, String recipeId) {
            this.sessionId = sessionId;
            this.hostUuid = hostUuid;
            this.hostName = hostName;
            this.recipeId = recipeId;
            this.createdAt = System.currentTimeMillis();
        }
    }

    public String hostSession(Player host, String recipeId) {
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return "coop-no-api";
        if (api.getCraftingRecipe(recipeId) == null) return "coop-recipe-unknown";

        // Cancel any existing session the host already has (refund contributions).
        for (CoopSession old : new java.util.ArrayList<>(sessions.values())) {
            if (old.hostUuid.equals(host.getUniqueId())) {
                refundSession(old);
                sessions.remove(old.sessionId);
            }
        }

        CoopSession session = new CoopSession(UUID.randomUUID(), host.getUniqueId(),
                host.getName(), recipeId.toLowerCase(Locale.ROOT));
        session.contributors.add(host.getUniqueId());
        sessions.put(session.sessionId, session);
        return null;
    }

    public String joinSession(Player joiner, UUID hostUuid) {
        CoopSession session = null;
        for (CoopSession s : sessions.values()) {
            if (s.hostUuid.equals(hostUuid)) { session = s; break; }
        }
        if (session == null) return "coop-not-found";
        if (!session.contributors.add(joiner.getUniqueId())) return "coop-already-joined";
        return null;
    }

    public String contribute(Player contributor, int slot, ItemStack item) {
        CoopSession session = findSessionByPlayer(contributor.getUniqueId());
        if (session == null) return "coop-not-in-session";
        if (item == null || item.getType().isAir()) return "coop-invalid-item";
        if (slot < 0 || slot > 35) return "coop-invalid-item";
        ItemStack actual = contributor.getInventory().getItem(slot);
        if (actual == null || actual.getType().isAir()) return "coop-invalid-item";
        // Remove the contributed stack from the player's inventory so
        // materials are actually committed to the session.
        ItemStack given = actual.clone();
        contributor.getInventory().setItem(slot, null);
        session.contributions
                .computeIfAbsent(contributor.getUniqueId(), k -> new java.util.concurrent.CopyOnWriteArrayList<>())
                .add(given);
        return null;
    }

    /** Remove a player from their session (on quit). Host leaving cancels it. */
    public void removePlayer(UUID uuid) {
        if (uuid == null) return;
        for (CoopSession s : new java.util.ArrayList<>(sessions.values())) {
            if (s.hostUuid.equals(uuid)) {
                refundSession(s);
                sessions.remove(s.sessionId);
                return;
            }
            if (s.contributors.remove(uuid)) {
                List<ItemStack> mine = s.contributions.remove(uuid);
                if (mine != null) refundItems(uuid, mine);
            }
        }
    }

    /** Cancel all active sessions and refund contributions (reload/disable). */
    public void clear() {
        for (CoopSession s : new java.util.ArrayList<>(sessions.values())) {
            refundSession(s);
        }
        sessions.clear();
    }

    /** Give back contributions to a player when they join (offline refunds). */
    public void refundPending(Player player) {
        if (player == null) return;
        List<ItemStack> items = pendingRefunds.remove(player.getUniqueId());
        if (items == null || items.isEmpty()) return;
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir()) continue;
            var overflow = player.getInventory().addItem(item.clone());
            for (ItemStack left : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), left);
            }
        }
        player.sendMessage(plugin.getMessageManager().getMessage("coop-refunded", true,
                java.util.Map.of("%count%", String.valueOf(items.size()))));
    }

    private void refundSession(CoopSession s) {
        if (s == null) return;
        for (Map.Entry<UUID, List<ItemStack>> e : s.contributions.entrySet()) {
            refundItems(e.getKey(), e.getValue());
        }
        s.contributions.clear();
    }

    private void refundItems(UUID playerUuid, List<ItemStack> items) {
        if (playerUuid == null || items == null || items.isEmpty()) return;
        Player p = Bukkit.getPlayer(playerUuid);
        if (p != null && p.isOnline()) {
            for (ItemStack item : items) {
                if (item == null || item.getType().isAir()) continue;
                var overflow = p.getInventory().addItem(item.clone());
                for (ItemStack left : overflow.values()) {
                    p.getWorld().dropItemNaturally(p.getLocation(), left);
                }
            }
        } else {
            List<ItemStack> stash = pendingRefunds.computeIfAbsent(playerUuid,
                    k -> new java.util.concurrent.CopyOnWriteArrayList<>());
            for (ItemStack item : items) {
                if (item != null && !item.getType().isAir()) stash.add(item.clone());
            }
        }
    }

    public String craftSession(Player host) {
        CoopSession session = findSessionByPlayer(host.getUniqueId());
        if (session == null) return "coop-not-in-session";
        if (!session.hostUuid.equals(host.getUniqueId())) return "coop-not-host";

        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return "coop-no-api";
        CraftRecipe recipe = api.getCraftingRecipe(session.recipeId);
        if (recipe == null) return "coop-recipe-unknown";

        // Aggregate all contributions by type + custom-model-data.
        Map<String, Integer> pooled = new HashMap<>();
        for (List<ItemStack> inner : session.contributions.values()) {
            for (ItemStack is : inner) {
                if (is != null && !is.getType().isAir()) {
                    pooled.merge(itemKey(is), is.getAmount(), Integer::sum);
                }
            }
        }
        // Verify all ingredients are met.
        // v1.1.2 — NPE hardening: null ingredients list / null ingredient / null item
        java.util.List<CraftRecipe.Ingredient> ings = recipe.ingredients();
        if (ings == null) ings = java.util.List.of();
        for (CraftRecipe.Ingredient ing : ings) {
            if (ing == null) continue;
            ItemStack ingItem = ing.item();
            if (ingItem == null) return "coop-insufficient-materials";
            int have = pooled.getOrDefault(itemKey(ingItem), 0);
            if (have < ing.amount()) return "coop-insufficient-materials";
        }
        // Mark consumed contributions so a later contribution call cannot
        // reuse the same materials for another craft.
        session.contributions.clear();

        // Execute: grant result + XP to each contributor.
        ItemStack resultItem = recipe.resultItem();   // null-checked below
        int contributorCount = session.contributors.size();
        for (UUID cu : session.contributors) {
            Player cp = Bukkit.getPlayer(cu);
            if (cp == null || !cp.isOnline()) continue;
            // v1.1.2 — NPE guard: skip grant if resultItem is null (corrupted recipe).
            if (resultItem != null) {
                var overflow = cp.getInventory().addItem(resultItem.clone());
                for (ItemStack leftover : overflow.values()) {
                    if (cp.getWorld() != null) {
                        cp.getWorld().dropItemNaturally(cp.getLocation(), leftover);
                    }
                }
            }
            // Split XP evenly (min 1 each).
            int xpShare = Math.max(1, recipe.xpReward() / contributorCount);
            try { api.addCraftingXp(cp, xpShare); } catch (Throwable ignored) {}
            try {
                if (plugin.getStatsManager() != null && plugin.getStatsManager().isEnabled()) {
                    plugin.getStatsManager().recordCraft(cp, recipe, 1, xpShare);
                }
                if (plugin.getDiscoveryManager() != null && plugin.getDiscoveryManager().isEnabled()) {
                    int bonus = plugin.getDiscoveryManager().checkDiscovery(cp, recipe, 1);
                    if (bonus > 0) api.addCraftingXp(cp, bonus);
                }
                if (plugin.getAchievementManager() != null && plugin.getAchievementManager().isEnabled()) {
                    plugin.getAchievementManager().checkAchievements(cp, recipe, 1);
                }
                if (plugin.getDecayManager() != null && plugin.getDecayManager().isEnabled()) {
                    plugin.getDecayManager().recordCraft(cu, recipe.id());
                }
                if (plugin.getMultiStepManager() != null && plugin.getMultiStepManager().isEnabled()) {
                    plugin.getMultiStepManager().recordStepCraft(cu, recipe.id());
                }
            } catch (Throwable ignored) {}
        }

        // Consume one set of materials from the pool (best-effort — we don't
        // take from inventories here; contributors are expected to have
        // /pcraft coop contribute'd the items, which removed them already).

        // Close the session.
        sessions.remove(session.sessionId);
        return null;
    }

    public CoopSession findSessionByPlayer(UUID uuid) {
        for (CoopSession s : sessions.values()) {
            if (s.contributors.contains(uuid)) return s;
        }
        return null;
    }

    public java.util.Collection<CoopSession> getActiveSessions() {
        return Collections.unmodifiableCollection(sessions.values());
    }

    private String itemKey(ItemStack item) {
        int cmd = 0;
        try {
            if (item.hasItemMeta()) {
                ItemMeta m = item.getItemMeta();
                if (m != null && m.hasCustomModelData()) {
                    Integer c = m.getCustomModelData();
                    if (c != null) cmd = c;
                }
            }
        } catch (Exception ignored) {}
        return item.getType().name() + ":" + cmd;
    }

    public void cancelSession(Player host) {
        CoopSession s = findSessionByPlayer(host.getUniqueId());
        if (s != null && s.hostUuid.equals(host.getUniqueId())) {
            refundSession(s);
            sessions.remove(s.sessionId);
        }
    }
}
