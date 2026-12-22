<div align="center">

# PhoenixCraft

**Categorized crafting GUI for PhoenixFish.**

Craft custom fishing rods and baits through a clean, fully configurable menu with crafting levels, queue, co-op, crafting table, batch preview and much more.

<br>

[![Latest release](https://img.shields.io/github/v/release/SudoPH/PhoenixCraft?style=for-the-badge&color=38BDF8&label=Latest)](https://github.com/SudoPH/PhoenixCraft/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/SudoPH/PhoenixCraft/total?style=for-the-badge&color=22C55E&label=Downloads)](https://github.com/SudoPH/PhoenixCraft/releases)
[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg?style=for-the-badge)](https://github.com/the-shop/mitnc/blob/main/LICENSE)

![Paper](https://img.shields.io/badge/Paper-1.21%2B-0EA5E9?style=flat-square)
![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?style=flat-square)
![Requires](https://img.shields.io/badge/Requires-PhoenixFish%201.3.4%2B-38BDF8?style=flat-square)
![Status](https://img.shields.io/badge/Status-Stable-22C55E?style=flat-square)

<br>

[**Download**](https://github.com/SudoPH/PhoenixCraft/releases/latest) ·
[**Installation**](#-installation) ·
[**Usage**](#-usage) ·
[**Configuration**](#-configuration) ·
[**Report a bug**](https://github.com/SudoPH/PhoenixCraft/issues)

</div>

<br>

> [!NOTE]
> **PhoenixCraft v1.2.0 is the first fully tested stable release.** Every feature flag is wired end-to-end, reload manager lifecycle is live, and English, Turkish and Simplified Chinese localizations are at full key parity. Tested with **PhoenixFish 1.7.1** on Paper 26.1.2 and Paper 26.3.

<br>

## ✨ What is it?

PhoenixCraft is a standalone **crafting GUI module** for the [PhoenixFish](https://github.com/SudoPH/PhoenixFish) fishing plugin. Players craft custom fishing rods and baits through a categorized menu, gated by PhoenixFish's crafting level and XP progression.

| | |
|:--|:--|
| 🎣 **Rods & baits** | 8-tier rod progression and 13 baits from PhoenixFish recipes |
| 🗂️ **Category tabs & slots** | Tabbed category menus, configurable 54-slot layout and action bar |
| 🔍 **Search, filter & sort** | Command/chat search, craftable/locked filters, ID/level/XP/tier sorting |
| ⭐ **Favorites** | Persistent per-player recipe bookmarks with a paginated favorites GUI |
| ⚙️ **Advanced crafting** | Success/failure chance, critical success, material scaling, conditional unlocks, multi-step recipes, per-recipe sounds |
| ⚡ **Batch preview** | 27-slot confirmation preview before executing a bulk craft |
| 📥 **Crafting queue** | Persistent `/pcraft queue` executed one craft per tick with the full craft pipeline |
| 👥 **Co-op crafting** | Host/join/contribute/craft sessions with contribution refunds |
| 🛠️ **Crafting table** | Interactive 3×3 grid (`/pcraft table`) that matches recipes and returns leftovers on close |
| 🏆 **Progression** | Stats, 9 achievement types, discovery bonus XP and recipe decay |
| 💰 **Economy, sharing, rental & black market** | Optional PhoenixFish-balance fees, recipe learning/books, player rentals and rotating black market |
| 🌍 **Localization** | English, Turkish and Simplified Chinese (`en`, `tr`, `zh_cn`) with full key parity |
| 🔄 **Live reload** | `/pcraft reload` applies language/config changes and spins up or tears down managers with feature flags |

<br>

## 📦 Installation

### Requirements

| Requirement | Version |
|:--|:--|
| Server software | **Paper 1.21+** (tested on Paper 26.1.2 and 26.3) |
| Java | **21** |
| [PhoenixFish](https://github.com/SudoPH/PhoenixFish/releases/latest) | **1.3.4 or newer** (hard dependency, `depend: [PhoenixFish]`; tested with 1.7.1) |

### Steps

1. Download **PhoenixFish** from its [releases page](https://github.com/SudoPH/PhoenixFish/releases/latest) and drop it into `plugins/`.
2. Download **PhoenixCraft** from the [latest release](https://github.com/SudoPH/PhoenixCraft/releases/latest) and drop it into `plugins/` too.
3. Start the server.
4. Check the console. You should see output like this:

   ```text
   [PhoenixFish] PhoenixFish başarıyla etkinleştirildi!
   [PhoenixCraft] Loaded language: tr
   [PhoenixCraft] PhoenixCraft v1.2.0 enabled.
   [PhoenixCraft] Connected to PhoenixFishAPI: com.phoenix.fish.api.PhoenixFishAPI
   ```

5. Join the game and run `/pcraft`.

> [!NOTE]
> If PhoenixFish is missing or its API service is unavailable, PhoenixCraft disables itself cleanly instead of throwing errors. Make sure both jars are in `plugins/`.

> [!TIP]
> Reload PhoenixFish with `/pf reload`. PhoenixCraft listens for `PhoenixFishReloadEvent` and closes open crafting menus automatically so players never see stale recipe data.

<br>

## 🎮 Usage

### Commands

All commands are under `/pcraft` (alias `/pc`).

| Command | Description |
|:--|:--|
| `/pcraft` | Opens the main menu |
| `/pcraft rods` / `/pcraft baits` | Jump straight to the rods / baits category |
| `/pcraft search [query]` | Search recipes; without a query opens chat search input |
| `/pcraft table` | Opens the interactive 3×3 crafting table GUI |
| `/pcraft queue` | Opens your crafting queue GUI |
| `/pcraft queue add <recipe-id> [count]` | Add a recipe to the queue |
| `/pcraft queue cancel` | Cancel all queued crafts |
| `/pcraft coop host <recipe-id>` | Host a co-op crafting session |
| `/pcraft coop join <player>` | Join a player's co-op session |
| `/pcraft coop contribute <slot>` | Contribute the stack in inventory slot (0–35) |
| `/pcraft coop craft` / `/pcraft coop cancel` | Execute / cancel the host's co-op session |
| `/pcraft coop leave` | Leave a co-op session |
| `/pcraft stats` | View your crafting statistics and leaderboard |
| `/pcraft achievements` | View crafting achievements |
| `/pcraft recipes` | View learned recipes (requires recipe sharing) |
| `/pcraft craftbook <recipe-id>` | Craft a recipe book |
| `/pcraft rent <offer\|accept\|list\|cancel> …` | Recipe rental commands |
| `/pcraft blackmarket [refresh]` | Open the black market GUI (`refresh` is admin-only) |
| `/pcraft sell <all\|hand>` | Sell crafted items for PhoenixFish balance |
| `/pcraft giverecipe <player> <recipe-id>` | Give a recipe/book to a player (admin) |
| `/pcraft reload` | Reload config, language and feature-flag managers (admin, console-friendly) |
| `/pcraft help` | Show help text |

### Permissions

| Permission | Default | Description |
|:--|:--:|:--|
| `phoenixcraft.use` | everyone | Use the `/pcraft` command |
| `phoenixcraft.admin` | op | Administrative subcommands (`reload`, `giverecipe`, black market refresh) |

### How crafting works

1. Open the menu with `/pcraft` and pick **Rods** or **Baits** (or use a category tab at the top of the menu).
2. Click a recipe to see its ingredients, level requirement, XP, fees and attribute info.
3. Use the craft buttons:
   - **Craft x1** — single craft.
   - **Craft & Close** — single craft and close the menu.
   - **MAX CRAFT** — bulk craft (when `batch-preview` is enabled this opens the 27-slot preview first; confirm with the green button).
4. Materials are taken automatically, the result is added to your inventory (overflow drops on the ground), and XP/level-ups are handled by PhoenixFish.
5. Optional extras on the detail screen:
   - **Add to Queue** — queues the recipe for background crafting.
   - **★ Favorites** (slot 51) — toggle a favorite and browse favorites from the main menu star.
6. Use `/pcraft table` for grid-based crafting: place ingredients in the 3×3 grid and click **Craft**. Leftover items are returned when the GUI closes.

### Menu layout

Every menu uses the same 54-slot layout (configurable through `gui.slots` and `gui.recipe-detail.slots`):

- **Row 1 (0–8):** gray outer border — replaced by clickable category tabs when multiple categories exist.
- **Rows 2–5:** 28 content slots (`10–43` minus border columns) with black padding.
- **Row 6 (45–53):** action bar — Prev (46), Search (47), Filter (48), Close/Back (49), Sort (50), Favorite (51), Next (52).

<br>

## ⚙️ Configuration

All settings live in `plugins/PhoenixCraft/config.yml`. Every subsystem is independently toggleable under `features:` without any code changes.

### Language

```yaml
settings:
  language: "en"   # bundled: en, tr, zh_cn — any custom lang/<code>/ works too
```

- Flat `messages_<lang>.yml` and modular `lang/<lang>/*.yml` files are supported with a 4-layer fallback cascade (active flat → active modular → English flat → English modular).
- `/pcraft reload` re-reads `config.yml` and the active language immediately.
- Run `/pcraft reload` to apply changes live; toggling a `features.<name>.enabled` flag creates or shuts down the corresponding manager and its tasks.

### Feature flags (`features:`)

| Flag | Default | System |
|:--|:--:|:--|
| `stats` / `achievements` / `discovery` / `favorites` | `true` | Core progression systems |
| `economy` / `recipe-sharing` / `blackmarket` / `recipe-rental` | `false` | Optional systems |
| `tabs` / `crafting-table` / `batch-preview` / `crafting-queue` / `crafting-coop` / `crafting-animation` | `true` | Advanced crafting UI & workflow systems |
| `success-failure-rate` / `critical-success` / `material-scaling` / `conditional-unlock` / `multi-step` | `true` | Per-recipe attributes from `recipe_attributes.yml` |
| `recipe-decay` | `false` | Forgetting recipes after inactivity |

> `features.<name>.enabled` is the master switch; the legacy per-section `enabled:` keys (e.g. `economy.enabled`) must also be `true` for runtime behavior.

### Extended recipe attributes (`recipe_attributes.yml`)

Per-recipe overrides for advanced features — a recipe with no entry behaves exactly like vanilla PhoenixFish crafting:

```yaml
recipes:
  legendary_rod:
    success-chance: 0.70          # F4: chance to succeed (1.0 = always)
    consume-on-fail: true         # ingredients consumed on a failed roll
    crit-chance: 0.05             # F5: critical success chance
    crit-output-multiplier: 2.0   # extra result copies on crit
    crit-xp-multiplier: 2.0       # bonus XP on crit
    crit-sound: "UI_TOAST_CHALLENGE_COMPLETE"
    material-scale:               # F7: fewer materials at higher levels
      base: 1.0
      level-factor: 0.01
      min: 0.5
      max: 1.0
    unlock-conditions:            # F8: craft:recipe:count, discover:count, level:N, fish:count
      - "level:50"
      - "craft:hardwood_rod:10"
      - "discover:25"
  netherite_rod:
    steps:                        # F6: ordered prerequisite recipe IDs
      - "smelted_netherite_ingot"
      - "forged_netherite_blade"
```

### Other config sections

`notifications`, `sounds`, `tier-sounds`, `particles`, `gui`, `pagination`, `search`, `filters`, `sort`, `economy`, `recipe-sharing`, `recipe-book-crafting`, `recipe-rental`, `discovery`, `blackmarket`, `stats`, `achievements`, `favorites`, `crafting-modifiers`.

> `/pcraft reload` keeps in-memory progression data intact (stats, achievements, learned recipes, queue, rentals). Achievement definitions are loaded when the achievements manager is created — turn the `achievements` flag off/on or restart to reload definitions.

<br>

## 🏗️ Architecture

PhoenixFish remains the source of truth for recipes, fishing data, crafting level/XP and balance. PhoenixCraft builds the GUIs and owns the crafting workflow and side systems on top of `PhoenixFishAPI`.

```text
┌─────────────────────────────────┐    ┌──────────────────────────────────┐
│      PhoenixFish (required)     │    │      PhoenixCraft (this plugin)  │
│  ─────────────────────────────  │    │  ──────────────────────────────  │
│  • custom_recipes.yml (recipes) │    │  • /pcraft command + tab            │
│  • rods.yml, baits.yml          │    │  • Config-driven 54-slot GUIs       │
│  • FishingData (craftLevel/XP)  │    │  • Craft flow, outcomes, scaling    │
│  • BaitManager, ItemFixer       │    │  • Stats, achievements, favorites   │
│  • PhoenixFishAPI (service)     │◄───┤  • Queue, co-op, table, batch, etc. │
│  • CraftingManager (game logic) │    │  • Listener, commands, i18n         │
└─────────────────────────────────┘    └──────────────────────────────────┘
            ▲                                      │
            │   Bukkit ServicesManager             │
            └──────────────────────────────────────┘
```

- Bukkit ServicesManager delivers the `PhoenixFishAPI` instance.
- Feature managers are created only when their flag is enabled and are shut down/rebound on reload.
- Player data is stored in `plugins/PhoenixCraft/*.yml` (`stats.yml`, `achievements.yml`, `learned_recipes.yml`, `discovered_recipes.yml`, `favorites.yml`, `queue.yml`, `steps_progress.yml`, `recipe_decay.yml`, `rentals.yml`, `blackmarket.yml`).

<br>

## 🔧 Development

<details>
<summary><b>Build from source</b></summary>

<br>

```bash
git clone https://github.com/SudoPH/PhoenixCraft.git
cd PhoenixCraft
mvn clean package
# → target/PhoenixCraft-1.2.0.jar
```

The build requires the PhoenixFish artifact (`com.Phoenix.Fish:PhoenixFish:1.3.4`) in your local Maven repository. Install the PhoenixFish jar first:

```bash
mvn install:install-file \
  -Dfile=PhoenixFish-1.7.0.jar \
  -DgroupId=com.Phoenix.Fish \
  -DartifactId=PhoenixFish \
  -Dversion=1.3.4 \
  -Dpackaging=jar \
  -DgeneratePom=true
```

</details>

<details>
<summary><b>Project structure</b></summary>

<br>

```text
PhoenixCraft/
├── pom.xml
└── src/main/
    ├── java/com/phoenix/craft/
    │   ├── PhoenixCraft.java              # Lifecycle, feature-flag manager sync, reload
    │   ├── achievements/AchievementManager.java
    │   ├── attributes/RecipeAttributesManager.java
    │   ├── batch/BatchPreviewManager.java
    │   ├── blackmarket/BlackMarketManager.java
    │   ├── command/CraftCommand.java + CraftTabCompleter.java
    │   ├── coop/CoopManager.java
    │   ├── crafting/ (Outcome, Tabs, MultiStep, Unlock, Animation, Decay)
    │   ├── economy/EconomyManager.java
    │   ├── favorites/FavoritesManager.java
    │   ├── gui/ (CraftingGUIManager, Holder, PlayerGUIState)
    │   ├── listener/CraftingListener.java
    │   ├── queue/CraftingQueueManager.java
    │   ├── recipes/RecipeManager.java
    │   ├── rental/RentalManager.java
    │   ├── stats/StatsManager.java
    │   ├── steps/MultiStepManager.java
    │   ├── table/CraftingTableManager.java
    │   └── util/ (MessageManager, NotificationHelper)
    └── resources/
        ├── config.yml, plugin.yml
        ├── recipe_attributes.yml, custom-achievements*.yml
        ├── messages_{en,tr,zh_cn}.yml
        └── lang/{en,tr,zh_cn}/*.yml
```

</details>

<br>

## 🗺️ Roadmap

Plans are indicative and may change based on feedback and testing.

**1.2.1 — Maintenance & integration**
- [ ] PlaceholderAPI support: crafting level/XP, total crafts, critical successes, discovered recipes, favorites, queue length and active rental/black market timers
- [ ] Public `PhoenixCraftAPI` and events: `CraftStartEvent` (cancellable), `CraftCompleteEvent`, `CraftFailEvent`, `RecipeDiscoverEvent`, `QueueCraftEvent`, `RentalCompleteEvent`, `BlackMarketPurchaseEvent`
- [ ] Automated tests for recipe matching, material scaling, success/crit formulas, queue persistence and reload lifecycle
- [ ] Hardening after the PhoenixFish `ItemFixer` fix: remove the temporary CMD `-1` GUI workaround
- [ ] Keep README/version compatibility notes up to date (PhoenixFish 1.7.x, Paper 26.3)

**1.3.0 — Player experience**
- [ ] **Daily Crafting Orders / Artisan Board**: daily and weekly craft objectives with PhoenixFish XP, money and item rewards, a progress/claim GUI and a configurable order pool
- [ ] **Crafting Specializations**: Rodsmith (rod crit/XP bonus), Baitmaster (bait yield/material efficiency) and Artisan (failure/fee reduction), with a selection GUI, switch cost, persistence and a feature flag
- [ ] **Research / Recipe Tree GUI**: visual dependency tree for multi-step recipes, unlock conditions and discovery progress, with recipe tracking
- [ ] **Queue improvements**: cancel individual entries, pause/resume, reorder, action-bar progress, completion notifications and auto-repeat while materials last
- [ ] **Crafting Table QoL**: matching recipe preview inside the 3×3 grid, recipe picker, auto-fill/clear buttons and shift-click crafting
- [ ] **Missing materials helper**: highlight missing ingredients on the detail screen with estimated PhoenixFish balance cost

**1.4.0 — Larger systems**
- [ ] **Crafting Seasons / Weekly Leaderboards**: weekly/monthly rankings by crafting XP, crafts and critical successes with season-end and participation rewards
- [ ] **Player Commission Board**: players post recipe orders paid with PhoenixFish balance; other players fulfil them through the crafting workflow with escrow, commission and anti-abuse limits
- [ ] **Scheduled crafting events**: 15-minute events such as "Artisan Frenzy" with bonus XP, increased crit chance, fee discounts or rare blueprint drops
- [ ] **Optional GUI icon pack**: dedicated custom-model-data range and optional resource pack support for PhoenixCraft GUI buttons/tabs (vanilla fallback without the pack)

**Future ideas**
- Crafting guilds / shared research (shared bonuses and recipe pools)
- Masterwork quality (cosmetic "Masterwork" prefix and bonus XP without changing balance)
- Blueprint collection, achievement and recipe book expansions

<br>

## 🤝 Contributing

- Open an [issue](https://github.com/SudoPH/PhoenixCraft/issues) for bug reports or feature requests.
- Pull requests are welcome. For major changes, please open an issue first.

<br>

## 📄 License

[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](https://github.com/the-shop/mitnc/blob/main/LICENSE)

PhoenixCraft is **source-available**, not OSI-approved open source or FSF free software. It is licensed under the **MIT + NO CLAUDE License (MITNC-1.0)**, which grants MIT-style permissions to everyone except Anthropic, PBC and its affiliates. See the [`LICENSE`](LICENSE) file for the complete license text.

<br>

## 📚 Related Projects

- 🎣 [**PhoenixFish**](https://github.com/SudoPH/PhoenixFish): the parent fishing plugin (required dependency)

<br>

<div align="center">

**Developed with passion. Built for Minecraft.**

Made by [SudoPH](https://github.com/SudoPH) · [Releases](https://github.com/SudoPH/PhoenixCraft/releases) · [Issues](https://github.com/SudoPH/PhoenixCraft/issues)

</div>
