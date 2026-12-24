package com.phoenix.craft.listener;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.gui.CraftingGUIHolder;
import com.phoenix.craft.gui.CraftingGUIManager;
import com.phoenix.craft.gui.PlayerGUIState;
import com.phoenix.craft.recipes.RecipeManager;
import com.phoenix.craft.table.CraftingTableManager;
import com.phoenix.craft.util.MessageManager;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * All PhoenixCraft GUI + chat interactions are captured here.
 *
 * <p>Faz 0.4.0: Added chat event handler for search input, plus
 * {@code cycle_filter}, {@code cycle_sort}, and {@code search} click actions.</p>
 */
public class CraftingListener implements Listener {

    private final PhoenixCraft plugin;
    private final CraftingGUIManager gui;
    private final PhoenixFishAPI fishApi;
    private final MessageManager messages;
    private final NamespacedKey actionKey;
    private final NamespacedKey valueKey;

    public CraftingListener(PhoenixCraft plugin, CraftingGUIManager gui,
                             PhoenixFishAPI fishApi, MessageManager messages) {
        this.plugin = plugin;
        this.gui = gui;
        this.fishApi = fishApi;
        this.messages = messages;
        this.actionKey = gui.getActionKey();
        this.valueKey = gui.getValueKey();
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        Inventory topInv = event.getView().getTopInventory();
        if (topInv == null) return;

        if (!(topInv.getHolder() instanceof CraftingGUIHolder holder)) return;

        // F2 — the 3x3 crafting table GUI has interactive grid slots.
        if (holder.getScreenType() == CraftingGUIHolder.ScreenType.TABLE) {
            handleTableClick(event, topInv);
            return;
        }

        // Always cancel — all other GUIs are pure view-only
        event.setCancelled(true);

        // Ignore clicks outside the top inventory (player inventory clicks)
        if (event.getClickedInventory() == null
                || !event.getClickedInventory().equals(topInv)) {
            return;
        }

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;

        ItemMeta meta = clicked.getItemMeta();
        String action = meta.getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
        if (action == null) return;

        if (!(event.getWhoClicked() instanceof Player player)) return;
        String value = meta.getPersistentDataContainer().get(valueKey, PersistentDataType.STRING);

        // Detect shift-click for bulk crafting
        boolean shiftClick = event.getClick() != null && event.getClick().isShiftClick();
        boolean rightClick = event.getClick() != null && event.getClick().isRightClick();

        switch (action) {
            case "main" -> gui.openMainMenu(player);
            case "category" -> {
                if (value != null) gui.openCategoryMenu(player, value, 0);
            }
            case "page" -> {
                // Legacy category-page action — kept for backward compat
                // with any third-party plugins that built buttons using
                // the old PDC format. v1.1.0 buttons now emit paginate_prev
                // / paginate_next instead.
                if (value != null) {
                    String[] parts = value.split(":", 2);
                    if (parts.length == 2) {
                        try {
                            int page = Integer.parseInt(parts[1]);
                            gui.openCategoryMenu(player, parts[0], page);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
            // v1.1.0 — generic pagination actions.
            //   value format: "menuType:context:pageNumber"
            //   menuType ∈ {category, recipes, achievements, blackmarket, search, favorites}
            //   context    = category id (for "category") or empty
            case "paginate_prev", "paginate_next" -> handlePaginate(action, player, value);
            case "recipe" -> {
                if (value != null) gui.openRecipeDetail(player, value);
            }
            case "craft" -> {
                if (value != null) gui.handleCraftClick(player, value, shiftClick, false, false);
            }
            case "craft_and_close" -> {
                if (value != null) gui.handleCraftClick(player, value, shiftClick, true, false);
            }
            case "craft_max" -> {
                if (value != null) gui.handleCraftClick(player, value, false, false, true);
            }
            case "toggle_favorite" -> {
                // Favorite / Bookmark toggle on the recipe detail GUI.
                // value = recipe id. The handler updates PDC state, plays a
                // sound, refreshes only slot 51 in-place, and sends a chat
                // confirmation — no GUI close/reopen.
                if (value != null) gui.handleFavoriteToggle(player, value);
            }
            case "open_stats" -> gui.openStatsMenu(player);
            case "open_achievements" -> gui.openAchievementsMenu(player);
            case "open_recipes" -> gui.openRecipesMenu(player);
            case "open_favorites" -> gui.openFavoritesMenu(player);
            case "open_blackmarket" -> gui.openBlackMarketMenu(player);
            case "open_rental" -> {
                // Recipe rental — handled by CraftCommand; the GUI just shows
                // a hint telling the player to use /pcraft rent for now.
                player.sendMessage(messages.getMessage("rental-usage", true));
            }
            case "queue_add" -> {
                if (value != null) gui.handleQueueAdd(player, value, 1);
            }
            case "batch_preview" -> {
                if (value != null) gui.openBatchPreview(player, value);
            }
            case "batch_confirm" -> {
                if (value != null) {
                    int sep = value.lastIndexOf(':');
                    if (sep > 0) {
                        String id = value.substring(0, sep);
                        int count = 1;
                        try {
                            count = Integer.parseInt(value.substring(sep + 1));
                        } catch (NumberFormatException ignored) {
                        }
                        gui.handleBatchConfirm(player, id, count);
                    }
                }
            }
            case "open_table" -> gui.openCraftingTable(player);
            case "open_queue" -> gui.openQueueMenu(player);
            case "open_coop" -> gui.openCoopHelp(player);
            case "blackmarket_purchase" -> {
                // value format: "recipeId:price" — split on the LAST colon so
                // recipe ids containing ':' are not truncated. The handler
                // re-reads the authoritative price from BlackMarketManager.
                if (value != null) {
                    int sep = value.lastIndexOf(':');
                    if (sep > 0) {
                        String recipeId = value.substring(0, sep);
                        double price = 0.0;
                        try {
                            price = Double.parseDouble(value.substring(sep + 1));
                        } catch (NumberFormatException ignored) {
                        }
                        gui.handleBlackMarketPurchase(player, recipeId, price);
                    }
                }
            }
            case "search" -> {
                // value = category (e.g. "rod" or "bait"), or "all"
                gui.startSearchInput(player, value);
            }
            case "cycle_filter" -> {
                handleCycleFilter(player, value);
            }
            case "cycle_sort" -> {
                handleCycleSort(player, value);
            }
            case "craft_disabled" -> {
                player.playSound(player, org.bukkit.Sound.ENTITY_VILLAGER_NO, 0.5f, 1.0f);
            }
            case "back_to_category" -> {
                if (value != null && !value.isEmpty() && !"none".equals(value)) {
                    gui.openCategoryMenu(player, value, 0);
                } else {
                    gui.openMainMenu(player);
                }
            }
            // ─── v1.3.0 — Artisan Board / Specializations / Research / Queue / Table QoL ───
            case "open_orders" -> gui.openOrdersMenu(player);
            case "artisan_claim" -> {
                if (value != null) gui.handleOrderClaim(player, value);
            }
            case "open_specializations" -> gui.openSpecializationsMenu(player);
            case "spec_select" -> {
                if (value != null) gui.handleSpecializationSelect(player, value);
            }
            case "open_research" -> gui.openResearchList(player, 0);
            case "research_open" -> {
                if (value != null) gui.openResearchTree(player, value);
            }
            case "research_track" -> {
                if (value != null) gui.handleResearchTrack(player, value);
            }
            case "queue_toggle_pause" -> gui.handleQueueTogglePause(player);
            case "queue_toggle_repeat" -> gui.handleQueueToggleRepeat(player);
            case "queue_entry_click" -> {
                if (value != null) {
                    try {
                        gui.handleQueueEntryClick(player, Integer.parseInt(value), shiftClick, rightClick);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            case "table_pick" -> {
                if (value != null) gui.handleTablePick(player, value);
            }
            // ─── v1.4.0 — Seasons / Commissions / Crafting events ───
            case "open_seasons" -> gui.openSeasonsMenu(player);
            case "seasons_metric" -> gui.handleSeasonMetricCycle(player);
            case "open_commissions" -> gui.openCommissionsMenu(player);
            case "commission_click" -> {
                if (value != null) gui.handleCommissionClick(player, value);
            }
            case "open_events" -> gui.openEventsMenu(player);
            case "close" -> player.closeInventory();
            case "none" -> { /* informational item, do nothing */ }
            default -> { /* unknown action, ignore */ }
        }
    }

    /**
     * v1.1.0 — Generic pagination handler. Parses the menu-type / context /
     * page-number triplet from the button's PDC value and dispatches to the
     * matching openXMenu(player, page) method.
     *
     * <p>Value format: {@code "menuType:context:pageNumber"} where
     * {@code context} may be empty (e.g. for non-category menus).</p>
     */
    private void handlePaginate(String action, Player player, String value) {
        if (value == null) return;
        // Split into 3 parts — the context itself may contain ':' for some
        // menus (e.g. blackmarket uses recipeId:price in a different action,
        // but never inside paginate_*). For paginate, context is either
        // empty or a single segment (category id). Split with limit 3.
        String[] parts = value.split(":", 3);
        if (parts.length < 3) return;
        String menuType = parts[0];
        String context = parts[1];
        int page;
        try {
            page = Integer.parseInt(parts[2]);
        } catch (NumberFormatException ignored) {
            return;
        }
        switch (menuType) {
            case "category" -> gui.openCategoryMenu(player, context, page);
            case "recipes" -> gui.openRecipesMenu(player, page);
            case "achievements" -> gui.openAchievementsMenu(player, page);
            case "blackmarket" -> gui.openBlackMarketMenu(player, page);
            case "favorites" -> gui.openFavoritesMenu(player, page);
            case "search" -> gui.openSearchPage(player, page);
            case "queue" -> gui.openQueueMenu(player, page);
            case "research" -> gui.openResearchList(player, page);
            case "orders" -> gui.openOrdersMenu(player, page);
            case "commissions" -> gui.openCommissionsMenu(player, page);
            case "table_picker" -> gui.openTablePicker(player, page);
            default -> { /* unknown menu type, ignore */ }
        }
    }

    /**
     * Faz 0.4.0: Handle filter mode cycling. The {@code value} parameter
     * carries the category the player is currently viewing (so we can
     * reopen the same category after cycling).
     */
    private void handleCycleFilter(Player player, String category) {
        PlayerGUIState state = gui.getPlayerState();
        // Build available modes from config
        List<PlayerGUIState.FilterMode> availableModes = new ArrayList<>();
        for (String s : plugin.getConfig().getStringList("filters.modes")) {
            try {
                availableModes.add(PlayerGUIState.FilterMode.valueOf(s.toLowerCase(Locale.ROOT).toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (availableModes.isEmpty()) {
            availableModes.add(PlayerGUIState.FilterMode.ALL);
        }

        state.cycleFilterMode(player.getUniqueId(), availableModes);

        // Reopen the current category menu (page 0 — list may have changed)
        if (category != null && !"none".equals(category)) {
            gui.openCategoryMenu(player, category, 0);
        }
    }

    /**
     * Faz 0.4.0: Handle sort mode cycling.
     */
    private void handleCycleSort(Player player, String category) {
        PlayerGUIState state = gui.getPlayerState();
        List<PlayerGUIState.SortMode> availableModes = new ArrayList<>();
        for (String s : plugin.getConfig().getStringList("sort.modes")) {
            try {
                availableModes.add(PlayerGUIState.SortMode.valueOf(s.toLowerCase(Locale.ROOT).toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (availableModes.isEmpty()) {
            availableModes.add(PlayerGUIState.SortMode.ID);
        }

        state.cycleSortMode(player.getUniqueId(), availableModes);

        if (category != null && !"none".equals(category)) {
            gui.openCategoryMenu(player, category, 0);
        }
    }

    /** Handle clicks inside the F2 crafting table GUI. */
    private void handleTableClick(InventoryClickEvent event, Inventory topInv) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        CraftingTableManager table = gui.getTableManager();
        if (table == null) {
            event.setCancelled(true);
            return;
        }
        Inventory clicked = event.getClickedInventory();
        if (clicked == null) {
            event.setCancelled(true);
            return;
        }
        if (clicked.equals(topInv)) {
            int rawSlot = event.getRawSlot();
            boolean shiftClick = event.getClick() != null && event.getClick().isShiftClick();
            for (int gridSlot : table.getGridSlots()) {
                if (gridSlot == rawSlot) {
                    // Grid slots behave like normal inventory slots so items
                    // can be placed/picked up. Shift-click is blocked so items
                    // never land in border/button slots.
                    event.setCancelled(event.isShiftClick());
                    // v1.3.0 — refresh the matching-recipe preview next tick.
                    plugin.getServer().getScheduler().runTask(plugin, () -> {
                        if (player.isOnline()) gui.updateTablePreview(player, topInv);
                    });
                    return;
                }
            }
            event.setCancelled(true);
            ItemStack clickedItem = event.getCurrentItem();
            if (clickedItem == null || !clickedItem.hasItemMeta()) return;
            ItemMeta meta = clickedItem.getItemMeta();
            if (meta == null) return;
            String action = meta.getPersistentDataContainer().get(actionKey, PersistentDataType.STRING);
            if (action == null) return;
            switch (action) {
                case "table_craft" -> gui.handleTableCraft(player, topInv, shiftClick);
                case "table_picker" -> gui.openTablePicker(player);
                case "table_autofill" -> gui.handleTableAutoFill(player, topInv);
                case "table_clear" -> gui.handleTableClear(player, topInv);
                case "close" -> player.closeInventory();
                default -> { /* informational slot */ }
            }
            return;
        }
        // Player inventory clicks: allow normal item movement; block shift-click
        // so ingredients are placed manually into the grid.
        event.setCancelled(event.isShiftClick());
    }

    /** Return leftover crafting-table grid items when the GUI closes. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof CraftingGUIHolder holder
                && holder.getScreenType() == CraftingGUIHolder.ScreenType.TABLE
                && event.getPlayer() instanceof Player player) {
            gui.returnTableItems(player, top);
        }
    }

    /**
     * v1.3.0 — restore PhoenixCraft's GUI snapshot after PhoenixFish's
     * ItemFixer (NORMAL priority) rewrote rod-based buttons/icons on open.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGuiOpen(InventoryOpenEvent event) {
        Inventory top = event.getInventory();
        if (top != null && top.getHolder() instanceof CraftingGUIHolder) {
            gui.restoreOpenSnapshot(top);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        Inventory topInv = event.getView().getTopInventory();
        if (topInv == null) return;
        if (topInv.getHolder() instanceof CraftingGUIHolder) {
            event.setCancelled(true);
        }
    }

    /**
     * Capture chat messages when a player is in search input mode.
     * The first message they type becomes the search query. Uses Paper's
     * AsyncChatEvent (the legacy AsyncPlayerChatEvent is deprecated and not
     * guaranteed to fire on modern Paper versions).
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        PlayerGUIState state = gui.getPlayerState();
        if (!state.isPendingSearch(player.getUniqueId())) {
            return;
        }

        // Cancel the chat message — we don't want it to broadcast
        event.setCancelled(true);

        String message = PlainTextComponentSerializer.plainText()
                .serialize(event.message()).trim();
        // Read category before clearing the pending state.
        String category = state.getPendingSearchCategory(player.getUniqueId());
        state.clearSearchInput(player.getUniqueId());

        // Handle cancel
        if ("cancel".equalsIgnoreCase(message)) {
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (player.isOnline()) {
                    player.sendMessage(messages.getMessage("search-cancelled", true));
                    gui.openMainMenu(player);
                }
            });
            return;
        }

        // Perform the search (sync — opens inventory)
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                gui.performSearch(player, message, category);
            }
        });
    }

    /**
     * Faz 0.5.0: Handle right-click of recipe book items.
     * When a player right-clicks while holding a recipe book, teach them
     * the recipe and consume the book.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRecipeBookUse(PlayerInteractEvent event) {
        RecipeManager recipeManager = plugin.getRecipeManager();
        if (recipeManager == null || !recipeManager.isEnabled()) return;
        if (event.getHand() == null) return;
        if (!event.getAction().isRightClick()) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir()) return;

        // Check if this is a recipe book via PDC
        String recipeId = recipeManager.getRecipeIdFromBook(item);
        if (recipeId == null) return;

        // Cancel the interact event so blocks aren't activated
        event.setCancelled(true);

        // Handle the book use (teaches recipe + consumes book)
        int before = item.getAmount();
        recipeManager.handleBookUse(player, item);
        // handleBookUse mutates the passed ItemStack; write the result back
        // explicitly so the consumed book is guaranteed to disappear from the
        // hand regardless of whether the event gave us a live inventory stack.
        if (item.getAmount() != before) {
            ItemStack updated = item.getAmount() > 0 ? item : null;
            if (event.getHand() == EquipmentSlot.HAND) {
                player.getInventory().setItemInMainHand(updated);
            } else {
                player.getInventory().setItemInOffHand(updated);
            }
        }
    }
}
