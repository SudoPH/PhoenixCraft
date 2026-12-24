package com.phoenix.craft.orders;

import com.phoenix.craft.specialization.SpecializationManager;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * v1.3.0 — verifies the pure period-key helpers used by the Artisan Board
 * (daily / ISO-week resets) and specialization parsing.
 */
class ArtisanBoardPeriodTest {

    @Test
    void dailyKeyIsIsoDate() {
        assertEquals("2026-12-24", ArtisanBoardManager.dailyKey(LocalDate.of(2026, 12, 24)));
    }

    @Test
    void weeklyKeyUsesIsoWeekBasedYear() {
        // 2024-12-30 (Monday) belongs to ISO week 2025-W01
        assertEquals("2025-W01", ArtisanBoardManager.weeklyKey(LocalDate.of(2024, 12, 30)));
        // 2026-12-24 is Thursday of ISO week 52
        assertEquals("2026-W52", ArtisanBoardManager.weeklyKey(LocalDate.of(2026, 12, 24)));
    }

    @Test
    void specParsingIsCaseInsensitiveAndNullSafe() {
        assertEquals(SpecializationManager.Spec.RODSMITH,
                SpecializationManager.Spec.parse("RodSmith"));
        assertEquals(SpecializationManager.Spec.BAITMASTER,
                SpecializationManager.Spec.parse(" baitmaster "));
        assertEquals(SpecializationManager.Spec.ARTISAN,
                SpecializationManager.Spec.parse("artisan"));
        assertNull(SpecializationManager.Spec.parse("unknown"));
        assertNull(SpecializationManager.Spec.parse(null));
    }
}
