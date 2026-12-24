package com.phoenix.craft.crafting;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the success / critical-success / material-scaling formulas extracted
 * into {@link CraftFormulas} (roadmap 1.2.1 — automated tests).
 */
class CraftFormulasTest {

    @Test
    void successChanceBoundariesAlwaysDecide() {
        assertTrue(CraftFormulas.rollChance(1.0, 0.999));
        assertTrue(CraftFormulas.rollChance(1.5, 0.999));
        assertFalse(CraftFormulas.rollChance(0.0, 0.0));
        assertFalse(CraftFormulas.rollChance(-0.1, 0.0));
    }

    @Test
    void successRollUsesStrictLessThanChance() {
        assertTrue(CraftFormulas.rollChance(0.5, 0.499));
        assertFalse(CraftFormulas.rollChance(0.5, 0.5));
        assertFalse(CraftFormulas.rollChance(0.5, 0.75));
    }

    @Test
    void critExtraResultsFollowRoundedMultiplier() {
        assertEquals(1, CraftFormulas.critExtraResults(1, 2.0));
        assertEquals(3, CraftFormulas.critExtraResults(3, 2.0));
        assertEquals(6, CraftFormulas.critExtraResults(3, 3.0));
        // 1.4 rounds to 1 → no extra copies
        assertEquals(0, CraftFormulas.critExtraResults(5, 1.4));
        // 2.5 rounds to 3 → two extra copies per craft
        assertEquals(10, CraftFormulas.critExtraResults(5, 2.5));
        assertEquals(0, CraftFormulas.critExtraResults(0, 2.0));
    }

    @Test
    void critBonusXpFollowsRoundedMultiplier() {
        assertEquals(50, CraftFormulas.critBonusXp(50, 2.0));
        assertEquals(100, CraftFormulas.critBonusXp(50, 3.0));
        assertEquals(0, CraftFormulas.critBonusXp(50, 1.0));
        assertEquals(0, CraftFormulas.critBonusXp(0, 2.0));
    }

    @Test
    void scaledAmountRoundsAndNeverDropsBelowOne() {
        assertEquals(5, CraftFormulas.scaledAmount(3, 1.5));   // 4.5 → 5
        assertEquals(2, CraftFormulas.scaledAmount(3, 0.5));   // 1.5 → 2
        assertEquals(1, CraftFormulas.scaledAmount(1, 0.1));   // 0.1 → min 1
        assertEquals(4, CraftFormulas.scaledAmount(4, 1.0));   // feature off
        assertEquals(5, CraftFormulas.scaledAmount(5, 0.0));   // <= 0 → unchanged
        assertEquals(0, CraftFormulas.scaledAmount(0, 1.5));
        assertEquals(0, CraftFormulas.scaledAmount(-3, 1.5));
    }

    @Test
    void materialScaleFormulaClampsToBounds() {
        // level-factor 0 disables the feature for the recipe
        assertEquals(1.0, CraftFormulas.materialScale(1.0, 0.0, 0.1, 2.0, 40));

        // 1.0 - (0.05 * 10) = 0.5
        assertEquals(0.5, CraftFormulas.materialScale(1.0, 0.05, 0.1, 2.0, 10), 1e-9);

        // 1.0 - (0.05 * 100) = -4.0 → clamped to min 0.1
        assertEquals(0.1, CraftFormulas.materialScale(1.0, 0.05, 0.1, 2.0, 100), 1e-9);

        // negative level factor raises the scale → clamped to max 2.0
        assertEquals(2.0, CraftFormulas.materialScale(1.0, -0.5, 0.1, 2.0, 10), 1e-9);

        // base itself is applied before clamping
        assertEquals(1.5, CraftFormulas.materialScale(1.5, 0.05, 0.1, 2.0, 0), 1e-9);
    }
}
