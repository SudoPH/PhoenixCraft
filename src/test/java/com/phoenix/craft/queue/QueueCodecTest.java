package com.phoenix.craft.queue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Covers the persistent crafting-queue codec ({@link QueueCodec}) that backs
 * {@code queue.yml} (roadmap 1.2.1 — queue persistence tests).
 */
class QueueCodecTest {

    private static final UUID ALICE = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Test
    void roundTripPreservesOrderAndFields() {
        List<QueueCodec.Entry> entries = List.of(
                new QueueCodec.Entry(ALICE, "rod:basic_rod", 1000L),
                new QueueCodec.Entry(BOB, "bait:shiny_lure", 2000L),
                new QueueCodec.Entry(ALICE, "rod:cosmic_rod", 3000L));

        String encoded = QueueCodec.encode(entries);
        List<QueueCodec.Entry> decoded = QueueCodec.decode(encoded);

        assertEquals(entries, decoded);
    }

    @Test
    void recipeIdIsNormalisedToLowerCase() {
        String encoded = QueueCodec.encode(List.of(
                new QueueCodec.Entry(ALICE, "ROD:Basic_Rod", 5L)));
        List<QueueCodec.Entry> decoded = QueueCodec.decode(encoded);
        assertEquals(1, decoded.size());
        assertEquals("rod:basic_rod", decoded.get(0).recipeId());
    }

    @Test
    void invalidLinesAreSkippedWithoutLosingValidOnes() {
        String data = String.join("\n",
                "not-a-uuid|rod:basic_rod|100",
                ALICE + "|rod:basic_rod|200",
                "",
                ALICE + "||300",
                ALICE + "|rod:cosmic_rod|not-a-number",
                "short-line",
                BOB + "|bait:shiny_lure|400");

        List<QueueCodec.Entry> decoded = QueueCodec.decode(data);

        assertEquals(List.of(
                new QueueCodec.Entry(ALICE, "rod:basic_rod", 200L),
                new QueueCodec.Entry(BOB, "bait:shiny_lure", 400L)), decoded);
    }

    @Test
    void emptyAndNullDataDecodeToEmptyList() {
        assertTrue(QueueCodec.decode(null).isEmpty());
        assertTrue(QueueCodec.decode("").isEmpty());
        assertTrue(QueueCodec.decode("   \n  ").isEmpty());
        assertEquals("", QueueCodec.encode(null));
        assertEquals("", QueueCodec.encode(List.of()));
    }

    @Test
    void encodeSkipsInvalidEntries() {
        String encoded = QueueCodec.encode(java.util.Arrays.asList(
                new QueueCodec.Entry(ALICE, "rod:basic_rod", 1L),
                new QueueCodec.Entry(BOB, "  ", 2L),
                null,
                new QueueCodec.Entry(BOB, "bait:shiny_lure", 3L)));
        assertEquals(2, QueueCodec.decode(encoded).size());
    }

    @Test
    void legacyParseAcceptsStringAndLongTimestamps() {
        QueueCodec.Entry fromStrings = QueueCodec.parse(ALICE.toString(), " ROD:Basic_Rod ", "12345");
        assertEquals(new QueueCodec.Entry(ALICE, "rod:basic_rod", 12345L), fromStrings);

        QueueCodec.Entry fromLong = QueueCodec.parse(BOB.toString(), "bait:shiny_lure", 99L);
        assertEquals(new QueueCodec.Entry(BOB, "bait:shiny_lure", 99L), fromLong);

        assertNull(QueueCodec.parse("bad-uuid", "rod:basic_rod", "1"));
        assertNull(QueueCodec.parse(ALICE.toString(), "", "1"));
        assertNull(QueueCodec.parse(ALICE.toString(), null, "1"));
        assertNull(QueueCodec.parse(ALICE.toString(), "rod:basic_rod", "oops"));
    }
}
