package com.phoenix.craft.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired when a craft is successfully added to the player's crafting queue.
 *
 * @since 1.2.1
 */
public class QueueCraftEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String recipeId;
    private final int queueSize;
    private final long queuedAt;

    public QueueCraftEvent(Player player, String recipeId, int queueSize, long queuedAt) {
        this.player = player;
        this.recipeId = recipeId;
        this.queueSize = queueSize;
        this.queuedAt = queuedAt;
    }

    public Player getPlayer() { return player; }
    public String getRecipeId() { return recipeId; }

    /** Total entries in the queue (all players) after this insertion. */
    public int getQueueSize() { return queueSize; }

    public long getQueuedAt() { return queuedAt; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
