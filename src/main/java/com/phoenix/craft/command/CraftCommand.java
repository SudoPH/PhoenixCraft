package com.phoenix.craft.command;

import com.phoenix.craft.PhoenixCraft;
import com.phoenix.craft.achievements.AchievementManager;
import com.phoenix.craft.blackmarket.BlackMarketManager;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.craft.coop.CoopManager;
import com.phoenix.craft.economy.EconomyManager;
import com.phoenix.craft.gui.CraftingGUIManager;
import com.phoenix.craft.queue.CraftingQueueManager;
import com.phoenix.craft.recipes.RecipeManager;
import com.phoenix.craft.rental.RentalManager;
import com.phoenix.craft.stats.StatsManager;
import com.phoenix.craft.util.MessageManager;
import com.phoenix.fish.api.CraftRecipe;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * /pcraft command — opens the crafting GUI.
 *
 * <p>Subcommands (cumulative through versions):
 * <ul>
 *   <li>{@code /pcraft} — open the main menu</li>
 *   <li>{@code /pcraft rods} — jump to rods category</li>
 *   <li>{@code /pcraft baits} — jump to baits category</li>
 *   <li>{@code /pcraft search <query>} — search recipes (Faz 0.4.0)</li>
 *   <li>{@code /pcraft stats} — view your crafting statistics (Faz 0.3.0)</li>
 *   <li>{@code /pcraft achievements} — view your achievements (Faz 0.3.0)</li>
 *   <li>{@code /pcraft recipes} — view your learned recipes (Faz 0.5.0)</li>
 *   <li>{@code /pcraft sell <all|hand>} — sell crafted items (Faz 0.5.0)</li>
 *   <li>{@code /pcraft giverecipe <player> <id>} — give recipe (admin, Faz 0.5.0)</li>
 *   <li>{@code /pcraft reload} — reload config (admin)</li>
 *   <li>{@code /pcraft help} — show help</li>
 * </ul>
 */
public class CraftCommand implements CommandExecutor {

    private final PhoenixCraft plugin;
    private final CraftingGUIManager gui;
    private final MessageManager messages;
    private volatile StatsManager statsManager;
    private volatile AchievementManager achievementManager;
    private volatile EconomyManager economyManager;
    private volatile RecipeManager recipeManager;
    private volatile RentalManager rentalManager;
    private volatile BlackMarketManager blackMarketManager;
    private volatile CraftingQueueManager queueManager;
    private volatile CoopManager coopManager;

    public CraftCommand(PhoenixCraft plugin, CraftingGUIManager gui, MessageManager messages,
                         StatsManager statsManager, AchievementManager achievementManager,
                         EconomyManager economyManager, RecipeManager recipeManager,
                         RentalManager rentalManager, BlackMarketManager blackMarketManager,
                         CraftingQueueManager queueManager, CoopManager coopManager) {
        this.plugin = plugin;
        this.gui = gui;
        this.messages = messages;
        this.statsManager = statsManager;
        this.achievementManager = achievementManager;
        this.economyManager = economyManager;
        this.recipeManager = recipeManager;
        this.rentalManager = rentalManager;
        this.blackMarketManager = blackMarketManager;
        this.queueManager = queueManager;
        this.coopManager = coopManager;
    }

    /** Rebind manager references after a config reload. */
    public void refreshManagers() {
        this.statsManager = plugin.getStatsManager();
        this.achievementManager = plugin.getAchievementManager();
        this.economyManager = plugin.getEconomyManager();
        this.recipeManager = plugin.getRecipeManager();
        this.rentalManager = plugin.getRentalManager();
        this.blackMarketManager = plugin.getBlackMarketManager();
        this.queueManager = plugin.getQueueManager();
        this.coopManager = plugin.getCoopManager();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        // /pcraft reload is console-friendly: handle it before the player-only guard.
        if (args.length >= 1 && (args[0].equalsIgnoreCase("reload") || args[0].equalsIgnoreCase("rl"))) {
            handleReload(sender);
            return true;
        }
        // /pcraft update is console-friendly too (free GitHub update check).
        if (args.length >= 1 && (args[0].equalsIgnoreCase("update") || args[0].equalsIgnoreCase("guncelle")
                || args[0].equalsIgnoreCase("güncelle"))) {
            if (!sender.hasPermission("phoenixcraft.admin")) {
                sender.sendMessage(messages.getMessage("reload-no-permission", false));
                return true;
            }
            handleUpdate(sender);
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.getMessage("command-player-only", false));
            return true;
        }

        if (!player.hasPermission("phoenixcraft.use")) {
            player.sendMessage(messages.getMessage("command-no-permission", true));
            return true;
        }

        if (args.length == 0) {
            gui.openMainMenu(player);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "rods", "rod", "oltalar" -> gui.openCategoryMenu(player, "rod", 0);
            case "baits", "bait", "yemler" -> gui.openCategoryMenu(player, "bait", 0);
            case "stats", "stat", "istatistik" -> handleStats(player);
            case "achievements", "achievement", "ach", "başarım" -> handleAchievements(player);
            case "search", "ara" -> handleSearch(player, args);
            case "recipes", "recipe", "tarifler" -> handleRecipes(player);
            case "craftbook", "kitap" -> handleCraftBook(player, args);
            case "rent", "kiralık" -> handleRent(player, args);
            case "blackmarket", "karaborsa" -> handleBlackMarket(player, args);
            case "table", "masa" -> gui.openCraftingTable(player);
            case "queue", "kuyruk" -> handleQueue(player, args);
            case "coop", "ortak" -> handleCoop(player, args);
            case "orders", "board", "siparisler" -> gui.openOrdersMenu(player);
            case "spec", "specialization", "specializations", "uzmanlik" -> gui.openSpecializationsMenu(player);
            case "tree", "research", "arastirma" -> handleResearch(player, args);
            case "seasons", "season", "sezon" -> handleSeasons(player, args);
            case "commissions", "commission", "komisyon" -> handleCommissions(player, args);
            case "events", "event", "etkinlik" -> handleEvents(player);
            case "sell", "sat" -> handleSell(player, args);
            case "giverecipe", "givetarif" -> handleGiveRecipe(player, args);
            case "help", "?" -> sendHelp(player);
            default -> player.sendMessage(messages.getMessage("command-unknown-subcommand", true));
        }
        return true;
    }

    private void handleStats(Player player) {
        if (statsManager == null || !statsManager.isEnabled()) {
            player.sendMessage(messages.getMessage("stats-disabled-message", true));
            return;
        }
        gui.openStatsMenu(player);
    }

    private void handleAchievements(Player player) {
        if (achievementManager == null || !achievementManager.isEnabled()) {
            player.sendMessage(messages.getMessage("achievements-disabled-message", true));
            return;
        }
        gui.openAchievementsMenu(player);
    }

    private void handleSearch(Player player, String[] args) {
        if (!plugin.getConfig().getBoolean("search.enabled", true)) {
            player.sendMessage(messages.getMessage("search-disabled", true));
            return;
        }

        if (args.length < 2) {
            gui.startSearchInput(player, null);
            return;
        }

        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < args.length; i++) {
            if (i > 1) sb.append(" ");
            sb.append(args[i]);
        }
        gui.performSearch(player, sb.toString(), null);
    }

    /**
     * Faz 0.5.0: /pcraft recipes — view learned recipes.
     */
    private void handleRecipes(Player player) {
        if (recipeManager == null || !recipeManager.isEnabled()) {
            player.sendMessage(messages.getMessage("recipe-sharing-disabled", true));
            return;
        }
        gui.openRecipesMenu(player);
    }

    /**
     * Faz 0.7.0: /pcraft craftbook <recipe-id> — craft a recipe book.
     * Checks materials, level, and require-learned from config.
     */
    private void handleCraftBook(Player player, String[] args) {
        if (!plugin.getConfig().getBoolean("recipe-book-crafting.enabled", false)) {
            player.sendMessage(messages.getMessage("craftbook-disabled", true));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(messages.getMessage("craftbook-usage", true));
            return;
        }
        if (recipeManager == null) {
            // Never consume materials when the book cannot be created.
            player.sendMessage(messages.getMessage("recipe-sharing-disabled", true));
            return;
        }

        String recipeId = args[1].toLowerCase(Locale.ROOT);

        // Check recipe exists in PhoenixFish
        if (plugin.getFishApi().getCraftingRecipe(recipeId) == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            player.sendMessage(messages.getMessage("craftbook-recipe-not-found", true, ph));
            return;
        }

        // Check book recipe exists in config
        String path = "recipe-book-crafting.recipes." + recipeId;
        if (!plugin.getConfig().contains(path)) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            player.sendMessage(messages.getMessage("craftbook-no-recipe-defined", true, ph));
            return;
        }

        // Check crafting level
        int requiredLevel = plugin.getConfig().getInt("recipe-book-crafting.crafting-level-requirement", 0);
        int playerLevel = plugin.getFishApi().getCraftingLevel(player.getUniqueId());
        if (requiredLevel > 0 && playerLevel < requiredLevel) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%required%", String.valueOf(requiredLevel));
            ph.put("%current%", String.valueOf(playerLevel));
            player.sendMessage(messages.getMessage("craftbook-low-level", true, ph));
            return;
        }

        // Check require-learned
        boolean requireLearned = plugin.getConfig().getBoolean(path + ".require-learned", false);
        if (requireLearned && recipeManager != null && recipeManager.isEnabled()
                && !recipeManager.hasLearned(player.getUniqueId(), recipeId)) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            player.sendMessage(messages.getMessage("craftbook-require-learned", true, ph));
            return;
        }

        // Check materials
        List<Map<String, Object>> materials = (List<Map<String, Object>>)
                plugin.getConfig().getList(path + ".materials");
        if (materials == null || materials.isEmpty()) {
            // No materials defined — give the book for free
            giveRecipeBook(player, recipeId);
            return;
        }

        // Check each material
        for (Map<String, Object> matEntry : materials) {
            String matName = (String) matEntry.get("material");
            int needed = matEntry.get("amount") instanceof Number
                    ? ((Number) matEntry.get("amount")).intValue() : 1;

            org.bukkit.Material mat = org.bukkit.Material.matchMaterial(matName.toUpperCase(Locale.ROOT));
            if (mat == null) continue;

            int owned = 0;
            for (org.bukkit.inventory.ItemStack inv : player.getInventory().getContents()) {
                if (inv != null && inv.getType() == mat) {
                    owned += inv.getAmount();
                }
            }

            if (owned < needed) {
                player.sendMessage(messages.getMessage("craftbook-missing-materials", true));
                return;
            }
        }

        // Consume materials
        for (Map<String, Object> matEntry : materials) {
            String matName = (String) matEntry.get("material");
            int needed = matEntry.get("amount") instanceof Number
                    ? ((Number) matEntry.get("amount")).intValue() : 1;

            org.bukkit.Material mat = org.bukkit.Material.matchMaterial(matName.toUpperCase(Locale.ROOT));
            if (mat == null) continue;

            int remaining = needed;
            org.bukkit.inventory.ItemStack[] contents = player.getInventory().getContents();
            for (int i = 0; i < contents.length && remaining > 0; i++) {
                org.bukkit.inventory.ItemStack inv = contents[i];
                if (inv == null || inv.getType() != mat) continue;
                int take = Math.min(inv.getAmount(), remaining);
                if (take >= inv.getAmount()) {
                    player.getInventory().setItem(i, null);
                } else {
                    inv.setAmount(inv.getAmount() - take);
                    player.getInventory().setItem(i, inv);
                }
                remaining -= take;
            }
        }

        // Give the recipe book
        giveRecipeBook(player, recipeId);
    }

    private void giveRecipeBook(Player player, String recipeId) {
        if (recipeManager == null) return;
        org.bukkit.inventory.ItemStack book = recipeManager.createRecipeBook(recipeId);
        if (book == null) return;

        Map<Integer, org.bukkit.inventory.ItemStack> overflow = player.getInventory().addItem(book);
        for (org.bukkit.inventory.ItemStack leftover : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }

        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", recipeId);
        player.sendMessage(messages.getMessage("craftbook-success", true, ph));
        try {
            player.playSound(player, org.bukkit.Sound.BLOCK_ANVIL_USE, 0.7f, 1.2f);
        } catch (Exception ignored) {
        }
    }

    /**
     * Faz 1.0.0: /pcraft rent — full recipe rental system.
     * Subcommands: offer, accept, list, cancel
     */
    private void handleRent(Player player, String[] args) {
        if (rentalManager == null || !rentalManager.isEnabled()) {
            player.sendMessage(messages.getMessage("rental-disabled", true));
            return;
        }

        if (args.length < 2) {
            player.sendMessage(messages.getMessage("rental-usage", true));
            return;
        }

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "offer" -> handleRentOffer(player, args);
            case "accept" -> handleRentAccept(player, args);
            case "list" -> handleRentList(player);
            case "cancel" -> handleRentCancel(player, args);
            default -> player.sendMessage(messages.getMessage("rental-usage", true));
        }
    }

    private void handleRentOffer(Player player, String[] args) {
        if (args.length < 5) {
            player.sendMessage(messages.getMessage("rental-offer-usage", true));
            return;
        }

        String recipeId = args[2].toLowerCase(Locale.ROOT);
        double price;
        int minutes;
        try {
            price = Double.parseDouble(args[3]);
            minutes = Integer.parseInt(args[4]);
        } catch (NumberFormatException e) {
            player.sendMessage(messages.getMessage("rental-offer-usage", true));
            return;
        }

        // Check if player has learned the recipe
        if (recipeManager != null && recipeManager.isEnabled()
                && !recipeManager.hasLearned(player.getUniqueId(), recipeId)) {
            player.sendMessage(messages.getMessage("rental-offer-not-learned", true));
            return;
        }

        String error = rentalManager.createOffer(player, recipeId, price, minutes);
        if (error != null) {
            // Send the error message with appropriate placeholders
            sendRentalError(player, error, recipeId, price, minutes);
        } else {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            ph.put("%price%", String.format(Locale.US, "%.2f", price));
            ph.put("%minutes%", String.valueOf(minutes));
            player.sendMessage(messages.getMessage("rental-offer-success", true, ph));
        }
    }

    private void handleRentAccept(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage(messages.getMessage("rental-accept-usage", true));
            return;
        }

        String ownerName = args[2];
        String recipeId = args[3].toLowerCase(Locale.ROOT);

        // Find the offer first — acceptOffer() removes it, so price/duration
        // must be captured before the call (otherwise the success message
        // showed literal %price% / %minutes%). Matching by owner name also
        // lets offers from offline owners be accepted.
        RentalManager.RentalOffer target = null;
        for (var offer : rentalManager.getAllOffers()) {
            if (offer.ownerName.equalsIgnoreCase(ownerName)
                    && offer.recipeId.equalsIgnoreCase(recipeId)) {
                target = offer;
                break;
            }
        }
        if (target == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%player%", ownerName);
            ph.put("%recipe%", recipeId);
            player.sendMessage(messages.getMessage("rental-accept-not-found", true, ph));
            return;
        }

        String error = rentalManager.acceptOffer(player, target.ownerUuid, recipeId);
        if (error != null) {
            sendRentalError(player, error, recipeId, target.price, target.durationMinutes);
        } else {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            ph.put("%owner%", target.ownerName);
            ph.put("%price%", String.format(Locale.US, "%.2f", target.price));
            ph.put("%minutes%", String.valueOf(target.durationMinutes));
            player.sendMessage(messages.getMessage("rental-accept-success", true, ph));
        }
    }

    private void handleRentList(Player player) {
        var offers = rentalManager.getAllOffers();
        if (offers.isEmpty()) {
            player.sendMessage(messages.getMessage("rental-list-empty", true));
            return;
        }

        player.sendMessage(messages.getMessage("rental-list-header", false));
        for (var offer : offers) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%player%", offer.ownerName);
            ph.put("%recipe%", offer.recipeId);
            ph.put("%price%", String.format(Locale.US, "%.2f", offer.price));
            ph.put("%minutes%", String.valueOf(offer.durationMinutes));
            player.sendMessage(messages.getMessage("rental-list-line", false, ph));
        }
    }

    private void handleRentCancel(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(messages.getMessage("rental-cancel-usage", true));
            return;
        }

        String recipeId = args[2].toLowerCase(Locale.ROOT);
        String error = rentalManager.cancelOffer(player, recipeId);
        if (error != null) {
            sendRentalError(player, error, recipeId, 0, 0);
        } else {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            player.sendMessage(messages.getMessage("rental-cancel-success", true, ph));
        }
    }

    private void sendRentalError(Player player, String errorKey,
                                   String recipe, double price, int minutes) {
        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", recipe);
        ph.put("%price%", String.format(Locale.US, "%.2f", price));
        ph.put("%minutes%", String.valueOf(minutes));
        ph.put("%player%", player.getName());
        ph.put("%balance%", String.format(Locale.US, "%.2f", plugin.getFishApi().getBalance(player.getUniqueId())));

        // Set %min% and %max% based on error type
        if (errorKey.contains("duration")) {
            ph.put("%min%", String.valueOf(plugin.getConfig().getInt("recipe-rental.min-duration-minutes", 5)));
            ph.put("%max%", String.valueOf(plugin.getConfig().getInt("recipe-rental.max-duration-minutes", 60)));
        } else if (errorKey.contains("price")) {
            ph.put("%min%", String.format(Locale.US, "%.2f", plugin.getConfig().getDouble("recipe-rental.min-price", 10)));
            double maxP = plugin.getConfig().getDouble("recipe-rental.max-price", 0);
            ph.put("%max%", maxP > 0 ? String.format(Locale.US, "%.2f", maxP) : "∞");
        } else if (errorKey.contains("accept-too-many")) {
            ph.put("%max%", String.valueOf(plugin.getConfig().getInt("recipe-rental.max-active-rentals-per-player", 5)));
        } else if (errorKey.contains("too-many")) {
            ph.put("%max%", String.valueOf(plugin.getConfig().getInt("recipe-rental.max-offers-per-player", 10)));
        }

        player.sendMessage(messages.getMessage(errorKey, true, ph));
    }

    /**
     * Faz 1.0.0: /pcraft blackmarket — open the black market GUI.
     */
    private void handleBlackMarket(Player player, String[] args) {
        if (blackMarketManager == null || !blackMarketManager.isEnabled()) {
            player.sendMessage(messages.getMessage("blackmarket-refresh-disabled", true));
            return;
        }

        // Admin subcommand: refresh
        if (args.length >= 2 && "refresh".equalsIgnoreCase(args[1])) {
            if (!player.hasPermission("phoenixcraft.admin")) {
                player.sendMessage(messages.getMessage("blackmarket-no-permission", true));
                return;
            }
            blackMarketManager.refreshStock(true);
            Map<String, String> ph = new HashMap<>();
            ph.put("%count%", String.valueOf(blackMarketManager.getStock().size()));
            player.sendMessage(messages.getMessage("blackmarket-refreshed", true, ph));
            return;
        }

        // Open the GUI
        gui.openBlackMarketMenu(player);
    }

    /**
     * Faz 1.0.0: /pcraft sell <all|hand> — sell crafted items.
     * Scans inventory for items matching recipe results and sells them.
     */
    private void handleSell(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(messages.getMessage("sell-usage", true));
            return;
        }

        var fishApi = plugin.getFishApi();
        var allRecipes = fishApi.getCraftingRecipes();
        if (allRecipes == null) allRecipes = java.util.List.of();

        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "all" -> {
                double totalPrice = 0;
                int totalSold = 0;

                ItemStack[] contents = player.getInventory().getContents();
                for (int i = 0; i < contents.length; i++) {
                    ItemStack item = contents[i];
                    if (item == null || item.getType().isAir()) continue;

                    // Check if this item matches any recipe result
                    for (var recipe : allRecipes) {
                        var result = recipe.resultItem();
                        if (result == null) continue;
                        if (item.getType() == result.getType()
                                && getCmd(item) == getCmd(result)) {
                            // Calculate price: use a base price formula
                            // price = recipe.xpReward * 2 * item.getAmount()
                            double itemPrice = recipe.xpReward() * 2.0 * item.getAmount();
                            totalPrice += itemPrice;
                            totalSold += item.getAmount();
                            player.getInventory().setItem(i, null);
                            break;
                        }
                    }
                }

                if (totalSold == 0) {
                    player.sendMessage(messages.getMessage("sell-no-items", true));
                    return;
                }

                // Deposit money
                fishApi.depositPlayer(player.getUniqueId(), totalPrice);

                Map<String, String> ph = new HashMap<>();
                ph.put("%count%", String.valueOf(totalSold));
                ph.put("%price%", String.format(Locale.US, "%.2f", totalPrice));
                player.sendMessage(messages.getMessage("sell-success", true, ph));
            }
            case "hand" -> {
                ItemStack item = player.getInventory().getItemInMainHand();
                if (item == null || item.getType().isAir()) {
                    player.sendMessage(messages.getMessage("sell-no-items", true));
                    return;
                }

                // Find matching recipe
                for (var recipe : allRecipes) {
                    var result = recipe.resultItem();
                    if (result == null) continue;
                    if (item.getType() == result.getType()
                            && getCmd(item) == getCmd(result)) {
                        double price = recipe.xpReward() * 2.0 * item.getAmount();
                        int amount = item.getAmount();
                        player.getInventory().setItemInMainHand(null);
                        fishApi.depositPlayer(player.getUniqueId(), price);

                        Map<String, String> ph = new HashMap<>();
                        ph.put("%count%", String.valueOf(amount));
                        ph.put("%price%", String.format(Locale.US, "%.2f", price));
                        player.sendMessage(messages.getMessage("sell-success", true, ph));
                        return;
                    }
                }

                player.sendMessage(messages.getMessage("sell-no-items", true));
            }
            default -> player.sendMessage(messages.getMessage("sell-usage", true));
        }
    }

    @SuppressWarnings("deprecation")
    private int getCmd(org.bukkit.inventory.ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        var meta = item.getItemMeta();
        if (meta == null || !meta.hasCustomModelData()) return 0;
        try {
            Integer cmd = meta.getCustomModelData();
            return cmd != null ? cmd : 0;
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Faz 0.5.0: /pcraft giverecipe <player> <recipe-id> — admin command
     * to teach a recipe to a player (or give them a recipe book).
     */
    private void handleGiveRecipe(Player player, String[] args) {
        if (!player.hasPermission("phoenixcraft.admin")) {
            player.sendMessage(messages.getMessage("giverecipe-no-permission", true));
            return;
        }

        if (args.length < 3) {
            player.sendMessage(messages.getMessage("giverecipe-usage", true));
            return;
        }

        String targetName = args[1];
        String recipeId = args[2].toLowerCase(Locale.ROOT);

        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%player%", targetName);
            player.sendMessage(messages.getMessage("giverecipe-player-not-found", true, ph));
            return;
        }

        if (plugin.getFishApi().getCraftingRecipe(recipeId) == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe%", recipeId);
            player.sendMessage(messages.getMessage("giverecipe-recipe-not-found", true, ph));
            return;
        }

        if (recipeManager == null) {
            player.sendMessage(messages.getMessage("recipe-sharing-disabled", true));
            return;
        }

        // If recipe-sharing is enabled, learn the recipe directly
        if (recipeManager.isEnabled()) {
            recipeManager.learnRecipe(target.getUniqueId(), recipeId);
        }

        // Also give a recipe book item
        ItemStack book = recipeManager.createRecipeBook(recipeId);
        if (book != null) {
            Map<Integer, ItemStack> overflow = target.getInventory().addItem(book);
            for (ItemStack leftover : overflow.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), leftover);
            }
        }

        Map<String, String> ph = new HashMap<>();
        ph.put("%recipe%", recipeId);
        ph.put("%player%", target.getName());
        player.sendMessage(messages.getMessage("giverecipe-success", true, ph));
    }

    /** v1.4.0 — /pcraft update: free async GitHub Releases update check. */
    private void handleUpdate(CommandSender sender) {
        var checker = plugin.getUpdateChecker();
        if (checker == null || !checker.isEnabled()) {
            sender.sendMessage(messages.getMessage("update-disabled", false));
            return;
        }
        sender.sendMessage(messages.getMessage("update-check-started", false));
        checker.checkAsync(ok -> {
            if (!ok) {
                sender.sendMessage(messages.getMessage("update-check-failed", false));
                return;
            }
            Map<String, String> ph = new HashMap<>();
            ph.put("%current%", plugin.getPluginMeta().getVersion());
            ph.put("%latest%", checker.getLatestVersion() == null ? "?" : checker.getLatestVersion());
            ph.put("%url%", checker.getLatestUrl() == null ? "" : checker.getLatestUrl());
            sender.sendMessage(messages.getMessage(
                    checker.isUpdateAvailable() ? "update-available" : "update-up-to-date", false, ph));
        });
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("phoenixcraft.admin")) {
            sender.sendMessage(messages.getMessage("reload-no-permission", true));
            return;
        }

        if (plugin.getFishApi() == null) {
            sender.sendMessage(messages.getMessage("reload-no-phoenixfish", true));
            return;
        }

        sender.sendMessage(messages.getMessage("reload-started", true));
        try {
            plugin.reloadCraftConfig();
        } catch (Exception e) {
            plugin.getLogger().severe("PhoenixCraft config reload failed: " + e.getMessage());
            sender.sendMessage(messages.getMessage("reload-failed", true));
            return;
        }
        sender.sendMessage(messages.getMessage("reload-success", true));

        sender.sendMessage(messages.getMessage("reload-phoenixfish-started", true));
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                // PhoenixFish's /phoenixfish reload requires a player sender, so dispatching
                // it as the console silently fails while still returning true. Run it as the
                // requesting player when possible so PhoenixFish actually reloads.
                boolean success;
                if (sender instanceof Player player) {
                    if (!player.hasPermission("phoenixfish.admin")) {
                        sender.sendMessage(messages.getMessage("reload-phoenixfish-failed", true));
                        return;
                    }
                    success = player.performCommand("phoenixfish reload");
                } else {
                    success = Bukkit.dispatchCommand(sender, "phoenixfish reload");
                }
                sender.sendMessage(messages.getMessage(
                        success ? "reload-phoenixfish-success" : "reload-phoenixfish-failed", true));
            } catch (Exception e) {
                plugin.getLogger().severe("PhoenixFish reload dispatch failed: " + e.getMessage());
                sender.sendMessage(messages.getMessage("reload-phoenixfish-failed", true));
            }
        });
    }

    private void handleQueue(Player player, String[] args) {
        if (queueManager == null || !queueManager.isEnabled()) {
            player.sendMessage(messages.getMessage("queue-disabled", true));
            return;
        }
        if (args.length < 2) {
            gui.openQueueMenu(player);
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "add", "ekle" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("queue-usage", true));
                    return;
                }
                int count = 1;
                if (args.length >= 4) {
                    try {
                        count = Math.max(1, Integer.parseInt(args[3]));
                    } catch (NumberFormatException e) {
                        player.sendMessage(messages.getMessage("queue-usage", true));
                        return;
                    }
                }
                gui.handleQueueAdd(player, args[2].toLowerCase(Locale.ROOT), count);
            }
            case "cancel", "iptal" -> {
                if (args.length >= 3) {
                    try {
                        int index = Integer.parseInt(args[2]) - 1;
                        boolean ok = queueManager.cancelEntry(player.getUniqueId(), index);
                        player.sendMessage(messages.getMessage(
                                ok ? "queue-entry-cancelled" : "queue-entry-not-found", true));
                    } catch (NumberFormatException e) {
                        player.sendMessage(messages.getMessage("queue-usage", true));
                    }
                } else {
                    int removed = queueManager.cancelAll(player.getUniqueId());
                    Map<String, String> ph = new HashMap<>();
                    ph.put("%count%", String.valueOf(removed));
                    player.sendMessage(messages.getMessage("queue-cancelled", true, ph));
                }
            }
            case "pause", "duraklat" -> {
                queueManager.setPaused(player.getUniqueId(), true);
                player.sendMessage(messages.getMessage("queue-paused", true));
            }
            case "resume", "devam" -> {
                queueManager.setPaused(player.getUniqueId(), false);
                player.sendMessage(messages.getMessage("queue-resumed", true));
            }
            case "repeat", "tekrar" -> {
                boolean on = queueManager.toggleAutoRepeat(player.getUniqueId());
                player.sendMessage(messages.getMessage(
                        on ? "queue-repeat-enabled" : "queue-repeat-disabled", true));
            }
            case "reorder", "move", "tasi" -> {
                if (args.length < 4) {
                    player.sendMessage(messages.getMessage("queue-usage", true));
                    return;
                }
                try {
                    int from = Integer.parseInt(args[2]) - 1;
                    int to = Integer.parseInt(args[3]) - 1;
                    boolean ok = queueManager.moveEntry(player.getUniqueId(), from, to);
                    player.sendMessage(messages.getMessage(
                            ok ? "queue-entry-moved" : "queue-entry-not-found", true));
                } catch (NumberFormatException e) {
                    player.sendMessage(messages.getMessage("queue-usage", true));
                }
            }
            default -> player.sendMessage(messages.getMessage("queue-usage", true));
        }
    }

    /** v1.4.0 — /pcraft seasons [xp|crafts|criticals] opens the season leaderboard GUI. */
    private void handleSeasons(Player player, String[] args) {
        if (plugin.getSeasonManager() == null || !plugin.getSeasonManager().isEnabled()) {
            player.sendMessage(messages.getMessage("seasons-disabled", true));
            return;
        }
        if (args.length >= 2) gui.setSeasonMetric(player, args[1]);
        gui.openSeasonsMenu(player);
    }

    /** v1.4.0 — /pcraft events opens the scheduled crafting events GUI. */
    private void handleEvents(Player player) {
        if (plugin.getCraftingEventManager() == null || !plugin.getCraftingEventManager().isEnabled()) {
            player.sendMessage(messages.getMessage("events-disabled", true));
            return;
        }
        gui.openEventsMenu(player);
    }

    /** v1.4.0 — /pcraft commissions [list|post <recipe> <count> <reward>|cancel <id>|claim <id>|abandon <id>] */
    private void handleCommissions(Player player, String[] args) {
        var manager = plugin.getCommissionManager();
        if (manager == null || !manager.isEnabled()) {
            player.sendMessage(messages.getMessage("commissions-disabled", true));
            return;
        }
        if (args.length < 2 || "list".equalsIgnoreCase(args[1]) || "liste".equalsIgnoreCase(args[1])) {
            gui.openCommissionsMenu(player);
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "post", "ekle" -> {
                if (args.length < 5) {
                    player.sendMessage(messages.getMessage("commissions-usage", true));
                    return;
                }
                int count;
                double reward;
                try {
                    count = Integer.parseInt(args[3]);
                    reward = Double.parseDouble(args[4]);
                } catch (NumberFormatException e) {
                    player.sendMessage(messages.getMessage("commissions-usage", true));
                    return;
                }
                String recipeId = args[2].toLowerCase(Locale.ROOT);
                String err = manager.post(player, recipeId, count, reward);
                if (err != null) {
                    player.sendMessage(messages.getMessage(err, true));
                    return;
                }
                // Find the just-posted commission id (newest by poster)
                String id = "";
                for (var c : manager.getAll()) {
                    if (c.posterUuid.equals(player.getUniqueId()) && c.recipeId.equalsIgnoreCase(recipeId)) {
                        id = c.id.toString();
                        break;
                    }
                }
                Map<String, String> ph = new HashMap<>();
                ph.put("%id%", id);
                ph.put("%recipe%", recipeId);
                ph.put("%count%", String.valueOf(count));
                ph.put("%reward%", String.format(Locale.US, "%.2f", reward));
                player.sendMessage(messages.getMessage("commissions-posted", true, ph));
            }
            case "cancel", "iptal" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("commissions-usage", true));
                    return;
                }
                UUID id = parseUuid(args[2]);
                if (id == null) {
                    player.sendMessage(messages.getMessage("commissions-not-found", true));
                    return;
                }
                String err = manager.cancel(player, id);
                if (err != null) player.sendMessage(messages.getMessage(err, true));
                else player.sendMessage(messages.getMessage("commissions-cancelled-command", true));
            }
            case "claim", "al" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("commissions-usage", true));
                    return;
                }
                UUID id = parseUuid(args[2]);
                if (id == null) {
                    player.sendMessage(messages.getMessage("commissions-not-found", true));
                    return;
                }
                String err = manager.claim(player, id);
                if (err != null) {
                    player.sendMessage(messages.getMessage(err, true));
                    return;
                }
                var c = manager.get(id);
                Map<String, String> ph = new HashMap<>();
                ph.put("%recipe%", c != null ? c.recipeId : "?");
                ph.put("%count%", String.valueOf(c != null ? c.count : 0));
                ph.put("%payout%", String.format(Locale.US, "%.2f", c != null ? manager.getPayout(c.reward) : 0));
                player.sendMessage(messages.getMessage("commissions-claimed", true, ph));
            }
            case "abandon", "birak" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("commissions-usage", true));
                    return;
                }
                UUID id = parseUuid(args[2]);
                if (id == null) {
                    player.sendMessage(messages.getMessage("commissions-not-found", true));
                    return;
                }
                String err = manager.abandon(player, id);
                player.sendMessage(messages.getMessage(err == null ? "commissions-abandoned" : err, true));
            }
            default -> player.sendMessage(messages.getMessage("commissions-usage", true));
        }
    }

    private static UUID parseUuid(String raw) {
        try {
            return UUID.fromString(raw);
        } catch (Exception e) {
            return null;
        }
    }

    /** v1.3.0 — /pcraft tree [recipe-id] opens the research list or a recipe tree. */
    private void handleResearch(Player player, String[] args) {
        if (plugin.getResearchManager() == null || !plugin.getResearchManager().isEnabled()) {
            player.sendMessage(messages.getMessage("research-disabled", true));
            return;
        }
        if (args.length < 2) {
            gui.openResearchList(player, 0);
            return;
        }
        String recipeId = args[1].toLowerCase(Locale.ROOT);
        if (plugin.getFishApi() == null || plugin.getFishApi().getCraftingRecipe(recipeId) == null) {
            Map<String, String> ph = new HashMap<>();
            ph.put("%recipe_id%", recipeId);
            player.sendMessage(messages.getMessage("craft-not-found", true, ph));
            return;
        }
        gui.openResearchTree(player, recipeId);
    }

    private void handleCoop(Player player, String[] args) {
        if (coopManager == null || !FeatureFlags.isEnabled(plugin, "crafting-coop")) {
            player.sendMessage(messages.getMessage("coop-disabled", true));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(messages.getMessage("coop-usage", true));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "host", "kur" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("coop-usage-host", true));
                    return;
                }
                String recipeId = args[2].toLowerCase(Locale.ROOT);
                if (plugin.getFishApi() == null
                        || plugin.getFishApi().getCraftingRecipe(recipeId) == null) {
                    player.sendMessage(messages.getMessage("coop-recipe-unknown", true));
                    return;
                }
                String err = coopManager.hostSession(player, recipeId);
                if (err != null) {
                    player.sendMessage(messages.getMessage(err, true));
                    return;
                }
                Map<String, String> ph = new HashMap<>();
                ph.put("%recipe%", recipeId);
                player.sendMessage(messages.getMessage("coop-host-success", true, ph));
            }
            case "join", "katil" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("coop-usage-join", true));
                    return;
                }
                Player host = Bukkit.getPlayerExact(args[2]);
                if (host == null) {
                    player.sendMessage(messages.getMessage("coop-not-found", true));
                    return;
                }
                String err = coopManager.joinSession(player, host.getUniqueId());
                if (err != null) {
                    player.sendMessage(messages.getMessage(err, true));
                    return;
                }
                Map<String, String> ph = new HashMap<>();
                ph.put("%host%", host.getName());
                player.sendMessage(messages.getMessage("coop-join-success", true, ph));
            }
            case "contribute", "katki" -> {
                if (args.length < 3) {
                    player.sendMessage(messages.getMessage("coop-usage-contribute", true));
                    return;
                }
                int slot;
                try {
                    slot = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    player.sendMessage(messages.getMessage("coop-usage-contribute", true));
                    return;
                }
                if (slot < 0 || slot > 35) {
                    player.sendMessage(messages.getMessage("coop-invalid-item", true));
                    return;
                }
                ItemStack item = player.getInventory().getItem(slot);
                if (item == null || item.getType().isAir()) {
                    player.sendMessage(messages.getMessage("coop-invalid-item", true));
                    return;
                }
                String itemName = item.getType().name().replace('_', ' ').toLowerCase(Locale.ROOT);
                String err = coopManager.contribute(player, slot, item);
                if (err != null) {
                    player.sendMessage(messages.getMessage(err, true));
                    return;
                }
                Map<String, String> ph = new HashMap<>();
                ph.put("%item%", itemName);
                player.sendMessage(messages.getMessage("coop-contribute-success", true, ph));
            }
            case "craft", "uret" -> {
                String err = coopManager.craftSession(player);
                if (err != null) {
                    player.sendMessage(messages.getMessage(err, true));
                    return;
                }
                player.sendMessage(messages.getMessage("coop-craft-success", true));
            }
            case "cancel", "iptal" -> {
                var session = coopManager.findSessionByPlayer(player.getUniqueId());
                if (session == null) {
                    player.sendMessage(messages.getMessage("coop-not-in-session", true));
                    return;
                }
                if (!session.hostUuid.equals(player.getUniqueId())) {
                    player.sendMessage(messages.getMessage("coop-not-host", true));
                    return;
                }
                coopManager.cancelSession(player);
                player.sendMessage(messages.getMessage("coop-leave-success", true));
            }
            case "leave", "ayril" -> {
                if (coopManager.findSessionByPlayer(player.getUniqueId()) == null) {
                    player.sendMessage(messages.getMessage("coop-not-in-session", true));
                    return;
                }
                coopManager.removePlayer(player.getUniqueId());
                player.sendMessage(messages.getMessage("coop-leave-success", true));
            }
            default -> player.sendMessage(messages.getMessage("coop-usage", true));
        }
    }

    private void sendHelp(Player player) {
        player.sendMessage(messages.getMessage("command-help-header", false));
        player.sendMessage(messages.getMessage("command-help-main", false));
        player.sendMessage(messages.getMessage("command-help-rods", false));
        player.sendMessage(messages.getMessage("command-help-baits", false));
        if (plugin.getConfig().getBoolean("search.enabled", true)) {
            player.sendMessage(messages.getMessage("command-help-search", false));
        }
        if (statsManager != null && statsManager.isEnabled()) {
            player.sendMessage(messages.getMessage("command-help-stats", false));
        }
        if (achievementManager != null && achievementManager.isEnabled()) {
            player.sendMessage(messages.getMessage("command-help-achievements", false));
        }
        if (recipeManager != null && recipeManager.isEnabled()) {
            player.sendMessage(messages.getMessage("command-help-recipes", false));
        }
        if (plugin.getConfig().getBoolean("recipe-book-crafting.enabled", false)) {
            player.sendMessage(messages.getMessage("command-help-craftbook", false));
        }
        if (rentalManager != null && rentalManager.isEnabled()) {
            player.sendMessage(messages.getMessage("command-help-rent", false));
        }
        if (blackMarketManager != null && blackMarketManager.isEnabled()) {
            player.sendMessage(messages.getMessage("command-help-blackmarket", false));
        }
        if (FeatureFlags.isEnabled(plugin, "crafting-table")) {
            player.sendMessage(messages.getMessage("command-help-table", false));
        }
        if (FeatureFlags.isEnabled(plugin, "crafting-queue")) {
            player.sendMessage(messages.getMessage("command-help-queue", false));
        }
        if (FeatureFlags.isEnabled(plugin, "crafting-coop")) {
            player.sendMessage(messages.getMessage("command-help-coop", false));
        }
        if (FeatureFlags.isEnabled(plugin, "artisan-board")) {
            player.sendMessage(messages.getMessage("command-help-orders", false));
        }
        if (FeatureFlags.isEnabled(plugin, "specializations")) {
            player.sendMessage(messages.getMessage("command-help-spec", false));
        }
        if (FeatureFlags.isEnabled(plugin, "research-tree")) {
            player.sendMessage(messages.getMessage("command-help-research", false));
        }
        if (FeatureFlags.isEnabled(plugin, "seasons")) {
            player.sendMessage(messages.getMessage("command-help-seasons", false));
        }
        if (FeatureFlags.isEnabled(plugin, "commissions")) {
            player.sendMessage(messages.getMessage("command-help-commissions", false));
        }
        if (FeatureFlags.isEnabled(plugin, "crafting-events")) {
            player.sendMessage(messages.getMessage("command-help-events", false));
        }
        player.sendMessage(messages.getMessage("command-help-sell", false));
        if (player.hasPermission("phoenixcraft.admin")) {
            player.sendMessage(messages.getMessage("command-help-giverecipe", false));
            player.sendMessage(messages.getMessage("command-help-reload", false));
            player.sendMessage(messages.getMessage("command-help-update", false));
        }
    }
}
