package com.phoenix.craft;

import com.phoenix.craft.achievements.AchievementManager;
import com.phoenix.craft.api.PhoenixCraftAPI;
import com.phoenix.craft.attributes.RecipeAttributesManager;
import com.phoenix.craft.batch.BatchPreviewManager;
import com.phoenix.craft.blackmarket.BlackMarketManager;
import com.phoenix.craft.command.CraftCommand;
import com.phoenix.craft.command.CraftTabCompleter;
import com.phoenix.craft.config.FeatureFlags;
import com.phoenix.craft.config.ManagerLifecycle;
import com.phoenix.craft.commissions.CommissionManager;
import com.phoenix.craft.coop.CoopManager;
import com.phoenix.craft.crafting.CraftingAnimationManager;
import com.phoenix.craft.crafting.CraftingOutcomeManager;
import com.phoenix.craft.crafting.TabsManager;
import com.phoenix.craft.crafting.UnlockConditionChecker;
import com.phoenix.craft.decay.RecipeDecayManager;
import com.phoenix.craft.discovery.DiscoveryManager;
import com.phoenix.craft.economy.EconomyManager;
import com.phoenix.craft.events.CraftingEventManager;
import com.phoenix.craft.favorites.FavoritesManager;
import com.phoenix.craft.gui.CraftingGUIManager;
import com.phoenix.craft.integration.PlaceholderSupport;
import com.phoenix.craft.listener.CraftingListener;
import com.phoenix.craft.orders.ArtisanBoardManager;
import com.phoenix.craft.queue.CraftingQueueManager;
import com.phoenix.craft.research.ResearchManager;
import com.phoenix.craft.seasons.SeasonManager;
import com.phoenix.craft.specialization.SpecializationManager;
import com.phoenix.craft.recipes.RecipeManager;
import com.phoenix.craft.rental.RentalManager;
import com.phoenix.craft.stats.StatsManager;
import com.phoenix.craft.steps.MultiStepManager;
import com.phoenix.craft.table.CraftingTableManager;
import com.phoenix.craft.update.UpdateChecker;
import com.phoenix.craft.util.MessageManager;
import com.phoenix.fish.api.PhoenixFishAPI;
import com.phoenix.fish.event.PhoenixFishReloadEvent;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * PhoenixCraft — categorized crafting GUI for PhoenixFish.
 *
 * <p>Modular architecture:
 * <ul>
 *   <li>{@link StatsManager} — per-player crafting stats</li>
 *   <li>{@link AchievementManager} — built-in + config-defined achievements</li>
 *   <li>{@link CraftingGUIManager} — GUI rendering + craft logic</li>
 *   <li>{@link MessageManager} — i18n loaded from lang/&lt;lang&gt;/*.yml</li>
 * </ul>
 *
 * <p>Every subsystem is gated by a {@code features.<name>.enabled} flag in
 * config.yml. Toggling a flag at runtime and running {@code /pcraft reload}
 * spins up or tears down the corresponding manager without a restart.</p>
 */
public final class PhoenixCraft extends JavaPlugin implements Listener {

    private PhoenixFishAPI fishApi;
    private CraftingGUIManager guiManager;
    private MessageManager messageManager;
    private StatsManager statsManager;
    private AchievementManager achievementManager;
    private EconomyManager economyManager;
    private RecipeManager recipeManager;
    private DiscoveryManager discoveryManager;
    private BlackMarketManager blackMarketManager;
    private RentalManager rentalManager;
    private FavoritesManager favoritesManager;

    // Advanced crafting features (F1/F2/F4-F12/F14)
    private RecipeAttributesManager attributesManager;
    private CraftingOutcomeManager outcomeManager;
    private UnlockConditionChecker unlockChecker;
    private MultiStepManager multiStepManager;
    private TabsManager tabsManager;
    private CraftingTableManager tableManager;
    private BatchPreviewManager batchPreviewManager;
    private CraftingQueueManager queueManager;
    private CoopManager coopManager;
    private RecipeDecayManager decayManager;
    private CraftingAnimationManager animationManager;

    private CraftCommand command;

    // v1.2.1 — public API service + soft PlaceholderAPI bridge
    private PhoenixCraftAPI api;
    private PlaceholderSupport placeholderSupport;

    // v1.3.0 — player experience managers
    private ArtisanBoardManager artisanBoardManager;
    private SpecializationManager specializationManager;
    private ResearchManager researchManager;

    // v1.4.0 — larger systems
    private SeasonManager seasonManager;
    private CommissionManager commissionManager;
    private CraftingEventManager craftingEventManager;
    private UpdateChecker updateChecker;

    @Override
    public void onEnable() {
        // 1. Save default config + language files
        saveDefaultConfig();
        // Only extract bundled language files if they don't exist yet —
        // saveResource(..., false) logs a warning every startup otherwise.
        if (!new java.io.File(getDataFolder(), "messages_en.yml").exists()) {
            saveResource("messages_en.yml", false);
        }
        if (!new java.io.File(getDataFolder(), "messages_tr.yml").exists()) {
            saveResource("messages_tr.yml", false);
        }

        // 2. Load MessageManager (reads config.yml → settings.language)
        this.messageManager = new MessageManager(this);

        // 3. Hook into PhoenixFish
        Plugin fishPlugin = Bukkit.getPluginManager().getPlugin("PhoenixFish");
        if (fishPlugin == null || !fishPlugin.isEnabled()) {
            getLogger().severe("======================================================");
            getLogger().severe(messageManager.getPlainMessage("console-phoenixfish-not-found"));
            getLogger().severe("======================================================");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        this.fishApi = Bukkit.getServicesManager().load(PhoenixFishAPI.class);
        if (this.fishApi == null) {
            getLogger().severe(messageManager.getPlainMessage("console-phoenixfish-api-not-registered"));
            getLogger().severe(messageManager.getPlainMessage("console-phoenixfish-api-not-registered-hint"));
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        if (!fishApi.isCraftingAvailable()) {
            getLogger().warning(messageManager.getPlainMessage("console-xp-system-disabled"));
            getLogger().warning(messageManager.getPlainMessage("console-xp-system-disabled-hint"));
        }

        // 4. Core managers (stats, achievements, economy, recipes, discovery,
        //    black market, rentals, favorites) — only created when enabled.
        syncCoreManagers(true);

        // 5. GUI manager — accepts nullable managers and skips rendering the
        //    corresponding buttons when a manager is null.
        this.guiManager = new CraftingGUIManager(this, fishApi, messageManager,
                statsManager, achievementManager, economyManager, recipeManager,
                discoveryManager, blackMarketManager, favoritesManager);

        // 6. Advanced crafting features (F1/F2/F4-F12/F14)
        syncAdvancedManagers(true);
        rebindManagers();

        // 6b. Public API service + PlaceholderAPI bridge (soft dependency)
        this.api = new PhoenixCraftAPI(this);
        Bukkit.getServicesManager().register(PhoenixCraftAPI.class, this.api, this, ServicePriority.Normal);
        this.placeholderSupport = new PlaceholderSupport(this);
        this.placeholderSupport.sync();

        // 7. Register listeners (always — the listener exits immediately when
        //    the clicked inventory isn't a PhoenixCraft GUI).
        Bukkit.getPluginManager().registerEvents(
                new CraftingListener(this, guiManager, fishApi, messageManager), this);
        // Self-register for PhoenixFishReloadEvent, PluginDisableEvent,
        // PlayerQuitEvent, PlayerJoinEvent
        Bukkit.getPluginManager().registerEvents(this, this);

        // 8. Register command
        PluginCommand cmd = getCommand("pcraft");
        if (cmd != null) {
            this.command = new CraftCommand(this, guiManager, messageManager,
                    statsManager, achievementManager, economyManager, recipeManager,
                    rentalManager, blackMarketManager, queueManager, coopManager);
            cmd.setExecutor(command);
            cmd.setTabCompleter(new CraftTabCompleter());
            command.refreshManagers();
        } else {
            getLogger().severe("plugin.yml'de 'pcraft' komutu tanımlı değil!");
        }

        // 9. Schedule auto-save (always scheduled — each manager saves only
        //    when dirty, so this also covers managers enabled via reload).
        scheduleAutoSave();

        // 10. Log success
        Map<String, String> ph = new HashMap<>();
        ph.put("%version%", getPluginMeta().getVersion());
        ph.put("%class%", fishApi.getClass().getName());
        getLogger().info(messageManager.getPlainMessage("console-plugin-enabled", ph));
        getLogger().info(messageManager.getPlainMessage("console-connected-api", ph));
    }

    // =====================================================================
    //  Manager lifecycle (shared by onEnable + /pcraft reload)
    // =====================================================================

    /**
     * Create managers whose feature flag is enabled and shut down/remove
     * managers whose flag was turned off. Dependencies are resolved in
     * order (e.g. achievements re-bind to the current StatsManager).
     */
    private void syncCoreManagers(boolean initial) {
        // stats
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "stats"), statsManager != null)) {
            case CREATE -> this.statsManager = new StatsManager(this);
            case SHUTDOWN -> {
                statsManager.shutdown();
                this.statsManager = null;
                getLogger().info("StatsManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("StatsManager disabled by features.stats.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // achievements (depends on stats)
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "achievements"), achievementManager != null)) {
            case CREATE -> this.achievementManager = new AchievementManager(this, statsManager, messageManager);
            case KEEP -> achievementManager.setStatsManager(statsManager);
            case SHUTDOWN -> {
                achievementManager.shutdown();
                this.achievementManager = null;
                getLogger().info("AchievementManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("AchievementManager disabled by features.achievements.enabled=false — zero overhead.");
            }
        }

        // economy
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "economy"), economyManager != null)) {
            case CREATE -> this.economyManager = new EconomyManager(this, fishApi);
            case SHUTDOWN -> {
                this.economyManager = null;
                getLogger().info("EconomyManager disabled by features.economy.enabled=false — zero overhead.");
            }
            case NONE -> {
                if (initial) getLogger().info("EconomyManager disabled by features.economy.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // recipe-sharing
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "recipe-sharing"), recipeManager != null)) {
            case CREATE -> this.recipeManager = new RecipeManager(this, fishApi, messageManager);
            case SHUTDOWN -> {
                recipeManager.shutdown();
                this.recipeManager = null;
                getLogger().info("RecipeManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("RecipeManager disabled by features.recipe-sharing.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // discovery
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "discovery"), discoveryManager != null)) {
            case CREATE -> this.discoveryManager = new DiscoveryManager(this, messageManager);
            case SHUTDOWN -> {
                discoveryManager.shutdown();
                this.discoveryManager = null;
                getLogger().info("DiscoveryManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("DiscoveryManager disabled by features.discovery.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // black market
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "blackmarket"), blackMarketManager != null)) {
            case CREATE -> this.blackMarketManager = new BlackMarketManager(this, fishApi);
            case SHUTDOWN -> {
                blackMarketManager.shutdown();
                this.blackMarketManager = null;
                getLogger().info("BlackMarketManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("BlackMarketManager disabled by features.blackmarket.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // recipe rental
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "recipe-rental"), rentalManager != null)) {
            case CREATE -> this.rentalManager = new RentalManager(this, fishApi, messageManager);
            case SHUTDOWN -> {
                rentalManager.shutdown();
                this.rentalManager = null;
                getLogger().info("RentalManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("RentalManager disabled by features.recipe-rental.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // favorites
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "favorites"), favoritesManager != null)) {
            case CREATE -> {
                this.favoritesManager = new FavoritesManager(this);
                this.favoritesManager.load();
            }
            case SHUTDOWN -> {
                favoritesManager.shutdown();
                this.favoritesManager = null;
                getLogger().info("FavoritesManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("FavoritesManager disabled by features.favorites.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // v1.3.0 — Artisan Board (daily / weekly crafting orders)
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "artisan-board"), artisanBoardManager != null)) {
            case CREATE -> this.artisanBoardManager = new ArtisanBoardManager(this, this::getFishApi);
            case SHUTDOWN -> {
                artisanBoardManager.shutdown();
                this.artisanBoardManager = null;
                getLogger().info("ArtisanBoardManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("ArtisanBoardManager disabled by features.artisan-board.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // v1.3.0 — Crafting specializations
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "specializations"), specializationManager != null)) {
            case CREATE -> this.specializationManager = new SpecializationManager(this, this::getFishApi);
            case SHUTDOWN -> {
                specializationManager.shutdown();
                this.specializationManager = null;
                getLogger().info("SpecializationManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("SpecializationManager disabled by features.specializations.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // v1.3.0 — Research / recipe tree tracking
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "research-tree"), researchManager != null)) {
            case CREATE -> this.researchManager = new ResearchManager(this);
            case SHUTDOWN -> {
                researchManager.shutdown();
                this.researchManager = null;
                getLogger().info("ResearchManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("ResearchManager disabled by features.research-tree.enabled=false — zero overhead.");
            }
            default -> { }
        }
        // v1.4.0 — Crafting Seasons / leaderboards
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "seasons"), seasonManager != null)) {
            case CREATE -> this.seasonManager = new SeasonManager(this, this::getFishApi);
            case SHUTDOWN -> {
                seasonManager.shutdown();
                this.seasonManager = null;
                getLogger().info("SeasonManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("SeasonManager disabled by features.seasons.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // v1.4.0 — Player Commission Board
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "commissions"), commissionManager != null)) {
            case CREATE -> this.commissionManager = new CommissionManager(this, this::getFishApi);
            case SHUTDOWN -> {
                commissionManager.shutdown();
                this.commissionManager = null;
                getLogger().info("CommissionManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("CommissionManager disabled by features.commissions.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // v1.4.0 — Scheduled crafting events
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "crafting-events"), craftingEventManager != null)) {
            case CREATE -> this.craftingEventManager = new CraftingEventManager(this, this::getFishApi);
            case SHUTDOWN -> {
                craftingEventManager.shutdown();
                this.craftingEventManager = null;
                getLogger().info("CraftingEventManager disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("CraftingEventManager disabled by features.crafting-events.enabled=false — zero overhead.");
            }
            default -> { }
        }

        // v1.4.0 — free GitHub Releases update notifier
        switch (ManagerLifecycle.decide(FeatureFlags.isEnabled(this, "update-checker"), updateChecker != null)) {
            case CREATE -> this.updateChecker = new UpdateChecker(this);
            case SHUTDOWN -> {
                updateChecker.shutdown();
                this.updateChecker = null;
                getLogger().info("UpdateChecker disabled — shut down.");
            }
            case NONE -> {
                if (initial) getLogger().info("UpdateChecker disabled by features.update-checker.enabled=false — zero overhead.");
            }
            default -> { }
        }
    }

    /**
     * Create/shut down advanced managers (F1/F2/F4-F12/F14) based on the
     * current feature flags. Requires {@link #guiManager} to be constructed.
     */
    private void syncAdvancedManagers(boolean initial) {
        boolean attrsNeeded = FeatureFlags.isEnabled(this, "success-failure-rate")
                || FeatureFlags.isEnabled(this, "critical-success")
                || FeatureFlags.isEnabled(this, "multi-step")
                || FeatureFlags.isEnabled(this, "material-scaling")
                || FeatureFlags.isEnabled(this, "conditional-unlock");
        if (attrsNeeded) {
            if (attributesManager == null) {
                this.attributesManager = new RecipeAttributesManager(this);
            } else {
                attributesManager.reload();
            }
        } else {
            // Attribute consumers cannot work without the attributes manager.
            this.outcomeManager = null;
            this.unlockChecker = null;
            if (multiStepManager != null) {
                multiStepManager.shutdown();
                this.multiStepManager = null;
            }
            this.attributesManager = null;
        }

        // F4/F5 outcome rolls (requires the attributes manager)
        if (ManagerLifecycle.shouldEnable(
                FeatureFlags.isEnabled(this, "success-failure-rate")
                        || FeatureFlags.isEnabled(this, "critical-success"),
                attributesManager != null)) {
            if (outcomeManager == null) {
                this.outcomeManager = new CraftingOutcomeManager(this, this::getFishApi, attributesManager);
            }
        } else if (outcomeManager != null) {
            this.outcomeManager = null;
        }

        // F8 conditional unlock
        if (ManagerLifecycle.shouldEnable(FeatureFlags.isEnabled(this, "conditional-unlock"),
                attributesManager != null)) {
            if (unlockChecker == null) {
                this.unlockChecker = new UnlockConditionChecker(this, this::getFishApi,
                        attributesManager, statsManager, discoveryManager);
                getLogger().info("UnlockConditionChecker enabled — conditional recipe unlocks active.");
            }
        } else if (unlockChecker != null) {
            this.unlockChecker = null;
        }

        // F6 multi-step
        if (ManagerLifecycle.shouldEnable(FeatureFlags.isEnabled(this, "multi-step"),
                attributesManager != null)) {
            if (multiStepManager == null) {
                this.multiStepManager = new MultiStepManager(this, this::getFishApi, attributesManager);
            }
        } else if (multiStepManager != null) {
            multiStepManager.shutdown();
            this.multiStepManager = null;
        }

        // F1 tabs
        if (FeatureFlags.isEnabled(this, "tabs")) {
            if (tabsManager == null) {
                this.tabsManager = new TabsManager(this, this::getFishApi);
            } else {
                tabsManager.refresh();
            }
        } else if (tabsManager != null) {
            this.tabsManager = null;
        }

        // F12 recipe decay (requires recipe-sharing)
        if (ManagerLifecycle.shouldEnable(FeatureFlags.isEnabled(this, "recipe-decay"),
                recipeManager != null)) {
            if (decayManager == null) {
                this.decayManager = new RecipeDecayManager(this, recipeManager);
            }
        } else if (decayManager != null) {
            decayManager.shutdown();
            this.decayManager = null;
        } else if (initial && FeatureFlags.isEnabled(this, "recipe-decay")) {
            getLogger().warning("RecipeDecayManager skipped — requires features.recipe-sharing.enabled=true.");
        }

        // F14 crafting animation
        if (FeatureFlags.isEnabled(this, "crafting-animation")) {
            if (animationManager == null) {
                this.animationManager = new CraftingAnimationManager(this);
            }
        } else if (animationManager != null) {
            animationManager.cancelAll();
            this.animationManager = null;
        }

        // F11 co-op crafting (keep the instance on disable so pending item
        // refunds for offline players aren't lost)
        if (FeatureFlags.isEnabled(this, "crafting-coop")) {
            if (coopManager == null) {
                this.coopManager = new CoopManager(this, this::getFishApi);
                getLogger().info("CoopManager enabled — co-op crafting sessions available via /pcraft coop.");
            }
        } else if (coopManager != null) {
            coopManager.clear();
        }

        // F2 crafting table (GUI-dependent)
        if (FeatureFlags.isEnabled(this, "crafting-table")) {
            if (tableManager == null && guiManager != null) {
                this.tableManager = new CraftingTableManager(this, this::getFishApi, guiManager);
            }
        } else if (tableManager != null) {
            if (guiManager != null) guiManager.closeTableGUIs();
            this.tableManager = null;
        }

        // F9 batch preview (GUI-dependent)
        if (FeatureFlags.isEnabled(this, "batch-preview") && guiManager != null) {
            if (batchPreviewManager == null) {
                this.batchPreviewManager = new BatchPreviewManager(this, this::getFishApi, guiManager);
            }
            batchPreviewManager.setAdvanced(attributesManager, outcomeManager);
        } else if (batchPreviewManager != null) {
            this.batchPreviewManager = null;
        }

        // F10 crafting queue (GUI-dependent)
        if (FeatureFlags.isEnabled(this, "crafting-queue")) {
            if (queueManager == null) {
                this.queueManager = new CraftingQueueManager(this, this::getFishApi);
                final CraftingGUIManager gui = guiManager;
                this.queueManager.setExecutor((p, r) -> gui.executeQueuedCraft(p, r));
            }
        } else if (queueManager != null) {
            queueManager.shutdown();
            this.queueManager = null;
        }
    }

    /** Push current manager references into the GUI + command handlers. */
    private void rebindManagers() {
        if (guiManager != null) {
            guiManager.refreshCoreManagers(statsManager, achievementManager, economyManager,
                    recipeManager, discoveryManager, blackMarketManager, favoritesManager);
            guiManager.setAttributesManager(attributesManager);
            guiManager.setOutcomeManager(outcomeManager);
            guiManager.setUnlockChecker(unlockChecker);
            guiManager.setMultiStepManager(multiStepManager);
            guiManager.setTabsManager(tabsManager);
            guiManager.setCoopManager(coopManager);
            guiManager.setRentalManager(rentalManager);
            guiManager.setDecayManager(decayManager);
            guiManager.setAnimationManager(animationManager);
            guiManager.setTableManager(tableManager);
            guiManager.setBatchPreviewManager(batchPreviewManager);
            guiManager.setQueueManager(queueManager);
            guiManager.setArtisanBoardManager(artisanBoardManager);
            guiManager.setSpecializationManager(specializationManager);
            guiManager.setResearchManager(researchManager);
            guiManager.setSeasonManager(seasonManager);
            guiManager.setCommissionManager(commissionManager);
            guiManager.setCraftingEventManager(craftingEventManager);
        }
        // Live fee-discount provider: Artisan specialization + active crafting events.
        if (economyManager != null) {
            economyManager.setFeeDiscountPercentProvider(uuid -> {
                double pct = 0.0;
                if (specializationManager != null) pct += specializationManager.feeDiscountPercent(uuid);
                if (craftingEventManager != null && craftingEventManager.isEnabled()) {
                    pct += craftingEventManager.getActiveFeeDiscountPercent();
                }
                return Math.min(100.0, pct);
            });
        }
        if (command != null) {
            command.refreshManagers();
        }
    }

    @Override
    public void onDisable() {
        // Remove public API service + PlaceholderAPI expansion first so other
        // plugins never call into half-shut-down managers.
        if (placeholderSupport != null) {
            placeholderSupport.unregister();
        }
        Bukkit.getServicesManager().unregisterAll(this);

        // Close any open crafting GUIs first (the F2 table GUI returns its
        // grid items via the InventoryCloseEvent listener).
        if (guiManager != null) {
            guiManager.closeAllGUIs();
        }

        // Save stats + achievements + recipes + every other persistent manager
        if (statsManager != null) {
            statsManager.shutdown();
        }
        if (achievementManager != null) {
            achievementManager.shutdown();
        }
        if (recipeManager != null) {
            recipeManager.shutdown();
        }
        if (discoveryManager != null) {
            discoveryManager.shutdown();
        }
        if (blackMarketManager != null) {
            blackMarketManager.shutdown();
        }
        if (rentalManager != null) {
            rentalManager.shutdown();
        }
        if (favoritesManager != null) {
            favoritesManager.shutdown();
        }
        if (multiStepManager != null) {
            multiStepManager.shutdown();
        }
        if (queueManager != null) {
            queueManager.shutdown();
        }
        if (decayManager != null) {
            decayManager.shutdown();
        }
        if (animationManager != null) {
            animationManager.cancelAll();
        }
        if (coopManager != null) {
            coopManager.clear();
        }
        if (artisanBoardManager != null) {
            artisanBoardManager.shutdown();
        }
        if (specializationManager != null) {
            specializationManager.shutdown();
        }
        if (researchManager != null) {
            researchManager.shutdown();
        }
        if (seasonManager != null) {
            seasonManager.shutdown();
        }
        if (commissionManager != null) {
            commissionManager.shutdown();
        }
        if (craftingEventManager != null) {
            craftingEventManager.shutdown();
        }
        if (updateChecker != null) {
            updateChecker.shutdown();
        }

        if (messageManager != null) {
            getLogger().info(messageManager.getPlainMessage("console-plugin-disabled"));
        } else {
            getLogger().info("PhoenixCraft disabled.");
        }
    }

    /**
     * Periodic auto-save of every dirty persistent manager. Runs regardless
     * of which features were enabled at boot, so managers created later via
     * reload are covered too.
     */
    private void scheduleAutoSave() {
        long intervalSec = getConfig().getLong("stats.auto-save-interval-seconds", 60);
        if (intervalSec <= 0) return;

        long intervalTicks = Math.max(20L, intervalSec * 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (statsManager != null) {
                statsManager.save();
            }
            if (decayManager != null) {
                decayManager.save();
            }
            if (multiStepManager != null) {
                multiStepManager.save();
            }
            if (achievementManager != null) {
                achievementManager.saveUnlocks();
            }
            if (recipeManager != null) {
                recipeManager.save();
            }
            if (discoveryManager != null) {
                discoveryManager.save();
            }
            if (rentalManager != null) {
                rentalManager.save();
            }
            if (favoritesManager != null) {
                favoritesManager.save();
            }
            if (queueManager != null) {
                queueManager.save();
            }
            if (artisanBoardManager != null) {
                artisanBoardManager.save();
            }
            if (specializationManager != null) {
                specializationManager.save();
            }
            if (researchManager != null) {
                researchManager.save();
            }
            if (seasonManager != null) {
                seasonManager.save();
            }
            if (commissionManager != null) {
                commissionManager.save();
            }
        }, intervalTicks, intervalTicks);
    }

    // =====================================================================
    //  Lifecycle event handlers
    // =====================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPhoenixFishReload(PhoenixFishReloadEvent event) {
        if (guiManager == null) return;
        getLogger().info("PhoenixFish reload detected (took " + event.getDurationMs()
                + "ms) — closing all open crafting GUIs.");
        for (Player p : Bukkit.getOnlinePlayers()) {
            guiManager.getPlayerState().clearSearchInput(p.getUniqueId());
        }
        if (attributesManager != null) attributesManager.reload();
        if (tabsManager != null) tabsManager.refresh();
        guiManager.closeAllGUIs();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPhoenixFishDisabled(PluginDisableEvent event) {
        if (guiManager == null) return;
        if (event.getPlugin() == null) return;
        if (!"PhoenixFish".equals(event.getPlugin().getName())) return;

        getLogger().warning("PhoenixFish was disabled at runtime! Closing all crafting GUIs.");
        getLogger().warning("Crafting will be unavailable until PhoenixFish is re-enabled.");
        guiManager.closeAllGUIs();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (coopManager != null) {
            coopManager.refundPending(event.getPlayer());
        }
        if (seasonManager != null && seasonManager.isEnabled()) {
            seasonManager.deliverPending(event.getPlayer());
        }
        if (updateChecker != null) {
            updateChecker.notifyAdminOnJoin(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (guiManager != null) {
            guiManager.clearCooldown(uuid);
            guiManager.getPlayerState().clear(uuid);
        }
        if (animationManager != null) animationManager.cancelFor(uuid);
        if (coopManager != null) coopManager.removePlayer(uuid);
        if (updateChecker != null) updateChecker.clearJoinNotice(uuid);
    }

    // =====================================================================
    //  Getters
    // =====================================================================

    public PhoenixFishAPI getFishApi() {
        return fishApi;
    }

    /** Public PhoenixCraftAPI registered in Bukkit's ServicesManager. */
    public PhoenixCraftAPI getPhoenixCraftAPI() {
        return api;
    }

    public PlaceholderSupport getPlaceholderSupport() {
        return placeholderSupport;
    }

    public CraftingGUIManager getGuiManager() {
        return guiManager;
    }

    public MessageManager getMessageManager() {
        return messageManager;
    }

    public StatsManager getStatsManager() {
        return statsManager;
    }

    public AchievementManager getAchievementManager() {
        return achievementManager;
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }

    public RecipeManager getRecipeManager() {
        return recipeManager;
    }

    public DiscoveryManager getDiscoveryManager() {
        return discoveryManager;
    }

    public BlackMarketManager getBlackMarketManager() {
        return blackMarketManager;
    }

    public RentalManager getRentalManager() {
        return rentalManager;
    }

    public FavoritesManager getFavoritesManager() {
        return favoritesManager;
    }

    public RecipeAttributesManager getAttributesManager() { return attributesManager; }
    public CraftingOutcomeManager getOutcomeManager() { return outcomeManager; }
    public UnlockConditionChecker getUnlockChecker() { return unlockChecker; }
    public MultiStepManager getMultiStepManager() { return multiStepManager; }
    public TabsManager getTabsManager() { return tabsManager; }
    public CraftingTableManager getTableManager() { return tableManager; }
    public BatchPreviewManager getBatchPreviewManager() { return batchPreviewManager; }
    public CraftingQueueManager getQueueManager() { return queueManager; }
    public CoopManager getCoopManager() { return coopManager; }
    public RecipeDecayManager getDecayManager() { return decayManager; }
    public CraftingAnimationManager getAnimationManager() { return animationManager; }

    public ArtisanBoardManager getArtisanBoardManager() { return artisanBoardManager; }
    public SpecializationManager getSpecializationManager() { return specializationManager; }
    public ResearchManager getResearchManager() { return researchManager; }
    public SeasonManager getSeasonManager() { return seasonManager; }
    public CommissionManager getCommissionManager() { return commissionManager; }
    public CraftingEventManager getCraftingEventManager() { return craftingEventManager; }
    public UpdateChecker getUpdateChecker() { return updateChecker; }

    /**
     * Reload PhoenixCraft config + language files. Called by /pcraft reload.
     *
     * <p>Re-reads config.yml, reloads MessageManager, then synchronises the
     * manager lifecycle with the feature flags: managers whose flag was
     * turned on are created and loaded, managers whose flag was turned off
     * are shut down (saving their data and cancelling tasks). GUI/command
     * references are rebound and open crafting GUIs are closed so they
     * re-render with the new config. Achievement definitions are only read
     * at manager construction — if achievements were already enabled, turn
     * the feature off and on (or restart) to reload definitions.</p>
     */
    public void reloadCraftConfig() {
        // Step 1: re-read config.yml from disk
        reloadConfig();

        // Step 2: reload MessageManager (settings.language + lang files)
        if (messageManager != null) {
            messageManager.reload();
        }

        // Step 3: apply feature-flag changes (create/teardown managers)
        syncCoreManagers(false);
        syncAdvancedManagers(false);
        rebindManagers();
        if (artisanBoardManager != null) artisanBoardManager.reload();
        if (seasonManager != null) seasonManager.reload();
        if (commissionManager != null) commissionManager.reload();
        if (craftingEventManager != null) craftingEventManager.reload();
        if (updateChecker != null) updateChecker.reload();
        if (placeholderSupport != null) placeholderSupport.sync();

        // Step 4: clear stale pending searches and close open GUIs so menus
        // are rebuilt with fresh manager references / config values.
        if (guiManager != null) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                guiManager.getPlayerState().clearSearchInput(p.getUniqueId());
            }
            guiManager.closeAllGUIs();
        }

        // Step 5: log the resulting state so admins can verify the reload.
        if (economyManager != null) {
            getLogger().info("EconomyManager after reload: enabled="
                    + economyManager.isEnabled()
                    + ", default-fee=$" + getConfig().getDouble("economy.default-fee", 0.0)
                    + ", charge-per-item-in-bulk="
                    + getConfig().getBoolean("economy.charge-per-item-in-bulk", true));
        }
        if (statsManager != null) {
            getLogger().info("StatsManager after reload: enabled=" + statsManager.isEnabled());
        }
        if (achievementManager != null) {
            getLogger().info("AchievementManager after reload: enabled=" + achievementManager.isEnabled());
        }
        if (discoveryManager != null) {
            getLogger().info("DiscoveryManager after reload: enabled=" + discoveryManager.isEnabled()
                    + ", bonus-xp-multiplier=" + getConfig().getDouble("discovery.bonus-xp-multiplier", 4.0));
        }
        if (recipeManager != null) {
            getLogger().info("RecipeManager after reload: enabled=" + recipeManager.isEnabled()
                    + ", require-learning=" + recipeManager.isRequireLearning());
        }
        if (rentalManager != null) {
            getLogger().info("RentalManager after reload: enabled=" + rentalManager.isEnabled());
        }
        if (blackMarketManager != null) {
            getLogger().info("BlackMarketManager after reload: enabled=" + blackMarketManager.isEnabled()
                    + ", refresh-interval-min=" + getConfig().getLong("blackmarket.refresh-interval-minutes", 360));
        }
        if (favoritesManager != null) {
            getLogger().info("FavoritesManager after reload: enabled=" + favoritesManager.isEnabled());
        }
        if (placeholderSupport != null) {
            getLogger().info("PlaceholderAPI integration after reload: registered="
                    + placeholderSupport.isRegistered());
        }
        getLogger().info("PhoenixCraft reload complete — managers synced with feature flags.");
    }
}
