package com.phoenix.craft.gui;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.achievements.AchievementManager;
import com.phoenix.craft.api.event.BlackMarketPurchaseEvent;
import com.phoenix.craft.api.event.CraftCompleteEvent;
import com.phoenix.craft.api.event.CraftFailEvent;
import com.phoenix.craft.api.event.CraftStartEvent;
import com.phoenix.craft.attributes.RecipeAttributesManager;
import com.phoenix.craft.batch.BatchPreviewManager;
import com.phoenix.craft.blackmarket.BlackMarketManager;
import com.phoenix.craft.crafting.CraftingAnimationManager;
import com.phoenix.craft.crafting.CraftingOutcomeManager;
import com.phoenix.craft.crafting.TabsManager;
import com.phoenix.craft.crafting.UnlockConditionChecker;
import com.phoenix.craft.coop.CoopManager;
import com.phoenix.craft.decay.RecipeDecayManager;
import com.phoenix.craft.queue.CraftingQueueManager;
import com.phoenix.craft.steps.MultiStepManager;
import com.phoenix.craft.table.CraftingTableManager;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.craft.discovery.DiscoveryManager;
import com.phoenix.craft.economy.EconomyManager;
import com.phoenix.craft.favorites.FavoritesManager;
import com.phoenix.craft.commissions.CommissionManager;
import com.phoenix.craft.events.CraftingEventManager;
import com.phoenix.craft.orders.ArtisanBoardManager;
import com.phoenix.craft.recipes.RecipeManager;
import com.phoenix.craft.research.ResearchManager;
import com.phoenix.craft.seasons.SeasonManager;
import com.phoenix.craft.specialization.SpecializationManager;
import com.phoenix.craft.stats.StatsManager;
import com.phoenix.craft.util.MessageManager;
import com.phoenix.craft.util.NotificationHelper;
import com.phoenix.fish.api.CraftBulkResult;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.CraftResult;
import com.phoenix.fish.api.PhoenixFishAPI;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.lang.reflect.Method;

/**
 * Crafting GUI manager for PhoenixCraft.
 *
 * <p>Faz 0.1.0: All player-facing text loaded from {@link MessageManager}
 * (config.yml + messages_*.yml). No hardcoded strings.</p>
 *
 * <p>Faz 0.2.0: Particle effects, tier sounds, and "MAX CRAFT" button added.
 * All configurable via config.yml.</p>
 *
 * <p>Faz 0.3.0: Stats + Achievements integration — every successful craft
 * is recorded, achievements are checked, and two new GUI screens are
 * available (stats menu, achievements menu).</p>
 *
 * <p>Screen types:
 * <ul>
 *   <li><b>MAIN</b> — 27 slots, category selection + stats/achievements</li>
 *   <li><b>CATEGORY</b> — 54 slots, recipe icons + pagination</li>
 *   <li><b>DETAIL</b> — 27 slots, single recipe + 3 craft buttons</li>
 *   <li><b>STATS</b> — 27 slots, player stats + leaderboard</li>
 *   <li><b>ACHIEVEMENTS</b> — 54 slots, achievement list (paginated)</li>
 * </ul>
 */
public class CraftingGUIManager {

    private final PhoenixCraft plugin;
    private final PhoenixFishAPI fishApi;
    private final MessageManager messages;
    private final MiniMessage miniMessage;
    // Core managers — rebound on /pcraft reload when a feature is toggled.
    private volatile StatsManager statsManager;
    private volatile AchievementManager achievementManager;
    private volatile EconomyManager economyManager;
    private volatile RecipeManager recipeManager;
    private volatile DiscoveryManager discoveryManager;
    private volatile BlackMarketManager blackMarketManager;
    private volatile FavoritesManager favoritesManager;

    // ─── Advanced managers (nullable; wired by PhoenixCraft) ───
    private volatile RecipeAttributesManager attributesManager;
    private volatile CraftingOutcomeManager outcomeManager;
    private volatile UnlockConditionChecker unlockChecker;
    private volatile MultiStepManager multiStepManager;
    private volatile BatchPreviewManager batchPreviewManager;
    private volatile CraftingQueueManager queueManager;
    private volatile CoopManager coopManager;
    private volatile CraftingTableManager tableManager;
    private volatile RecipeDecayManager decayManager;
    private volatile CraftingAnimationManager animationManager;
    private volatile TabsManager tabsManager;
    private volatile com.phoenix.craft.rental.RentalManager rentalManager;
    private volatile ArtisanBoardManager artisanBoardManager;
    private volatile SpecializationManager specializationManager;
    private volatile ResearchManager researchManager;
    private volatile SeasonManager seasonManager;
    private volatile CommissionManager commissionManager;
    private volatile CraftingEventManager craftingEventManager;
    /** v1.4.0 — per-player selected leaderboard metric in the Seasons GUI. */
    private final Map<UUID, String> seasonMetricByPlayer = new ConcurrentHashMap<>();

    private final NamespacedKey actionKey;
    private final NamespacedKey valueKey;

    /** Per-player craft cooldown timestamps (config-driven). */
    private final Map<UUID, Long> craftCooldowns = new ConcurrentHashMap<>();

    /**
     * v1.3.0 — snapshots of GUI inventories taken right before opening them.
     * PhoenixFish's ItemFixer rewrites FISHING_ROD items on InventoryOpenEvent
     * (it treats every custom CHEST-type GUI as a container), which replaces
     * PhoenixCraft button names/lore — e.g. the RODS button became "Old Rod".
     * We restore the exact snapshot at MONITOR priority after ItemFixer ran.
     * Keyed by identity because Inventory implementations may share equals().
     */
    private final Map<Inventory, ItemStack[]> pendingOpenSnapshots = new java.util.IdentityHashMap<>();

    /** Per-player last successful craft timestamp. */
    private final Map<UUID, Long> lastCraftTimestamps = new ConcurrentHashMap<>();

    /** Per-player filter/sort/search state (Faz 0.4.0). */
    private final PlayerGUIState playerState = new PlayerGUIState();

    public PlayerGUIState getPlayerState() {
        return playerState;
    }

    public void setAttributesManager(RecipeAttributesManager m) { this.attributesManager = m; }
    public void setOutcomeManager(CraftingOutcomeManager m) { this.outcomeManager = m; }
    public void setUnlockChecker(UnlockConditionChecker m) { this.unlockChecker = m; }
    public void setMultiStepManager(MultiStepManager m) { this.multiStepManager = m; }
    public void setBatchPreviewManager(BatchPreviewManager m) { this.batchPreviewManager = m; }
    public void setQueueManager(CraftingQueueManager m) { this.queueManager = m; }
    public void setCoopManager(CoopManager m) { this.coopManager = m; }
    public void setTableManager(CraftingTableManager m) { this.tableManager = m; }
    public void setDecayManager(RecipeDecayManager m) { this.decayManager = m; }
    public void setAnimationManager(CraftingAnimationManager m) { this.animationManager = m; }
    public void setTabsManager(TabsManager m) { this.tabsManager = m; }
    public void setRentalManager(com.phoenix.craft.rental.RentalManager m) { this.rentalManager = m; }
    public void setArtisanBoardManager(ArtisanBoardManager m) { this.artisanBoardManager = m; }
    public void setSpecializationManager(SpecializationManager m) { this.specializationManager = m; }
    public void setResearchManager(ResearchManager m) { this.researchManager = m; }
    public void setSeasonManager(SeasonManager m) { this.seasonManager = m; }
    public void setCommissionManager(CommissionManager m) { this.commissionManager = m; }
    public void setCraftingEventManager(CraftingEventManager m) { this.craftingEventManager = m; }

    /** Rebind core manager references after a config reload. */
    public void refreshCoreManagers(StatsManager stats, AchievementManager ach,
                                    EconomyManager eco, RecipeManager recipe,
                                    DiscoveryManager discovery, BlackMarketManager bm,
                                    FavoritesManager fav) {
        this.statsManager = stats;
        this.achievementManager = ach;
        this.economyManager = eco;
        this.recipeManager = recipe;
        this.discoveryManager = discovery;
        this.blackMarketManager = bm;
        this.favoritesManager = fav;
    }

    /**
     * Open a PhoenixCraft GUI after snapshotting its contents so
     * {@link #restoreOpenSnapshot(Inventory)} can undo any inventory-open
     * mutation made by other plugins (notably PhoenixFish's ItemFixer).
     */
    public void openGui(Player player, Inventory inv) {
        if (player == null || inv == null) return;
        ItemStack[] contents = inv.getContents();
        ItemStack[] snapshot = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            snapshot[i] = contents[i] == null ? null : contents[i].clone();
        }
        pendingOpenSnapshots.put(inv, snapshot);
        try {
            player.openInventory(inv);
        } finally {
            pendingOpenSnapshots.remove(inv);
        }
    }

    /**
     * Restore the pre-open snapshot of a PhoenixCraft GUI. Called from an
     * InventoryOpenEvent listener at MONITOR priority (after PhoenixFish's
     * NORMAL-priority ItemFixer) so our button names, lore and PDC survive.
     */
    public void restoreOpenSnapshot(Inventory inv) {
        if (inv == null) return;
        ItemStack[] snapshot = pendingOpenSnapshots.remove(inv);
        if (snapshot == null) return;
        if (!(inv.getHolder() instanceof CraftingGUIHolder)) return;
        ItemStack[] current = inv.getContents();
        int len = Math.min(snapshot.length, current.length);
        for (int i = 0; i < len; i++) {
            inv.setItem(i, snapshot[i] == null ? null : snapshot[i].clone());
        }
    }

    /** Return grid items and close any open F2 crafting-table GUIs. */
    public void closeTableGUIs() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            try {
                var view = p.getOpenInventory();
                if (view == null) continue;
                Inventory top = view.getTopInventory();
                if (top != null && top.getHolder() instanceof CraftingGUIHolder holder
                        && holder.getScreenType() == CraftingGUIHolder.ScreenType.TABLE) {
                    returnTableItems(p, top);
                    p.closeInventory();
                }
            } catch (Exception ignored) {
            }
        }
    }

    public CraftingTableManager getTableManager() { return tableManager; }
    public CraftingQueueManager getQueueManager() { return queueManager; }
    public CoopManager getCoopManager() { return coopManager; }

    public CraftingGUIManager(PhoenixCraft plugin, PhoenixFishAPI fishApi, MessageManager messages,
                               StatsManager statsManager, AchievementManager achievementManager,
                               EconomyManager economyManager, RecipeManager recipeManager,
                               DiscoveryManager discoveryManager, BlackMarketManager blackMarketManager,
                               FavoritesManager favoritesManager) {
        this.plugin = plugin;
        this.fishApi = fishApi;
        this.messages = messages;
        this.miniMessage = messages.getMiniMessage();
        this.statsManager = statsManager;
        this.achievementManager = achievementManager;
        this.economyManager = economyManager;
        this.recipeManager = recipeManager;
        this.discoveryManager = discoveryManager;
        this.blackMarketManager = blackMarketManager;
        this.favoritesManager = favoritesManager;
        this.actionKey = new NamespacedKey(plugin, "craft_action");
        this.valueKey = new NamespacedKey(plugin, "craft_value");

        // ─── v1.2.0 — Load slot indexes from config.yml ───
        // Every value has a hardcoded default fallback so a missing or
        // malformed `gui.slots:` section never crashes the plugin.
        int[] cs = loadContentSlots();
        int[] ab = {
                loadSlot("gui.slots.info-left",   DEFAULT_SLOT_INFO_LEFT),
                loadSlot("gui.slots.prev-page",   DEFAULT_SLOT_PREV_PAGE),
                loadSlot("gui.slots.search",      DEFAULT_SLOT_SEARCH),
                loadSlot("gui.slots.filter",      DEFAULT_SLOT_FILTER),
                loadSlot("gui.slots.back-close",  DEFAULT_SLOT_BACK_CLOSE),
                loadSlot("gui.slots.sort",        DEFAULT_SLOT_SORT),
                loadSlot("gui.slots.favorite",    DEFAULT_SLOT_FAVORITE),
                loadSlot("gui.slots.next-page",   DEFAULT_SLOT_NEXT_PAGE),
                loadSlot("gui.slots.info-right",  DEFAULT_SLOT_INFO_RIGHT)
        };
        int[] abDefaults = {
                DEFAULT_SLOT_INFO_LEFT, DEFAULT_SLOT_PREV_PAGE, DEFAULT_SLOT_SEARCH,
                DEFAULT_SLOT_FILTER, DEFAULT_SLOT_BACK_CLOSE, DEFAULT_SLOT_SORT,
                DEFAULT_SLOT_FAVORITE, DEFAULT_SLOT_NEXT_PAGE, DEFAULT_SLOT_INFO_RIGHT
        };
        // Detect duplicate action-bar slots or overlap with content slots and
        // fall back to the documented default layout (config comment promises
        // colliding slots are detected and ignored).
        boolean layoutCollides = false;
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int slot : ab) {
            if (!seen.add(slot)) layoutCollides = true;
        }
        for (int contentSlot : cs) {
            if (seen.contains(contentSlot)) layoutCollides = true;
        }
        if (layoutCollides) {
            plugin.getLogger().warning("gui.slots layout has colliding action-bar/content slots — "
                    + "falling back to the default slot layout.");
            cs = DEFAULT_CONTENT_SLOTS.clone();
            ab = abDefaults;
        }
        this.contentSlots = cs;
        this.contentSlotsPerPage = contentSlots.length;
        this.slotInfoLeft    = ab[0];
        this.slotPrevPage    = ab[1];
        this.slotSearch      = ab[2];
        this.slotFilter      = ab[3];
        this.slotBackClose   = ab[4];
        this.slotSort        = ab[5];
        this.slotFavorite    = ab[6];
        this.slotNextPage    = ab[7];
        this.slotInfoRight   = ab[8];

        int[] detailDefaults = {13, 11, 14, 15, 22, 16, 20};
        int[] detail = {
                loadSlot("gui.recipe-detail.slots.result-preview",   detailDefaults[0]),
                loadSlot("gui.recipe-detail.slots.ingredients-list", detailDefaults[1]),
                loadSlot("gui.recipe-detail.slots.craft-single",     detailDefaults[2]),
                loadSlot("gui.recipe-detail.slots.craft-close",      detailDefaults[3]),
                loadSlot("gui.recipe-detail.slots.craft-max",        detailDefaults[4]),
                loadSlot("gui.recipe-detail.slots.queue-add",        detailDefaults[5]),
                loadSlot("gui.recipe-detail.slots.batch-preview",    detailDefaults[6])
        };
        boolean detailCollides = false;
        java.util.Set<Integer> detailSeen = new java.util.HashSet<>();
        for (int slot : detail) {
            if (!detailSeen.add(slot) || seen.contains(slot)) detailCollides = true;
        }
        if (detailCollides) {
            plugin.getLogger().warning("gui.recipe-detail.slots layout has colliding slots — "
                    + "falling back to the default detail layout.");
            detail = detailDefaults;
        }
        this.slotResultPreview    = detail[0];
        this.slotIngredientsList  = detail[1];
        this.slotCraftSingle      = detail[2];
        this.slotCraftClose       = detail[3];
        this.slotCraftMax         = detail[4];
        this.slotQueueAdd         = detail[5];
        this.slotBatchPreview     = detail[6];

        // Log the resolved layout so admins can verify their config took effect.
        plugin.getLogger().info("GUI layout loaded: " + contentSlotsPerPage + " content slots, "
                + "action-bar=[" + slotPrevPage + "◀," + slotSearch + "🔍,"
                + slotFilter + "FilterWhere," + slotBackClose + "✖,"
                + slotSort + "SortWhere," + slotFavorite + "★,"
                + slotNextPage + "▶]");
    }

    /**
     * Read a single slot index from config.yml with validation.
     * Falls back to {@code def} if the value is missing, out of [0,53]
     * range, or the config read throws.
     *
     * @since v1.2.0
     */
    private int loadSlot(String path, int def) {
        try {
            int v = plugin.getConfig().getInt(path, def);
            if (v < 0 || v > 53) {
                plugin.getLogger().warning("Slot '" + path + "'=" + v
                        + " is out of range [0,53] — using default " + def + ".");
                return def;
            }
            return v;
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed reading slot '" + path + "': "
                    + t.getMessage() + " — using default " + def + ".");
            return def;
        }
    }

    /**
     * Read the content-slot list from config.yml with full validation.
     * Skips out-of-range slots, deduplicates, and caps at 28 entries.
     * Falls back to {@link #DEFAULT_CONTENT_SLOTS} if anything goes wrong.
     *
     * @since v1.2.0
     */
    private int[] loadContentSlots() {
        try {
            java.util.List<Integer> raw = plugin.getConfig().getIntegerList("gui.slots.content-slots");
            if (raw == null || raw.isEmpty()) return DEFAULT_CONTENT_SLOTS.clone();
            java.util.List<Integer> cleaned = new java.util.ArrayList<>();
            for (Integer s : raw) {
                if (s == null) continue;
                if (s < 0 || s > 53) {
                    plugin.getLogger().warning("Content slot " + s + " out of range [0,53] — skipped.");
                    continue;
                }
                if (cleaned.contains(s)) {
                    plugin.getLogger().warning("Duplicate content slot " + s + " — skipped.");
                    continue;
                }
                if (cleaned.size() >= 28) {
                    plugin.getLogger().warning("Content slot list capped at 28 entries — extras ignored.");
                    break;
                }
                cleaned.add(s);
            }
            if (cleaned.isEmpty()) {
                plugin.getLogger().warning("gui.slots.content-slots is empty — using default layout.");
                return DEFAULT_CONTENT_SLOTS.clone();
            }
            int[] result = new int[cleaned.size()];
            for (int i = 0; i < cleaned.size(); i++) result[i] = cleaned.get(i);
            return result;
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed loading content-slots: "
                    + t.getMessage() + " — using default layout.");
            return DEFAULT_CONTENT_SLOTS.clone();
        }
    }

    public NamespacedKey getActionKey() {
        return actionKey;
    }

    public NamespacedKey getValueKey() {
        return valueKey;
    }

    private long getCraftCooldownMs() {
        // v1.2.0 — try the new crafting-modifiers section first, fall back to
        // the legacy settings.craft-cooldown-ms key, then to the hardcoded default.
        try {
            long v = plugin.getConfig().getLong("crafting-modifiers.craft-cooldown-ms",
                    plugin.getConfig().getLong("settings.craft-cooldown-ms", 150L));
            return Math.max(0, v);
        } catch (Throwable t) {
            return 150L;
        }
    }

    private int getBulkCraftCap() {
        // v1.2.0 — try crafting-modifiers.bulk-craft-cap → settings.bulk-craft-cap → default.
        try {
            int v = plugin.getConfig().getInt("crafting-modifiers.bulk-craft-cap",
                    plugin.getConfig().getInt("settings.bulk-craft-cap", 1000));
            return Math.max(1, v);
        } catch (Throwable t) {
            return 1000;
        }
    }

    private int getItemsPerPage() {
        int configured = plugin.getConfig().getInt("pagination.items-per-page", contentSlotsPerPage);
        return Math.max(1, Math.min(configured, contentSlotsPerPage));
    }

    // =====================================================================
    //  LAYOUT CONSTANTS — strict 54-slot blueprint (single source of truth)
    // =====================================================================
    //  v1.1.0 — Standardized Row 6 navigation across EVERY menu:
    //
    //    Slot 45: info / decoration         (GRAY pane on menus without info)
    //    Slot 46: ◀ PREVIOUS PAGE           (ARROW or GRAY pane if disabled)
    //    Slot 47: SEARCH                    (category menus only)
    //    Slot 48: FILTER                    (category menus only)
    //    Slot 49: ✖ CLOSE / BACK BARRIER    (always — centre, never moves)
    //    Slot 50: SORT                      (category menus only)
    //    Slot 51: ★ FAVORITE STAR           (toggle on detail; opens favorites
    //                                        GUI from main menu / list menus)
    //    Slot 52: ▶ NEXT PAGE               (ARROW or GRAY pane if disabled)
    //    Slot 53: refresh / decoration      (GRAY pane on menus without refresh)
    //
    //  Row 1 (0-8):   Outer border — GRAY Stained Glass (always)
    //  Rows 2-5:      Content area — 4 rows × 7 columns = 28 slots
    //                 (slots 10-43, skipping the left/right GRAY columns)
    //                 The remaining border-column slots on rows 2-5 are
    //                 filled with BLACK Stained Glass padding so there
    //                 are NO stray/floating items anywhere in the GUI.
    //  Row 6 (45-53): Action bar — see above.
    // =====================================================================
    //  v1.2.0 — Slot indexes are now CONFIG-DRIVEN via the `gui.slots`
    //  section in config.yml. The static finals below are DEFAULTS used
    //  only when the config is missing/malformed. At construction time
    //  the manager reads the config and populates the instance fields
    //  (contentSlots, slotPrevPage, slotNextPage, etc.) — all rendering
    //  code uses the instance fields, never the static finals directly.
    // =====================================================================
    private static final int[] DEFAULT_CONTENT_SLOTS = {
        10, 11, 12, 13, 14, 15, 16,
        19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34,
        37, 38, 39, 40, 41, 42, 43
    };
    private static final int DEFAULT_SLOT_INFO_LEFT  = 45;
    private static final int DEFAULT_SLOT_PREV_PAGE  = 46;
    private static final int DEFAULT_SLOT_SEARCH     = 47;
    private static final int DEFAULT_SLOT_FILTER     = 48;
    private static final int DEFAULT_SLOT_BACK_CLOSE = 49;
    private static final int DEFAULT_SLOT_SORT       = 50;
    private static final int DEFAULT_SLOT_FAVORITE   = 51;
    private static final int DEFAULT_SLOT_NEXT_PAGE  = 52;
    private static final int DEFAULT_SLOT_INFO_RIGHT = 53;

    // ─── Instance fields — populated from config.yml at construction ───
    private final int[] contentSlots;
    private final int contentSlotsPerPage;
    private final int slotInfoLeft;
    private final int slotPrevPage;
    private final int slotSearch;
    private final int slotFilter;
    private final int slotBackClose;
    private final int slotSort;
    private final int slotFavorite;
    private final int slotNextPage;
    private final int slotInfoRight;

    // Recipe-detail slots — also config-driven
    private final int slotResultPreview;
    private final int slotIngredientsList;
    private final int slotCraftSingle;
    private final int slotCraftClose;
    private final int slotCraftMax;
    private final int slotQueueAdd;
    private final int slotBatchPreview;

    // ─── Border + padding materials (defaults; the actual values come from
    //     gui.outer-border / gui.inner-padding in config.yml, read lazily by
    //     fillChrome54 at render time so a /pcraft reload picks them up) ───
    private static final String DEFAULT_OUTER_BORDER = "GRAY_STAINED_GLASS_PANE";
    private static final String DEFAULT_INNER_PADDING = "BLACK_STAINED_GLASS_PANE";

    // ─── Menu-type identifiers used by the generic pagination helpers ───
    //   These are encoded into button PDC values so the listener knows
    //   which openXMenu(...) method to call when the arrow is clicked.
    public static final String MENU_CATEGORY     = "category";
    public static final String MENU_RECIPES      = "recipes";
    public static final String MENU_ACHIEVEMENTS = "achievements";
    public static final String MENU_BLACKMARKET  = "blackmarket";
    public static final String MENU_SEARCH       = "search";
    public static final String MENU_FAVORITES    = "favorites";
    public static final String MENU_QUEUE        = "queue";
    public static final String MENU_RESEARCH     = "research";
    public static final String MENU_ORDERS       = "orders";
    public static final String MENU_SEASONS      = "seasons";
    public static final String MENU_COMMISSIONS  = "commissions";

    private int populateContent(Inventory inv, List<ItemStack> items) {
        int placed = 0;
        for (int i = 0; i < contentSlots.length && i < items.size(); i++) {
            ItemStack item = items.get(i);
            if (item == null) continue;
            inv.setItem(contentSlots[i], item);
            placed++;
        }
        return placed;
    }

    /**
     * Fill the standardized 54-slot chrome:
     *   • Row 1 (0-8):      outer GRAY border
     *   • Rows 2-5 cols 0/8: outer GRAY border (left + right edges)
     *   • Rows 2-5 cols 1-7: inner BLACK padding — INCLUDING unused content
     *     slots, so the GUI never has empty/null slots that look "spilled".
     *   • Row 6 (45-53):    outer GRAY border (action-bar slots overlay this)
     *
     * <p>v1.1.1 — CRITICAL FIX: Previously this method skipped content slots
     * (10-43), leaving them as null ItemStacks when the caller didn't place
     * an icon there. That made the main menu look like items were "spilling
     * into padding rows" because half the content area was empty. Now we
     * fill EVERY non-action-bar slot — the caller overwrites the ones they
     * want with icons, and the rest stay as clean BLACK padding.</p>
     *
     * <p>Action-bar slots (45-53) are still reserved for the caller —
     * {@link #renderActionBar54} fills them explicitly.</p>
     */
    private void fillChrome54(Inventory inv) {
        Material outerMat = parseMaterial(
                plugin.getConfig().getString("gui.outer-border", DEFAULT_OUTER_BORDER),
                Material.GRAY_STAINED_GLASS_PANE);
        Material innerMat = parseMaterial(
                plugin.getConfig().getString("gui.inner-padding", DEFAULT_INNER_PADDING),
                Material.BLACK_STAINED_GLASS_PANE);

        ItemStack outer = borderPane(outerMat);
        ItemStack inner = borderPane(innerMat);

        // Action-bar slots are reserved — renderActionBar54 fills them.
        // Everything else (border + content area) gets a pane here; the
        // caller overwrites specific content slots with icons afterwards.
        boolean[] isActionBar = new boolean[54];
        int[] actionBar = {slotInfoLeft, slotPrevPage, slotSearch, slotFilter,
                slotBackClose, slotSort, slotFavorite, slotNextPage, slotInfoRight};
        for (int s : actionBar) isActionBar[s] = true;

        for (int i = 0; i < 54; i++) {
            if (isActionBar[i]) continue; // renderActionBar54 fills these
            int row = i / 9;
            int col = i % 9;
            // Outer border = top row, bottom row, left col, right col.
            // Inner padding = everything else (including unused content slots).
            if (row == 0 || row == 5 || col == 0 || col == 8) {
                inv.setItem(i, outer);
            } else {
                inv.setItem(i, inner);
            }
        }
    }

    /**
     * Build a "blank" glass pane for borders/padding — empty name, no lore,
     * HIDE_ENCHANTS + HIDE_ATTRIBUTES so it shows no tooltip at all.
     */
    private ItemStack borderPane(Material mat) {
        ItemStack pane = new ItemStack(mat);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES,
                    ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            pane.setItemMeta(meta);
        }
        return pane;
    }

    /**
     * Generic previous-page button. The {@code menuType} tells the listener
     * which menu to reopen, and {@code context} carries any extra info
     * needed (e.g. category id for category menus, search query for search).
     *
     * <p>PDC value format: {@code menuType:context:pageNumber}. The listener
     * splits on ":" and dispatches to the right open method.</p>
     */
    private ItemStack buildPrevPageButton(String menuType, String context,
                                            int currentPage, int totalPages) {
        // Always render — keeps the action bar symmetric on page 1/1
        if (currentPage > 0) {
            String arrowMat = plugin.getConfig().getString("gui.buttons.prev-page", "ARROW");
            return createButton(parseMaterial(arrowMat, Material.ARROW),
                    "category-prev-page", List.of(),
                    "paginate_prev", menuType + ":" + (context == null ? "" : context) + ":" + (currentPage - 1));
        }
        String disabledMat = plugin.getConfig().getString("gui.buttons.page-disabled", "GRAY_STAINED_GLASS_PANE");
        return createButton(parseMaterial(disabledMat, Material.GRAY_STAINED_GLASS_PANE),
                "category-prev-page-disabled", List.of(),
                "none", "none");
    }

    private ItemStack buildNextPageButton(String menuType, String context,
                                            int currentPage, int totalPages) {
        if (currentPage < totalPages - 1) {
            String arrowMat = plugin.getConfig().getString("gui.buttons.next-page", "ARROW");
            return createButton(parseMaterial(arrowMat, Material.ARROW),
                    "category-next-page", List.of(),
                    "paginate_next", menuType + ":" + (context == null ? "" : context) + ":" + (currentPage + 1));
        }
        String disabledMat = plugin.getConfig().getString("gui.buttons.page-disabled", "GRAY_STAINED_GLASS_PANE");
        return createButton(parseMaterial(disabledMat, Material.GRAY_STAINED_GLASS_PANE),
                "category-next-page-disabled", List.of(),
                "none", "none");
    }

    /**
     * Render the standardized action bar (Row 6) into a 54-slot inventory.
     * Caller passes in the menu-type + context so pagination arrows know
     * where to go, plus optional flags for whether search/filter/sort/fav
     * buttons should be shown (some menus don't have those concepts).
     *
     * <p>v1.1.0: Honors the {@code features.gui.*} sub-flags from config.yml.
     * If a flag is false, the corresponding button is replaced with a black
     * padding pane — no tooltip, no click handler.</p>
     *
     * <p>v1.1.1: New {@code showSearchOnly} flag for the main dashboard —
     * renders ONLY the Search button at slot 47 (no Filter/Sort). This locks
     * Search into the action bar per the user's spec, instead of letting it
     * float in the content area.</p>
     *
     * @param showSearchFilterSort  true on category menus (renders Search +
     *                              Filter + Sort at slots 47/48/50)
     * @param showSearchOnly        true on the main menu (renders ONLY Search
     *                              at slot 47, leaves Filter/Sort as padding)
     * @param favoriteRecipeId      non-null on recipe detail (renders the
     *                              ★ toggle button); null on list menus
     *                              (renders the "open favorites GUI" button)
     */
    private void renderActionBar54(Inventory inv, Player player,
                                     String menuType, String context,
                                     int currentPage, int totalPages,
                                     boolean showSearchFilterSort,
                                     boolean showSearchOnly,
                                     String favoriteRecipeId) {
        // Determine which GUI affordances are enabled.
        boolean paginationEnabled = FeatureFlags.isGuiEnabled(plugin, "pagination-arrows");
        boolean favoriteStarEnabled = FeatureFlags.isGuiEnabled(plugin, "favorite-star");
        boolean searchBtnEnabled = FeatureFlags.isGuiEnabled(plugin, "search-button")
                && plugin.getConfig().getBoolean("search.enabled", true);
        boolean filterBtnEnabled = FeatureFlags.isGuiEnabled(plugin, "filter-button")
                && plugin.getConfig().getBoolean("filters.enabled", true);
        boolean sortBtnEnabled = FeatureFlags.isGuiEnabled(plugin, "sort-button")
                && plugin.getConfig().getBoolean("sort.enabled", true);

        // Black padding pane used to fill disabled slots (no tooltip).
        Material innerMat = parseMaterial(
                plugin.getConfig().getString("gui.inner-padding", DEFAULT_INNER_PADDING),
                Material.BLACK_STAINED_GLASS_PANE);
        ItemStack paddingPane = borderPane(innerMat);

        // ─── Slot 46: ◀ PREV / Slot 52: ▶ NEXT ───
        //   Always rendered — symmetric layout. Disabled (gray pane) when no
        //   previous/next page OR when features.gui.pagination-arrows is false.
        if (paginationEnabled) {
            inv.setItem(slotPrevPage, buildPrevPageButton(menuType, context, currentPage, totalPages));
            inv.setItem(slotNextPage, buildNextPageButton(menuType, context, currentPage, totalPages));
        } else {
            inv.setItem(slotPrevPage, paddingPane);
            inv.setItem(slotNextPage, paddingPane);
        }

        // ─── Slot 47: SEARCH ───
        //   v1.1.1 — Locked here on the main menu too (per user spec).
        //   Rendered when EITHER showSearchFilterSort OR showSearchOnly is true
        //   (and the search-button GUI flag + search.enabled config are both on).
        boolean wantSearch = (showSearchFilterSort || showSearchOnly) && searchBtnEnabled;
        if (wantSearch) {
            // On the main menu we use the "main-menu-search-name" key so the
            // tooltip matches the dashboard's visual language; on category
            // menus we keep the legacy "category-search" key for backward compat.
            String searchNameKey = showSearchOnly ? "main-menu-search-name" : "category-search";
            List<String> searchLoreKeys = showSearchOnly
                    ? List.of("main-menu-search-lore-1")
                    : List.of("category-search-lore");
            String searchMat = plugin.getConfig().getString("gui.buttons.search", "COMPASS");
            inv.setItem(slotSearch, createButton(parseMaterial(searchMat, Material.COMPASS),
                    searchNameKey, searchLoreKeys,
                    "search", context != null ? context : "all"));
        } else {
            inv.setItem(slotSearch, paddingPane);
        }

        // ─── Slot 48: FILTER / Slot 50: SORT ───
        //   Only on category menus (showSearchFilterSort=true). On the main
        //   menu (showSearchOnly=true) and everywhere else, these slots are
        //   clean BLACK padding — nothing floats.
        if (showSearchFilterSort) {
            if (filterBtnEnabled) {
                inv.setItem(slotFilter, buildFilterButton(player, context));
            } else {
                inv.setItem(slotFilter, paddingPane);
            }
            if (sortBtnEnabled) {
                inv.setItem(slotSort, buildSortButton(player, context));
            } else {
                inv.setItem(slotSort, paddingPane);
            }
        } else {
            inv.setItem(slotFilter, paddingPane);
            inv.setItem(slotSort, paddingPane);
        }

        // ─── Slot 49: ✖ CLOSE / BACK BARRIER (centre, ALWAYS rendered) ───
        //   This is the user's primary escape hatch — it must never be empty.
        String backMat = plugin.getConfig().getString("gui.buttons.back", "BARRIER");
        inv.setItem(slotBackClose, createButton(parseMaterial(backMat, Material.BARRIER),
                "category-back-to-main", List.of(),
                "main", "none"));

        // ─── Slot 51: ★ FAVORITE STAR ───
        //   • On recipe DETAIL: toggles favorite for that specific recipe.
        //   • On list/main menus: opens the Favorites GUI (list of favorites).
        //   • Disabled entirely if features.gui.favorite-star.enabled=false
        //     OR if the favorites system itself is disabled.
        if (!favoriteStarEnabled || favoritesManager == null || !favoritesManager.isEnabled()) {
            inv.setItem(slotFavorite, paddingPane);
        } else if (favoriteRecipeId != null) {
            inv.setItem(slotFavorite, buildFavoriteButton(player, favoriteRecipeId));
        } else if (FeatureFlags.isGuiEnabled(plugin, "favorites-gui")) {
            // Show the "open favorites list" button (golden nether star)
            String favMat = plugin.getConfig().getString("gui.buttons.favorite-on", "NETHER_STAR");
            ItemStack favBtn = createButton(parseMaterial(favMat, Material.NETHER_STAR),
                    "main-menu-favorites-name",
                    List.of("main-menu-favorites-lore-1", "main-menu-favorites-lore-2"),
                    "open_favorites", "none");
            // Add enchant glint to make it stand out
            ItemMeta m = favBtn.getItemMeta();
            if (m != null) {
                m.addEnchant(Enchantment.UNBREAKING, 1, true);
                m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                favBtn.setItemMeta(m);
            }
            inv.setItem(slotFavorite, favBtn);
        } else {
            inv.setItem(slotFavorite, paddingPane);
        }
    }

    /** Legacy overload — keep old callers compiling. Equivalent to showSearchOnly=false. */
    private void renderActionBar54(Inventory inv, Player player,
                                     String menuType, String context,
                                     int currentPage, int totalPages,
                                     boolean showSearchFilterSort,
                                     String favoriteRecipeId) {
        renderActionBar54(inv, player, menuType, context, currentPage, totalPages,
                showSearchFilterSort, false, favoriteRecipeId);
    }

    // =====================================================================
    //  MAIN MENU
    // =====================================================================

    public void openMainMenu(Player player) {
        // ─── v1.2.0 — Config-driven main dashboard ───
        //
        //   The icon layout is read from `gui.main-menu.icons` in config.yml.
        //   Server owners can rearrange icons, swap materials, change tooltip
        //   lang keys, or remove icons entirely by editing the config — no
        //   Java code changes required.
        //
        //   Each icon entry has: slot, material, name-key, lore-keys, action,
        //   value, and optional `feature` (gates visibility by a feature flag)
        //   and `dynamic` (fills placeholders at render time).
        //
        //   The chrome (gray border + black padding) and the action bar
        //   (slots 46/49/51/52) are still rendered by fillChrome54 +
        //   renderActionBar54, so the layout is always symmetric regardless
        //   of which icons are configured.
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("main-menu-title"));

        // Fill the standardized chrome (gray border + black padding, no stray items).
        fillChrome54(inv);

        // ─── Render config-driven icons ───
        renderConfigDrivenMainMenuIcons(inv, player);

        // ─── Standardized action bar (Row 6) ───
        //   Slot 46: ◀ PREV (disabled — main menu is page 1/1)
        //   Slot 47: 🔍 SEARCH (locked here per user spec — v1.1.1)
        //   Slot 49: ✖ CLOSE BARRIER (centre, locked)
        //   Slot 51: ★ FAVORITES (locked here per user spec)
        //   Slot 52: ▶ NEXT (disabled)
        renderActionBar54(inv, player, MENU_CATEGORY, null,
                0, 1, false, true, null);

        openGui(player, inv);
    }

    /**
     * Iterate the {@code gui.main-menu.icons} config list and render each
     * icon at its configured slot. Skips icons whose {@code feature} flag
     * is disabled, or whose slot is out of range / collides with an
     * action-bar slot.
     *
     * <p>v1.2.0 — every config read is wrapped in try/catch so a malformed
     * icon entry (missing material, invalid slot, etc.) is skipped with a
     * console warning instead of crashing the entire main-menu render.</p>
     *
     * @since v1.2.0
     */
    private void renderConfigDrivenMainMenuIcons(Inventory inv, Player player) {
        java.util.List<java.util.Map<?, ?>> icons;
        try {
            icons = plugin.getConfig().getMapList("gui.main-menu.icons");
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed reading gui.main-menu.icons: "
                    + t.getMessage() + " — main menu will show no icons.");
            return;
        }
        if (icons == null || icons.isEmpty()) {
            // No icon list configured — fall back to the hardcoded defaults
            // so the main menu is never empty.
            renderDefaultMainMenuIcons(inv, player);
            return;
        }

        // Build a set of action-bar slots so we don't overwrite them.
        java.util.Set<Integer> reserved = new java.util.HashSet<>();
        reserved.add(slotInfoLeft); reserved.add(slotPrevPage); reserved.add(slotSearch);
        reserved.add(slotFilter); reserved.add(slotBackClose); reserved.add(slotSort);
        reserved.add(slotFavorite); reserved.add(slotNextPage); reserved.add(slotInfoRight);

        for (int i = 0; i < icons.size(); i++) {
            java.util.Map<?, ?> entry = icons.get(i);
            if (entry == null) continue;
            try {
                Object slotObj = entry.get("slot");
                if (!(slotObj instanceof Integer)) {
                    plugin.getLogger().warning("gui.main-menu.icons[" + i + "]: missing/invalid 'slot' — skipping.");
                    continue;
                }
                int slot = (Integer) slotObj;
                if (slot < 0 || slot > 53 || reserved.contains(slot)) {
                    plugin.getLogger().warning("gui.main-menu.icons[" + i + "]: slot " + slot
                            + " is out of range or reserved (action-bar) — skipping.");
                    continue;
                }

                // Feature flag gate — skip if the named feature is disabled.
                String feature = entry.get("feature") instanceof String ? (String) entry.get("feature") : null;
                if (feature != null && !feature.isEmpty()
                        && !"info-icon".equals(feature)   // info-icon is always shown
                        && !FeatureFlags.isEnabled(plugin, feature)
                        && !FeatureFlags.isGuiEnabled(plugin, feature)) {
                    continue;
                }

                String material = entry.get("material") instanceof String ? (String) entry.get("material") : "STONE";
                String nameKey = entry.get("name-key") instanceof String ? (String) entry.get("name-key") : "main-menu-rods-name";
                java.util.List<String> loreKeys = new java.util.ArrayList<>();
                Object loreObj = entry.get("lore-keys");
                if (loreObj instanceof java.util.List<?> ll) {
                    for (Object o : ll) if (o instanceof String s) loreKeys.add(s);
                }
                String action = entry.get("action") instanceof String ? (String) entry.get("action") : "none";
                String value = entry.get("value") instanceof String ? (String) entry.get("value") : "none";
                boolean dynamic = Boolean.TRUE.equals(entry.get("dynamic"));

                ItemStack icon;
                if (dynamic) {
                    // The "info-icon" is dynamic — fill %xp%, %xp_required%, %level%.
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%xp%", String.valueOf(fishApi.getCraftingXp(player.getUniqueId())));
                    ph.put("%xp_required%", String.valueOf(fishApi.getCraftingXpRequired(player.getUniqueId())));
                    ph.put("%level%", String.valueOf(fishApi.getCraftingLevel(player.getUniqueId())));
                    icon = createInfoButton(ph);
                } else {
                    icon = createButton(parseMaterial(material, Material.STONE),
                            nameKey, loreKeys, action, value);
                }
                inv.setItem(slot, icon);
            } catch (Throwable t) {
                plugin.getLogger().warning("gui.main-menu.icons[" + i + "]: render failed — "
                        + t.getMessage() + " — skipping.");
            }
        }
    }

    /**
     * Hardcoded fallback for when {@code gui.main-menu.icons} is missing or
     * empty. Renders the v1.1.1 default 3×2 central matrix.
     *
     * @since v1.2.0
     */
    private void renderDefaultMainMenuIcons(Inventory inv, Player player) {
        // RODS (slot 11)
        String rodsMat = plugin.getConfig().getString("gui.category-icons.rods", "FISHING_ROD");
        inv.setItem(11, createButton(parseMaterial(rodsMat, Material.FISHING_ROD),
                "main-menu-rods-name",
                List.of("main-menu-rods-lore-1", "main-menu-rods-lore-2"),
                "category", "rod"));
        // INFO (slot 22)
        Map<String, String> infoPh = new HashMap<>();
        infoPh.put("%xp%", String.valueOf(fishApi.getCraftingXp(player.getUniqueId())));
        infoPh.put("%xp_required%", String.valueOf(fishApi.getCraftingXpRequired(player.getUniqueId())));
        infoPh.put("%level%", String.valueOf(fishApi.getCraftingLevel(player.getUniqueId())));
        inv.setItem(22, createInfoButton(infoPh));
        // BAITS (slot 12)
        String baitsMat = plugin.getConfig().getString("gui.category-icons.baits", "STICK");
        inv.setItem(12, createButton(parseMaterial(baitsMat, Material.STICK),
                "main-menu-baits-name",
                List.of("main-menu-baits-lore-1", "main-menu-baits-lore-2"),
                "category", "bait"));
        // STATS (slot 31)
        if (statsManager != null && statsManager.isEnabled()) {
            String statsMat = plugin.getConfig().getString("gui.buttons.stats", "BOOK");
            inv.setItem(31, createButton(parseMaterial(statsMat, Material.BOOK),
                    "main-menu-stats-name",
                    List.of("main-menu-stats-lore-1", "main-menu-stats-lore-2"),
                    "open_stats", "none"));
        }
        // RECIPES (slot 33)
        if (recipeManager != null && recipeManager.isEnabled()) {
            String recipesMat = plugin.getConfig().getString("gui.buttons.recipes", "WRITTEN_BOOK");
            inv.setItem(33, createButton(parseMaterial(recipesMat, Material.WRITTEN_BOOK),
                    "main-menu-recipes-name",
                    List.of("main-menu-recipes-lore-1", "main-menu-recipes-lore-2"),
                    "open_recipes", "none"));
        }
        // ACHIEVEMENTS (slot 32)
        if (achievementManager != null && achievementManager.isEnabled()) {
            String achMat = plugin.getConfig().getString("gui.buttons.achievements", "GOLDEN_APPLE");
            inv.setItem(32, createButton(parseMaterial(achMat, Material.GOLDEN_APPLE),
                    "main-menu-achievements-name",
                    List.of("main-menu-achievements-lore-1", "main-menu-achievements-lore-2"),
                    "open_achievements", "none"));
        }
    }

    /**
     * Open the Favorites GUI — a paginated list of the player's favorited
     * recipes. Each entry is the recipe's result-item icon (with a star
     * marker in the lore), and clicking opens the recipe detail. Slot 51
     * shows the "remove-from-favorites" toggle on the recipe detail screen.
     *
     * @param player the viewing player
     * @since v1.1.0
     */
    public void openFavoritesMenu(Player player) {
        openFavoritesMenu(player, 0);
    }

    public void openFavoritesMenu(Player player, int page) {
        if (favoritesManager == null || !favoritesManager.isEnabled()) {
            player.sendMessage(messages.getMessage("favorite-disabled", true));
            return;
        }
        List<String> favIds = favoritesManager.getFavorites(player.getUniqueId());
        if (favIds.isEmpty()) {
            openFavoritesEmptyMenu(player);
            return;
        }

        // Resolve recipe objects for each favorite (skip recipes that no
        // longer exist in PhoenixFish — they're orphaned favorites).
        List<CraftRecipe> favRecipes = new ArrayList<>();
        for (String id : favIds) {
            CraftRecipe r = fishApi.getCraftingRecipe(id);
            if (r != null) favRecipes.add(r);
        }
        if (favRecipes.isEmpty()) {
            // All favorited recipes were removed from PhoenixFish — show the
            // empty state directly (never recurse: favIds is still non-empty).
            openFavoritesEmptyMenu(player);
            return;
        }

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) favRecipes.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("favorites-gui-title"));
        fillChrome54(inv);

        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, favRecipes.size());
        List<ItemStack> pageItems = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            pageItems.add(buildFavoriteRecipeIcon(player, favRecipes.get(i)));
        }
        populateContent(inv, pageItems);

        renderActionBar54(inv, player, MENU_FAVORITES, null, page, totalPages, false, null);
        openGui(player, inv);
    }

    /** Render the empty Favorites state (no favorites / all orphaned). */
    private void openFavoritesEmptyMenu(Player player) {
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("favorites-gui-title"));
        fillChrome54(inv);
        ItemStack placeholder = new ItemStack(parseMaterial(
                plugin.getConfig().getString("gui.buttons.empty-category", "BARRIER"),
                Material.BARRIER));
        ItemMeta meta = placeholder.getItemMeta();
        if (meta != null) {
            meta.displayName(messages.getMessage("favorites-empty-name"));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(messages.getMessage("favorites-empty-lore-1"));
            lore.add(messages.getMessage("favorites-empty-lore-2"));
            lore.add(Component.empty());
            lore.add(messages.getMessage("favorites-gui-empty-lore"));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            placeholder.setItemMeta(meta);
        }
        inv.setItem(22, placeholder); // center
        renderActionBar54(inv, player, MENU_FAVORITES, null, 0, 1, false, null);
        openGui(player, inv);
    }

    /**
     * Build a recipe icon for the Favorites GUI — same look as the standard
     * recipe icon, but with an extra "★ Favorited" lore line at the top so
     * the player can tell which favorites they're looking at.
     */
    private ItemStack buildFavoriteRecipeIcon(Player player, CraftRecipe recipe) {
        ItemStack icon = buildRecipeIcon(player, recipe);
        ItemMeta meta = icon.getItemMeta();
        if (meta == null) return icon;
        List<Component> lore = new ArrayList<>(meta.lore() != null ? meta.lore() : List.of());
        lore.add(0, messages.getMessage("favorite-lore-on-1"));
        meta.lore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    private ItemStack createInfoButton(Map<String, String> ph) {
        String matName = plugin.getConfig().getString("gui.buttons.info", "CRAFTING_TABLE");
        Material mat = parseMaterial(matName, Material.CRAFTING_TABLE);
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.displayName(messages.getMessage("main-menu-info-name"));
        List<Component> lore = new ArrayList<>();
        lore.add(messages.getMessage("main-menu-info-line-1", ph));
        lore.add(messages.getMessage("main-menu-info-line-2", ph));
        lore.add(messages.getMessage("main-menu-info-line-3", ph));
        lore.add(messages.getMessage("main-menu-info-line-4", ph));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
        meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
        GuiIconPack.apply(plugin, item, meta, "info");
        item.setItemMeta(meta);
        return item;
    }

    // =====================================================================
    //  CATEGORY MENU (paginated)
    // =====================================================================

    public void openCategoryMenu(Player player, String category, int page) {
        List<CraftRecipe> allRecipes = fishApi.getCraftingRecipesByCategory(category);

        if (allRecipes == null || allRecipes.isEmpty()) {
            openEmptyCategoryMenu(player, category);
            return;
        }

        // Faz 0.4.0: apply filter + sort
        UUID uuid = player.getUniqueId();
        List<CraftRecipe> recipes = new ArrayList<>(allRecipes);
        recipes = applyFilter(player, recipes);
        recipes = applySort(player, recipes);

        // Re-check empty after filter
        if (recipes.isEmpty()) {
            // Filtered everything out — recipes DO exist in this category,
            // they're just hidden by the active filter. Show a distinct
            // placeholder (not the "no recipes — admin must add" one).
            openFilterExcludedMenu(player, category,
                    playerState.getFilterMode(player.getUniqueId()));
            return;
        }

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) recipes.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;

        // Title
        String titleKey;
        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%page%", String.valueOf(page + 1));
        titlePh.put("%total%", String.valueOf(totalPages));
        titlePh.put("%category%", category);
        if ("rod".equals(category)) {
            titleKey = "category-rods-title";
        } else if ("bait".equals(category)) {
            titleKey = "category-baits-title";
        } else {
            titleKey = "category-misc-title";
        }
        Component title = messages.getMessage(titleKey, titlePh);

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.CATEGORY, category, page),
                54,
                title);

        // v1.1.0 — Standardized chrome (gray border + black padding, no stray items)
        fillChrome54(inv);

        // F1 — category tab bar in the top row (slots 0..8)
        renderCategoryTabs(inv, player, category);

        int startIndex = page * itemsPerPage;
        int endIndex = Math.min(startIndex + itemsPerPage, recipes.size());
        List<ItemStack> pageItems = new ArrayList<>(endIndex - startIndex);
        for (int i = startIndex; i < endIndex; i++) {
            pageItems.add(buildRecipeIcon(player, recipes.get(i)));
        }
        populateContent(inv, pageItems);

        // Standardized action bar (Row 6) — search/filter/sort enabled
        renderActionBar54(inv, player, MENU_CATEGORY, category, page, totalPages,
                true, null);

        openGui(player, inv);
    }

    /**
     * Faz 0.4.0: Apply the player's current filter mode to a recipe list.
     */
    private List<CraftRecipe> applyFilter(Player player, List<CraftRecipe> recipes) {
        if (!plugin.getConfig().getBoolean("filters.enabled", true)) {
            return recipes;
        }
        PlayerGUIState.FilterMode mode = playerState.getFilterMode(player.getUniqueId());
        if (mode == PlayerGUIState.FilterMode.ALL) {
            return recipes;
        }
        List<CraftRecipe> filtered = new ArrayList<>();
        for (CraftRecipe r : recipes) {
            boolean canCraft = canCraftEffective(player, r);
            if (mode == PlayerGUIState.FilterMode.CRAFTABLE && canCraft) {
                filtered.add(r);
            } else if (mode == PlayerGUIState.FilterMode.LOCKED && !canCraft) {
                filtered.add(r);
            }
        }
        return filtered;
    }

    /**
     * Faz 0.4.0: Apply the player's current sort mode to a recipe list.
     */
    private List<CraftRecipe> applySort(Player player, List<CraftRecipe> recipes) {
        if (!plugin.getConfig().getBoolean("sort.enabled", true)) {
            return recipes;
        }
        PlayerGUIState.SortMode mode = playerState.getSortMode(player.getUniqueId());
        List<CraftRecipe> sorted = new ArrayList<>(recipes);
        switch (mode) {
            case ID:
                sorted.sort((a, b) -> a.id().compareToIgnoreCase(b.id()));
                break;
            case LEVEL:
                sorted.sort((a, b) -> Integer.compare(
                        a.craftingLevelRequirement(), b.craftingLevelRequirement()));
                break;
            case XP:
                // Descending — biggest XP first
                sorted.sort((a, b) -> Integer.compare(b.xpReward(), a.xpReward()));
                break;
            case TIER:
                // By result item's custom-model-data (ascending)
                sorted.sort((a, b) -> Integer.compare(
                        getCmd(a.resultItem()), getCmd(b.resultItem())));
                break;
        }
        return sorted;
    }

    /**
     * Faz 0.4.0: Build the filter button showing the current mode.
     * @param category the current category (stored in PDC value so the
     *                 listener knows which category to reopen after cycling)
     */
    private ItemStack buildFilterButton(Player player, String category) {
        PlayerGUIState.FilterMode mode = playerState.getFilterMode(player.getUniqueId());
        String modeKey;
        String matName;
        switch (mode) {
            case CRAFTABLE:
                modeKey = "filter-mode-craftable";
                matName = plugin.getConfig().getString("gui.buttons.filter-craftable", "LIME_DYE");
                break;
            case LOCKED:
                modeKey = "filter-mode-locked";
                matName = plugin.getConfig().getString("gui.buttons.filter-locked", "RED_DYE");
                break;
            case ALL:
            default:
                modeKey = "filter-mode-all";
                matName = plugin.getConfig().getString("gui.buttons.filter-all", "HOPPER");
                break;
        }
        String modeStr = messages.getPlainMessage(modeKey);
        Map<String, String> ph = new HashMap<>();
        ph.put("%mode%", modeStr);
        return createButton(parseMaterial(matName, Material.HOPPER),
                "filter-button-name", List.of("filter-button-lore"),
                "cycle_filter", ph, category != null ? category : "none");
    }

    /**
     * Faz 0.4.0: Build the sort button showing the current mode.
     * @param category the current category (stored in PDC value so the
     *                 listener knows which category to reopen after cycling)
     */
    private ItemStack buildSortButton(Player player, String category) {
        PlayerGUIState.SortMode mode = playerState.getSortMode(player.getUniqueId());
        String modeKey;
        String matName;
        switch (mode) {
            case LEVEL:
                modeKey = "sort-mode-level";
                matName = plugin.getConfig().getString("gui.buttons.sort-level", "EXPERIENCE_BOTTLE");
                break;
            case XP:
                modeKey = "sort-mode-xp";
                matName = plugin.getConfig().getString("gui.buttons.sort-xp", "GOLD_INGOT");
                break;
            case TIER:
                modeKey = "sort-mode-tier";
                matName = plugin.getConfig().getString("gui.buttons.sort-tier", "DIAMOND");
                break;
            case ID:
            default:
                modeKey = "sort-mode-id";
                matName = plugin.getConfig().getString("gui.buttons.sort-id", "PAPER");
                break;
        }
        String modeStr = messages.getPlainMessage(modeKey);
        Map<String, String> ph = new HashMap<>();
        ph.put("%mode%", modeStr);
        return createButton(parseMaterial(matName, Material.PAPER),
                "sort-button-name", List.of("sort-button-lore"),
                "cycle_sort", ph, category != null ? category : "none");
    }

    /**
     * Empty state for a category with no recipes.
     */
    private void openEmptyCategoryMenu(Player player, String category) {
        String titleKey;
        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%category%", category);
        if ("rod".equals(category)) {
            titleKey = "empty-rods-title";
        } else if ("bait".equals(category)) {
            titleKey = "empty-baits-title";
        } else {
            titleKey = "empty-misc-title";
        }
        Component title = messages.getMessage(titleKey, titlePh);

        // v1.1.0 — use 54-slot standardized chrome so the empty state matches
        // the rest of the GUI's visual language.
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.CATEGORY, category, 0),
                54,
                title);
        fillChrome54(inv);
        renderCategoryTabs(inv, player, category);

        // Center placeholder (slot 22)
        String placeholderMat = plugin.getConfig().getString("gui.buttons.empty-category", "BARRIER");
        ItemStack placeholder = new ItemStack(parseMaterial(placeholderMat, Material.BARRIER));
        ItemMeta meta = placeholder.getItemMeta();
        if (meta != null) {
            meta.displayName(messages.getMessage("empty-category-name"));
            Map<String, String> ph = new HashMap<>();
            ph.put("%category%", category);
            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(messages.getMessage("empty-category-lore-1"));
            lore.add(messages.getMessage("empty-category-lore-2"));
            lore.add(Component.empty());
            lore.add(messages.getMessage("empty-category-lore-3", ph));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            placeholder.setItemMeta(meta);
        }
        inv.setItem(22, placeholder);

        // Standardized action bar — Back to main at slot 49
        renderActionBar54(inv, player, MENU_CATEGORY, category, 0, 1, false, null);

        openGui(player, inv);
    }

    /**
     * Empty state shown when the player's current filter excluded every
     * recipe in the category. Distinct from {@link #openEmptyCategoryMenu}
     * because the recipes DO exist — they're just hidden by the filter.
     *
     * <p>Provides a working filter button (slot 11) so the player can
     * cycle the filter back to a mode that shows recipes, plus a back
     * button (slot 15) to the main menu. If PhoenixFish's crafting is
     * unavailable (e.g. {@code xp-system.enabled: false}), an extra
     * hint line tells the player what to do.</p>
     *
     * @param player   the player viewing the GUI
     * @param category the current category (e.g. {@code "rod"} or {@code "bait"})
     * @param mode     the filter mode that excluded everything
     * @since 0.4.1
     */
    private void openFilterExcludedMenu(Player player, String category,
                                          PlayerGUIState.FilterMode mode) {
        String titleKey;
        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%category%", category);
        if ("rod".equals(category)) {
            titleKey = "empty-rods-title";
        } else if ("bait".equals(category)) {
            titleKey = "empty-baits-title";
        } else {
            titleKey = "empty-misc-title";
        }
        Component title = messages.getMessage(titleKey, titlePh);

        // v1.1.0 — use 54-slot standardized chrome.
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.CATEGORY, category, 0),
                54,
                title);
        fillChrome54(inv);
        renderCategoryTabs(inv, player, category);

        // Resolve the localized label for the active filter mode
        String modeKey;
        switch (mode) {
            case CRAFTABLE -> modeKey = "filter-mode-craftable";
            case LOCKED -> modeKey = "filter-mode-locked";
            case ALL -> modeKey = "filter-mode-all";
            default -> modeKey = "filter-mode-all";
        }
        String modeLabel = messages.getPlainMessage(modeKey);
        Map<String, String> ph = new HashMap<>();
        ph.put("%category%", category);
        ph.put("%mode%", modeLabel);

        // Center placeholder (slot 22) — explains the filter excluded everything
        String placeholderMat = plugin.getConfig().getString("gui.buttons.empty-category", "BARRIER");
        ItemStack placeholder = new ItemStack(parseMaterial(placeholderMat, Material.BARRIER));
        ItemMeta meta = placeholder.getItemMeta();
        if (meta != null) {
            meta.displayName(messages.getMessage("filter-no-match-name"));
            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(messages.getMessage("filter-no-match-lore-1", ph));
            lore.add(messages.getMessage("filter-no-match-lore-2", ph));
            lore.add(messages.getMessage("filter-no-match-lore-3", ph));

            String reason = invokeCraftingUnavailableReason(fishApi);
            if (reason == null) {
                try {
                    if (!fishApi.isCraftingAvailable()) {
                        reason = "xp-system-disabled";
                    }
                } catch (Throwable ignored) {
                }
            }
            if (reason != null) {
                Map<String, String> reasonPh = new HashMap<>();
                reasonPh.put("%reason%", reason);
                lore.add(Component.empty());
                lore.add(messages.getMessage("filter-no-match-system-disabled", reasonPh));
            }

            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            placeholder.setItemMeta(meta);
        }
        inv.setItem(22, placeholder);

        // Filter button at slot 11 — lets the player cycle the filter back
        inv.setItem(11, buildFilterButton(player, category));

        // Standardized action bar — Back to main at slot 49
        renderActionBar54(inv, player, MENU_CATEGORY, category, 0, 1, false, null);

        openGui(player, inv);
    }

    /**
     * Reflectively call {@code PhoenixFishAPI.getCraftingUnavailableReason()}
     * if the method is available on the loaded PhoenixFish build. This lets
     * PhoenixCraft compile against OLDER PhoenixFish jars (which don't
     * expose this method yet) and only use the detailed reason code when
     * the runtime PhoenixFish is new enough.
     *
     * @param fishApi the PhoenixFish API instance (never null)
     * @return the reason code (e.g. {@code "xp-system-disabled"}), or
     *         {@code null} if the method is unavailable or crafting is
     *         fully available.
     * @since 0.4.1
     */
    private String invokeCraftingUnavailableReason(PhoenixFishAPI fishApi) {
        if (fishApi == null) return null;
        try {
            Method m = fishApi.getClass().getMethod("getCraftingUnavailableReason");
            Object result = m.invoke(fishApi);
            return result instanceof String ? (String) result : null;
        } catch (NoSuchMethodException ignored) {
            // Old PhoenixFish build — method doesn't exist; fall back.
            return null;
        } catch (Throwable ignored) {
            // Any other reflection/runtime error — fail soft.
            return null;
        }
    }

    /**
     * Build the recipe's result item as the icon, with lore listing required materials.
     *
     * <p>v1.1.2 — NPE hardening: every PhoenixFish API return value is now
     * null-checked. If {@code recipe.resultItem()} returns null (corrupted
     * recipe definition, race during PhoenixFish reload, etc.), we substitute
     * a BARRIER placeholder so the GUI still renders and the player sees a
     * clear "broken recipe" indicator instead of a stack trace. Same for
     * null {@code recipe.ingredients()} and null {@code ing.item()}.</p>
     */
    private ItemStack buildRecipeIcon(Player player, CraftRecipe recipe) {
        ItemStack resultItem = recipe.resultItem();
        if (resultItem == null) {
            // Corrupted recipe — render a BARRIER so the slot isn't empty.
            plugin.getLogger().warning("Recipe '" + recipe.id()
                    + "' has null resultItem() — rendering BARRIER placeholder.");
            ItemStack broken = new ItemStack(Material.BARRIER);
            ItemMeta brokenMeta = broken.getItemMeta();
            if (brokenMeta != null) {
                brokenMeta.displayName(messages.getMessage("craft-recipe-unknown"));
                brokenMeta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
                brokenMeta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
                broken.setItemMeta(brokenMeta);
            }
            return broken;
        }
        ItemStack icon = resultItem.clone();
        ItemMeta meta = icon.getItemMeta();
        if (meta == null) return icon;

        List<Component> lore = new ArrayList<>(meta.lore() != null ? meta.lore() : List.of());
        lore.add(Component.empty());
        lore.add(messages.getMessage("recipe-ingredients-header"));

        boolean hasAllMaterials = true;
        List<CraftRecipe.Ingredient> ingredients = effectiveIngredients(player, recipe);
        if (ingredients == null) ingredients = List.of();   // defensive — null list
        for (CraftRecipe.Ingredient ing : ingredients) {
            if (ing == null) continue;                       // defensive — null entry
            ItemStack ingItem = ing.item();
            int owned = ingItem == null ? 0 : countMatchingInventory(player, ingItem);
            int needed = ing.amount();
            boolean ok = owned >= needed;
            if (!ok) hasAllMaterials = false;

            Map<String, String> ph = new HashMap<>();
            ph.put("%color%", ok ? "<green>" : "<red>");
            ph.put("%name%", describeItem(ingItem));
            ph.put("%owned%", String.valueOf(owned));
            ph.put("%needed%", String.valueOf(needed));
            lore.add(messages.getMessageRaw("recipe-ingredient-line", ph));
        }

        lore.add(Component.empty());
        int playerLevel = fishApi.getCraftingLevel(player.getUniqueId());
        boolean levelOk = playerLevel >= recipe.craftingLevelRequirement();
        Map<String, String> levelPh = new HashMap<>();
        levelPh.put("%color%", levelOk ? "<green>" : "<red>");
        levelPh.put("%required%", String.valueOf(recipe.craftingLevelRequirement()));
        levelPh.put("%current%", String.valueOf(playerLevel));
        lore.add(messages.getMessageRaw("recipe-level-line", levelPh));

        Map<String, String> xpPh = new HashMap<>();
        xpPh.put("%xp%", String.valueOf(recipe.xpReward()));
        lore.add(messages.getMessage("recipe-xp-line", xpPh));

        lore.add(Component.empty());
        boolean learnedOk = !isLockedByLearning(player, recipe);
        boolean unlockOk = !isUnlockLocked(player, recipe);
        boolean stepOk = !isMultiStepLocked(player, recipe);
        if (multiStepManager != null && FeatureFlags.isEnabled(plugin, "multi-step")
                && multiStepManager.hasSteps(recipe.id())) {
            int cur = Math.min(multiStepManager.getCurrentStep(player.getUniqueId(), recipe.id()),
                    multiStepManager.getTotalSteps(recipe.id()));
            Map<String, String> stepPh = new HashMap<>();
            stepPh.put("%current%", String.valueOf(cur));
            stepPh.put("%total%", String.valueOf(multiStepManager.getTotalSteps(recipe.id())));
            lore.add(messages.getMessage("multi-step-progress", stepPh));
        }
        if (!unlockOk) {
            lore.add(messages.getMessage("unlock-locked-lore"));
            if (attributesManager != null) {
                for (String cond : attributesManager.getUnlockConditions(recipe.id())) {
                    lore.add(formatUnlockCondition(cond));
                }
            }
        }
        if (!unlockOk) {
            lore.add(messages.getMessage("unlock-locked-name"));
        } else if (!stepOk) {
            lore.add(messages.getMessage("multi-step-locked"));
        } else if (!learnedOk) {
            lore.add(messages.getMessage("recipe-not-learned"));
        } else if (!levelOk) {
            lore.add(messages.getMessage("recipe-status-low-level"));
        } else if (!hasAllMaterials) {
            lore.add(messages.getMessage("recipe-status-missing-materials"));
        } else {
            lore.add(messages.getMessage("recipe-status-craftable"));
        }

        meta.lore(lore);
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "recipe");
        meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, recipe.id());
        icon.setItemMeta(meta);
        return icon;
    }

    /**
     * True when recipe-sharing requires learning and this player has not
     * learned the recipe yet. Used to render locked GUI state consistently
     * with the actual craft-time check.
     */
    private boolean isLockedByLearning(Player player, CraftRecipe recipe) {
        if (recipeManager == null || !recipeManager.isEnabled()
                || !recipeManager.isRequireLearning()) return false;
        if (recipeManager.hasLearned(player.getUniqueId(), recipe.id())) return false;
        // Temporarily rented recipes grant access until the rental expires.
        if (rentalManager != null && rentalManager.isEnabled()
                && rentalManager.hasActiveRental(player.getUniqueId(), recipe.id())) {
            return false;
        }
        return true;
    }

    /** True when conditional-unlock (F8) is enabled and a condition is unmet. */
    private boolean isUnlockLocked(Player player, CraftRecipe recipe) {
        if (unlockChecker == null || recipe == null
                || !FeatureFlags.isEnabled(plugin, "conditional-unlock")) return false;
        return !unlockChecker.isUnlocked(player.getUniqueId(), recipe.id());
    }

    /** True when multi-step (F6) is enabled and the final recipe still has pending steps. */
    private boolean isMultiStepLocked(Player player, CraftRecipe recipe) {
        if (multiStepManager == null || recipe == null
                || !FeatureFlags.isEnabled(plugin, "multi-step")) return false;
        return multiStepManager.hasSteps(recipe.id())
                && !multiStepManager.isUnlocked(player.getUniqueId(), recipe.id());
    }

    /** Current F7 material scaling factor for this player/recipe (1.0 = off). */
    private double getMaterialScale(Player player, CraftRecipe recipe) {
        if (attributesManager == null || player == null || recipe == null
                || !FeatureFlags.isEnabled(plugin, "material-scaling")) return 1.0;
        double scale = attributesManager.getMaterialScale(recipe.id(),
                fishApi.getCraftingLevel(player.getUniqueId()));
        if (Double.isNaN(scale) || scale <= 0.0) return 1.0;
        return scale;
    }

    /** Ingredients with F7 scaled amounts applied (returns raw list when scale is 1.0). */
    private List<CraftRecipe.Ingredient> effectiveIngredients(Player player, CraftRecipe recipe) {
        List<CraftRecipe.Ingredient> raw = recipe.ingredients();
        if (raw == null) return List.of();
        double scale = getMaterialScale(player, recipe);
        if (scale == 1.0) return raw;
        List<CraftRecipe.Ingredient> out = new ArrayList<>(raw.size());
        for (CraftRecipe.Ingredient ing : raw) {
            if (ing == null) continue;
            int amount = CraftingOutcomeManager.scaledAmount(ing.amount(), scale);
            out.add(new CraftRecipe.Ingredient(ing.item(), amount));
        }
        return out;
    }

    /** True when F7 scaling actually changes this recipe's ingredient counts. */
    private boolean usesScaledIngredients(Player player, CraftRecipe recipe) {
        double scale = getMaterialScale(player, recipe);
        if (scale == 1.0) return false;
        List<CraftRecipe.Ingredient> raw = recipe.ingredients();
        if (raw == null) return false;
        for (CraftRecipe.Ingredient ing : raw) {
            if (ing == null) continue;
            if (CraftingOutcomeManager.scaledAmount(ing.amount(), scale) != ing.amount()) return true;
        }
        return false;
    }

    /** Count items matching type + CMD across the main inventory + hotbar (0..35). */
    private int countMatchingInventory(Player player, ItemStack template) {
        if (player == null || template == null) return 0;
        int total = 0;
        ItemStack[] contents = player.getInventory().getContents();
        int len = Math.min(36, contents.length);
        for (int i = 0; i < len; i++) {
            ItemStack inv = contents[i];
            if (inv == null || inv.getType().isAir()) continue;
            if (matchesTemplate(inv, template)) total += inv.getAmount();
        }
        return total;
    }

    /** Take {@code needed} matching items from inventory slots 9..35 then 0..8. */
    private boolean takeMatching(Player player, ItemStack template, int needed) {
        int remaining = needed;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            int from = pass == 0 ? 9 : 0;
            int to = pass == 0 ? 35 : 8;
            for (int slot = from; slot <= to && remaining > 0; slot++) {
                ItemStack inv = player.getInventory().getItem(slot);
                if (!matchesTemplate(inv, template)) continue;
                int take = Math.min(inv.getAmount(), remaining);
                if (take >= inv.getAmount()) {
                    player.getInventory().setItem(slot, null);
                } else {
                    inv.setAmount(inv.getAmount() - take);
                    player.getInventory().setItem(slot, inv);
                }
                remaining -= take;
            }
        }
        return remaining == 0;
    }

    /** Max craftable with F7 scaled ingredients (requires level check). */
    private int maxCraftableScaled(Player player, CraftRecipe recipe) {
        if (player == null || recipe == null) return 0;
        if (fishApi.getCraftingLevel(player.getUniqueId()) < recipe.craftingLevelRequirement()) return 0;
        int max = Integer.MAX_VALUE;
        List<CraftRecipe.Ingredient> ings = effectiveIngredients(player, recipe);
        if (ings.isEmpty()) return 1;
        for (CraftRecipe.Ingredient ing : ings) {
            if (ing == null) continue;
            if (ing.item() == null) return 0;
            int per = ing.amount();
            if (per <= 0) continue;
            int have = countMatchingInventory(player, ing.item());
            max = Math.min(max, have / per);
            if (max == 0) return 0;
        }
        return max == Integer.MAX_VALUE ? 1 : max;
    }

    /** Max craftable using the appropriate path (scaled or PhoenixFish). */
    private int maxCraftableEffective(Player player, CraftRecipe recipe) {
        if (player == null || recipe == null) return 0;
        if (usesScaledIngredients(player, recipe)) return maxCraftableScaled(player, recipe);
        return fishApi.maxCraftable(player, recipe);
    }

    /** True when the player could craft this recipe right now (all rules applied). */
    private boolean canCraftEffective(Player player, CraftRecipe recipe) {
        if (recipe == null) return false;
        if (isLockedByLearning(player, recipe)
                || isUnlockLocked(player, recipe)
                || isMultiStepLocked(player, recipe)) return false;
        return maxCraftableEffective(player, recipe) > 0;
    }

    /**
     * Execute the F7 scaled crafting path: consume scaled ingredients,
     * grant {@code count} results, award XP. All-or-nothing with snapshot
     * rollback. Returns the number crafted (0 on failure).
     */
    private int craftScaled(Player player, CraftRecipe recipe, int count) {
        if (player == null || recipe == null || count <= 0) return 0;
        List<CraftRecipe.Ingredient> ings = effectiveIngredients(player, recipe);
        // Pre-verify all ingredients are available.
        for (CraftRecipe.Ingredient ing : ings) {
            if (ing == null) continue;
            if (ing.item() == null) return 0;
            int need = ing.amount() * count;
            if (need > 0 && countMatchingInventory(player, ing.item()) < need) return 0;
        }
        // Snapshot slots 0..35 for rollback.
        ItemStack[] snapshot = new ItemStack[36];
        ItemStack[] contents = player.getInventory().getContents();
        int len = Math.min(36, contents.length);
        for (int i = 0; i < len; i++) {
            snapshot[i] = contents[i] == null ? null : contents[i].clone();
        }
        for (CraftRecipe.Ingredient ing : ings) {
            if (ing == null || ing.item() == null) continue;
            int need = ing.amount() * count;
            if (need > 0 && !takeMatching(player, ing.item(), need)) {
                for (int i = 0; i < len; i++) player.getInventory().setItem(i, snapshot[i]);
                return 0;
            }
        }
        ItemStack template = recipe.resultItem();
        if (template != null) {
            for (int i = 0; i < count; i++) {
                ItemStack result = template.clone();
                var overflow = player.getInventory().addItem(result);
                for (ItemStack leftover : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), leftover);
                }
            }
        }
        int xp = recipe.xpReward() * count;
        if (xp > 0) fishApi.addCraftingXp(player, xp);
        return count;
    }

    /** Run unlock + multi-step + learning checks. Sends message + fail sound unless silent. */
    private boolean checkCraftPreconditions(Player player, CraftRecipe recipe, boolean silent) {
        if (isUnlockLocked(player, recipe)) {
            if (!silent) {
                player.sendMessage(messages.getMessage("unlock-locked-name", true));
                playFailSound(player, recipe);
            }
            return false;
        }
        if (isMultiStepLocked(player, recipe)) {
            if (!silent) {
                player.sendMessage(messages.getMessage("multi-step-locked", true));
                playFailSound(player, recipe);
            }
            return false;
        }
        if (isLockedByLearning(player, recipe)) {
            if (!silent) {
                player.sendMessage(messages.getMessage("recipe-not-learned", true));
                playFailSound(player, recipe);
            }
            return false;
        }
        return true;
    }

    /**
     * Roll the F4 success chance. On a failed roll consumes ingredients when
     * consume-on-fail is enabled and sends the failure feedback.
     * Returns true when the craft may proceed.
     */
    private boolean rollSuccessOrFail(Player player, CraftRecipe recipe, boolean silent) {
        if (outcomeManager == null || !FeatureFlags.isEnabled(plugin, "success-failure-rate")) return true;
        double chance = outcomeManager.successChance(recipe.id());
        // v1.3.0 — Artisan specialization reduces failure chance.
        if (specializationManager != null && specializationManager.isEnabled()) {
            chance = Math.min(1.0, chance + specializationManager.failureReduction(player.getUniqueId(), recipe));
        }
        if (chance >= 1.0) return true;
        if (outcomeManager.rollSuccessWithChance(chance)) return true;
        if (outcomeManager.consumeOnFail(recipe.id())) {
            outcomeManager.consumeIngredients(player, recipe, getMaterialScale(player, recipe));
        }
        if (!silent) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%chance%", String.valueOf(Math.round(chance * 100.0)));
            player.sendMessage(messages.getMessage("craft-fail-roll", true, ph));
            playFailSound(player, recipe);
        }
        return false;
    }

    /** Result of one F5 critical-success roll. */
    private record CritOutcome(boolean critical, int bonusXp, int extraItems) {
        static final CritOutcome NONE = new CritOutcome(false, 0, 0);
    }

    /**
     * Roll and apply F5 critical success after a successful craft: grants
     * extra result copies + bonus XP. Also records the critical in stats and
     * exposes the roll result for {@code CraftCompleteEvent}.
     */
    private CritOutcome applyCritIfAny(Player player, CraftRecipe recipe, int baseCrafts,
                                       int baseXp, boolean silent) {
        if (outcomeManager == null || !FeatureFlags.isEnabled(plugin, "critical-success"))
            return CritOutcome.NONE;
        // v1.3.0 — Rodsmith adds crit chance on rod recipes; v1.4.0 events add global crit bonus.
        double critBonus = (specializationManager != null && specializationManager.isEnabled())
                ? specializationManager.critBonus(player.getUniqueId(), recipe) : 0.0;
        if (craftingEventManager != null && craftingEventManager.isEnabled()) {
            critBonus += craftingEventManager.getActiveCritBonus();
        }
        if (baseCrafts <= 0 || !outcomeManager.rollCrit(recipe.id(), critBonus)) return CritOutcome.NONE;
        int extra = outcomeManager.critExtraResultCount(recipe.id(), baseCrafts);
        int bonusXp = outcomeManager.critBonusXp(recipe.id(), baseXp);
        if (extra > 0) outcomeManager.giveExtraResults(player, recipe, extra);
        if (bonusXp > 0) outcomeManager.awardBonusXp(player, bonusXp);
        if (statsManager != null && statsManager.isEnabled()) {
            statsManager.recordCritical(player.getUniqueId(), 1);
        }
        if (!silent) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(extra));
            ph.put("%xp%", String.valueOf(bonusXp));
            player.sendMessage(messages.getMessage("craft-critical-success", true, ph));
            playCritSound(player, recipe);
        }
        return new CritOutcome(true, bonusXp, extra);
    }

    /** Fire the cancellable CraftStartEvent. Returns false when a plugin cancelled it. */
    private boolean fireCraftStart(Player player, CraftRecipe recipe, int count,
                                   boolean bulk, boolean silent) {
        CraftStartEvent event = new CraftStartEvent(player, recipe, count, bulk);
        try {
            Bukkit.getPluginManager().callEvent(event);
        } catch (Throwable t) {
            plugin.getLogger().warning("CraftStartEvent listener failed: " + t.getMessage());
        }
        if (!event.isCancelled()) return true;
        if (!silent) player.sendMessage(messages.getMessage("craft-cancelled", true));
        fireCraftFail(player, recipe, "cancelled");
        return false;
    }

    private void fireCraftFail(Player player, CraftRecipe recipe, String reason) {
        try {
            Bukkit.getPluginManager().callEvent(new CraftFailEvent(player, recipe, reason));
        } catch (Throwable ignored) {
        }
    }

    private void fireCraftComplete(Player player, CraftRecipe recipe, int craftedCount,
                                   int xpAwarded, boolean critical) {
        try {
            Bukkit.getPluginManager().callEvent(
                    new CraftCompleteEvent(player, recipe, craftedCount, xpAwarded, critical));
        } catch (Throwable ignored) {
        }
    }

    /** v1.3.0 — Rodsmith bonus XP on rod recipes; returns bonus awarded. */
    private int applySpecializationXp(Player player, CraftRecipe recipe, int baseXp) {
        if (specializationManager == null || !specializationManager.isEnabled()) return 0;
        int bonus = specializationManager.xpBonus(player.getUniqueId(), recipe, baseXp);
        if (bonus > 0) {
            try {
                fishApi.addCraftingXp(player, bonus);
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed to award specialization XP to "
                        + player.getName() + ": " + t.getMessage());
            }
        }
        return bonus;
    }

    /** v1.4.0 — active crafting-event XP bonus (percentage of base XP). */
    private int applyEventXp(Player player, CraftRecipe recipe, int baseXp) {
        if (craftingEventManager == null || !craftingEventManager.isEnabled() || baseXp <= 0) return 0;
        double pct = craftingEventManager.getActiveXpBonusPercent();
        if (pct <= 0) return 0;
        int bonus = (int) Math.round(baseXp * (pct / 100.0));
        if (bonus > 0) {
            try {
                fishApi.addCraftingXp(player, bonus);
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed to award event XP to " + player.getName()
                        + ": " + t.getMessage());
            }
        }
        return bonus;
    }

    private void tryEventBlueprintDrop(Player player) {
        if (craftingEventManager != null && craftingEventManager.isEnabled()) {
            craftingEventManager.tryBlueprintDrop(player);
        }
    }

    /** v1.3.0 — Baitmaster extra yield + material-save refund on bait recipes. */
    private void applyBaitmasterSuccess(Player player, CraftRecipe recipe, int craftedCount) {
        if (specializationManager == null || !specializationManager.isEnabled()) return;
        java.util.UUID uuid = player.getUniqueId();
        if (specializationManager.rollBaitExtraYield(uuid, recipe)) {
            int extra = specializationManager.baitExtraYieldAmount() * Math.max(1, craftedCount);
            giveResultCopies(player, recipe, extra);
            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(extra));
            player.sendMessage(messages.getMessage("baitmaster-extra-yield", true, ph));
        }
        if (specializationManager.rollBaitMaterialSave(uuid, recipe)) {
            refundOneEachIngredient(player, recipe);
            player.sendMessage(messages.getMessage("baitmaster-material-saved", true));
        }
    }

    private void giveResultCopies(Player player, CraftRecipe recipe, int copies) {
        if (player == null || recipe == null || copies <= 0) return;
        ItemStack template = recipe.resultItem();
        if (template == null) return;
        for (int i = 0; i < copies; i++) {
            var overflow = player.getInventory().addItem(template.clone());
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    private void refundOneEachIngredient(Player player, CraftRecipe recipe) {
        List<CraftRecipe.Ingredient> ingredients = recipe.ingredients();
        if (ingredients == null) return;
        for (CraftRecipe.Ingredient ing : ingredients) {
            if (ing == null || ing.item() == null) continue;
            ItemStack refund = ing.item().clone();
            refund.setAmount(1);
            var overflow = player.getInventory().addItem(refund);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    private void playCritSound(Player player, CraftRecipe recipe) {
        if (!NotificationHelper.shouldPlayCraftSuccessSound(plugin)) return;
        String name = attributesManager != null ? attributesManager.getCritSound(recipe.id()) : null;
        if (name == null) name = plugin.getConfig().getString("sounds.crit", "UI_TOAST_CHALLENGE_COMPLETE");
        Sound sound = parseSound(name, Sound.UI_TOAST_CHALLENGE_COMPLETE);
        if (sound != null) {
            try { player.playSound(player, sound, 0.8f, 1.0f); } catch (Exception ignored) {}
        }
    }

    private void playFailSound(Player player, CraftRecipe recipe) {
        if (!NotificationHelper.shouldPlayCraftFailSound(plugin)) return;
        String name = attributesManager != null && recipe != null
                ? attributesManager.getFailSound(recipe.id()) : null;
        if (name == null) name = plugin.getConfig().getString("sounds.craft-fail", "ENTITY_VILLAGER_NO");
        Sound sound = parseSound(name, Sound.ENTITY_VILLAGER_NO);
        if (sound != null) {
            try { player.playSound(player, sound, 0.5f, 1.0f); } catch (Exception ignored) {}
        }
    }

    /** Format one unlock-condition string into a localized lore line. */
    private Component formatUnlockCondition(String condition) {
        if (condition == null || condition.isBlank()) return Component.empty();
        String[] parts = condition.split(":");
        String type = parts[0].toLowerCase(Locale.ROOT);
        try {
            switch (type) {
                case "craft": {
                    if (parts.length < 3) return Component.text(condition);
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%recipe%", parts[1]);
                    ph.put("%count%", parts[2]);
                    return messages.getMessageRaw("unlock-condition-craft", ph);
                }
                case "discover": {
                    if (parts.length < 2) return Component.text(condition);
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%count%", parts[1]);
                    return messages.getMessageRaw("unlock-condition-discover", ph);
                }
                case "level": {
                    if (parts.length < 2) return Component.text(condition);
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%level%", parts[1]);
                    return messages.getMessageRaw("unlock-condition-level", ph);
                }
                case "fish": {
                    if (parts.length < 2) return Component.text(condition);
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%count%", parts[1]);
                    return messages.getMessageRaw("unlock-condition-fish", ph);
                }
                default:
                    return Component.text(condition);
            }
        } catch (Exception e) {
            return Component.text(condition);
        }
    }

    /** Format a multiplier nicely (e.g. 2.0 -> "2", 1.5 -> "1.5"). */
    private String formatMultiplier(double v) {
        if (Math.abs(v - Math.rint(v)) < 0.0001) return String.valueOf((long) Math.rint(v));
        return String.format(Locale.US, "%.2f", v);
    }

    // =====================================================================
    //  RECIPE DETAIL
    // =====================================================================

    public void openRecipeDetail(Player player, String recipeId) {
        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }

        // ─── v1.1.0 — 54-slot recipe detail GUI ───
        //   Row 1 (0-8):    GRAY outer border
        //   Rows 2-5:       BLACK padding + result/ingredients/craft buttons
        //                   slot 11 = ingredients | slot 13 = result preview
        //                   slot 14 = CRAFT       | slot 15 = CRAFT & CLOSE
        //                   slot 22 = MAX CRAFT (only if maxCraftable > 1)
        //   Row 6 (45-53):  standardized action bar — slot 46 prev-disabled,
        //                   slot 49 BACK BARRIER, slot 51 FAVORITE toggle,
        //                   slot 52 next-disabled.
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.DETAIL,
                        recipe.category(), 0, recipe.id()),
                54,
                messages.getMessage("detail-title"));

        // v1.1.0 — Standardized chrome (gray border + black padding)
        fillChrome54(inv);

        // Result preview at slot 13
        // v1.1.2 — NPE guard: recipe.resultItem() may return null if the
        // PhoenixFish recipe definition is corrupted or being reloaded.
        ItemStack resultRaw = recipe.resultItem();
        ItemStack preview;
        if (resultRaw == null) {
            plugin.getLogger().warning("Recipe '" + recipe.id()
                    + "' has null resultItem() in openRecipeDetail — using BARRIER.");
            preview = new ItemStack(Material.BARRIER);
        } else {
            preview = resultRaw.clone();
        }
        ItemMeta previewMeta = preview.getItemMeta();
        if (previewMeta != null) {
            List<Component> lore = new ArrayList<>(previewMeta.lore() != null ? previewMeta.lore() : List.of());
            lore.add(Component.empty());
            lore.add(messages.getMessage("detail-result-lore"));
            previewMeta.lore(lore);
            preview.setItemMeta(previewMeta);
        }
        inv.setItem(slotResultPreview, preview);

        // Ingredients list — slot from gui.recipe-detail.slots.ingredients-list
        inv.setItem(slotIngredientsList, buildIngredientsItem(player, recipe));

        if (multiStepManager != null && FeatureFlags.isEnabled(plugin, "multi-step")
                && multiStepManager.hasSteps(recipe.id())) {
            multiStepManager.ensureTracking(player.getUniqueId(), recipe.id());
        }

        // Three craft buttons (Faz 0.2.0)
        boolean lockedByLearning = isLockedByLearning(player, recipe);
        boolean lockedByUnlock = isUnlockLocked(player, recipe);
        boolean lockedBySteps = isMultiStepLocked(player, recipe);
        int maxCraftable = maxCraftableEffective(player, recipe);
        boolean canCraft = !lockedByLearning && !lockedByUnlock && !lockedBySteps
                && maxCraftable > 0;

        String craftReadyMat = plugin.getConfig().getString("gui.buttons.craft-ready", "LIME_CONCRETE");
        String craftCloseMat = plugin.getConfig().getString("gui.buttons.craft-ready-close", "GREEN_CONCRETE");
        String craftMaxMat = plugin.getConfig().getString("gui.buttons.craft-max", "YELLOW_CONCRETE");
        String disabledMat = plugin.getConfig().getString("gui.buttons.craft-disabled", "RED_CONCRETE");

        if (canCraft) {
            inv.setItem(slotCraftSingle, buildCraftButton(craftReadyMat, "detail-craft-name",
                    buildCraftLore("detail-craft-lore-1", "detail-craft-lore-2",
                            "detail-craft-shift-hint", maxCraftable),
                    "craft", recipe.id()));

            inv.setItem(slotCraftClose, buildCraftButton(craftCloseMat, "detail-craft-close-name",
                    buildCraftLore("detail-craft-close-lore-1", null,
                            "detail-craft-close-shift-hint", maxCraftable),
                    "craft_and_close", recipe.id()));

            if (maxCraftable > 1) {
                Map<String, String> maxPh = new HashMap<>();
                maxPh.put("%count%", String.valueOf(maxCraftable));
                List<Component> maxLore = new ArrayList<>();
                maxLore.add(messages.getMessage("detail-craft-max-lore-1", maxPh));
                maxLore.add(messages.getMessage("detail-craft-max-lore-2"));
                ItemStack maxBtn = buildCraftButton(craftMaxMat, "detail-craft-max-name",
                        maxLore, "craft_max", recipe.id());
                ItemMeta maxBtnMeta = maxBtn.getItemMeta();
                if (maxBtnMeta != null) {
                    maxBtnMeta.displayName(messages.getMessage("detail-craft-max-name", maxPh));
                    maxBtn.setItemMeta(maxBtnMeta);
                }
                inv.setItem(slotCraftMax, maxBtn);
            }
        } else {
            int playerLevel = fishApi.getCraftingLevel(player.getUniqueId());
            boolean levelOk = playerLevel >= recipe.craftingLevelRequirement();
            String reasonKey;
            if (lockedByUnlock) {
                reasonKey = "unlock-locked-name";
            } else if (lockedBySteps) {
                reasonKey = "multi-step-locked";
            } else if (lockedByLearning) {
                reasonKey = "recipe-not-learned";
            } else if (!levelOk) {
                reasonKey = "detail-craft-disabled-reason-level";
            } else {
                reasonKey = "detail-craft-disabled-reason-materials";
            }

            List<Component> disabledLore = new ArrayList<>();
            disabledLore.add(messages.getMessage(reasonKey));
            disabledLore.add(messages.getMessage("detail-craft-disabled-lore-2"));

            inv.setItem(slotCraftSingle, buildCraftButton(disabledMat, "detail-craft-disabled-name",
                    disabledLore, "craft_disabled", recipe.id()));
            inv.setItem(slotCraftClose, buildCraftButton(disabledMat, "detail-craft-disabled-name",
                    disabledLore, "craft_disabled", recipe.id()));
        }

        // ─── Advanced feature buttons ───
        if (queueManager != null && FeatureFlags.isEnabled(plugin, "crafting-queue")) {
            inv.setItem(slotQueueAdd, createButton(Material.HOPPER,
                    "detail-queue-add-btn-name", List.of("detail-queue-add-btn-lore"),
                    "queue_add", recipe.id()));
        }
        if (batchPreviewManager != null && FeatureFlags.isEnabled(plugin, "batch-preview")
                && canCraft) {
            inv.setItem(slotBatchPreview, createButton(Material.CHEST,
                    "detail-batch-preview-btn-name", List.of("detail-batch-preview-btn-lore"),
                    "batch_preview", recipe.id()));
        }

        // ─── Standardized action bar (Row 6) ───
        //   Slot 49: BACK BARRIER (centre) — overrides the default CLOSE
        //            so clicking it returns to the category menu instead
        //            of just closing. We pass favoriteRecipeId = recipe.id()
        //            so slot 51 shows the ★ FAVORITE TOGGLE button (not the
        //            "open favorites list" button used on list menus).
        renderActionBar54(inv, player, MENU_CATEGORY, recipe.category(),
                0, 1, false, recipe.id());

        // Override the centre Close button with a BACK button (recipe detail
        // returns to its parent category menu, not the main menu).
        String backMat = plugin.getConfig().getString("gui.buttons.back", "BARRIER");
        inv.setItem(slotBackClose, createButton(parseMaterial(backMat, Material.BARRIER),
                "detail-back-name", List.of("detail-back-lore"),
                "back_to_category",
                recipe.category() != null ? recipe.category() : "none"));

        openGui(player, inv);
    }

    /**
     * Build the Favorite toggle button for the recipe detail GUI.
     *
     * <p>Two visual states:</p>
     * <ul>
     *   <li><b>Not favorited</b> — plain {@code NETHER_STAR}, name
     *       "☆ Favorite Recipe", lore "Click to favorite this recipe."</li>
     *   <li><b>Favorited</b> — enchanted {@code NETHER_STAR} (glowing),
     *       name "★ Favorited!", lore "Status: Favorited" +
     *       "Click to remove from favorites."</li>
     * </ul>
     *
     * <p>PDC: action = {@code "toggle_favorite"}, value = recipeId.</p>
     *
     * @param player   the player viewing the detail GUI
     * @param recipeId the recipe id whose favorite state to reflect
     * @return the button itemstack
     */
    private ItemStack buildFavoriteButton(Player player, String recipeId) {
        boolean isFavorite = favoritesManager != null
                && favoritesManager.isEnabled()
                && favoritesManager.isFavorite(player.getUniqueId(), recipeId);

        String matName = plugin.getConfig().getString(
                isFavorite ? "gui.buttons.favorite-on" : "gui.buttons.favorite-off",
                "NETHER_STAR");
        Material mat = parseMaterial(matName, Material.NETHER_STAR);
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        String nameKey = isFavorite ? "favorite-name-on" : "favorite-name-off";
        meta.displayName(messages.getMessage(nameKey));

        List<Component> lore = new ArrayList<>();
        if (isFavorite) {
            lore.add(messages.getMessage("favorite-lore-on-1"));
            lore.add(messages.getMessage("favorite-lore-on-2"));
            // Glowing enchant glint — hide the enchant text so only the glint shows
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        } else {
            lore.add(messages.getMessage("favorite-lore-off-1"));
            lore.add(messages.getMessage("favorite-lore-off-2"));
        }
        meta.lore(lore);

        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "toggle_favorite");
        meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, recipeId);
        GuiIconPack.apply(plugin, item, meta, isFavorite ? "favorite_on" : "favorite_off");
        item.setItemMeta(meta);
        return item;
    }

    /**
     * Handle a click on the Favorite toggle button. Toggles the recipe's
     * favorite state in the player's profile, plays a sound, refreshes the
     * button in-place (no GUI close/reopen), and sends a chat confirmation.
     *
     * @param player   the clicking player
     * @param recipeId the recipe id (from the button's PDC value)
     */
    public void handleFavoriteToggle(Player player, String recipeId) {
        if (favoritesManager == null || !favoritesManager.isEnabled()) {
            player.sendMessage(messages.getMessage("favorite-disabled", true));
            return;
        }

        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }

        boolean nowFavorite = favoritesManager.toggleFavorite(player.getUniqueId(), recipeId);

        // Play a feedback sound
        try {
            Sound sound = nowFavorite
                    ? parseSound(plugin.getConfig().getString("sounds.favorite-add", "UI_TOAST_CHALLENGE_COMPLETE"),
                            Sound.UI_TOAST_CHALLENGE_COMPLETE)
                    : parseSound(plugin.getConfig().getString("sounds.favorite-remove", "ENTITY_ITEM_PICKUP"),
                            Sound.ENTITY_ITEM_PICKUP);
            player.playSound(player, sound, 0.6f, 1.2f);
        } catch (Exception ignored) {
        }

        // Send a chat confirmation.
        // IMPORTANT: use getMessageRaw (NOT getMessage) so the recipe's
        // display-name MiniMessage tags (e.g. <bold><#00CED1>Ocean's Wrath)
        // survive placeholder substitution and are deserialized by MiniMessage
        // instead of being escaped and shown as raw text in chat.
        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", describeItem(recipe.resultItem()));
        String msgKey = nowFavorite ? "favorite-added" : "favorite-removed";
        player.sendMessage(messages.getMessageRaw(msgKey, true, ph));

        // ─── Refresh ONLY slot 51 in-place — no GUI close/reopen ───
        // This keeps the player's cursor and view position stable.
        if (isPlayerViewingCraftingGUI(player)) {
            Inventory topInv = player.getOpenInventory().getTopInventory();
            if (topInv.getHolder() instanceof CraftingGUIHolder holder
                    && holder.getScreenType() == CraftingGUIHolder.ScreenType.DETAIL
                    && recipeId.equals(holder.getRecipeId())) {
                topInv.setItem(slotFavorite, buildFavoriteButton(player, recipeId));
            }
        }
    }

    private ItemStack buildIngredientsItem(Player player, CraftRecipe recipe) {
        ItemStack ingredientsItem = new ItemStack(Material.BOOK);
        ItemMeta ingMeta = ingredientsItem.getItemMeta();
        if (ingMeta == null) return ingredientsItem;

        ingMeta.displayName(messages.getMessage("detail-ingredients-name"));
        List<Component> ingLore = new ArrayList<>();
        // v1.1.2 — NPE hardening: null ingredients list / null ingredient entry / null item
        double scale = getMaterialScale(player, recipe);
        // v1.3.0 — missing-materials helper (highlights missing ingredients +
        // estimated PhoenixFish balance cost).
        boolean missingHelper = FeatureFlags.isEnabled(plugin, "missing-materials-helper")
                && plugin.getConfig().getBoolean("missing-materials.enabled", true);
        int totalMissingItems = 0;
        double totalMissingCost = 0.0;
        List<CraftRecipe.Ingredient> ingredients = effectiveIngredients(player, recipe);
        if (ingredients == null) ingredients = List.of();
        for (CraftRecipe.Ingredient ing : ingredients) {
            if (ing == null) continue;
            ItemStack ingItem = ing.item();
            int owned = ingItem == null ? 0 : countMatchingInventory(player, ingItem);
            boolean ok = owned >= ing.amount();
            Map<String, String> ph = new HashMap<>();
            ph.put("%color%", ok ? "<green>" : "<red>");
            ph.put("%name%", describeItem(ingItem));
            ph.put("%needed%", String.valueOf(ing.amount()));
            ph.put("%owned%", String.valueOf(owned));
            ingLore.add(messages.getMessageRaw("detail-ingredient-line", ph));
            if (missingHelper && !ok && ing.amount() > 0) {
                int missing = ing.amount() - owned;
                double itemCost = missing * getMaterialPrice(ingItem != null ? ingItem.getType() : Material.STONE);
                totalMissingItems += missing;
                totalMissingCost += itemCost;
                Map<String, String> mph = new HashMap<>();
                mph.put("%missing%", String.valueOf(missing));
                mph.put("%cost%", String.format(Locale.US, "%.2f", itemCost));
                ingLore.add(messages.getMessage("detail-missing-line", mph));
            }
        }
        if (missingHelper && totalMissingItems > 0) {
            Map<String, String> mph = new HashMap<>();
            mph.put("%items%", String.valueOf(totalMissingItems));
            mph.put("%cost%", String.format(Locale.US, "%.2f", totalMissingCost));
            ingLore.add(messages.getMessage("detail-missing-total-line", mph));
        }
        int playerLevel = fishApi.getCraftingLevel(player.getUniqueId());
        if (scale != 1.0) {
            Map<String, String> scalePh = new HashMap<>();
            scalePh.put("%scale%", formatMultiplier(scale));
            scalePh.put("%level%", String.valueOf(playerLevel));
            ingLore.add(messages.getMessage("material-scaled-line", scalePh));
        }
        ingLore.add(Component.empty());

        boolean levelOk = playerLevel >= recipe.craftingLevelRequirement();
        Map<String, String> levelPh = new HashMap<>();
        levelPh.put("%color%", levelOk ? "<green>" : "<red>");
        levelPh.put("%required%", String.valueOf(recipe.craftingLevelRequirement()));
        levelPh.put("%current%", String.valueOf(playerLevel));
        ingLore.add(messages.getMessageRaw("detail-level-line", levelPh));

        Map<String, String> xpPh = new HashMap<>();
        xpPh.put("%xp%", String.valueOf(recipe.xpReward()));
        ingLore.add(messages.getMessage("detail-xp-line", xpPh));

        // Faz 0.0.3: last craft time + max craftable
        Long lastTs = lastCraftTimestamps.get(player.getUniqueId());
        if (lastTs != null) {
            Map<String, String> timePh = new HashMap<>();
            timePh.put("%time%", formatTimeAgo(lastTs));
            ingLore.add(messages.getMessage("detail-last-craft", timePh));
        }

        int maxCraftable = maxCraftableEffective(player, recipe);
        Map<String, String> maxPh = new HashMap<>();
        maxPh.put("%count%", String.valueOf(Math.max(0, maxCraftable)));
        ingLore.add(messages.getMessage("detail-max-craftable", maxPh));

        // ─── Advanced attribute info (F4/F5/F6/F8) ───
        if (outcomeManager != null && FeatureFlags.isEnabled(plugin, "success-failure-rate")) {
            double chance = outcomeManager.successChance(recipe.id());
            if (chance < 1.0) {
                Map<String, String> ph = new HashMap<>();
                ph.put("%chance%", String.valueOf(Math.round(chance * 100.0)));
                ingLore.add(messages.getMessage("detail-success-rate-name"));
                ingLore.add(messages.getMessage("detail-success-rate-lore", ph));
            }
        }
        if (outcomeManager != null && FeatureFlags.isEnabled(plugin, "critical-success")) {
            double critChance = outcomeManager.critChance(recipe.id());
            if (critChance > 0.0) {
                Map<String, String> ph = new HashMap<>();
                ph.put("%chance%", String.valueOf(Math.round(critChance * 100.0)));
                ph.put("%outmult%", formatMultiplier(attributesManager != null
                        ? attributesManager.getCritOutputMultiplier(recipe.id()) : 2.0));
                ph.put("%xpmult%", formatMultiplier(attributesManager != null
                        ? attributesManager.getCritXpMultiplier(recipe.id()) : 2.0));
                ingLore.add(messages.getMessage("detail-crit-chance-name"));
                ingLore.add(messages.getMessage("detail-crit-chance-lore", ph));
            }
        }
        if (multiStepManager != null && FeatureFlags.isEnabled(plugin, "multi-step")
                && multiStepManager.hasSteps(recipe.id())) {
            int total = multiStepManager.getTotalSteps(recipe.id());
            int current = Math.min(multiStepManager.getCurrentStep(player.getUniqueId(), recipe.id()), total);
            Map<String, String> ph = new HashMap<>();
            ph.put("%current%", String.valueOf(current));
            ph.put("%total%", String.valueOf(total));
            ingLore.add(messages.getMessage("detail-multi-step-name"));
            ingLore.add(messages.getMessage("detail-multi-step-lore", ph));
            if (current < total) {
                ingLore.add(messages.getMessage("detail-multi-step-locked"));
            }
        }
        if (attributesManager != null && FeatureFlags.isEnabled(plugin, "conditional-unlock")
                && attributesManager.hasUnlockConditions(recipe.id())) {
            boolean unlocked = !isUnlockLocked(player, recipe);
            ingLore.add(messages.getMessage("detail-unlock-conds-name"));
            ingLore.add(messages.getMessage(unlocked
                    ? "detail-unlock-conds-unlocked"
                    : "detail-unlock-conds-locked"));
            for (String cond : attributesManager.getUnlockConditions(recipe.id())) {
                ingLore.add(formatUnlockCondition(cond));
            }
        }

        // Üretim ücreti satırı — sadece ekonomi açıksa göster (Faz 1.0.1)
        // Tek üretim ücreti ve (maxCraftable > 1 ise) toplu üretim ücretini göster.
        // Bakiye yetmiyorsa kırmızı, yeterliyse yeşil olsun.
        if (economyManager != null && economyManager.isEnabled()) {
            double singleFee = economyManager.getFee(recipe, player.getUniqueId());
            double balance = economyManager.getBalance(player.getUniqueId());
            boolean canAffordSingle = balance >= singleFee;
            Map<String, String> feePh = new HashMap<>();
            feePh.put("%color%", canAffordSingle ? "<green>" : "<red>");
            feePh.put("%fee%", String.format(java.util.Locale.US, "%.2f", singleFee));
            // getMessageRaw — %color% carries a real MiniMessage tag (<green>/<red>)
            // that MUST be deserialized, not escaped. This is the fix for the
            // raw "<red>Craft Fee: $100.00" rendering bug.
            ingLore.add(messages.getMessageRaw("detail-craft-fee-line", feePh));

            if (maxCraftable > 1) {
                double bulkFee = economyManager.calculateBulkFee(recipe, maxCraftable, player.getUniqueId());
                boolean canAffordBulk = balance >= bulkFee;
                Map<String, String> bulkPh = new HashMap<>();
                bulkPh.put("%color%", canAffordBulk ? "<green>" : "<red>");
                bulkPh.put("%fee%", String.format(java.util.Locale.US, "%.2f", bulkFee));
                bulkPh.put("%count%", String.valueOf(maxCraftable));
                // getMessageRaw — same reason as the single fee line above.
                ingLore.add(messages.getMessageRaw("detail-craft-fee-bulk-line", bulkPh));
            }
        }

        ingMeta.lore(ingLore);
        GuiIconPack.apply(plugin, ingredientsItem, ingMeta, "ingredients");
        ingredientsItem.setItemMeta(ingMeta);
        return ingredientsItem;
    }

    private List<Component> buildCraftLore(String line1Key, String line2Key,
                                            String shiftHintKey, int maxCraftable) {
        List<Component> lore = new ArrayList<>();
        lore.add(messages.getMessage(line1Key));
        if (line2Key != null) {
            lore.add(messages.getMessage(line2Key));
        }
        if (maxCraftable > 1 && shiftHintKey != null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(maxCraftable));
            lore.add(Component.empty());
            lore.add(messages.getMessage(shiftHintKey, ph));
        }
        return lore;
    }

    private ItemStack buildCraftButton(String matName, String nameKey,
                                        List<Component> lore, String action, String value) {
        Material mat = parseMaterial(matName, Material.LIME_CONCRETE);
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        meta.displayName(messages.getMessage(nameKey));
        if (!lore.isEmpty()) {
            meta.lore(lore);
        }
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, value);
        GuiIconPack.applyByAction(plugin, item, meta, action, value, nameKey);
        item.setItemMeta(meta);
        return item;
    }

    // =====================================================================
    //  CRAFT ACTION
    // =====================================================================

    /**
     * Handle a click on a craft button.
     *
     * @param player       the clicking player
     * @param recipeId     the recipe id from the button's PDC value
     * @param shiftClick   true if the player shift-clicked → bulk craft
     * @param closeAfter   true if the GUI should close after a successful craft
     * @param forceMax     true if this is the MAX CRAFT button (always bulk)
     */
    public void handleCraftClick(Player player, String recipeId, boolean shiftClick,
                                  boolean closeAfter, boolean forceMax) {
        UUID uuid = player.getUniqueId();
        if (!tryUseCooldown(uuid)) return;

        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }

        // Decide: single or bulk?
        boolean doBulk = shiftClick || forceMax;
        if (doBulk) {
            if (batchPreviewManager != null && FeatureFlags.isEnabled(plugin, "batch-preview")) {
                if (!checkCraftPreconditions(player, recipe, false)) return;
                int max = maxCraftableEffective(player, recipe);
                batchPreviewManager.openPreview(player, recipe.id(),
                        Math.min(Math.max(max, 1), getBulkCraftCap()));
                return;
            }
            handleBulkCraft(player, recipe, closeAfter);
        } else {
            handleSingleCraft(player, recipe, closeAfter);
        }
    }

    /** Applies the per-player craft cooldown; returns false if still cooling down. */
    private boolean tryUseCooldown(UUID uuid) {
        long now = System.currentTimeMillis();
        Long last = craftCooldowns.get(uuid);
        long cooldown = getCraftCooldownMs();
        if (last != null && (now - last) < cooldown) return false;
        craftCooldowns.put(uuid, now);
        return true;
    }

    /** Open the F9 batch preview for a recipe detail button click. */
    public void openBatchPreview(Player player, String recipeId) {
        if (batchPreviewManager == null || !FeatureFlags.isEnabled(plugin, "batch-preview")) return;
        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }
        if (!checkCraftPreconditions(player, recipe, false)) return;
        int max = maxCraftableEffective(player, recipe);
        batchPreviewManager.openPreview(player, recipe.id(),
                Math.min(Math.max(max, 1), getBulkCraftCap()));
    }

    /** Confirm click on the F9 batch preview screen. */
    public void handleBatchConfirm(Player player, String recipeId, int count) {
        if (batchPreviewManager == null || !FeatureFlags.isEnabled(plugin, "batch-preview")) return;
        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }
        if (!tryUseCooldown(player.getUniqueId())) return;
        executeBulkCraft(player, recipe, false, Math.max(1, count));
    }

    /** Called by CraftingQueueManager on the main thread for one queued craft. */
    public String executeQueuedCraft(Player player, CraftRecipe recipe) {
        if (recipe == null) return "unknown_recipe";
        return executeSingleCraft(player, recipe, false, true);
    }

    private void handleSingleCraft(Player player, CraftRecipe recipe, boolean closeAfter) {
        executeSingleCraft(player, recipe, closeAfter, false);
    }

    /**
     * Core single-craft pipeline. Returns null on success, or a short
     * machine-readable reason on failure (used by the crafting queue).
     */
    private String executeSingleCraft(Player player, CraftRecipe recipe, boolean closeAfter, boolean silent) {
        if (!fireCraftStart(player, recipe, 1, false, silent)) return "cancelled";
        if (!checkCraftPreconditions(player, recipe, silent)) {
            fireCraftFail(player, recipe, "not-allowed");
            return "not-allowed";
        }

        int maxCraftable = maxCraftableEffective(player, recipe);
        if (maxCraftable <= 0) {
            String failReason;
            int playerLevel = fishApi.getCraftingLevel(player.getUniqueId());
            if (playerLevel < recipe.craftingLevelRequirement()) {
                failReason = "low-level";
                if (!silent) sendFailMessage(player, "craft-fail-level", recipe, "level");
            } else {
                failReason = "missing-materials";
                if (!silent) {
                    player.sendMessage(messages.getMessage("craft-fail-materials", true));
                    playFailSound(player, recipe);
                }
            }
            fireCraftFail(player, recipe, failReason);
            return "missing-materials";
        }

        if (!rollSuccessOrFail(player, recipe, silent)) {
            fireCraftFail(player, recipe, "roll-failed");
            return "roll-failed";
        }

        UUID uuid = player.getUniqueId();
        double chargedFee = 0.0;
        if (economyManager != null && economyManager.isEnabled()) {
            double fee = economyManager.getFee(recipe, uuid);
            if (fee > 0) {
                if (!economyManager.canAfford(uuid, recipe)) {
                    if (!silent) {
                        Map<String, String> feePh = new HashMap<>();
                        feePh.put("%needed%", String.format(Locale.US, "%.2f", fee));
                        feePh.put("%balance%", String.format(Locale.US, "%.2f", economyManager.getBalance(uuid)));
                        player.sendMessage(messages.getMessage("economy-insufficient-funds", true, feePh));
                        playFailSound(player, recipe);
                    }
                    fireCraftFail(player, recipe, "insufficient-funds");
                    return "insufficient-funds";
                }
                if (!economyManager.chargeFee(uuid, recipe)) {
                    if (!silent) {
                        Map<String, String> feePh = new HashMap<>();
                        feePh.put("%needed%", String.format(Locale.US, "%.2f", fee));
                        feePh.put("%balance%", String.format(Locale.US, "%.2f", economyManager.getBalance(uuid)));
                        player.sendMessage(messages.getMessage("economy-insufficient-funds", true, feePh));
                        playFailSound(player, recipe);
                    }
                    fireCraftFail(player, recipe, "insufficient-funds");
                    return "insufficient-funds";
                }
                chargedFee = fee;
            }
        }

        CraftResult result;
        if (usesScaledIngredients(player, recipe)) {
            int crafted = craftScaled(player, recipe, 1);
            result = crafted > 0 ? CraftResult.SUCCESS : CraftResult.MISSING_MATERIALS;
        } else {
            try {
                result = fishApi.craft(player, recipe);
            } catch (Throwable t) {
                plugin.getLogger().severe("PhoenixFish craft failed for " + player.getName()
                        + " recipe=" + recipe.id() + ": " + t.getMessage());
                result = CraftResult.INTERNAL_ERROR;
            }
        }
        if (result != CraftResult.SUCCESS) {
            if (chargedFee > 0) economyManager.refund(uuid, chargedFee);
            if (!silent) {
                switch (result) {
                    case LOW_LEVEL -> sendFailMessage(player, "craft-fail-level", recipe, "level");
                    case MISSING_MATERIALS -> {
                        player.sendMessage(messages.getMessage("craft-fail-materials", true));
                        playFailSound(player, recipe);
                    }
                    case NO_DATA -> {
                        player.sendMessage(messages.getMessage("craft-no-data", true));
                        playFailSound(player, recipe);
                    }
                    case UNKNOWN_RECIPE -> {
                        player.sendMessage(messages.getMessage("craft-recipe-unknown", true));
                        playFailSound(player, recipe);
                    }
                    default -> {
                        player.sendMessage(messages.getMessage("craft-internal-error", true));
                        playFailSound(player, recipe);
                    }
                }
            }
            String failReason = result.name().toLowerCase(Locale.ROOT);
            fireCraftFail(player, recipe, failReason);
            return failReason;
        }

        int baseXp = recipe.xpReward();
        int specXp = applySpecializationXp(player, recipe, baseXp);
        int eventXp = applyEventXp(player, recipe, baseXp);
        CritOutcome crit = applyCritIfAny(player, recipe, 1, baseXp, silent);
        int critBonusXp = crit.bonusXp();
        applyBaitmasterSuccess(player, recipe, 1);
        tryEventBlueprintDrop(player);

        if (!silent) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%item%", describeItem(recipe.resultItem()));
            ph.put("%xp%", String.valueOf(baseXp + specXp + eventXp));
            if (NotificationHelper.shouldSendCraftSuccessChat(plugin)) {
                player.sendMessage(messages.getMessageRaw("craft-success-single", true, ph));
            }
            playCraftSound(player, recipe);
            spawnSuccessParticles(player, 1);
        }
        lastCraftTimestamps.put(uuid, System.currentTimeMillis());
        int totalXp = baseXp + critBonusXp + specXp + eventXp;
        recordCraftAndCheckAchievements(player, recipe, 1, totalXp, crit.critical());
        fireCraftComplete(player, recipe, 1, totalXp, crit.critical());

        if (!silent) {
            if (closeAfter) {
                Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
            } else {
                final String recipeIdFinal = recipe.id();
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (isPlayerViewingCraftingGUI(player)) {
                        openRecipeDetail(player, recipeIdFinal);
                    }
                });
            }
        }
        return null;
    }

    private void handleBulkCraft(Player player, CraftRecipe recipe, boolean closeAfter) {
        executeBulkCraft(player, recipe, closeAfter, 0);
    }

    private void executeBulkCraft(Player player, CraftRecipe recipe, boolean closeAfter, int requestedCount) {
        if (!checkCraftPreconditions(player, recipe, false)) {
            fireCraftFail(player, recipe, "not-allowed");
            return;
        }

        int maxCraftable = maxCraftableEffective(player, recipe);
        if (maxCraftable <= 0) {
            int playerLevel = fishApi.getCraftingLevel(player.getUniqueId());
            if (playerLevel < recipe.craftingLevelRequirement()) {
                sendFailMessage(player, "craft-fail-level", recipe, "level");
                fireCraftFail(player, recipe, "low-level");
            } else {
                player.sendMessage(messages.getMessage("craft-fail-materials", true));
                playFailSound(player, recipe);
                fireCraftFail(player, recipe, "missing-materials");
            }
            return;
        }

        int toCraft = requestedCount > 0 ? Math.min(requestedCount, maxCraftable) : maxCraftable;
        toCraft = Math.min(toCraft, getBulkCraftCap());
        if (toCraft <= 0) return;

        if (!fireCraftStart(player, recipe, toCraft, true, false)) return;

        if (!rollSuccessOrFail(player, recipe, false)) {
            fireCraftFail(player, recipe, "roll-failed");
            return;
        }

        UUID uuid = player.getUniqueId();
        double chargedFee = 0.0;
        if (economyManager != null && economyManager.isEnabled()) {
            double fee = economyManager.calculateBulkFee(recipe, toCraft, uuid);
            if (fee > 0) {
                if (!economyManager.canAffordBulk(uuid, recipe, toCraft)) {
                    Map<String, String> feePh = new HashMap<>();
                    feePh.put("%needed%", String.format(Locale.US, "%.2f", fee));
                    feePh.put("%balance%", String.format(Locale.US, "%.2f", economyManager.getBalance(uuid)));
                    player.sendMessage(messages.getMessage("economy-insufficient-funds", true, feePh));
                    playFailSound(player, recipe);
                    fireCraftFail(player, recipe, "insufficient-funds");
                    return;
                }
                if (!economyManager.chargeBulkFee(uuid, recipe, toCraft)) {
                    Map<String, String> feePh = new HashMap<>();
                    feePh.put("%needed%", String.format(Locale.US, "%.2f", fee));
                    feePh.put("%balance%", String.format(Locale.US, "%.2f", economyManager.getBalance(uuid)));
                    player.sendMessage(messages.getMessage("economy-insufficient-funds", true, feePh));
                    playFailSound(player, recipe);
                    fireCraftFail(player, recipe, "insufficient-funds");
                    return;
                }
                chargedFee = fee;
            }
        }

        CraftBulkResult bulkResult;
        if (usesScaledIngredients(player, recipe)) {
            int crafted = craftScaled(player, recipe, toCraft);
            if (crafted > 0) {
                bulkResult = new CraftBulkResult(CraftResult.SUCCESS, crafted, recipe.xpReward() * crafted, 0);
            } else {
                bulkResult = CraftBulkResult.failure(CraftResult.MISSING_MATERIALS);
            }
        } else {
            try {
                bulkResult = fishApi.craftBulk(player, recipe, toCraft);
            } catch (Throwable t) {
                plugin.getLogger().severe("PhoenixFish bulk craft failed for " + player.getName()
                        + " recipe=" + recipe.id() + ": " + t.getMessage());
                bulkResult = CraftBulkResult.failure(CraftResult.INTERNAL_ERROR);
            }
        }
        if (bulkResult.result() == CraftResult.SUCCESS && chargedFee > 0) {
            double actualFee = economyManager.calculateBulkFee(recipe, bulkResult.craftedCount(), uuid);
            double diff = chargedFee - actualFee;
            if (diff > 0.0001) economyManager.refund(uuid, diff);
        } else if (bulkResult.result() != CraftResult.SUCCESS && chargedFee > 0) {
            economyManager.refund(uuid, chargedFee);
        }

        switch (bulkResult.result()) {
            case SUCCESS -> {
                int specXp = applySpecializationXp(player, recipe, bulkResult.xpAwarded());
                int eventXp = applyEventXp(player, recipe, bulkResult.xpAwarded());
                CritOutcome crit = applyCritIfAny(player, recipe, bulkResult.craftedCount(),
                        bulkResult.xpAwarded(), false);
                int critBonusXp = crit.bonusXp();
                applyBaitmasterSuccess(player, recipe, bulkResult.craftedCount());
                tryEventBlueprintDrop(player);
                int totalXp = bulkResult.xpAwarded() + critBonusXp + specXp + eventXp;
                Map<String, String> ph = new HashMap<>();
                ph.put("%count%", String.valueOf(bulkResult.craftedCount()));
                ph.put("%item%", describeItem(recipe.resultItem()));
                ph.put("%xp%", String.valueOf(bulkResult.xpAwarded() + specXp + eventXp));
                if (NotificationHelper.shouldSendCraftSuccessChat(plugin)) {
                    player.sendMessage(messages.getMessageRaw("craft-success-bulk", true, ph));
                }

                playCraftSound(player, recipe);
                spawnSuccessParticles(player, bulkResult.craftedCount());
                lastCraftTimestamps.put(uuid, System.currentTimeMillis());

                recordCraftAndCheckAchievements(player, recipe,
                        bulkResult.craftedCount(), totalXp, crit.critical());
                fireCraftComplete(player, recipe, bulkResult.craftedCount(),
                        totalXp, crit.critical());

                if (closeAfter) {
                    Bukkit.getScheduler().runTask(plugin, () -> player.closeInventory());
                } else {
                    final String recipeIdFinal = recipe.id();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (isPlayerViewingCraftingGUI(player)) {
                            openRecipeDetail(player, recipeIdFinal);
                        }
                    });
                }
            }
            case LOW_LEVEL -> {
                sendFailMessage(player, "craft-fail-level", recipe, "level");
                fireCraftFail(player, recipe, "low-level");
            }
            case MISSING_MATERIALS -> {
                player.sendMessage(messages.getMessage("craft-fail-materials", true));
                playFailSound(player, recipe);
                fireCraftFail(player, recipe, "missing-materials");
            }
            case NO_DATA -> {
                player.sendMessage(messages.getMessage("craft-no-data", true));
                playFailSound(player, recipe);
                fireCraftFail(player, recipe, "no-data");
            }
            case UNKNOWN_RECIPE -> {
                player.sendMessage(messages.getMessage("craft-recipe-unknown", true));
                playFailSound(player, recipe);
                fireCraftFail(player, recipe, "unknown-recipe");
            }
            default -> {
                player.sendMessage(messages.getMessage("craft-bulk-internal-error", true));
                playFailSound(player, recipe);
                fireCraftFail(player, recipe, bulkResult.result() == null
                        ? "internal-error" : bulkResult.result().name().toLowerCase(Locale.ROOT));
            }
        }
    }

    private void sendFailMessage(Player player, String key, CraftRecipe recipe, String reason) {
        Map<String, String> ph = new HashMap<>();
        ph.put("%required%", String.valueOf(recipe.craftingLevelRequirement()));
        ph.put("%current%", String.valueOf(fishApi.getCraftingLevel(player.getUniqueId())));
        player.sendMessage(messages.getMessage(key, true, ph));
        playFailSound(player, recipe);
    }

    /**
     * Faz 0.3.0: Record this craft in the stats system, then check all
     * achievements for newly-unlocked ones. Both systems are no-ops if
     * disabled in config. Also feeds the decay tracker, multi-step progress
     * and the visual crafting animation.
     */
    private void recordCraftAndCheckAchievements(Player player, CraftRecipe recipe,
                                                   int craftedCount, int xpAwarded) {
        recordCraftAndCheckAchievements(player, recipe, craftedCount, xpAwarded, false);
    }

    private void recordCraftAndCheckAchievements(Player player, CraftRecipe recipe,
                                                   int craftedCount, int xpAwarded, boolean critical) {
        if (statsManager != null && statsManager.isEnabled()) {
            statsManager.recordCraft(player, recipe, craftedCount, xpAwarded);
        }
        // v1.3.0 — feed the Artisan Board (daily / weekly orders)
        if (artisanBoardManager != null && artisanBoardManager.isEnabled()) {
            artisanBoardManager.recordCraft(player, recipe, craftedCount, critical);
        }
        // v1.4.0 — seasons leaderboards + commission fulfilment
        if (seasonManager != null && seasonManager.isEnabled()) {
            seasonManager.recordCraft(player, recipe, craftedCount, xpAwarded, critical);
        }
        if (commissionManager != null && commissionManager.isEnabled()) {
            commissionManager.recordCraft(player, recipe, craftedCount);
        }
        // Faz 0.6.0: Discovery bonus XP check — award silently, notification
        // is handled by DiscoveryManager itself (title + chat)
        if (discoveryManager != null && discoveryManager.isEnabled()) {
            int bonusXp = discoveryManager.checkDiscovery(player, recipe, craftedCount);
            if (bonusXp > 0) {
                fishApi.addCraftingXp(player, bonusXp);
            }
        }
        if (achievementManager != null && achievementManager.isEnabled()) {
            achievementManager.checkAchievements(player, recipe, craftedCount);
        }
        // F12 — track last-craft time for recipe decay
        if (decayManager != null && decayManager.isEnabled()) {
            decayManager.recordCraft(player.getUniqueId(), recipe.id());
        }
        // F6 — advance multi-step chains
        if (multiStepManager != null && FeatureFlags.isEnabled(plugin, "multi-step")) {
            List<String> ids = new ArrayList<>();
            List<CraftRecipe> all = fishApi.getCraftingRecipes();
            if (all != null) {
                for (CraftRecipe r : all) {
                    if (r != null && r.id() != null) ids.add(r.id());
                }
            }
            if (multiStepManager.onCraftSuccess(player.getUniqueId(), recipe.id(), ids)) {
                Map<String, String> ph = new HashMap<>();
                ph.put("%step%", recipe.id());
                player.sendMessage(messages.getMessage("multi-step-step-complete", true, ph));
            }
        }
        // F14 — visual crafting animation
        if (animationManager != null && craftedCount > 0) {
            animationManager.playCraftAnimation(player, recipe.resultItem());
        }
    }

    // =====================================================================
    //  BLACK MARKET MENU — Faz 1.0.0
    // =====================================================================

    public void openBlackMarketMenu(Player player) {
        openBlackMarketMenu(player, 0);
    }

    public void openBlackMarketMenu(Player player, int page) {
        if (blackMarketManager == null || !blackMarketManager.isEnabled()) {
            player.sendMessage(messages.getMessage("blackmarket-refresh-disabled", true));
            return;
        }

        var stock = blackMarketManager.getStock();
        long untilRefresh = blackMarketManager.getTimeUntilRefresh();
        String timeStr = formatBlackMarketTime(untilRefresh);

        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%time%", timeStr);

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("blackmarket-title", titlePh));

        // v1.1.0 — standardized chrome + paginated stock
        fillChrome54(inv);

        // Pre-fetch player state once (avoid hitting PhoenixFish's cache repeatedly
        // inside the loop — balance is per-player, learned-state is per-recipe)
        UUID playerUuid = player.getUniqueId();
        double playerBalance = fishApi.getBalance(playerUuid);
        int purchaseLimit = blackMarketManager.getPurchaseLimit();
        int purchaseCount = blackMarketManager.getPurchaseCount(playerUuid);
        boolean alreadyBoughtThisCycle = purchaseLimit > 0 && purchaseCount >= purchaseLimit;

        // Build the full list of stock items (resolved to recipes), then slice.
        List<ItemStack> allStockItems = new ArrayList<>();
        for (Map.Entry<String, Double> entry : stock.entrySet()) {
            String recipeId = entry.getKey();
            double price = entry.getValue();

            com.phoenix.fish.api.CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
            if (recipe == null) continue;

            // v1.1.2 — NPE guard: skip recipes with null resultItem (corrupted
            // PhoenixFish data). Previously this would NPE on .clone() and
            // abort the entire black-market render, leaving an empty GUI.
            ItemStack resultRaw = recipe.resultItem();
            if (resultRaw == null) {
                plugin.getLogger().warning("Black market recipe '" + recipeId
                        + "' has null resultItem() — skipping.");
                continue;
            }
            ItemStack icon = resultRaw.clone();
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) continue;

            String recipeName = describeItem(resultRaw);
            Map<String, String> namePh = new HashMap<>();
            namePh.put("%recipe%", recipeName);
            meta.displayName(messages.getMessageRaw("blackmarket-item-name", namePh));

            boolean alreadyLearned = recipeManager != null
                    && recipeManager.isEnabled()
                    && recipeManager.hasLearned(playerUuid, recipeId);
            boolean canAfford = playerBalance >= price;

            Map<String, String> pricePh = new HashMap<>();
            pricePh.put("%price%", String.format(Locale.US, "%.2f", price));
            Map<String, String> balancePh = new HashMap<>();
            balancePh.put("%balance%", String.format(Locale.US, "%.2f", playerBalance));

            List<Component> lore = new ArrayList<>();
            lore.add(Component.empty());
            lore.add(messages.getMessage("blackmarket-item-lore-1", pricePh));
            lore.add(messages.getMessage("blackmarket-item-lore-balance", balancePh));
            if (canAfford) {
                lore.add(messages.getMessage("blackmarket-item-affordable"));
            } else {
                lore.add(messages.getMessage("blackmarket-item-not-affordable"));
            }
            lore.add(Component.empty());
            if (alreadyLearned) {
                lore.add(messages.getMessage("blackmarket-item-learned"));
            } else if (alreadyBoughtThisCycle) {
                Map<String, String> limitPh = new HashMap<>();
                limitPh.put("%count%", String.valueOf(purchaseCount));
                limitPh.put("%limit%", String.valueOf(purchaseLimit));
                lore.add(messages.getMessage("blackmarket-item-already-bought", limitPh));
            } else {
                lore.add(messages.getMessage("blackmarket-item-lore-2"));
            }
            lore.add(messages.getMessage("blackmarket-item-lore-3"));

            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "blackmarket_purchase");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING,
                    recipeId + ":" + String.format(Locale.US, "%.2f", price));
            icon.setItemMeta(meta);
            allStockItems.add(icon);
        }

        // Paginate
        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) allStockItems.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, allStockItems.size());
        populateContent(inv, allStockItems.subList(start, end));

        renderActionBar54(inv, player, MENU_BLACKMARKET, null, page, totalPages, false, null);

        openGui(player, inv);
    }

    /**
     * Handle a black market purchase click.
     */
    public void handleBlackMarketPurchase(Player player, String recipeId, double price) {
        if (blackMarketManager == null || !blackMarketManager.isEnabled()) return;
        if (recipeId == null) return;

        // Check if still in stock — use the authoritative current price from
        // the manager, never the price embedded in the item's PDC (it can be
        // stale after a stock refresh and is locale-formatted client-visible
        // data). The passed price is kept only for API compatibility.
        Double currentPriceObj = blackMarketManager.getPrice(recipeId);
        if (currentPriceObj == null || !blackMarketManager.isInStock(recipeId)) {
            player.sendMessage(messages.getMessage("blackmarket-purchase-sold-out", true));
            return;
        }
        double currentPrice = currentPriceObj;

        // Check if already bought this cycle
        if (!blackMarketManager.canPurchase(player.getUniqueId())) {
            player.sendMessage(messages.getMessage("blackmarket-purchase-already-bought", true));
            return;
        }

        // Check if already learned
        if (recipeManager != null && recipeManager.isEnabled()
                && recipeManager.hasLearned(player.getUniqueId(), recipeId)) {
            player.sendMessage(messages.getMessage("blackmarket-purchase-already-learned", true));
            return;
        }

        // The recipe book is the product — refuse before charging if we
        // cannot deliver it (recipe-sharing disabled / manager unavailable).
        if (recipeManager == null || !recipeManager.isEnabled()) {
            player.sendMessage(messages.getMessage("recipe-sharing-disabled", true));
            return;
        }
        ItemStack book = recipeManager.createRecipeBook(recipeId);
        if (book == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }

        // Check balance
        double balance = fishApi.getBalance(player.getUniqueId());
        if (balance < currentPrice) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%price%", String.format(Locale.US, "%.2f", currentPrice));
            ph.put("%balance%", String.format(Locale.US, "%.2f", balance));
            player.sendMessage(messages.getMessage("blackmarket-purchase-insufficient-funds", true, ph));
            return;
        }

        // Charge, deliver, then record the purchase.
        fishApi.withdrawPlayer(player.getUniqueId(), currentPrice);

        Map<Integer, ItemStack> overflow = player.getInventory().addItem(book);
        for (ItemStack leftover : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }

        blackMarketManager.recordPurchase(player.getUniqueId());

        try {
            Bukkit.getPluginManager().callEvent(
                    new BlackMarketPurchaseEvent(player, recipeId, currentPrice));
        } catch (Throwable ignored) {
        }

        // Notify
        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", recipeId);
        ph.put("%price%", String.format(Locale.US, "%.2f", currentPrice));
        player.sendMessage(messages.getMessage("blackmarket-purchase-success", true, ph));

        // Refresh the GUI
        openBlackMarketMenu(player);
    }

    private String formatBlackMarketTime(long ms) {
        if (ms <= 0) return messages.getPlainMessage("blackmarket-time-expired");
        long minutes = ms / 60_000L;
        long hours = minutes / 60;
        if (hours > 0) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(hours));
            ph.put("%minutes%", String.valueOf(minutes % 60));
            return messages.getPlainMessage("blackmarket-time-hours", ph);
        }
        Map<String, String> ph = new HashMap<>();
        ph.put("%count%", String.valueOf(minutes));
        return messages.getPlainMessage("blackmarket-time-minutes", ph);
    }

    // =====================================================================
    //  RECIPES MENU — Faz 0.5.0
    // =====================================================================

    public void openRecipesMenu(Player player) {
        openRecipesMenu(player, 0);
    }

    public void openRecipesMenu(Player player, int page) {
        if (recipeManager == null || !recipeManager.isEnabled()) {
            player.sendMessage(messages.getMessage("recipe-sharing-disabled", true));
            return;
        }

        // v1.1.2 — NPE guard: PhoenixFish may return null during a reload race.
        java.util.List<CraftRecipe> allRecipes = fishApi.getCraftingRecipes();
        if (allRecipes == null) allRecipes = java.util.List.of();
        int total = allRecipes.size();
        int learnedCount = recipeManager.getLearnedCount(player.getUniqueId());

        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%learned%", String.valueOf(learnedCount));
        titlePh.put("%total%", String.valueOf(total));

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("recipes-title", titlePh));

        // v1.1.0 — standardized chrome + multi-page pagination
        fillChrome54(inv);

        String lockedMat = plugin.getConfig().getString("gui.buttons.recipe-locked", "WRITTEN_BOOK");
        String learnedMat = plugin.getConfig().getString("gui.buttons.recipe-learned", "KNOWLEDGE_BOOK");

        // Build the full list of recipe items, then slice for the current page.
        List<ItemStack> recipeItems = new ArrayList<>();
        for (CraftRecipe recipe : allRecipes) {
            boolean isLearned = recipeManager.hasLearned(player.getUniqueId(), recipe.id());
            Material mat = parseMaterial(
                    isLearned ? learnedMat : lockedMat,
                    isLearned ? Material.KNOWLEDGE_BOOK : Material.WRITTEN_BOOK);

            ItemStack item = new ItemStack(mat);
            ItemMeta meta = item.getItemMeta();
            if (meta == null) continue;

            String nameKey = isLearned ? "recipe-learned-name" : "recipe-locked-name";
            Map<String, String> namePh = new HashMap<>();
            namePh.put("%name%", describeItem(recipe.resultItem()));
            // getMessageRaw — %name% may contain MiniMessage tags from rod names
            meta.displayName(messages.getMessageRaw(nameKey, namePh));

            List<Component> lore = new ArrayList<>();
            lore.add(messages.getMessage(isLearned
                    ? "recipe-learned-lore-1"
                    : "recipe-locked-lore-1"));
            lore.add(Component.empty());
            lore.add(messages.getMessage(isLearned
                    ? "recipe-learned-lore-2"
                    : "recipe-locked-lore-3"));

            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            GuiIconPack.apply(plugin, item, meta, isLearned ? "recipe_learned" : "recipe_locked");
            item.setItemMeta(meta);

            recipeItems.add(item);
        }

        // Paginate
        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) recipeItems.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, recipeItems.size());
        populateContent(inv, recipeItems.subList(start, end));

        renderActionBar54(inv, player, MENU_RECIPES, null, page, totalPages, false, null);

        openGui(player, inv);
    }

    // =====================================================================
    //  STATS MENU — Faz 0.3.0
    // =====================================================================

    public void openStatsMenu(Player player) {
        if (statsManager == null || !statsManager.isEnabled()) {
            player.sendMessage(messages.getMessage("stats-disabled-message", true));
            return;
        }

        // v1.1.0 — use 54-slot standardized chrome for visual consistency.
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("stats-title"));
        fillChrome54(inv);

        UUID uuid = player.getUniqueId();
        StatsManager.PlayerStats stats = statsManager.getStats(uuid);

        // Slot 21: Personal stats book (left of center top)
        ItemStack statsItem = new ItemStack(Material.BOOK);
        ItemMeta statsMeta = statsItem.getItemMeta();
        if (statsMeta != null) {
            statsMeta.displayName(messages.getMessage("stats-title"));
            List<Component> lore = new ArrayList<>();

            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(stats.totalCrafts));
            lore.add(messages.getMessage("stats-total-crafts", ph));

            ph.clear();
            ph.put("%xp%", String.valueOf(stats.totalXpEarned));
            lore.add(messages.getMessage("stats-total-xp", ph));

            ph.clear();
            ph.put("%count%", String.valueOf(stats.recipeCounts.size()));
            lore.add(messages.getMessage("stats-unique-recipes", ph));

            ph.clear();
            ph.put("%time%", formatTimeAgo(stats.firstCraftTimestamp));
            lore.add(messages.getMessage("stats-first-craft", ph));

            ph.clear();
            ph.put("%time%", formatTimeAgo(stats.lastCraftTimestamp));
            lore.add(messages.getMessage("stats-last-craft", ph));

            if (economyManager != null && economyManager.isEnabled()) {
                double balance = economyManager.getBalance(uuid);
                Map<String, String> balPh = new HashMap<>();
                balPh.put("%balance%", String.format(java.util.Locale.US, "%.2f", balance));
                lore.add(messages.getMessage("stats-balance", balPh));
            }

            statsMeta.lore(lore);
            statsMeta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            statsMeta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            GuiIconPack.apply(plugin, statsItem, statsMeta, "stats");
            statsItem.setItemMeta(statsMeta);
        }
        inv.setItem(21, statsItem);

        // Slot 23: Leaderboard (right of center top)
        int topN = plugin.getConfig().getInt("stats.leaderboard-top-n", 10);
        List<Map.Entry<UUID, Integer>> top = statsManager.getTopCrafters(topN);

        ItemStack leaderboard = new ItemStack(Material.GOLDEN_APPLE);
        ItemMeta lbMeta = leaderboard.getItemMeta();
        if (lbMeta != null) {
            Map<String, String> lbTitlePh = new HashMap<>();
            lbTitlePh.put("%n%", String.valueOf(topN));
            lbMeta.displayName(messages.getMessage("stats-leaderboard-header", lbTitlePh));

            List<Component> lbLore = new ArrayList<>();
            if (top.isEmpty()) {
                lbLore.add(messages.getMessage("stats-leaderboard-empty"));
            } else {
                int rank = 1;
                for (Map.Entry<UUID, Integer> entry : top) {
                    String name = Bukkit.getOfflinePlayer(entry.getKey()).getName();
                    if (name == null) name = "???";
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%rank%", String.valueOf(rank));
                    ph.put("%player%", name);
                    ph.put("%count%", String.valueOf(entry.getValue()));
                    lbLore.add(messages.getMessage("stats-leaderboard-line", ph));
                    rank++;
                }
            }
            lbMeta.lore(lbLore);
            lbMeta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            lbMeta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            GuiIconPack.apply(plugin, leaderboard, lbMeta, "leaderboard");
            leaderboard.setItemMeta(lbMeta);
        }
        inv.setItem(23, leaderboard);

        // Standardized action bar — Back to main at slot 49
        renderActionBar54(inv, player, MENU_CATEGORY, null, 0, 1, false, null);

        openGui(player, inv);
    }

    /**
     * Re-run the player's last search and open the results at the given page.
     * Called by the listener when the player clicks the next/prev pagination
     * arrow on the search results menu.
     *
     * @param player the player
     * @param page   zero-indexed page number
     * @since v1.1.0
     */
    public void openSearchPage(Player player, int page) {
        if (!plugin.getConfig().getBoolean("search.enabled", true)) {
            player.sendMessage(messages.getMessage("search-disabled", true));
            return;
        }
        UUID uuid = player.getUniqueId();
        String query = playerState.getLastSearchQuery(uuid);
        if (query == null || query.isEmpty()) {
            openMainMenu(player);
            return;
        }
        String category = playerState.getLastSearchCategory(uuid);
        List<CraftRecipe> results = findSearchResults(query, category);
        if (results.isEmpty()) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%query%", query);
            player.sendMessage(messages.getMessage("search-no-results", true, ph));
            return;
        }
        openSearchResultMenu(player, query, results, page);
    }

    // =====================================================================
    //  SEARCH MENU — Faz 0.4.0
    // =====================================================================

    /**
     * Start chat-based search input. The player is prompted to type a query
     * in chat. The CraftingListener's chat handler will capture the next
     * message and call {@link #performSearch}.
     *
     * @param category restrict search to this category, or null for all
     */
    public void startSearchInput(Player player, String category) {
        if (!plugin.getConfig().getBoolean("search.enabled", true)) {
            player.sendMessage(messages.getMessage("search-disabled", true));
            return;
        }

        // Close the inventory so the player can type in chat
        player.closeInventory();

        long timeoutSec = Math.max(1L, plugin.getConfig().getLong("search.chat-input-timeout-seconds", 30));
        long timeoutMs = timeoutSec * 1000L;
        playerState.setPendingSearchCategory(player.getUniqueId(), category);
        playerState.startSearchInput(player.getUniqueId(), timeoutMs);

        Map<String, String> ph = new HashMap<>();
        ph.put("%seconds%", String.valueOf(timeoutSec));
        player.sendMessage(messages.getMessage("search-prompt", true, ph));
        player.sendMessage(messages.getMessage("search-prompt-cancel", true));

        // Schedule a timeout check. clearSearchInputIfExpired() only clears
        // this exact pending search, so a stale timeout task can never wipe
        // out a newer search the player started afterwards.
        final UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (playerState.clearSearchInputIfExpired(uuid) && player.isOnline()) {
                player.sendMessage(messages.getMessage("search-timeout", true));
            }
        }, timeoutSec * 20L);
    }

    /**
     * Perform a search across all recipes (or a specific category) and open
     * the results menu. Called by CraftingListener when the player types
     * a chat message during search input mode.
     *
     * @param player   the searching player
     * @param query    the search query
     * @param category restrict to this category, or null for all
     */
    public void performSearch(Player player, String query, String category) {
        if (!plugin.getConfig().getBoolean("search.enabled", true)) {
            player.sendMessage(messages.getMessage("search-disabled", true));
            return;
        }

        int minLen = plugin.getConfig().getInt("search.min-query-length", 2);
        if (query == null || query.length() < minLen) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%min%", String.valueOf(minLen));
            player.sendMessage(messages.getMessage("search-too-short", true, ph));
            return;
        }

        List<CraftRecipe> results = findSearchResults(query, category);

        if (results.isEmpty()) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%query%", query);
            player.sendMessage(messages.getMessage("search-no-results", true, ph));
            return;
        }

        // Remember the query + category so the search-results menu can
        // paginate with the exact same scope.
        playerState.setLastSearchQuery(player.getUniqueId(), query);
        playerState.setLastSearchCategory(player.getUniqueId(), category);

        openSearchResultMenu(player, query, results, 0);
    }

    /**
     * Build the search result list for a query, optionally scoped to a
     * category. Locale-safe (Turkish dotted/dotless I) and null-safe.
     */
    private List<CraftRecipe> findSearchResults(String query, String category) {
        List<CraftRecipe> allRecipes = fishApi.getCraftingRecipes();
        if (allRecipes == null) allRecipes = new ArrayList<>();
        if (category != null && !category.isEmpty() && !"all".equalsIgnoreCase(category)) {
            allRecipes = allRecipes.stream()
                    .filter(r -> r != null && category.equalsIgnoreCase(r.category()))
                    .toList();
        }

        String q = query.toLowerCase(Locale.ROOT);
        List<CraftRecipe> results = new ArrayList<>();
        for (CraftRecipe r : allRecipes) {
            if (r == null) continue;
            String id = r.id();
            if (id != null && id.toLowerCase(Locale.ROOT).contains(q)) {
                results.add(r);
                continue;
            }
            ItemStack result = r.resultItem();
            if (result != null && result.hasItemMeta()) {
                ItemMeta meta = result.getItemMeta();
                if (meta != null && meta.hasDisplayName()) {
                    String name = plainText(meta.displayName()).toLowerCase(Locale.ROOT);
                    if (name.contains(q)) {
                        results.add(r);
                    }
                }
            }
        }

        int maxResults = Math.max(1, plugin.getConfig().getInt("search.max-results", 45));
        if (results.size() > maxResults) {
            results = new ArrayList<>(results.subList(0, maxResults));
        }
        return results;
    }

    /**
     * Open the search results menu (page 0).
     */
    private void openSearchResultMenu(Player player, String query, List<CraftRecipe> results) {
        openSearchResultMenu(player, query, results, 0);
    }

    /**
     * Open the search results menu at a specific page (v1.1.0 — paginated).
     */
    private void openSearchResultMenu(Player player, String query,
                                        List<CraftRecipe> results, int page) {
        Map<String, String> titlePh = new HashMap<>();
        // Player-supplied query is rendered into a MiniMessage title — escape
        // tags so chat input cannot inject formatting/click components.
        titlePh.put("%query%", miniMessage.escapeTags(query));
        titlePh.put("%count%", String.valueOf(results.size()));
        Component title = messages.getMessageRaw("search-title-with-count", titlePh);

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                title);

        // v1.1.0 — standardized chrome
        fillChrome54(inv);

        // Build icons for ALL results, then slice for the current page.
        List<ItemStack> allItems = new ArrayList<>();
        for (CraftRecipe recipe : results) {
            allItems.add(buildRecipeIcon(player, recipe));
        }

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) allItems.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, allItems.size());
        populateContent(inv, allItems.subList(start, end));

        renderActionBar54(inv, player, MENU_SEARCH, null, page, totalPages, false, null);

        openGui(player, inv);
    }

    // =====================================================================
    //  ACHIEVEMENTS MENU
    // =====================================================================

    public void openAchievementsMenu(Player player) {
        openAchievementsMenu(player, 0);
    }

    public void openAchievementsMenu(Player player, int page) {
        if (achievementManager == null || !achievementManager.isEnabled()) {
            player.sendMessage(messages.getMessage("achievements-disabled-message", true));
            return;
        }

        Map<String, AchievementManager.Achievement> achievements = achievementManager.getAchievements();
        int total = achievements.size();
        int unlocked = achievementManager.getUnlockedCount(player.getUniqueId());

        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%unlocked%", String.valueOf(unlocked));
        titlePh.put("%total%", String.valueOf(total));

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("achievements-title", titlePh));

        // v1.1.0 — standardized chrome + multi-page pagination
        fillChrome54(inv);

        Set<String> unlockedIds = achievementManager.getUnlocked(player.getUniqueId());
        String lockedMat = plugin.getConfig().getString("gui.buttons.achievement-locked", "GRAY_DYE");
        String unlockedMat = plugin.getConfig().getString("gui.buttons.achievement-unlocked", "GOLD_INGOT");

        List<ItemStack> achItems = new ArrayList<>();
        for (AchievementManager.Achievement ach : achievements.values()) {
            boolean isUnlocked = unlockedIds.contains(ach.id);
            Material mat = parseMaterial(
                    isUnlocked ? unlockedMat : lockedMat,
                    isUnlocked ? Material.GOLD_INGOT : Material.GRAY_DYE);

            ItemStack item = new ItemStack(mat);
            ItemMeta meta = item.getItemMeta();
            if (meta == null) continue;

            String tierKey = "achievement-tier-" + ach.tier;
            String tierPrefix = messages.getPlainMessage(tierKey);
            String achName = messages.getPlainMessage(ach.nameKey);
            String displayName = (tierPrefix != null && !tierPrefix.isEmpty())
                    ? tierPrefix + " " + achName : achName;

            String nameKey = isUnlocked ? "achievement-unlocked-name" : "achievement-locked-name";
            Map<String, String> namePh = new HashMap<>();
            namePh.put("%name%", displayName);
            meta.displayName(messages.getMessageRaw(nameKey, namePh));

            Map<String, String> descPh = new HashMap<>();
            descPh.put("%description%", messages.getPlainMessage(ach.descKey));

            List<Component> lore = new ArrayList<>();
            lore.add(messages.getMessage(isUnlocked
                    ? "achievement-unlocked-lore-1"
                    : "achievement-locked-lore-1", descPh));

            if (!isUnlocked) {
                String progressStr = achievementManager.getProgressString(player.getUniqueId(), ach);
                if (!progressStr.equals("—")) {
                    String[] parts = progressStr.split("/");
                    if (parts.length == 2) {
                        Map<String, String> progPh = new HashMap<>();
                        progPh.put("%current%", parts[0]);
                        progPh.put("%target%", parts[1]);
                        lore.add(messages.getMessage("achievement-progress", progPh));
                    }
                }
            }

            lore.add(Component.empty());
            lore.add(messages.getMessage(isUnlocked
                    ? "achievement-unlocked-lore-3"
                    : "achievement-locked-lore-3"));

            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            String achIcon = !isUnlocked ? "ach_locked" : switch (ach.getTier()) {
                case BRONZE -> "ach_bronze";
                case SILVER -> "ach_silver";
                case GOLD -> "ach_gold";
                case DIAMOND -> "ach_diamond";
                default -> "ach_unlocked";
            };
            GuiIconPack.apply(plugin, item, meta, achIcon);
            item.setItemMeta(meta);

            achItems.add(item);
        }

        // Paginate
        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) achItems.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, achItems.size());
        populateContent(inv, achItems.subList(start, end));

        renderActionBar54(inv, player, MENU_ACHIEVEMENTS, null, page, totalPages, false, null);

        openGui(player, inv);
    }

    /**
     * Format a timestamp as "X seconds/minutes/hours/days ago".
     * Returns "never" if timestamp is 0.
     */
    private String formatTimeAgo(long timestampMs) {
        if (timestampMs == 0L) {
            return messages.getPlainMessage("time-never");
        }
        long secondsAgo = (System.currentTimeMillis() - timestampMs) / 1000L;
        Map<String, String> ph = new HashMap<>();
        ph.put("%count%", String.valueOf(secondsAgo));
        if (secondsAgo < 5) {
            return messages.getPlainMessage("time-just-now");
        } else if (secondsAgo < 60) {
            return messages.getPlainMessage("time-seconds-ago", ph);
        } else if (secondsAgo < 3600) {
            ph.put("%count%", String.valueOf(secondsAgo / 60));
            return messages.getPlainMessage("time-minutes-ago", ph);
        } else if (secondsAgo < 86400) {
            ph.put("%count%", String.valueOf(secondsAgo / 3600));
            return messages.getPlainMessage("time-hours-ago", ph);
        } else {
            ph.put("%count%", String.valueOf(secondsAgo / 86400));
            return messages.getPlainMessage("time-days-ago", ph);
        }
    }

    // =====================================================================
    //  Sounds + Particles — Faz 0.2.0
    // =====================================================================

    /**
     * Play a craft-success sound. Tier-specific sounds come from config.yml's
     * tier-sounds section (matched by result item's custom-model-data).
     * Falls back to sounds.craft-success.
     */
    private void playCraftSound(Player player, CraftRecipe recipe) {
        if (!NotificationHelper.shouldPlayCraftSuccessSound(plugin)) return;
        try {
            Sound sound = null;
            // F13 — per-recipe success-sound override
            if (attributesManager != null && recipe != null) {
                String override = attributesManager.getSuccessSound(recipe.id());
                if (override != null) sound = parseSound(override, null);
            }
            if (sound == null) sound = pickTierSound(recipe);
            if (sound == null) {
                String defaultName = plugin.getConfig().getString("sounds.craft-success", "BLOCK_ANVIL_USE");
                sound = parseSound(defaultName, Sound.BLOCK_ANVIL_USE);
            }
            player.playSound(player, sound, 0.7f, 1.2f);

            // Bulk bonus chime
            int bulkCap = getBulkCraftCap();
            if (bulkCap >= 10) {
                String bonusName = plugin.getConfig().getString("sounds.bulk-craft-bonus", "UI_TOAST_CHALLENGE_COMPLETE");
                Sound bonusSound = parseSound(bonusName, Sound.UI_TOAST_CHALLENGE_COMPLETE);
                player.playSound(player, bonusSound, 0.5f, 1.0f);
            }
        } catch (Exception ignored) {
        }
    }

    private void playFailSound(Player player) {
        playFailSound(player, null);
    }

    /**
     * Look up the tier-specific sound for a recipe from config.yml's tier-sounds section.
     */
    private Sound pickTierSound(CraftRecipe recipe) {
        ItemStack result = recipe.resultItem();
        if (result == null || !result.hasItemMeta()) return null;
        int cmd = getCmd(result);
        if (cmd == 0) return null;

        ConfigurationSection tierSounds = plugin.getConfig().getConfigurationSection("tier-sounds");
        if (tierSounds == null) return null;

        String soundName = tierSounds.getString(String.valueOf(cmd));
        if (soundName == null) return null;
        return parseSound(soundName, null);
    }

    /**
     * Spawn success particles at the player's location. Count scales with
     * crafted items (config: particles.bulk-multiplier).
     */
    private void spawnSuccessParticles(Player player, int craftedCount) {
        if (!plugin.getConfig().getBoolean("particles.enabled", true)) return;

        try {
            String particleName = plugin.getConfig().getString("particles.success-particle", "HAPPY_VILLAGER");
            Particle particle = parseParticle(particleName, Particle.HAPPY_VILLAGER);
            int baseCount = plugin.getConfig().getInt("particles.success-count", 5);
            double radius = plugin.getConfig().getDouble("particles.success-radius", 0.5);
            double bulkMultiplier = plugin.getConfig().getDouble("particles.bulk-multiplier", 0.2);

            int total = baseCount + (int) (craftedCount * bulkMultiplier);
            if (total > 100) total = 100; // hard cap

            Location loc = player.getLocation().add(0, 1, 0); // chest height
            player.getWorld().spawnParticle(particle, loc, total,
                    radius, radius, radius, 0.05);
        } catch (Exception ignored) {
        }
    }

    // =====================================================================
    //  Cleanup
    // =====================================================================

    public void clearCooldown(UUID uuid) {
        craftCooldowns.remove(uuid);
        lastCraftTimestamps.remove(uuid);
    }

    public void closeAllGUIs() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                if (player.getOpenInventory() == null
                        || player.getOpenInventory().getTopInventory() == null) {
                    continue;
                }
                if (player.getOpenInventory().getTopInventory().getHolder()
                        instanceof CraftingGUIHolder) {
                    player.closeInventory();
                    player.sendMessage(messages.getMessage("gui-closed-reload", true));
                }
            } catch (Exception ignored) {
            }
        }
    }

    // =====================================================================
    //  Helpers
    // =====================================================================

    private boolean isPlayerViewingCraftingGUI(Player player) {
        return player.isOnline()
                && player.getOpenInventory() != null
                && player.getOpenInventory().getTopInventory() != null
                && player.getOpenInventory().getTopInventory().getHolder()
                        instanceof CraftingGUIHolder;
    }

    private ItemStack createButton(Material mat, String nameKey, List<String> loreKeys,
                                     String action, String value) {
        return createButton(mat, nameKey, loreKeys, action, null, value);
    }

    /** Re-apply an icon-pack CMD to an already built item (for special states). */
    private ItemStack withIcon(ItemStack item, String iconKey) {
        if (item == null) return null;
        ItemMeta m = item.getItemMeta();
        if (m == null) return item;
        GuiIconPack.apply(plugin, item, m, iconKey);
        item.setItemMeta(m);
        return item;
    }

    /**
     * Create a button with placeholder support for the display name.
     * Faz 0.4.0: needed for filter/sort buttons that show the current mode.
     *
     * @param namePlaceholders  placeholders applied to the name key only
     *                          (lore keys are rendered without placeholders)
     */
    private ItemStack createButton(Material mat, String nameKey, List<String> loreKeys,
                                     String action, Map<String, String> namePlaceholders,
                                     String value) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        if (namePlaceholders != null && !namePlaceholders.isEmpty()) {
            meta.displayName(messages.getMessage(nameKey, namePlaceholders));
        } else {
            meta.displayName(messages.getMessage(nameKey));
        }
        if (loreKeys != null && !loreKeys.isEmpty()) {
            List<Component> lore = new ArrayList<>();
            for (String key : loreKeys) {
                lore.add(messages.getMessage(key));
            }
            meta.lore(lore);
        }
        meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, value);
        GuiIconPack.applyByAction(plugin, item, meta, action, value, nameKey);
        item.setItemMeta(meta);
        return item;
    }

    private void fillBorders(Inventory inv, int size, Material paneMat) {
        ItemStack pane = new ItemStack(paneMat);
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.empty());
            pane.setItemMeta(meta);
        }
        int rows = size / 9;
        for (int i = 0; i < size; i++) {
            int row = i / 9;
            int col = i % 9;
            if (row == 0 || row == rows - 1 || col == 0 || col == 8) {
                inv.setItem(i, pane);
            }
        }
    }

    private int countInInventory(Player player, ItemStack template) {
        return countMatchingInventory(player, template);
    }

    /** v1.3.0 — estimated PhoenixFish balance price for one missing material. */
    private double getMaterialPrice(Material material) {
        double def = plugin.getConfig().getDouble("missing-materials.default-price", 5.0);
        if (material == null) return Math.max(0.0, def);
        double price = plugin.getConfig().getDouble("missing-materials.prices." + material.name(), def);
        return Math.max(0.0, price);
    }

    @SuppressWarnings("deprecation")
    private boolean matchesTemplate(ItemStack inv, ItemStack template) {
        // v1.1.2 — NPE guard: a null template (corrupted ingredient) never
        // matches anything; previously this NPE'd at template.getType().
        if (template == null || inv == null) return false;
        if (inv.getType() != template.getType()) return false;
        return getCmd(inv) == getCmd(template);
    }

    @SuppressWarnings("deprecation")
    private int getCmd(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        ItemMeta m = item.getItemMeta();
        if (m == null || !m.hasCustomModelData()) return 0;
        try {
            Integer cmd = m.getCustomModelData();
            return cmd != null ? cmd : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Get the display name of an item as a MiniMessage-compatible string.
     * If the item has a custom display name, returns it as a MiniMessage string
     * (preserving color tags). Otherwise returns the material name.
     */
    private String describeItem(ItemStack item) {
        if (item == null) return "???";

        // 1) If the item has a custom display name (e.g. "Cosmic Rod" set by
        //    PhoenixFish's rods.yml/baits.yml), use it — preserve colors via
        //    MiniMessage serialization so the lore stays styled.
        if (item.hasItemMeta()) {
            ItemMeta m = item.getItemMeta();
            if (m != null && m.hasDisplayName()) {
                return miniMessage.serialize(m.displayName());
            }
        }

        // 2) For vanilla items without a custom display name, return a
        //    MiniMessage <lang:...> tag that points at the vanilla
        //    translation key. The CLIENT resolves this against its own
        //    language file, so a player on a Chinese client sees "末影水晶"
        //    instead of the raw enum name "end crystal".
        //
        //    Paper API: Material.translationKey() (since 1.13.1) returns
        //    e.g. "block.minecraft.fishing_rod" or "item.minecraft.end_crystal".
        //    MiniMessage: <lang:block.minecraft.fishing_rod> — supported by
        //    Adventure 4.x (bundled with Paper 1.21).
        try {
            String translationKey = item.getType().translationKey();
            if (translationKey != null && !translationKey.isEmpty()) {
                return "<lang:" + translationKey + ">";
            }
        } catch (Throwable ignored) {
            // Old Bukkit builds may not have translationKey() — fall through.
        }

        // 3) Last-resort fallback: raw enum name (legacy behavior).
        return item.getType().name().replace("_", " ").toLowerCase(Locale.ROOT);
    }

    private String plainText(Component component) {
        if (component == null) return "";
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                .serialize(component);
    }

    private Material parseMaterial(String name, Material fallback) {
        if (name == null) return fallback;
        Material m = Material.matchMaterial(name.toUpperCase(Locale.ROOT));
        if (m == null) {
            plugin.getLogger().warning("Invalid material in config: " + name + " — using " + fallback);
            return fallback;
        }
        return m;
    }

    private Sound parseSound(String name, Sound fallback) {
        if (name == null) return fallback;
        try {
            return Sound.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Invalid sound in config: " + name + " — using " + fallback);
            return fallback;
        }
    }

    private Particle parseParticle(String name, Particle fallback) {
        if (name == null) return fallback;
        try {
            return Particle.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Invalid particle in config: " + name + " — using " + fallback);
            return fallback;
        }
    }

    // =====================================================================
    //  F1 — CATEGORY TAB BAR
    // =====================================================================

    private void renderCategoryTabs(Inventory inv, Player player, String activeCategory) {
        if (tabsManager == null || !FeatureFlags.isEnabled(plugin, "tabs")) return;
        List<String> tabs = tabsManager.getTabs();
        if (tabs == null || tabs.size() < 2) return;
        int max = Math.min(tabs.size(), 9);
        for (int i = 0; i < max; i++) {
            String tab = tabs.get(i);
            if (tab == null || tab.isBlank()) continue;
            boolean active = activeCategory != null && activeCategory.equalsIgnoreCase(tab);
            String tabKey = tab.toLowerCase(Locale.ROOT);
            String cfgMat = plugin.getConfig().getString("gui.category-icons." + tabKey);
            if (cfgMat == null) {
                // Legacy config uses plural keys: rods/baits
                cfgMat = plugin.getConfig().getString("gui.category-icons." + tabKey + "s", "PAPER");
            }
            Material mat = parseMaterial(cfgMat, Material.PAPER);
            ItemStack btn = new ItemStack(mat);
            ItemMeta m = btn.getItemMeta();
            if (m == null) continue;
            String display = tabsManager.getTabDisplayName(tab);
            if (display == null || display.isBlank()) display = tab;
            m.displayName(miniMessage.deserialize(display));
            List<Component> lore = new ArrayList<>();
            if (active) {
                lore.add(messages.getMessage("category-tab-active"));
                m.addEnchant(Enchantment.UNBREAKING, 1, true);
                m.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            } else {
                lore.add(messages.getMessage("category-tab-label"));
            }
            m.lore(lore);
            m.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING,
                    active ? "none" : "category");
            m.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, tab);
            String tabLower = tab.toLowerCase(Locale.ROOT);
            GuiIconPack.apply(plugin, btn, m, switch (tabLower) {
                case "rod", "rods" -> "tab_rod";
                case "bait", "baits" -> "tab_bait";
                default -> "tab_category";
            });
            btn.setItemMeta(m);
            inv.setItem(i, btn);
        }
    }

    // =====================================================================
    //  F10 — CRAFTING QUEUE
    // =====================================================================

    public void openQueueMenu(Player player) {
        openQueueMenu(player, 0);
    }

    public void openQueueMenu(Player player, int page) {
        if (queueManager == null || !queueManager.isEnabled()) {
            player.sendMessage(messages.getMessage("queue-disabled", true));
            return;
        }
        UUID uuid = player.getUniqueId();
        List<CraftingQueueManager.QueuedCraft> mine = queueManager.getPlayerEntries(uuid);

        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%count%", String.valueOf(mine.size()));
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("queue-title", titlePh));
        fillChrome54(inv);

        // v1.3.0 — pause/resume (slot 45) + auto-repeat (slot 53) toggles
        boolean paused = queueManager.isPaused(uuid);
        boolean autoRepeat = queueManager.isAutoRepeat(uuid);
        inv.setItem(slotInfoLeft, createButton(
                paused ? Material.LIME_DYE : Material.GRAY_DYE,
                paused ? "queue-resume-btn-name" : "queue-pause-btn-name",
                List.of("queue-pause-btn-lore"),
                "queue_toggle_pause", "none"));
        inv.setItem(slotInfoRight, createButton(
                autoRepeat ? Material.LIME_DYE : Material.GRAY_DYE,
                autoRepeat ? "queue-repeat-on-btn-name" : "queue-repeat-off-btn-name",
                List.of("queue-repeat-btn-lore"),
                "queue_toggle_repeat", "none"));

        if (mine.isEmpty()) {
            ItemStack empty = new ItemStack(Material.HOPPER);
            ItemMeta em = empty.getItemMeta();
            if (em != null) {
                em.displayName(messages.getMessage("queue-empty"));
                em.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
                em.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
                GuiIconPack.apply(plugin, empty, em, "queue_empty");
                empty.setItemMeta(em);
            }
            inv.setItem(22, empty);
            renderActionBar54(inv, player, MENU_QUEUE, null, 0, 1, false, false, null);
            openGui(player, inv);
            return;
        }

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) mine.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, mine.size());
        List<ItemStack> items = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            CraftingQueueManager.QueuedCraft qc = mine.get(i);
            CraftRecipe recipe = fishApi.getCraftingRecipe(qc.recipeId());
            ItemStack icon;
            if (recipe == null || recipe.resultItem() == null) {
                icon = new ItemStack(Material.BARRIER);
                ItemMeta bm = icon.getItemMeta();
                if (bm != null) bm.displayName(messages.getMessage("craft-recipe-unknown"));
            } else {
                icon = recipe.resultItem().clone();
            }
            ItemMeta im = icon.getItemMeta();
            if (im != null) {
                List<Component> lore = new ArrayList<>(im.lore() != null ? im.lore() : List.of());
                lore.add(Component.empty());
                Map<String, String> posPh = new HashMap<>();
                posPh.put("%pos%", String.valueOf(i + 1));
                posPh.put("%total%", String.valueOf(mine.size()));
                lore.add(messages.getMessage("queue-entry-position", posPh));
                lore.add(messages.getMessage("queue-entry-cancel-lore"));
                lore.add(messages.getMessage("queue-entry-up-lore"));
                lore.add(messages.getMessage("queue-entry-down-lore"));
                im.lore(lore);
                // v1.3.0 — plain click cancels, shift-click moves up, right-click moves down
                im.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "queue_entry_click");
                im.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, String.valueOf(i));
                icon.setItemMeta(im);
            }
            items.add(icon);
        }
        populateContent(inv, items);
        renderActionBar54(inv, player, MENU_QUEUE, null, page, totalPages, false, false, null);
        openGui(player, inv);
    }

    // =====================================================================
    //  v1.3.0 — QUEUE ENTRY CONTROLS
    // =====================================================================

    public void handleQueueEntryClick(Player player, int index, boolean shift, boolean right) {
        if (queueManager == null || !queueManager.isEnabled()) return;
        UUID uuid = player.getUniqueId();
        if (shift) {
            if (queueManager.moveEntry(uuid, index, index - 1)) {
                player.sendMessage(messages.getMessage("queue-entry-moved", true));
            }
        } else if (right) {
            if (queueManager.moveEntry(uuid, index, index + 1)) {
                player.sendMessage(messages.getMessage("queue-entry-moved", true));
            }
        } else {
            if (queueManager.cancelEntry(uuid, index)) {
                player.sendMessage(messages.getMessage("queue-entry-cancelled", true));
            }
        }
        openQueueMenu(player, 0);
    }

    public void handleQueueTogglePause(Player player) {
        if (queueManager == null || !queueManager.isEnabled()) return;
        boolean paused = queueManager.togglePaused(player.getUniqueId());
        player.sendMessage(messages.getMessage(paused ? "queue-paused" : "queue-resumed", true));
        openQueueMenu(player, 0);
    }

    public void handleQueueToggleRepeat(Player player) {
        if (queueManager == null || !queueManager.isEnabled()) return;
        boolean on = queueManager.toggleAutoRepeat(player.getUniqueId());
        player.sendMessage(messages.getMessage(on ? "queue-repeat-enabled" : "queue-repeat-disabled", true));
        openQueueMenu(player, 0);
    }

    /** Add a recipe to the player's crafting queue (handles count + feedback). */
    public void handleQueueAdd(Player player, String recipeId, int count) {
        if (queueManager == null || !queueManager.isEnabled()) {
            player.sendMessage(messages.getMessage("queue-disabled", true));
            return;
        }
        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }
        if (!checkCraftPreconditions(player, recipe, false)) return;
        int requests = Math.max(1, count);
        int added = 0;
        String lastError = null;
        for (int i = 0; i < requests; i++) {
            lastError = queueManager.enqueue(player, recipe.id());
            if (lastError != null) break;
            added++;
        }
        if (added > 0) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(added));
            ph.put("%recipe%", describeItem(recipe.resultItem()));
            player.sendMessage(messages.getMessageRaw("queue-added", true, ph));
        }
        if (lastError != null) {
            if ("queue-full".equals(lastError)) {
                Map<String, String> ph = new HashMap<>();
                ph.put("%max%", String.valueOf(queueManager.getMaxQueueSize()));
                player.sendMessage(messages.getMessage("queue-full", true, ph));
            } else if ("queue-disabled".equals(lastError)) {
                player.sendMessage(messages.getMessage("queue-disabled", true));
            } else {
                Map<String, String> ph = new HashMap<>();
                ph.put("%recipe_id%", recipe.id());
                player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            }
        }
    }

    // =====================================================================
    //  F2 — CRAFTING TABLE GUI
    // =====================================================================

    public void openCraftingTable(Player player) {
        if (tableManager == null || !FeatureFlags.isEnabled(plugin, "crafting-table")) {
            player.sendMessage(messages.getMessage("crafting-table-disabled", true));
            return;
        }
        tableManager.openTable(player);
    }

    /** Execute a craft from the 3×3 grid table GUI (single). */
    public void handleTableCraft(Player player, Inventory tableInv) {
        handleTableCraft(player, tableInv, false);
    }

    /**
     * v1.3.0 — execute a table craft. When {@code repeat} is true (shift-click)
     * the craft repeats while the grid still matches a recipe (up to 64 or
     * the bulk craft cap).
     */
    public void handleTableCraft(Player player, Inventory tableInv, boolean repeat) {
        if (tableManager == null || !FeatureFlags.isEnabled(plugin, "crafting-table")) return;
        if (player == null || tableInv == null) return;

        int rounds = repeat ? Math.min(64, Math.max(1, getBulkCraftCap())) : 1;
        int craftedTotal = 0;
        CraftRecipe lastRecipe = null;

        for (int r = 0; r < rounds; r++) {
            CraftRecipe recipe = tableManager.matchGrid(player, tableInv);
            if (recipe == null) {
                if (r == 0) {
                    player.sendMessage(messages.getMessage("crafting-table-no-match", true));
                    playFailSound(player);
                }
                break;
            }
            lastRecipe = recipe;

            CraftStartEvent startEvent = new CraftStartEvent(player, recipe, 1, false);
            try {
                Bukkit.getPluginManager().callEvent(startEvent);
            } catch (Throwable t) {
                plugin.getLogger().warning("CraftStartEvent listener failed: " + t.getMessage());
            }
            if (startEvent.isCancelled()) {
                if (r == 0) player.sendMessage(messages.getMessage("craft-cancelled", true));
                fireCraftFail(player, recipe, "cancelled");
                break;
            }
            if (!checkCraftPreconditions(player, recipe, false)) {
                fireCraftFail(player, recipe, "not-allowed");
                break;
            }
            if (fishApi.getCraftingLevel(player.getUniqueId()) < recipe.craftingLevelRequirement()) {
                sendFailMessage(player, "craft-fail-level", recipe, "level");
                fireCraftFail(player, recipe, "low-level");
                break;
            }

            // Charge the crafting fee (if economy is enabled) before consuming
            // the grid so table crafting cannot bypass fees.
            UUID uuid = player.getUniqueId();
            double chargedFee = 0.0;
            if (economyManager != null && economyManager.isEnabled()) {
                double fee = economyManager.getFee(recipe, uuid);
                if (fee > 0) {
                    if (!economyManager.canAfford(uuid, recipe) || !economyManager.chargeFee(uuid, recipe)) {
                        Map<String, String> feePh = new HashMap<>();
                        feePh.put("%needed%", String.format(Locale.US, "%.2f", fee));
                        feePh.put("%balance%", String.format(Locale.US, "%.2f", economyManager.getBalance(uuid)));
                        player.sendMessage(messages.getMessage("economy-insufficient-funds", true, feePh));
                        playFailSound(player, recipe);
                        fireCraftFail(player, recipe, "insufficient-funds");
                        break;
                    }
                    chargedFee = fee;
                }
            }

            ItemStack result = recipe.resultItem();
            if (result == null) {
                if (chargedFee > 0) economyManager.refund(uuid, chargedFee);
                player.sendMessage(messages.getMessage("craft-recipe-unknown", true));
                playFailSound(player, recipe);
                fireCraftFail(player, recipe, "unknown-recipe");
                break;
            }
            tableManager.consumeFromGrid(tableInv, recipe);
            var overflow = player.getInventory().addItem(result.clone());
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            int xp = recipe.xpReward();
            if (xp > 0) fishApi.addCraftingXp(player, xp);
            recordCraftAndCheckAchievements(player, recipe, 1, xp, false);
            fireCraftComplete(player, recipe, 1, xp, false);
            craftedTotal++;
        }

        if (craftedTotal > 0 && lastRecipe != null) {
            tableManager.updatePreview(player, tableInv);
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", describeItem(lastRecipe.resultItem()));
            ph.put("%count%", String.valueOf(craftedTotal));
            player.sendMessage(messages.getMessageRaw("crafting-table-success", true, ph));
            playCraftSound(player, lastRecipe);
            spawnSuccessParticles(player, craftedTotal);
        }
    }

    // =====================================================================
    //  v1.3.0 — CRAFTING TABLE QoL (picker / auto-fill / clear)
    // =====================================================================

    public static final String MENU_TABLE_PICKER = "table_picker";

    /** Open the paginated recipe picker for the crafting table. */
    public void openTablePicker(Player player) {
        openTablePicker(player, 0);
    }

    public void openTablePicker(Player player, int page) {
        if (tableManager == null || !FeatureFlags.isEnabled(plugin, "crafting-table")) {
            player.sendMessage(messages.getMessage("crafting-table-disabled", true));
            return;
        }
        List<CraftRecipe> all = fishApi.getCraftingRecipes();
        if (all == null) all = List.of();

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("crafting-table-picker-title"));
        fillChrome54(inv);

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, all.size());

        List<ItemStack> icons = new ArrayList<>();
        for (int i = start; i < end; i++) {
            CraftRecipe recipe = all.get(i);
            if (recipe == null) continue;
            ItemStack icon;
            if (recipe.resultItem() != null) {
                icon = recipe.resultItem().clone();
            } else {
                icon = new ItemStack(Material.PAPER);
            }
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<Component> lore = new ArrayList<>(meta.lore() != null ? meta.lore() : List.of());
                lore.add(Component.empty());
                lore.add(messages.getMessage("crafting-table-picker-entry-lore"));
                meta.lore(lore);
                meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "table_pick");
                meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, recipe.id());
                icon.setItemMeta(meta);
            }
            icons.add(icon);
        }
        populateContent(inv, icons);
        renderActionBar54(inv, player, MENU_TABLE_PICKER, null, page, totalPages, false, false, null);
        openGui(player, inv);
    }

    /** Recipe picked from the table picker — open a fresh table and auto-fill it. */
    public void handleTablePick(Player player, String recipeId) {
        if (tableManager == null) return;
        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }
        tableManager.setSelectedRecipe(player.getUniqueId(), recipe.id());
        tableManager.openTable(player);
        Inventory top = player.getOpenInventory() != null
                ? player.getOpenInventory().getTopInventory() : null;
        if (top != null && top.getHolder() instanceof CraftingGUIHolder h
                && h.getScreenType() == CraftingGUIHolder.ScreenType.TABLE) {
            boolean complete = tableManager.autoFill(player, top, recipe.id());
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", describeItem(recipe.resultItem()));
            player.sendMessage(messages.getMessage(complete
                    ? "crafting-table-autofill-done" : "crafting-table-autofill-partial", true, ph));
        }
    }

    public void handleTableAutoFill(Player player, Inventory tableInv) {
        if (tableManager == null || tableInv == null) return;
        String selected = tableManager.getSelectedRecipe(player.getUniqueId());
        if (selected == null) {
            player.sendMessage(messages.getMessage("crafting-table-no-selected", true));
            return;
        }
        CraftRecipe recipe = fishApi.getCraftingRecipe(selected);
        if (recipe == null) {
            player.sendMessage(messages.getMessage("crafting-table-no-selected", true));
            return;
        }
        boolean complete = tableManager.autoFill(player, tableInv, selected);
        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", describeItem(recipe.resultItem()));
        player.sendMessage(messages.getMessage(complete
                ? "crafting-table-autofill-done" : "crafting-table-autofill-partial", true, ph));
    }

    public void handleTableClear(Player player, Inventory tableInv) {
        if (tableManager == null || tableInv == null) return;
        tableManager.clearGrid(player, tableInv);
        player.sendMessage(messages.getMessage("crafting-table-cleared", true));
    }

    /** Called after any grid edit to refresh the matching-recipe preview. */
    public void updateTablePreview(Player player, Inventory tableInv) {
        if (tableManager == null || tableInv == null) return;
        tableManager.updatePreview(player, tableInv);
    }

    /** Return leftover grid items to the player when the table GUI closes. */
    public void returnTableItems(Player player, Inventory tableInv) {
        if (tableManager == null || player == null || tableInv == null) return;
        for (int slot : tableManager.getGridSlots()) {
            ItemStack item = tableInv.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            tableInv.setItem(slot, null);
            var overflow = player.getInventory().addItem(item);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    // =====================================================================
    //  F11 — CO-OP HELP (main-menu icon)
    // =====================================================================

    public void openCoopHelp(Player player) {
        if (coopManager == null || !FeatureFlags.isEnabled(plugin, "crafting-coop")) {
            player.sendMessage(messages.getMessage("coop-disabled", true));
            return;
        }
        player.sendMessage(messages.getMessage("coop-usage", true));
        player.sendMessage(messages.getMessage("coop-usage-host", true));
        player.sendMessage(messages.getMessage("coop-usage-join", true));
    }

    // =====================================================================
    //  v1.3.0 — ARTISAN BOARD (DAILY / WEEKLY ORDERS)
    // =====================================================================

    public void openOrdersMenu(Player player) {
        openOrdersMenu(player, 0);
    }

    public void openOrdersMenu(Player player, int page) {
        if (artisanBoardManager == null || !artisanBoardManager.isEnabled()) {
            player.sendMessage(messages.getMessage("order-disabled", true));
            return;
        }
        List<ArtisanBoardManager.OrderDef> active = artisanBoardManager.getActiveOrders();
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("orders-title"));
        fillChrome54(inv);

        if (active.isEmpty()) {
            inv.setItem(22, createButton(Material.PAPER, "orders-empty-name",
                    List.of("orders-empty-lore"), "none", "none"));
            renderActionBar54(inv, player, MENU_ORDERS, null, 0, 1, false, false, null);
            openGui(player, inv);
            return;
        }

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) active.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, active.size());
        UUID uuid = player.getUniqueId();
        List<ItemStack> icons = new ArrayList<>();
        for (int i = start; i < end; i++) {
            ArtisanBoardManager.OrderDef def = active.get(i);
            int progress = Math.min(artisanBoardManager.getProgress(uuid, def.id), def.amount);
            boolean claimed = artisanBoardManager.isClaimed(uuid, def.id);
            boolean complete = progress >= def.amount;

            Material mat = def.period == ArtisanBoardManager.Period.WEEKLY ? Material.MAP : Material.PAPER;
            if (claimed) mat = Material.LIME_DYE;
            ItemStack icon = new ItemStack(mat);
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) continue;
            String periodKey = def.period == ArtisanBoardManager.Period.WEEKLY
                    ? "orders-period-weekly" : "orders-period-daily";
            Map<String, String> namePh = new HashMap<>();
            namePh.put("%period%", messages.getPlainMessage(periodKey));
            meta.displayName(messages.getMessage("orders-card-name", namePh));

            List<Component> lore = new ArrayList<>();
            lore.add(messages.getMessage("orders-type-line", Map.of("%desc%", describeOrder(def))));
            Map<String, String> progPh = new HashMap<>();
            progPh.put("%progress%", String.valueOf(progress));
            progPh.put("%target%", String.valueOf(def.amount));
            lore.add(messages.getMessage("orders-progress-line", progPh));
            if (def.xp > 0) lore.add(messages.getMessage("orders-reward-xp", Map.of("%xp%", String.valueOf(def.xp))));
            if (def.money > 0) lore.add(messages.getMessage("orders-reward-money",
                    Map.of("%money%", String.format(Locale.US, "%.2f", def.money))));
            for (ArtisanBoardManager.ItemReward r : def.items) {
                Map<String, String> rph = new HashMap<>();
                rph.put("%item%", r.material.name().replace('_', ' ').toLowerCase(Locale.ROOT));
                rph.put("%amount%", String.valueOf(r.amount));
                lore.add(messages.getMessage("orders-reward-item", rph));
            }
            lore.add(Component.empty());
            if (claimed) {
                lore.add(messages.getMessage("orders-status-claimed"));
            } else if (complete) {
                lore.add(messages.getMessage("orders-status-complete"));
                lore.add(messages.getMessage("orders-claim-hint"));
            } else {
                lore.add(messages.getMessage("orders-status-progress"));
            }
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING,
                    complete && !claimed ? "artisan_claim" : "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, def.id);
            String orderIcon = claimed ? "order_claimed"
                    : (complete ? "order_ready"
                    : (def.period == ArtisanBoardManager.Period.WEEKLY ? "order_weekly" : "order_daily"));
            GuiIconPack.apply(plugin, icon, meta, orderIcon);
            icon.setItemMeta(meta);
            icons.add(icon);
        }
        populateContent(inv, icons);
        renderActionBar54(inv, player, MENU_ORDERS, null, page, totalPages, false, false, null);
        openGui(player, inv);
    }

    private String describeOrder(ArtisanBoardManager.OrderDef def) {
        Map<String, String> ph = new HashMap<>();
        ph.put("%target%", def.target == null || def.target.isBlank() ? "?" : def.target);
        ph.put("%amount%", String.valueOf(def.amount));
        String key = switch (def.type == null ? "" : def.type.toLowerCase(Locale.ROOT)) {
            case "craft-recipe" -> "orders-desc-craft-recipe";
            case "craft-category" -> "orders-desc-craft-category";
            case "critical" -> "orders-desc-critical";
            default -> "orders-desc-craft-total";
        };
        return messages.getPlainMessage(key, ph);
    }

    public void handleOrderClaim(Player player, String orderId) {
        if (artisanBoardManager == null || !artisanBoardManager.isEnabled()) {
            player.sendMessage(messages.getMessage("order-disabled", true));
            return;
        }
        ArtisanBoardManager.OrderDef def = artisanBoardManager.findActiveOrder(orderId);
        String err = artisanBoardManager.claim(player, orderId);
        if (err != null) {
            player.sendMessage(messages.getMessage(err, true));
            return;
        }
        Map<String, String> ph = new HashMap<>();
        ph.put("%order%", def != null ? def.id : String.valueOf(orderId));
        ph.put("%xp%", String.valueOf(def != null ? def.xp : 0));
        ph.put("%money%", String.format(Locale.US, "%.2f", def != null ? def.money : 0.0));
        player.sendMessage(messages.getMessage("order-claimed-success", true, ph));
        try {
            player.playSound(player, Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        } catch (Throwable ignored) {
        }
        openOrdersMenu(player, 0);
    }

    // =====================================================================
    //  v1.3.0 — CRAFTING SPECIALIZATIONS
    // =====================================================================

    public void openSpecializationsMenu(Player player) {
        if (specializationManager == null || !specializationManager.isEnabled()) {
            player.sendMessage(messages.getMessage("spec-disabled", true));
            return;
        }
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("spec-title"));
        fillChrome54(inv);

        SpecializationManager.Spec current = specializationManager.get(player.getUniqueId());
        SpecializationManager.Spec[] specs = SpecializationManager.Spec.values();
        int[] slots = {20, 22, 24};
        for (int i = 0; i < specs.length && i < slots.length; i++) {
            SpecializationManager.Spec spec = specs[i];
            String key = spec.configKey();
            Material mat = switch (spec) {
                case RODSMITH -> Material.FISHING_ROD;
                case BAITMASTER -> Material.TRIPWIRE_HOOK;
                case ARTISAN -> Material.EXPERIENCE_BOTTLE;
            };
            boolean active = spec == current;
            ItemStack icon = new ItemStack(mat);
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) continue;
            meta.displayName(messages.getMessage("spec-" + key + "-name"));
            List<Component> lore = new ArrayList<>();
            lore.add(messages.getMessage("spec-" + key + "-desc-1"));
            lore.add(messages.getMessage("spec-" + key + "-desc-2"));
            lore.add(Component.empty());
            if (active) {
                lore.add(messages.getMessage("spec-current-line"));
            } else if (current == null) {
                lore.add(messages.getMessage("spec-select-free-line"));
            } else {
                lore.add(messages.getMessage("spec-switch-cost-line", Map.of(
                        "%cost%", String.format(Locale.US, "%.2f", specializationManager.getSwitchCost()))));
            }
            lore.add(messages.getMessage("spec-click-hint"));
            meta.lore(lore);
            if (active) {
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "spec_select");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, key);
            GuiIconPack.apply(plugin, icon, meta, "spec_" + key);
            icon.setItemMeta(meta);
            inv.setItem(slots[i], icon);
        }

        renderActionBar54(inv, player, "spec", null, 0, 1, false, false, null);
        openGui(player, inv);
    }

    public void handleSpecializationSelect(Player player, String specKey) {
        if (specializationManager == null || !specializationManager.isEnabled()) {
            player.sendMessage(messages.getMessage("spec-disabled", true));
            return;
        }
        SpecializationManager.Spec spec = SpecializationManager.Spec.parse(specKey);
        if (spec == null) {
            player.sendMessage(messages.getMessage("spec-invalid", true));
            return;
        }
        String err = specializationManager.select(player, spec);
        if (err != null) {
            player.sendMessage(messages.getMessage(err, true));
            if ("spec-insufficient-funds".equals(err)) {
                Map<String, String> ph = new HashMap<>();
                ph.put("%cost%", String.format(Locale.US, "%.2f", specializationManager.getSwitchCost()));
                ph.put("%balance%", String.format(Locale.US, "%.2f", fishApi.getBalance(player.getUniqueId())));
                player.sendMessage(messages.getMessage("spec-insufficient-funds-detail", true, ph));
            }
            return;
        }
        Map<String, String> ph = new HashMap<>();
        ph.put("%spec%", messages.getPlainMessage("spec-" + spec.configKey() + "-name"));
        player.sendMessage(messages.getMessage("spec-selected", true, ph));
        try {
            player.playSound(player, Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
        } catch (Throwable ignored) {
        }
        openSpecializationsMenu(player);
    }

    // =====================================================================
    //  v1.3.0 — RESEARCH / RECIPE TREE GUI
    // =====================================================================

    public void openResearchList(Player player) {
        openResearchList(player, 0);
    }

    public void openResearchList(Player player, int page) {
        if (researchManager == null || !researchManager.isEnabled()) {
            player.sendMessage(messages.getMessage("research-disabled", true));
            return;
        }
        List<CraftRecipe> all = fishApi.getCraftingRecipes();
        if (all == null) all = List.of();
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("research-title"));
        fillChrome54(inv);

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, all.size());
        UUID uuid = player.getUniqueId();
        List<ItemStack> icons = new ArrayList<>();
        for (int i = start; i < end; i++) {
            CraftRecipe recipe = all.get(i);
            if (recipe == null) continue;
            ItemStack icon = recipe.resultItem() != null
                    ? recipe.resultItem().clone() : new ItemStack(Material.PAPER);
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) continue;
            List<Component> lore = new ArrayList<>(meta.lore() != null ? meta.lore() : List.of());
            lore.add(Component.empty());
            boolean discovered = discoveryManager != null && discoveryManager.isEnabled()
                    && discoveryManager.hasDiscovered(uuid, recipe.id());
            lore.add(messages.getMessage(discovered
                    ? "research-list-discovered" : "research-list-undiscovered"));
            if (attributesManager != null && attributesManager.hasSteps(recipe.id())) {
                int total = attributesManager.getSteps(recipe.id()).size();
                int current = multiStepManager != null && multiStepManager.isEnabled()
                        ? Math.min(total, multiStepManager.getCurrentStep(uuid, recipe.id())) : 0;
                lore.add(messages.getMessage("research-list-steps", Map.of(
                        "%current%", String.valueOf(current), "%total%", String.valueOf(total))));
            }
            if (attributesManager != null && attributesManager.hasUnlockConditions(recipe.id())) {
                List<String> conds = attributesManager.getUnlockConditions(recipe.id());
                int ok = countSatisfiedConditions(uuid, conds);
                lore.add(messages.getMessage(ok >= conds.size()
                        ? "research-list-conditions-ok" : "research-list-conditions-locked",
                        Map.of("%ok%", String.valueOf(ok), "%total%", String.valueOf(conds.size()))));
            }
            if (researchManager.isTracked(uuid, recipe.id())) {
                lore.add(messages.getMessage("research-list-tracked"));
            }
            lore.add(messages.getMessage("research-list-click-lore"));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "research_open");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, recipe.id());
            icon.setItemMeta(meta);
            icons.add(icon);
        }
        populateContent(inv, icons);
        renderActionBar54(inv, player, MENU_RESEARCH, null, page, totalPages, false, false, null);
        openGui(player, inv);
    }

    private int countSatisfiedConditions(UUID uuid, List<String> conditions) {
        if (conditions == null || unlockChecker == null) return conditions == null ? 0 : conditions.size();
        int ok = 0;
        for (String cond : conditions) {
            if (unlockChecker.isSatisfied(uuid, cond)) ok++;
        }
        return ok;
    }

    /** Open the visual dependency-tree detail screen for one recipe. */
    public void openResearchTree(Player player, String recipeId) {
        if (researchManager == null || !researchManager.isEnabled()) {
            player.sendMessage(messages.getMessage("research-disabled", true));
            return;
        }
        CraftRecipe recipe = fishApi.getCraftingRecipe(recipeId);
        if (recipe == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }
        UUID uuid = player.getUniqueId();
        List<String> steps = attributesManager != null ? attributesManager.getSteps(recipe.id()) : List.of();
        int completed = (multiStepManager != null && multiStepManager.isEnabled() && multiStepManager.hasSteps(recipe.id()))
                ? multiStepManager.getCurrentStep(uuid, recipe.id()) : 0;
        if (multiStepManager != null && multiStepManager.isEnabled() && multiStepManager.hasSteps(recipe.id())) {
            multiStepManager.ensureTracking(uuid, recipe.id());
        }
        boolean discovered = discoveryManager != null && discoveryManager.isEnabled()
                && discoveryManager.hasDiscovered(uuid, recipe.id());
        boolean tracked = researchManager.isTracked(uuid, recipe.id());

        Map<String, String> titlePh = new HashMap<>();
        titlePh.put("%recipe%", recipe.id());
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("research-tree-title", titlePh));
        fillChrome54(inv);

        // ─── Root recipe (slot 4) ───
        ItemStack root = recipe.resultItem() != null
                ? recipe.resultItem().clone() : new ItemStack(Material.PAPER);
        ItemMeta rm = root.getItemMeta();
        if (rm != null) {
            List<Component> lore = new ArrayList<>(rm.lore() != null ? rm.lore() : List.of());
            lore.add(Component.empty());
            lore.add(messages.getMessage("research-root-lore"));
            lore.add(messages.getMessage(discovered
                    ? "research-status-discovered" : "research-status-undiscovered"));
            if (!steps.isEmpty()) {
                Map<String, String> ph = new HashMap<>();
                ph.put("%current%", String.valueOf(Math.min(completed, steps.size())));
                ph.put("%total%", String.valueOf(steps.size()));
                lore.add(messages.getMessage("research-tree-steps-progress", ph));
            }
            if (tracked) lore.add(messages.getMessage("research-list-tracked"));
            lore.add(messages.getMessage("research-tree-node-hint"));
            rm.lore(lore);
            rm.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "recipe");
            rm.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, recipe.id());
            root.setItemMeta(rm);
        }
        inv.setItem(4, root);

        // ─── Prerequisite steps (slots 10..16) ───
        if (steps.isEmpty()) {
            ItemStack noSteps = createButton(Material.PAPER, "research-tree-no-steps-name",
                    List.of("research-tree-no-steps-lore"), "none", "none");
            noSteps = withIcon(noSteps, "research_no_node");
            inv.setItem(13, noSteps);
        } else {
            int max = Math.min(steps.size(), 7);
            for (int i = 0; i < max; i++) {
                String stepId = steps.get(i);
                CraftRecipe stepRecipe = fishApi.getCraftingRecipe(stepId);
                ItemStack stepIcon = stepRecipe != null && stepRecipe.resultItem() != null
                        ? stepRecipe.resultItem().clone() : new ItemStack(Material.PAPER);
                ItemMeta sm = stepIcon.getItemMeta();
                if (sm == null) continue;
                List<Component> lore = new ArrayList<>(sm.lore() != null ? sm.lore() : List.of());
                lore.add(Component.empty());
                Map<String, String> ph = new HashMap<>();
                ph.put("%step%", String.valueOf(i + 1));
                ph.put("%total%", String.valueOf(steps.size()));
                ph.put("%recipe%", stepId);
                lore.add(messages.getMessage("research-tree-step-line", ph));
                lore.add(messages.getMessage(i < completed
                        ? "research-tree-step-done" : "research-tree-step-pending"));
                lore.add(messages.getMessage("research-tree-node-hint"));
                sm.lore(lore);
                sm.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "research_open");
                sm.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, stepId);
                stepIcon.setItemMeta(sm);
                inv.setItem(10 + i, stepIcon);
            }
        }

        // ─── Unlock conditions (slots 19..25) ───
        List<String> conditions = attributesManager != null
                ? attributesManager.getUnlockConditions(recipe.id()) : List.of();
        if (conditions.isEmpty()) {
            ItemStack noConds = createButton(Material.PAPER, "research-tree-no-conditions-name",
                    List.of("research-tree-no-conditions-lore"), "none", "none");
            noConds = withIcon(noConds, "research_no_node");
            inv.setItem(22, noConds);
        } else {
            int max = Math.min(conditions.size(), 7);
            for (int i = 0; i < max; i++) {
                String cond = conditions.get(i);
                boolean met = unlockChecker != null ? unlockChecker.isSatisfied(uuid, cond) : true;
                ItemStack cIcon = new ItemStack(met ? Material.LIME_DYE : Material.RED_DYE);
                ItemMeta cm = cIcon.getItemMeta();
                if (cm == null) continue;
                cm.displayName(formatUnlockCondition(cond));
                cm.lore(List.of(messages.getMessage(met
                        ? "research-tree-condition-met" : "research-tree-condition-unmet")));
                cm.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
                cm.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
                GuiIconPack.apply(plugin, cIcon, cm, met ? "research_cond_met" : "research_cond_unmet");
                cIcon.setItemMeta(cm);
                inv.setItem(19 + i, cIcon);
            }
        }

        // ─── Action bar + side slots ───
        renderActionBar54(inv, player, MENU_RESEARCH, null, 0, 1, false, false, null);
        // Centre back button returns to the research list.
        String backMat = plugin.getConfig().getString("gui.buttons.back", "BARRIER");
        inv.setItem(slotBackClose, createButton(parseMaterial(backMat, Material.BARRIER),
                "research-back-name", List.of("research-back-lore"), "open_research", "none"));
        // Tracking toggle (slot 45)
        inv.setItem(slotInfoLeft, createButton(tracked ? Material.LIME_DYE : Material.GRAY_DYE,
                tracked ? "research-track-on-name" : "research-track-off-name",
                List.of("research-track-lore"), "research_track", recipe.id()));
        // Discovery summary (slot 53)
        ItemStack discInfo = new ItemStack(Material.BOOK);
        ItemMeta dm = discInfo.getItemMeta();
        if (dm != null) {
            dm.displayName(messages.getMessage("research-discovery-name"));
            List<Component> lore = new ArrayList<>();
            lore.add(messages.getMessage(discovered
                    ? "research-status-discovered" : "research-status-undiscovered"));
            if (discoveryManager != null && discoveryManager.isEnabled()) {
                lore.add(messages.getMessage("research-discovery-count", Map.of(
                        "%count%", String.valueOf(discoveryManager.getDiscoveredCount(uuid)),
                        "%total%", String.valueOf(allRecipeCount()))));
            }
            dm.lore(lore);
            dm.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            dm.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            GuiIconPack.apply(plugin, discInfo, dm, "research_discovery");
            discInfo.setItemMeta(dm);
        }
        inv.setItem(slotInfoRight, discInfo);

        openGui(player, inv);
    }

    private int allRecipeCount() {
        List<CraftRecipe> all = fishApi.getCraftingRecipes();
        return all == null ? 0 : all.size();
    }

    public void handleResearchTrack(Player player, String recipeId) {
        if (researchManager == null || !researchManager.isEnabled()) {
            player.sendMessage(messages.getMessage("research-disabled", true));
            return;
        }
        boolean now = researchManager.toggleTracked(player.getUniqueId(), recipeId);
        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", recipeId);
        player.sendMessage(messages.getMessage(now ? "research-tracked" : "research-untracked", true, ph));
        openResearchTree(player, recipeId);
    }

    // =====================================================================
    //  v1.4.0 — CRAFTING SEASONS / LEADERBOARDS
    // =====================================================================

    private static String formatCountdown(long totalSeconds) {
        if (totalSeconds < 0) totalSeconds = 0;
        long d = totalSeconds / 86400;
        long h = (totalSeconds % 86400) / 3600;
        long m = (totalSeconds % 3600) / 60;
        long sec = totalSeconds % 60;
        if (d > 0) return d + "d " + h + "h " + m + "m";
        if (h > 0) return h + "h " + m + "m";
        if (m > 0) return m + "m " + sec + "s";
        return sec + "s";
    }

    private static String nextMetric(String metric) {
        if ("xp".equals(metric)) return "crafts";
        if ("crafts".equals(metric)) return "criticals";
        return "xp";
    }

    public void openSeasonsMenu(Player player) {
        if (seasonManager == null || !seasonManager.isEnabled()) {
            player.sendMessage(messages.getMessage("seasons-disabled", true));
            return;
        }
        UUID uuid = player.getUniqueId();
        String metric = seasonMetricByPlayer.computeIfAbsent(uuid, k -> seasonManager.getRankingMetric());
        String season = seasonManager.getSeasonKey() == null ? "?" : seasonManager.getSeasonKey();
        int limit = Math.max(1, Math.min(getContentSlotsPerPage(),
                plugin.getConfig().getInt("seasons.leaderboard-top", 10)));

        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("seasons-title", Map.of("%season%", season)));
        fillChrome54(inv);

        List<UUID> top = seasonManager.getTopUuids(metric, limit);
        List<ItemStack> icons = new ArrayList<>();
        int rank = 1;
        for (UUID target : top) {
            SeasonManager.SeasonStats ss = seasonManager.getStats(target);
            int value = seasonManager.getValue(ss, metric);
            if (value <= 0) continue;
            org.bukkit.OfflinePlayer offline = Bukkit.getOfflinePlayer(target);
            String name = offline.getName();
            if (name == null) name = target.toString().substring(0, 8);

            ItemStack icon = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta meta = icon.getItemMeta();
            if (meta instanceof org.bukkit.inventory.meta.SkullMeta skull) {
                skull.setOwningPlayer(offline);
                meta = skull;
            }
            if (meta == null) continue;
            Map<String, String> namePh = new HashMap<>();
            namePh.put("%rank%", String.valueOf(rank));
            namePh.put("%player%", name);
            meta.displayName(messages.getMessage("seasons-entry-name", namePh));

            List<Component> lore = new ArrayList<>();
            String metricLabel = messages.getPlainMessage("seasons-metric-" + metric);
            lore.add(messages.getMessage("seasons-entry-metric-line", Map.of(
                    "%metric%", metricLabel, "%value%", String.valueOf(value))));
            lore.add(messages.getMessage("seasons-entry-xp", Map.of("%xp%", String.valueOf(ss.xp))));
            lore.add(messages.getMessage("seasons-entry-crafts", Map.of("%crafts%", String.valueOf(ss.crafts))));
            lore.add(messages.getMessage("seasons-entry-criticals", Map.of("%criticals%", String.valueOf(ss.criticals))));
            if (target.equals(uuid)) lore.add(messages.getMessage("seasons-entry-you"));
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            icon.setItemMeta(meta);
            icons.add(icon);
            rank++;
        }

        if (icons.isEmpty()) {
            inv.setItem(22, withIcon(createButton(Material.PAPER, "seasons-empty-name",
                    List.of("seasons-empty-lore"), "none", "none"), "seasons_empty"));
        } else {
            populateContent(inv, icons);
        }

        // slot 45: metric cycle button
        String metricLabel = messages.getPlainMessage("seasons-metric-" + metric);
        inv.setItem(slotInfoLeft, createButton(Material.COMPASS, "seasons-metric-btn-name",
                List.of("seasons-metric-btn-lore"), "seasons_metric",
                Map.of("%metric%", metricLabel), "none"));

        // slot 53: season info + personal stats
        ItemStack info = new ItemStack(Material.CLOCK);
        ItemMeta infoMeta = info.getItemMeta();
        if (infoMeta != null) {
            infoMeta.displayName(messages.getMessage("seasons-info-name"));
            SeasonManager.SeasonStats mine = seasonManager.getStats(uuid);
            int myRank = seasonManager.getPlayerRank(uuid, metric);
            List<Component> lore = new ArrayList<>();
            lore.add(messages.getMessage("seasons-info-season", Map.of("%season%", season)));
            lore.add(messages.getMessage("seasons-info-mode", Map.of("%mode%",
                    messages.getPlainMessage("seasons-mode-" + seasonManager.getMode()))));
            lore.add(messages.getMessage("seasons-info-time-left", Map.of("%time%",
                    formatCountdown(seasonManager.getSecondsUntilReset()))));
            lore.add(Component.empty());
            lore.add(messages.getMessage("seasons-info-your-rank", Map.of("%rank%",
                    myRank <= 0 ? "-" : String.valueOf(myRank))));
            lore.add(messages.getMessage("seasons-info-your-xp", Map.of("%xp%", String.valueOf(mine.xp))));
            lore.add(messages.getMessage("seasons-info-your-crafts", Map.of("%crafts%", String.valueOf(mine.crafts))));
            lore.add(messages.getMessage("seasons-info-your-criticals", Map.of("%criticals%", String.valueOf(mine.criticals))));
            infoMeta.lore(lore);
            infoMeta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            infoMeta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            GuiIconPack.apply(plugin, info, infoMeta, "seasons");
            info.setItemMeta(infoMeta);
        }
        inv.setItem(slotInfoRight, info);

        renderActionBar54(inv, player, MENU_SEASONS, null, 0, 1, false, false, null);
        openGui(player, inv);
    }

    public void setSeasonMetric(Player player, String metric) {
        if (player == null || metric == null) return;
        String m = metric.trim().toLowerCase(Locale.ROOT);
        if (m.equals("xp") || m.equals("crafts") || m.equals("criticals")) {
            seasonMetricByPlayer.put(player.getUniqueId(), m);
        }
    }

    public void handleSeasonMetricCycle(Player player) {
        if (seasonManager == null || !seasonManager.isEnabled()) {
            player.sendMessage(messages.getMessage("seasons-disabled", true));
            return;
        }
        UUID uuid = player.getUniqueId();
        String current = seasonMetricByPlayer.computeIfAbsent(uuid, k -> seasonManager.getRankingMetric());
        String next = nextMetric(current);
        seasonMetricByPlayer.put(uuid, next);
        player.sendMessage(messages.getMessage("seasons-metric-changed", true,
                Map.of("%metric%", messages.getPlainMessage("seasons-metric-" + next))));
        openSeasonsMenu(player);
    }

    // =====================================================================
    //  v1.4.0 — PLAYER COMMISSION BOARD
    // =====================================================================

    private int getContentSlotsPerPage() {
        return contentSlotsPerPage;
    }

    public void openCommissionsMenu(Player player) {
        openCommissionsMenu(player, 0);
    }

    public void openCommissionsMenu(Player player, int page) {
        if (commissionManager == null || !commissionManager.isEnabled()) {
            player.sendMessage(messages.getMessage("commissions-disabled", true));
            return;
        }
        List<CommissionManager.Commission> all = commissionManager.getAll();
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("commissions-title", Map.of("%count%", String.valueOf(all.size()))));
        fillChrome54(inv);

        if (all.isEmpty()) {
            inv.setItem(22, withIcon(createButton(Material.PAPER, "commissions-empty-name",
                    List.of("commissions-empty-lore"), "none", "none"), "commissions_empty"));
            renderActionBar54(inv, player, MENU_COMMISSIONS, null, 0, 1, false, false, null);
            openGui(player, inv);
            return;
        }

        int itemsPerPage = getItemsPerPage();
        int totalPages = Math.max(1, (int) Math.ceil((double) all.size() / itemsPerPage));
        if (page < 0) page = 0;
        if (page >= totalPages) page = totalPages - 1;
        int start = page * itemsPerPage;
        int end = Math.min(start + itemsPerPage, all.size());
        long now = System.currentTimeMillis();
        UUID viewer = player.getUniqueId();

        List<ItemStack> icons = new ArrayList<>();
        for (int i = start; i < end; i++) {
            CommissionManager.Commission c = all.get(i);
            CraftRecipe recipe = fishApi.getCraftingRecipe(c.recipeId);
            ItemStack icon = recipe != null && recipe.resultItem() != null
                    ? recipe.resultItem().clone() : new ItemStack(Material.PAPER);
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) continue;

            List<Component> lore = new ArrayList<>(meta.lore() != null ? meta.lore() : List.of());
            lore.add(Component.empty());
            lore.add(messages.getMessage("commissions-card-poster", Map.of("%poster%", c.posterName)));
            lore.add(messages.getMessage("commissions-card-count", Map.of(
                    "%count%", String.valueOf(c.count), "%recipe%", c.recipeId)));
            lore.add(messages.getMessage("commissions-card-reward", Map.of(
                    "%reward%", String.format(Locale.US, "%.2f", c.reward),
                    "%payout%", String.format(Locale.US, "%.2f", commissionManager.getPayout(c.reward)))));
            if (c.claimedBy != null) {
                lore.add(messages.getMessage("commissions-card-progress", Map.of(
                        "%progress%", String.valueOf(Math.min(c.progress, c.count)),
                        "%count%", String.valueOf(c.count))));
            }
            boolean isPoster = viewer.equals(c.posterUuid);
            boolean isClaimer = viewer.equals(c.claimedBy);
            if (isPoster) {
                lore.add(messages.getMessage("commissions-status-poster"));
                if (c.claimedBy == null) lore.add(messages.getMessage("commissions-hint-cancel"));
                else lore.add(messages.getMessage("commissions-status-claimed-by",
                        Map.of("%player%", c.claimedByName == null ? "???" : c.claimedByName)));
            } else if (isClaimer) {
                lore.add(messages.getMessage("commissions-status-yours"));
                lore.add(messages.getMessage("commissions-hint-abandon"));
            } else if (c.claimedBy == null) {
                lore.add(messages.getMessage("commissions-status-open"));
                lore.add(messages.getMessage("commissions-hint-claim"));
            } else {
                lore.add(messages.getMessage("commissions-status-claimed-by",
                        Map.of("%player%", c.claimedByName == null ? "???" : c.claimedByName)));
            }
            long remaining = Math.max(0L, (c.expiresAt - now) / 1000L);
            lore.add(messages.getMessage("commissions-card-expires", Map.of("%time%", formatCountdown(remaining))));

            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "commission_click");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, c.id.toString());
            icon.setItemMeta(meta);
            icons.add(icon);
        }
        populateContent(inv, icons);
        renderActionBar54(inv, player, MENU_COMMISSIONS, null, page, totalPages, false, false, null);
        openGui(player, inv);
    }

    public void handleCommissionClick(Player player, String idStr) {
        if (commissionManager == null || !commissionManager.isEnabled()) {
            player.sendMessage(messages.getMessage("commissions-disabled", true));
            return;
        }
        UUID id;
        try {
            id = UUID.fromString(idStr);
        } catch (Exception e) {
            player.sendMessage(messages.getMessage("commissions-not-found", true));
            return;
        }
        CommissionManager.Commission c = commissionManager.get(id);
        if (c == null) {
            player.sendMessage(messages.getMessage("commissions-not-found", true));
            openCommissionsMenu(player, 0);
            return;
        }
        UUID viewer = player.getUniqueId();
        String err;
        if (viewer.equals(c.posterUuid)) {
            err = commissionManager.cancel(player, id);
            if (err == null) {
                player.sendMessage(messages.getMessage("commissions-cancelled", true,
                        Map.of("%reward%", String.format(Locale.US, "%.2f", c.reward))));
            } else {
                player.sendMessage(messages.getMessage(err, true));
            }
        } else if (viewer.equals(c.claimedBy)) {
            err = commissionManager.abandon(player, id);
            player.sendMessage(messages.getMessage(err == null ? "commissions-abandoned" : err, true));
        } else if (c.claimedBy == null) {
            err = commissionManager.claim(player, id);
            if (err == null) {
                player.sendMessage(messages.getMessage("commissions-claimed", true, Map.of(
                        "%recipe%", c.recipeId,
                        "%count%", String.valueOf(c.count),
                        "%payout%", String.format(Locale.US, "%.2f", commissionManager.getPayout(c.reward)))));
            } else {
                player.sendMessage(messages.getMessage(err, true));
            }
        } else {
            player.sendMessage(messages.getMessage("commissions-already-claimed", true));
        }
        openCommissionsMenu(player, 0);
    }

    // =====================================================================
    //  v1.4.0 — SCHEDULED CRAFTING EVENTS
    // =====================================================================

    public void openEventsMenu(Player player) {
        if (craftingEventManager == null || !craftingEventManager.isEnabled()) {
            player.sendMessage(messages.getMessage("events-disabled", true));
            return;
        }
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.MAIN),
                54,
                messages.getMessage("events-title"));
        fillChrome54(inv);

        long now = System.currentTimeMillis();
        List<CraftingEventManager.EventDef> defs = craftingEventManager.getEvents();
        List<ItemStack> icons = new ArrayList<>();
        for (CraftingEventManager.EventDef def : defs) {
            boolean active = craftingEventManager.isActive(def, now);
            ItemStack icon = new ItemStack(def.material);
            ItemMeta meta = icon.getItemMeta();
            if (meta == null) continue;
            meta.displayName(miniMessage.deserialize(def.displayName));
            List<Component> lore = new ArrayList<>();
            if (active) {
                lore.add(messages.getMessage("events-card-status-active", Map.of("%time%",
                        formatCountdown(craftingEventManager.getTimeUntilEndMillis(def, now) / 1000L))));
            } else {
                lore.add(messages.getMessage("events-card-status-upcoming", Map.of("%time%",
                        formatCountdown(craftingEventManager.getTimeUntilStartMillis(def, now) / 1000L))));
            }
            lore.add(messages.getMessage("events-card-duration", Map.of(
                    "%duration%", String.valueOf(def.durationMinutes),
                    "%interval%", String.valueOf(def.intervalMinutes))));
            if (def.xpBonusPercent > 0) {
                lore.add(messages.getMessage("events-card-xp",
                        Map.of("%percent%", formatPercent(def.xpBonusPercent))));
            }
            if (def.critBonus > 0) {
                lore.add(messages.getMessage("events-card-crit",
                        Map.of("%percent%", formatPercent(def.critBonus * 100.0))));
            }
            if (def.feeDiscountPercent > 0) {
                lore.add(messages.getMessage("events-card-fee",
                        Map.of("%percent%", formatPercent(def.feeDiscountPercent))));
            }
            if (def.blueprintDropChance > 0 && !def.blueprintPool.isEmpty()) {
                lore.add(messages.getMessage("events-card-blueprint",
                        Map.of("%chance%", formatPercent(def.blueprintDropChance * 100.0))));
            }
            meta.lore(lore);
            meta.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
            meta.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            if ("event_frenzy".equals(def.id)) {
                GuiIconPack.apply(plugin, icon, meta, "event_frenzy");
            } else if ("events".equals(def.id)) {
                GuiIconPack.apply(plugin, icon, meta, "events");
            }
            icon.setItemMeta(meta);
            icons.add(icon);
        }
        if (icons.isEmpty()) {
            inv.setItem(22, withIcon(createButton(Material.PAPER, "events-empty-name",
                    List.of("events-empty-lore"), "none", "none"), "events_empty"));
        } else {
            populateContent(inv, icons);
        }
        renderActionBar54(inv, player, "events", null, 0, 1, false, false, null);
        openGui(player, inv);
    }

    private static String formatPercent(double pct) {
        if (Math.abs(pct - Math.rint(pct)) < 0.0001) {
            return String.format(Locale.ROOT, "%.0f", pct);
        }
        return String.format(Locale.ROOT, "%.1f", pct);
    }
}
