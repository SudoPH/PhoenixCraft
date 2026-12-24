package com.phoenix.craft.crafting;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.attributes.RecipeAttributesManager;
import com.phoenix.fish.api.CraftRecipe;
import com.phoenix.fish.api.PhoenixFishAPI;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Rolls the F4 success/failure chance and F5 critical success chance for a
 * recipe, using per-recipe values from {@link RecipeAttributesManager}.
 *
 * <p><b>Design:</b> the success roll happens BEFORE PhoenixFish's craft call.
 * If the roll fails, the caller consumes the ingredients only when the recipe
 * has {@code consume-on-fail: true} and never calls PhoenixFish — so no item
 * or XP has to be revoked afterwards (revoking was unreliable: PhoenixFish's
 * {@code addCraftingXp} ignores negative amounts, and removing by material
 * could delete the wrong stack).</p>
 *
 * <p>Critical success is applied AFTER a successful craft: extra result
 * copies are granted and bonus XP is added through the PhoenixFish API.</p>
 *
 * <p>If a recipe has no attributes entry, success chance is 1.0 and crit
 * chance is 0.0 — behavior is identical to plain PhoenixFish crafting.</p>
 *
 * @since 1.0.7 (features #4, #5)
 */
public class CraftingOutcomeManager {

    private final PhoenixCraft plugin;
    private final Supplier<PhoenixFishAPI> fishApiSupplier;
    private final RecipeAttributesManager attributes;

    public CraftingOutcomeManager(PhoenixCraft plugin,
                                    Supplier<PhoenixFishAPI> fishApiSupplier,
                                    RecipeAttributesManager attributes) {
        this.plugin = plugin;
        this.fishApiSupplier = fishApiSupplier;
        this.attributes = attributes;
    }

    /** Configured success chance in [0.0, 1.0] (1.0 = always succeeds). */
    public double successChance(String recipeId) {
        return attributes.getSuccessChance(recipeId);
    }

    /** Configured crit chance in [0.0, 1.0] (0.0 = never crits). */
    public double critChance(String recipeId) {
        return attributes.getCritChance(recipeId);
    }

    /** Roll the F4 success check. Returns true when the craft may proceed. */
    public boolean rollSuccess(String recipeId) {
        double chance = successChance(recipeId);
        if (chance >= 1.0) return true;
        if (chance <= 0.0) return false;
        return CraftFormulas.rollChance(chance, ThreadLocalRandom.current().nextDouble());
    }

    /** Roll the F5 critical success check. */
    public boolean rollCrit(String recipeId) {
        return rollCrit(recipeId, 0.0);
    }

    /**
     * Roll the F5 critical success check with an extra flat chance bonus
     * (e.g. Rodsmith specialization). The combined chance is clamped to 1.0.
     */
    public boolean rollCrit(String recipeId, double bonusChance) {
        double chance = Math.min(1.0, Math.max(0.0, critChance(recipeId) + bonusChance));
        if (chance <= 0.0) return false;
        if (chance >= 1.0) return true;
        return CraftFormulas.rollChance(chance, ThreadLocalRandom.current().nextDouble());
    }

    /** Roll the F4 success check with an explicit chance override. */
    public boolean rollSuccessWithChance(double chance) {
        if (chance >= 1.0) return true;
        if (chance <= 0.0) return false;
        return CraftFormulas.rollChance(chance, ThreadLocalRandom.current().nextDouble());
    }

    /** True if a failed roll should still consume the recipe ingredients. */
    public boolean consumeOnFail(String recipeId) {
        return attributes.consumeOnFail(recipeId);
    }

    /** Extra result copies granted on crit for {@code baseCrafts} normal crafts. */
    public int critExtraResultCount(String recipeId, int baseCrafts) {
        return CraftFormulas.critExtraResults(baseCrafts, attributes.getCritOutputMultiplier(recipeId));
    }

    /** Bonus XP granted on crit for {@code baseXp} normal XP. */
    public int critBonusXp(String recipeId, int baseXp) {
        return CraftFormulas.critBonusXp(baseXp, attributes.getCritXpMultiplier(recipeId));
    }

    /**
     * Scale an ingredient amount by the F7 material scale factor. Rounds to
     * the nearest whole item, always at least 1 for a positive base amount.
     */
    public static int scaledAmount(int baseAmount, double scale) {
        return CraftFormulas.scaledAmount(baseAmount, scale);
    }

    /**
     * Grant extra copies of the recipe result (crit bonus). Overflow is
     * dropped naturally at the player's feet, same as normal crafting.
     */
    public void giveExtraResults(Player player, CraftRecipe recipe, int copies) {
        if (player == null || recipe == null || copies <= 0) return;
        ItemStack template = recipe.resultItem();
        if (template == null) return;
        for (int i = 0; i < copies; i++) {
            ItemStack extra = template.clone();
            Map<Integer, ItemStack> overflow = player.getInventory().addItem(extra);
            for (ItemStack leftover : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    /** Award bonus XP (crit bonus) through PhoenixFish's crafting XP system. */
    public void awardBonusXp(Player player, int amount) {
        if (player == null || amount <= 0) return;
        PhoenixFishAPI api = fishApiSupplier.get();
        if (api == null) return;
        try {
            api.addCraftingXp(player, amount);
        } catch (Throwable t) {
            plugin.getLogger().warning("Failed to award bonus XP to " + player.getName()
                    + ": " + t.getMessage());
        }
    }

    /**
     * Consume the recipe's ingredients from the player's inventory for a
     * failed success roll when {@code consume-on-fail} is enabled. Supports
     * scaled amounts (F7). All-or-nothing: if any ingredient is missing, the
     * inventory is restored from a snapshot.
     */
    public boolean consumeIngredients(Player player, CraftRecipe recipe, double materialScale) {
        if (player == null || recipe == null) return false;
        List<CraftRecipe.Ingredient> ingredients = recipe.ingredients();
        if (ingredients == null || ingredients.isEmpty()) return true;

        // Snapshot slots 0..35 so a partial consumption can be rolled back.
        ItemStack[] snapshot = new ItemStack[36];
        ItemStack[] contents = player.getInventory().getContents();
        int len = Math.min(36, contents.length);
        for (int i = 0; i < len; i++) {
            snapshot[i] = contents[i] == null ? null : contents[i].clone();
        }

        for (CraftRecipe.Ingredient ing : ingredients) {
            if (ing == null) continue;
            ItemStack item = ing.item();
            if (item == null) continue;
            int need = scaledAmount(ing.amount(), materialScale);
            if (need <= 0) continue;
            if (!takeMatching(player, item, need)) {
                for (int i = 0; i < len; i++) {
                    player.getInventory().setItem(i, snapshot[i]);
                }
                return false;
            }
        }
        return true;
    }

    /** Take {@code needed} items matching template (type + custom-model-data). */
    private boolean takeMatching(Player player, ItemStack template, int needed) {
        int remaining = needed;
        // Main inventory (9..35) first, then hotbar (0..8) — same as PhoenixFish.
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            int from = pass == 0 ? 9 : 0;
            int to = pass == 0 ? 35 : 8;
            for (int slot = from; slot <= to && remaining > 0; slot++) {
                ItemStack inv = player.getInventory().getItem(slot);
                if (!matches(inv, template)) continue;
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

    private boolean matches(ItemStack inv, ItemStack template) {
        if (inv == null || template == null) return false;
        if (inv.getType() != template.getType()) return false;
        return getCmd(inv) == getCmd(template);
    }

    @SuppressWarnings("deprecation")
    private int getCmd(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        var meta = item.getItemMeta();
        if (meta == null || !meta.hasCustomModelData()) return 0;
        try {
            Integer cmd = meta.getCustomModelData();
            return cmd != null ? cmd : 0;
        } catch (Exception e) {
            return 0;
        }
    }
}
