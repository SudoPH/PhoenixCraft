package com.phoenix.craft.seasons;

import com.phoenix.craft.events.CraftingEventManager;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * v1.4.0 — pure schedule helpers for seasons and crafting events.
 */
class SeasonAndEventScheduleTest {

    @Test
    void seasonKeysUseIsoWeekAndCalendarMonth() {
        assertEquals("2025-W01", SeasonManager.weeklyKey(LocalDate.of(2024, 12, 30)));
        assertEquals("2026-W52", SeasonManager.weeklyKey(LocalDate.of(2026, 12, 24)));
        assertEquals("2026-12", SeasonManager.monthlyKey(LocalDate.of(2026, 12, 24)));
        assertEquals("2027-01", SeasonManager.monthlyKey(LocalDate.of(2027, 1, 1)));
    }

    @Test
    void eventWindowUsesIntervalDurationAndOffset() {
        long minute = 60_000L;
        // interval 120, duration 15, offset 0
        assertTrue(CraftingEventManager.isActiveAt(0, 120, 15, 0));
        assertTrue(CraftingEventManager.isActiveAt(14 * minute + 59_000L, 120, 15, 0));
        assertFalse(CraftingEventManager.isActiveAt(15 * minute, 120, 15, 0));
        assertFalse(CraftingEventManager.isActiveAt(119 * minute, 120, 15, 0));
        assertTrue(CraftingEventManager.isActiveAt(120 * minute, 120, 15, 0));

        // offset 30: starts at minute 30
        assertFalse(CraftingEventManager.isActiveAt(29 * minute, 120, 15, 30));
        assertTrue(CraftingEventManager.isActiveAt(30 * minute, 120, 15, 30));
        assertFalse(CraftingEventManager.isActiveAt(45 * minute, 120, 15, 30));

        // duration >= interval clamps to always active
        assertTrue(CraftingEventManager.isActiveAt(0, 15, 15, 0));
        assertTrue(CraftingEventManager.isActiveAt(14 * minute, 15, 15, 0));
        assertFalse(CraftingEventManager.isActiveAt(0, 0, 15, 0));
    }
}
