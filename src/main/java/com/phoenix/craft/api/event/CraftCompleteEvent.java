package com.phoenix.craft.api.event;

import com.phoenix.fish.api.CraftRecipe;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired after a craft succeeds, once results, XP and statistics have been
 * applied. For bulk crafts {@link #getCraftedCount()} is the number of items
 * produced and {@link #getXpAwarded()} includes any critical bonus XP.
 *
 * @since 1.2.1
 */
public class CraftCompleteEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CraftRecipe recipe;
    private final int craftedCount;
    private final int xpAwarded;
    private final boolean critical;

    public CraftCompleteEvent(Player player, CraftRecipe recipe, int craftedCount,
                              int xpAwarded, boolean critical) {
        this.player = player;
        this.recipe = recipe;
        this.craftedCount = craftedCount;
        this.xpAwarded = xpAwarded;
        this.critical = critical;
    }

    public Player getPlayer() { return player; }
    public CraftRecipe getRecipe() { return recipe; }
    public int getCraftedCount() { return craftedCount; }
    public int getXpAwarded() { return xpAwarded; }
    public boolean isCritical() { return critical; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
