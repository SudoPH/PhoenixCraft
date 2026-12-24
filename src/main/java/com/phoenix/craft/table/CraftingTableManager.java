package com.phoenix.craft.table;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.gui.CraftingGUIHolder;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Custom crafting-table GUI (F2 + v1.3.0 QoL). A 3×3 grid (slots 11–13,
 * 20–22, 29–31) where the player physically places ingredients.
 *
 * <p>v1.3.0 QoL additions: live matching-recipe preview in the result slot,
 * recipe picker GUI, auto-fill / clear buttons and shift-click (repeat)
 * crafting.</p>
 *
 * @since 1.0.7 (feature #2)
 */
public class CraftingTableManager {

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final com.phoenix.craft.gui.CraftingGUIManager guiManager;
    private final org.bukkit.NamespacedKey actionKey;
    private final org.bukkit.NamespacedKey valueKey;
    private final Map<UUID, String> selectedRecipe = new ConcurrentHashMap<>();

    /** Slot indices of the 3×3 grid in the 54-slot inventory. */
    private static final int[] GRID_SLOTS = {11, 12, 13, 20, 21, 22, 29, 30, 31};
    private static final int CRAFT_BUTTON_SLOT = 23;
    private static final int RESULT_SLOT = 25;
    private static final int PICKER_SLOT = 15;
    private static final int AUTOFILL_SLOT = 24;
    private static final int CLEAR_SLOT = 33;
    private static final int CLOSE_SLOT = 49;

    public CraftingTableManager(PhoenixCraft plugin,
                                 Supplier<PhoenixFishAPI> fishApiSupplier,
                                 com.phoenix.craft.gui.CraftingGUIManager guiManager) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        this.guiManager = guiManager;
        this.actionKey = guiManager.getActionKey();
        this.valueKey = guiManager.getValueKey();
    }

    public void openTable(Player player) {
        Inventory inv = Bukkit.createInventory(
                new CraftingGUIHolder(CraftingGUIHolder.ScreenType.TABLE, "table", 0, null),
                54,
                plugin.getMessageManager().getMessage("crafting-table-title"));

        // Fill borders with gray panes.
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta pm = pane.getItemMeta();
        if (pm != null) { pm.displayName(Component.empty()); pane.setItemMeta(pm); }
        for (int i = 0; i < 54; i++) {
            int row = i / 9, col = i % 9;
            if (row == 0 || row == 5 || col == 0 || col == 8) inv.setItem(i, pane);
        }

        // Craft button (slot 23)
        ItemStack craftBtn = new ItemStack(Material.CRAFTING_TABLE);
        ItemMeta cm = craftBtn.getItemMeta();
        if (cm != null) {
            cm.displayName(msg("crafting-table-craft-name"));
            cm.lore(List.of(msg("crafting-table-craft-lore"), msg("crafting-table-shift-hint")));
            cm.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "table_craft");
            cm.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
            com.phoenix.craft.gui.GuiIconPack.applyByAction(plugin, craftBtn, cm, "table_craft", "none", null);
            craftBtn.setItemMeta(cm);
        }
        inv.setItem(CRAFT_BUTTON_SLOT, craftBtn);

        // v1.3.0 QoL buttons
        inv.setItem(PICKER_SLOT, button(Material.BOOK, "crafting-table-picker-name",
                List.of("crafting-table-picker-lore"), "table_picker"));
        inv.setItem(AUTOFILL_SLOT, button(Material.HOPPER, "crafting-table-autofill-name",
                List.of("crafting-table-autofill-lore"), "table_autofill"));
        inv.setItem(CLEAR_SLOT, button(Material.BUCKET, "crafting-table-clear-name",
                List.of("crafting-table-clear-lore"), "table_clear"));

        // Close button (slot 49)
        inv.setItem(CLOSE_SLOT, button(Material.BARRIER, "crafting-table-close-name",
                List.of(), "close"));

        updatePreview(player, inv);
        guiManager.openGui(player, inv);
    }

    private Component msg(String key) {
        return plugin.getMessageManager().getMessage(key);
    }

    private ItemStack button(Material mat, String nameKey, List<String> loreKeys,
                             String action) {
        ItemStack item = new ItemStack(mat);
        ItemMeta m = item.getItemMeta();
        if (m == null) return item;
        m.displayName(msg(nameKey));
        List<Component> lore = new ArrayList<>();
        for (String k : loreKeys) lore.add(msg(k));
        m.lore(lore);
        m.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, action);
        m.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
        com.phoenix.craft.gui.GuiIconPack.applyByAction(plugin, item, m, action, "none", null);
        item.setItemMeta(m);
        return item;
    }

    /**
     * v1.3.0 — refresh the result-preview slot with the currently matching
     * recipe (or an empty placeholder).
     */
    public void updatePreview(Player player, Inventory inv) {
        if (inv == null) return;
        CraftRecipe matched = player == null ? null : matchGrid(player, inv);
        if (matched != null && matched.resultItem() != null) {
            ItemStack icon = matched.resultItem().clone();
            ItemMeta m = icon.getItemMeta();
            if (m != null) {
                List<Component> lore = new ArrayList<>(m.lore() != null ? m.lore() : List.of());
                lore.add(Component.empty());
                lore.add(msg("crafting-table-preview-lore-1"));
                lore.add(msg("crafting-table-preview-lore-2"));
                m.lore(lore);
                m.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "table_craft");
                m.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
                icon.setItemMeta(m);
            }
            inv.setItem(RESULT_SLOT, icon);
            if (player != null && matched.id() != null) {
                selectedRecipe.put(player.getUniqueId(), matched.id().toLowerCase(Locale.ROOT));
            }
        } else {
            ItemStack empty = new ItemStack(Material.PAPER);
            ItemMeta em = empty.getItemMeta();
            if (em != null) {
                em.displayName(msg("crafting-table-result-name"));
                em.lore(List.of(msg("crafting-table-preview-empty")));
                em.getPersistentDataContainer().set(actionKey, PersistentDataType.STRING, "none");
                em.getPersistentDataContainer().set(valueKey, PersistentDataType.STRING, "none");
                com.phoenix.craft.gui.GuiIconPack.apply(plugin, empty, em, "table_empty");
                empty.setItemMeta(em);
            }
            inv.setItem(RESULT_SLOT, empty);
        }
    }

    public void setSelectedRecipe(UUID uuid, String recipeId) {
        if (uuid == null) return;
        if (recipeId == null || recipeId.isBlank()) selectedRecipe.remove(uuid);
        else selectedRecipe.put(uuid, recipeId.toLowerCase(Locale.ROOT));
    }

    public String getSelectedRecipe(UUID uuid) {
        return uuid == null ? null : selectedRecipe.get(uuid);
    }

    /**
     * v1.3.0 — auto-fill missing ingredients for a recipe from the player's
     * inventory into empty grid slots. Returns true when all ingredients for
     * the recipe ended up in the grid.
     */
    public boolean autoFill(Player player, Inventory inv, String recipeId) {
        if (player == null || inv == null || recipeId == null) return false;
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return false;
        CraftRecipe recipe = api.getCraftingRecipe(recipeId);
        if (recipe == null || recipe.ingredients() == null) return false;
        setSelectedRecipe(player.getUniqueId(), recipe.id());

        boolean complete = true;
        for (CraftRecipe.Ingredient ing : recipe.ingredients()) {
            if (ing == null || ing.item() == null) continue;
            int have = 0;
            for (int slot : GRID_SLOTS) {
                ItemStack g = inv.getItem(slot);
                if (matchesTypeCmd(g, ing.item())) have += g.getAmount();
            }
            int need = ing.amount() - have;
            if (need <= 0) continue;

            int taken = takeFromInventory(player, ing.item(), need);
            if (taken < need) complete = false;
            if (taken <= 0) continue;

            // Distribute the taken items into empty grid slots.
            int remaining = taken;
            for (int slot : GRID_SLOTS) {
                if (remaining <= 0) break;
                ItemStack existing = inv.getItem(slot);
                if (existing != null && !existing.getType().isAir()) continue;
                ItemStack stack = ing.item().clone();
                stack.setAmount(Math.min(remaining, stack.getMaxStackSize()));
                inv.setItem(slot, stack);
                remaining -= stack.getAmount();
            }
            if (remaining > 0) {
                // No room left in grid — return the overflow to the player.
                ItemStack back = ing.item().clone();
                back.setAmount(remaining);
                var overflow = player.getInventory().addItem(back);
                for (ItemStack left : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), left);
                }
                complete = false;
            }
        }
        updatePreview(player, inv);
        return complete;
    }

    /** Pull up to {@code want} matching items from player inventory (main then hotbar). */
    private int takeFromInventory(Player player, ItemStack template, int want) {
        int remaining = want;
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            int from = pass == 0 ? 9 : 0;
            int to = pass == 0 ? 35 : 8;
            for (int slot = from; slot <= to && remaining > 0; slot++) {
                ItemStack inv = player.getInventory().getItem(slot);
                if (!matchesTypeCmd(inv, template)) continue;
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
        return want - remaining;
    }

    /** v1.3.0 — return all grid items to the player and clear the grid. */
    public void clearGrid(Player player, Inventory inv) {
        if (player == null || inv == null) return;
        for (int slot : GRID_SLOTS) {
            ItemStack item = inv.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            inv.setItem(slot, null);
            var overflow = player.getInventory().addItem(item);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
        updatePreview(player, inv);
    }

    /**
     * Attempt to match the current grid contents against the recipe pool.
     * Called when the player clicks the "Craft" button.
     *
     * @return the matched recipe, or null if no match
     */
    public CraftRecipe matchGrid(Player player, Inventory inv) {
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return null;
        List<CraftRecipe> all;
        try { all = api.getCraftingRecipes(); }
        catch (Throwable t) { return null; }
        if (all == null) return null;

        // Collect grid contents (material + custom-model-data + amount).
        List<GridMatcher.GridStack> grid = new java.util.ArrayList<>();
        for (int slot : GRID_SLOTS) {
            ItemStack is = inv.getItem(slot);
            if (is == null || is.getType().isAir()) continue;
            grid.add(new GridMatcher.GridStack(is.getType(), cmd(is), is.getAmount()));
        }
        if (grid.isEmpty()) return null;

        // Find a recipe whose ingredients are all present in the grid with
        // sufficient amounts (matching type + custom-model-data).
        for (CraftRecipe r : all) {
            if (r.ingredients() == null || r.ingredients().isEmpty()) continue;
            List<GridMatcher.IngredientSpec> specs = new java.util.ArrayList<>(r.ingredients().size());
            boolean validRecipe = true;
            for (CraftRecipe.Ingredient ing : r.ingredients()) {
                if (ing == null || ing.item() == null) { validRecipe = false; break; }
                specs.add(new GridMatcher.IngredientSpec(
                        ing.item().getType(), cmd(ing.item()), ing.amount()));
            }
            if (validRecipe && GridMatcher.matches(grid, specs)) return r;
        }
        return null;
    }

    /** Consume the recipe's ingredients from the grid (type + CMD match). */
    public void consumeFromGrid(Inventory inv, CraftRecipe recipe) {
        java.util.List<CraftRecipe.Ingredient> ings = recipe.ingredients();
        if (ings == null) return;
        for (CraftRecipe.Ingredient ing : ings) {
            if (ing == null || ing.item() == null) continue;
            int remaining = ing.amount();
            for (int slot : GRID_SLOTS) {
                if (remaining <= 0) break;
                ItemStack is = inv.getItem(slot);
                if (!matchesTypeCmd(is, ing.item())) continue;
                int take = Math.min(is.getAmount(), remaining);
                if (take >= is.getAmount()) {
                    inv.setItem(slot, null);
                } else {
                    is.setAmount(is.getAmount() - take);
                    inv.setItem(slot, is);
                }
                remaining -= take;
            }
        }
    }

    private boolean matchesTypeCmd(ItemStack a, ItemStack b) {
        if (a == null || b == null) return false;
        if (a.getType() != b.getType()) return false;
        return cmd(a) == cmd(b);
    }

    @SuppressWarnings("deprecation")
    private int cmd(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        ItemMeta m = item.getItemMeta();
        if (m == null || !m.hasCustomModelData()) return 0;
        try {
            Integer c = m.getCustomModelData();
            return c != null ? c : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    public int[] getGridSlots() { return GRID_SLOTS; }
    public int getResultSlot() { return RESULT_SLOT; }
    public int getPickerSlot() { return PICKER_SLOT; }
    public int getAutofillSlot() { return AUTOFILL_SLOT; }
    public int getClearSlot() { return CLEAR_SLOT; }
}
