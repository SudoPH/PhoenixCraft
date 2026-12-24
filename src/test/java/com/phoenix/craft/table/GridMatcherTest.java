package com.phoenix.craft.table;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the 3×3 crafting-table recipe matcher extracted into
 * {@link GridMatcher} (roadmap 1.2.1 — automated tests).
 */
class GridMatcherTest {

    private static GridMatcher.GridStack stack(Material m, int cmd, int amount) {
        return new GridMatcher.GridStack(m, cmd, amount);
    }

    private static GridMatcher.IngredientSpec ing(Material m, int cmd, int amount) {
        return new GridMatcher.IngredientSpec(m, cmd, amount);
    }

    @Test
    void matchesWhenEveryIngredientIsPresent() {
        List<GridMatcher.GridStack> grid = List.of(
                stack(Material.FISHING_ROD, 101, 1),
                stack(Material.STRING, 0, 3));
        List<GridMatcher.IngredientSpec> recipe = List.of(
                ing(Material.FISHING_ROD, 101, 1),
                ing(Material.STRING, 0, 2));
        assertTrue(GridMatcher.matches(grid, recipe));
    }

    @Test
    void slotOrderDoesNotMatter() {
        List<GridMatcher.GridStack> grid = List.of(
                stack(Material.STRING, 0, 2),
                stack(Material.FISHING_ROD, 101, 1));
        List<GridMatcher.IngredientSpec> recipe = List.of(
                ing(Material.FISHING_ROD, 101, 1),
                ing(Material.STRING, 0, 2));
        assertTrue(GridMatcher.matches(grid, recipe));
    }

    @Test
    void amountsAcrossMultipleStacksAreSummed() {
        List<GridMatcher.GridStack> grid = List.of(
                stack(Material.STRING, 0, 2),
                stack(Material.STRING, 0, 3));
        assertTrue(GridMatcher.matches(grid, List.of(ing(Material.STRING, 0, 5))));
        assertFalse(GridMatcher.matches(grid, List.of(ing(Material.STRING, 0, 6))));
    }

    @Test
    void customModelDataMustMatch() {
        List<GridMatcher.GridStack> grid = List.of(stack(Material.FISHING_ROD, 101, 1));
        assertFalse(GridMatcher.matches(grid, List.of(ing(Material.FISHING_ROD, 102, 1))));
        assertTrue(GridMatcher.matches(grid, List.of(ing(Material.FISHING_ROD, 101, 1))));
    }

    @Test
    void itemTypeMustMatch() {
        List<GridMatcher.GridStack> grid = List.of(stack(Material.STRING, 0, 4));
        assertFalse(GridMatcher.matches(grid, List.of(ing(Material.STICK, 0, 1))));
    }

    @Test
    void insufficientAmountFails() {
        List<GridMatcher.GridStack> grid = List.of(stack(Material.STRING, 0, 1));
        assertFalse(GridMatcher.matches(grid, List.of(ing(Material.STRING, 0, 2))));
    }

    @Test
    void emptyInputsNeverMatch() {
        List<GridMatcher.IngredientSpec> recipe = List.of(ing(Material.STRING, 0, 1));
        assertFalse(GridMatcher.matches(List.of(), recipe));
        assertFalse(GridMatcher.matches(null, recipe));
        assertFalse(GridMatcher.matches(List.of(stack(Material.STRING, 0, 1)), List.of()));
        assertFalse(GridMatcher.matches(List.of(stack(Material.STRING, 0, 1)), null));
    }

    @Test
    void everyIngredientMustBeSatisfiedIndependently() {
        List<GridMatcher.GridStack> grid = List.of(
                stack(Material.STRING, 0, 3),
                stack(Material.STICK, 0, 1));
        // Two entries of the same item: each requirement is checked against
        // the full grid total (1.2.0 semantics), not summed together.
        List<GridMatcher.IngredientSpec> passing = List.of(
                ing(Material.STRING, 0, 2),
                ing(Material.STRING, 0, 3),
                ing(Material.STICK, 0, 1));
        assertTrue(GridMatcher.matches(grid, passing));

        List<GridMatcher.IngredientSpec> failing = List.of(
                ing(Material.STRING, 0, 2),
                ing(Material.STRING, 0, 4),
                ing(Material.STICK, 0, 1));
        assertFalse(GridMatcher.matches(grid, failing));
    }
}
