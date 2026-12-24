package com.phoenix.craft.api.event;

import com.phoenix.fish.api.CraftRecipe;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired when a craft attempt fails. {@link #getReason()} is a short,
 * machine-readable key such as {@code missing-materials}, {@code low-level},
 * {@code roll-failed}, {@code insufficient-funds}, {@code not-allowed},
 * {@code cancelled} or {@code internal-error}.
 *
 * @since 1.2.1
 */
public class CraftFailEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CraftRecipe recipe;
    private final String reason;

    public CraftFailEvent(Player player, CraftRecipe recipe, String reason) {
        this.player = player;
        this.recipe = recipe;
        this.reason = reason == null ? "unknown" : reason;
    }

    public Player getPlayer() { return player; }
    public CraftRecipe getRecipe() { return recipe; }
    public String getReason() { return reason; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
