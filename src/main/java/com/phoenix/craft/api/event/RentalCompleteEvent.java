package com.phoenix.craft.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

/**
 * Fired when a recipe rental is completed — that is, a renter accepts an
 * offer, the payment is transferred and the timed rental becomes active.
 *
 * @since 1.2.1
 */
public class RentalCompleteEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player renter;
    private final UUID ownerUuid;
    private final String ownerName;
    private final String recipeId;
    private final double price;
    private final int durationMinutes;
    private final long expiresAt;

    public RentalCompleteEvent(Player renter, UUID ownerUuid, String ownerName,
                               String recipeId, double price, int durationMinutes,
                               long expiresAt) {
        this.renter = renter;
        this.ownerUuid = ownerUuid;
        this.ownerName = ownerName;
        this.recipeId = recipeId;
        this.price = price;
        this.durationMinutes = durationMinutes;
        this.expiresAt = expiresAt;
    }

    public Player getRenter() { return renter; }
    public UUID getOwnerUuid() { return ownerUuid; }
    public String getOwnerName() { return ownerName; }
    public String getRecipeId() { return recipeId; }
    public double getPrice() { return price; }
    public int getDurationMinutes() { return durationMinutes; }

    /** Epoch millis when the rental expires. */
    public long getExpiresAt() { return expiresAt; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
