package com.phoenix.craft.crafting;

/**
 * Pure, Bukkit-free crafting formulas shared by the runtime managers and the
 * automated test-suite.
 *
 * <p>Keeping these calculations in a plain Java class lets JUnit verify the
 * success/critical/scale math without booting a Paper server.</p>
 *
 * @since 1.2.1
 */
public final class CraftFormulas {

    private CraftFormulas() {}

    /**
     * Scale an ingredient amount by the F7 material scale factor. Rounds to
     * the nearest whole item, always at least 1 for a positive base amount.
     * A scale of {@code <= 0} or exactly {@code 1.0} leaves the amount alone.
     */
    public static int scaledAmount(int baseAmount, double scale) {
        if (baseAmount <= 0) return 0;
        if (scale <= 0.0 || scale == 1.0) return baseAmount;
        return Math.max(1, (int) Math.round(baseAmount * scale));
    }

    /**
     * F7 dynamic material scale: {@code base - (levelFactor * playerLevel)},
     * clamped to {@code [min, max]}. A {@code levelFactor} of 0 disables the
     * feature for the recipe and returns {@code 1.0}.
     */
    public static double materialScale(double base, double levelFactor,
                                       double min, double max, int playerLevel) {
        if (levelFactor == 0.0) return 1.0;
        double scale = base - (levelFactor * playerLevel);
        return Math.max(min, Math.min(max, scale));
    }

    /**
     * Resolve a probability check with an explicit roll in {@code [0, 1)}.
     * Chances of {@code >= 1.0} always pass and {@code <= 0.0} always fail.
     */
    public static boolean rollChance(double chance, double roll) {
        if (chance >= 1.0) return true;
        if (chance <= 0.0) return false;
        return roll < chance;
    }

    /** Extra result copies granted on a critical success. */
    public static int critExtraResults(int baseCrafts, double multiplier) {
        int mult = (int) Math.round(multiplier);
        if (mult <= 1 || baseCrafts <= 0) return 0;
        return baseCrafts * (mult - 1);
    }

    /** Bonus XP granted on a critical success. */
    public static int critBonusXp(int baseXp, double multiplier) {
        int mult = (int) Math.round(multiplier);
        if (mult <= 1 || baseXp <= 0) return 0;
        return baseXp * (mult - 1);
    }
}
