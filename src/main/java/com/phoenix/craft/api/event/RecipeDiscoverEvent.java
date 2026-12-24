package com.phoenix.craft.api.event;

import com.phoenix.fish.api.CraftRecipe;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * Fired the first time a player crafts a recipe and its discovery bonus is
 * granted.
 *
 * @since 1.2.1
 */
public class RecipeDiscoverEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final CraftRecipe recipe;
    private final int bonusXp;

    public RecipeDiscoverEvent(Player player, CraftRecipe recipe, int bonusXp) {
        this.player = player;
        this.recipe = recipe;
        this.bonusXp = bonusXp;
    }

    public Player getPlayer() { return player; }
    public CraftRecipe getRecipe() { return recipe; }
    public String getRecipeId() { return recipe != null ? recipe.id() : null; }
    public int getBonusXp() { return bonusXp; }

    @Override
    public HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
