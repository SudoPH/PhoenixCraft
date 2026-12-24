package com.phoenix.craft.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired after a player successfully purchases a recipe book from the black
 * market (balance charged, book delivered, purchase recorded).
 *
 * @since 1.2.1
 */
public class BlackMarketPurchaseEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String recipeId;
    private final double price;

    public BlackMarketPurchaseEvent(Player player, String recipeId, double price) {
        this.player = player;
        this.recipeId = recipeId;
        this.price = price;
    }

    public Player getPlayer() { return player; }
    public String getRecipeId() { return recipeId; }
    public double getPrice() { return price; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
