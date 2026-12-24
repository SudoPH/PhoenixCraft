package com.phoenix.craft.table;

import org.bukkit.Material;

import java.util.List;

/**
 * Pure 3×3 crafting-table recipe matcher, extracted from
 * {@link CraftingTableManager} so it can be unit-tested without a server.
 *
 * <p>Semantics (unchanged from 1.2.0): a recipe matches when every ingredient
 * has at least its required amount somewhere in the grid, matched by item
 * type + custom-model-data. Slot order does not matter.</p>
 *
 * @since 1.2.1
 */
public final class GridMatcher {

    private GridMatcher() {}

    /** One stack present in the crafting grid. */
    public record GridStack(Material material, int customModelData, int amount) {
        public GridStack {
            if (material == null) throw new IllegalArgumentException("material");
            if (amount < 1) amount = 1;
        }
    }

    /** One recipe ingredient requirement. */
    public record IngredientSpec(Material material, int customModelData, int amount) {
        public IngredientSpec {
            if (material == null) throw new IllegalArgumentException("material");
        }
    }

    /** Type + custom-model-data equality. */
    public static boolean sameItem(GridStack a, IngredientSpec b) {
        if (a == null || b == null) return false;
        return a.material() == b.material() && a.customModelData() == b.customModelData();
    }

    /**
     * True when the grid contains every ingredient in sufficient amount.
     * An empty grid or an empty ingredient list never matches.
     */
    public static boolean matches(List<GridStack> grid, List<IngredientSpec> ingredients) {
        if (grid == null || grid.isEmpty()) return false;
        if (ingredients == null || ingredients.isEmpty()) return false;

        for (IngredientSpec ing : ingredients) {
            if (ing == null || ing.material() == null) return false;
            int have = 0;
            for (GridStack stack : grid) {
                if (stack == null || !sameItem(stack, ing)) continue;
                have += stack.amount();
            }
            if (have < ing.amount()) return false;
        }
        return true;
    }
}
