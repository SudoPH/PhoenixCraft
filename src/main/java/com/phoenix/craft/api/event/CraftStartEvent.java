package com.phoenix.craft.api.event;

import com.phoenix.fish.api.CraftRecipe;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired when a player starts a crafting action (single, bulk, batch-confirmed
 * or queued) and before materials/fees/outcome rolls are processed.
 *
 * <p>Cancelling this event aborts the craft without consuming anything.</p>
 *
 * @since 1.2.1
 */
public class CraftStartEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CraftRecipe recipe;
    private final int count;
    private final boolean bulk;
    private boolean cancelled;
    private String cancelReason;

    public CraftStartEvent(Player player, CraftRecipe recipe, int count, boolean bulk) {
        this.player = player;
        this.recipe = recipe;
        this.count = Math.max(1, count);
        this.bulk = bulk;
    }

    public Player getPlayer() { return player; }
    public CraftRecipe getRecipe() { return recipe; }

    /** Requested number of crafts (single = 1, bulk = N). */
    public int getCount() { return count; }

    /** True for bulk / batch / queued paths that may craft more than once. */
    public boolean isBulk() { return bulk; }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    public String getCancelReason() { return cancelReason; }

    public void setCancelReason(String cancelReason) { this.cancelReason = cancelReason; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
