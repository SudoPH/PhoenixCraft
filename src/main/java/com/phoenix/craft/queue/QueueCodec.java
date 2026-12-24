package com.phoenix.craft.queue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Pure serialization codec for the persistent crafting queue.
 *
 * <p>Format: one entry per line, {@code uuid|recipeId|queuedAt}. Lines with an
 * invalid UUID, a blank recipe id or a malformed timestamp are skipped so a
 * corrupted {@code queue.yml} never prevents startup.</p>
 *
 * @since 1.2.1
 */
public final class QueueCodec {

    private QueueCodec() {}

    /** Decoded queue entry. */
    public record Entry(UUID playerUuid, String recipeId, long queuedAt) {}

    /** Encode entries into the line-based format. Never returns null. */
    public static String encode(List<Entry> entries) {
        StringBuilder sb = new StringBuilder();
        if (entries == null) return "";
        for (Entry e : entries) {
            if (e == null || e.playerUuid() == null || e.recipeId() == null
                    || e.recipeId().isBlank()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.playerUuid()).append('|')
                    .append(e.recipeId().toLowerCase(Locale.ROOT)).append('|')
                    .append(e.queuedAt());
        }
        return sb.toString();
    }

    /** Decode the line-based format. Never returns null; invalid lines are skipped. */
    public static List<Entry> decode(String data) {
        List<Entry> out = new ArrayList<>();
        if (data == null || data.isBlank()) return out;
        for (String line : data.split("\\R")) {
            if (line == null || line.isBlank()) continue;
            String[] parts = line.split("\\|", -1);
            if (parts.length < 3) continue;
            Entry e = parse(parts[0], parts[1], parts[2]);
            if (e != null) out.add(e);
        }
        return out;
    }

    /**
     * Parse one entry from raw string fields (used both by the line codec and
     * by the legacy {@code queue.<n>.*} YAML loader).
     *
     * @return the entry, or null when the UUID/recipe/timestamp is invalid
     */
    public static Entry parse(String playerStr, String recipeId, String queuedAtStr) {
        if (playerStr == null || recipeId == null || recipeId.isBlank()) return null;
        UUID uuid;
        try {
            uuid = UUID.fromString(playerStr.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
        long queuedAt;
        try {
            queuedAt = Long.parseLong(queuedAtStr.trim());
        } catch (NumberFormatException e) {
            return null;
        }
        return new Entry(uuid, recipeId.trim().toLowerCase(Locale.ROOT), queuedAt);
    }

    /** Convenience wrapper for the legacy YAML numeric timestamp. */
    public static Entry parse(String playerStr, String recipeId, long queuedAt) {
        return parse(playerStr, recipeId, Long.toString(queuedAt));
    }
}
