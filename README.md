<div align="center">

# PhoenixCraft

**Categorized crafting GUI for PhoenixFish.**

Craft custom fishing rods and baits through a clean, fully configurable menu with crafting levels, queue, co-op, crafting table, batch preview and much more.

<br>

[![Latest release](https://img.shields.io/github/v/release/SudoPH/PhoenixCraft?style=for-the-badge&color=38BDF8&label=Latest)](https://github.com/SudoPH/PhoenixCraft/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/SudoPH/PhoenixCraft/total?style=for-the-badge&color=22C55E&label=Downloads)](https://github.com/SudoPH/PhoenixCraft/releases)
[![License: MITNC-1.1](https://img.shields.io/badge/License-MITNC--1.1-red.svg?style=for-the-badge)](https://github.com/the-shop/mitnc/blob/v1.1/LICENSE)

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
> **PhoenixCraft v1.4.0 — Larger Systems.** Adds **Crafting Seasons / weekly & monthly leaderboards** with rank + participation rewards, the **Player Commission Board** (escrow-paid crafting commissions fulfilled through the normal craft workflow), and **Scheduled Crafting Events** (e.g. *Artisan Frenzy*: bonus XP, increased crit chance, fee discounts, rare blueprint drops). Every subsystem — including all v1.3.0 systems — has an `enabled` feature flag that can be toggled live via `/pcraft reload`. Includes the optional **GUI icon pack** (71 icons, CMD `60000–60999`) merged into PhoenixFish's single resource pack, PlaceholderAPI expansion, public `PhoenixCraftAPI` + 7 events and a 36-test JUnit 5 suite. Tested with **PhoenixFish 1.7.1** on Paper 26.1.2 and Paper 26.3.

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
| 🔌 **Integrations** | Optional PlaceholderAPI expansion (`%phoenixcraft_*%`), public `PhoenixCraftAPI` service and crafting events for other plugins |
| 📋 **Artisan Board** | Daily & weekly crafting orders with progress/claim GUI and configurable XP, money and item rewards |
| 🎓 **Crafting Specializations** | Rodsmith (rod crit/XP), Baitmaster (extra bait + material saves), Artisan (failure & fee reduction) with selection GUI |
| 🌳 **Research / Recipe Tree** | Visual multi-step dependency tree, unlock conditions, discovery progress and per-player recipe tracking |
| 🧰 **Queue & Table QoL** | Individual cancel, pause/resume, reorder, action-bar progress, auto-repeat; live table match preview, recipe picker, auto-fill/clear, shift-click crafting |
| 🧮 **Missing materials helper** | Highlights missing ingredients on the recipe detail screen with estimated PhoenixFish balance cost |
| 🏆 **Crafting Seasons** | Weekly/monthly leaderboards (XP, crafts, criticals) with rank + participation rewards and pending delivery offline |
| 🤝 **Commission Board** | Escrow-paid player commissions fulfilled through the normal crafting workflow, with fees and anti-abuse limits |
| 🎉 **Scheduled Events** | Recurring crafting events (e.g. Artisan Frenzy) with bonus XP, crit chance, fee discounts and rare blueprint drops (blueprints need `recipe-sharing`) |
| 🔔 **Free Update Checker** | Async GitHub Releases API check on startup/every 6h → console warning + optional admin join notice; no API key, no paid service |
| 🎨 **Optional GUI icon pack** | 71 pixel-art icons for every GUI button, card and state via CMD `60000–60999`, merged into the single PhoenixFish pack (vanilla fallback without it) |
| 🔄 **Live reload** | `/pcraft reload` applies language/config changes and spins up or tears down managers with feature flags |

<br>

## 📦 Installation

### Requirements

| Requirement | Version |
|:--|:--|
| Server software | **Paper 1.21+** (tested on Paper 26.1.2 and 26.3) |
| Java | **21** |
| [PhoenixFish](https://github.com/SudoPH/PhoenixFish/releases/latest) | **1.3.4 or newer** (hard dependency, `depend: [PhoenixFish]`; tested with 1.7.1) |
| [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) | Optional (`softdepend: [PlaceholderAPI]`), any 2.x build with the `PlaceholderExpansion` API |

### Steps

1. Download **PhoenixFish** from its [releases page](https://github.com/SudoPH/PhoenixFish/releases/latest) and drop it into `plugins/`.
2. Download **PhoenixCraft** from the [latest release](https://github.com/SudoPH/PhoenixCraft/releases/latest) and drop it into `plugins/` too.
3. Start the server.
4. Check the console. You should see output like this:

   ```text
   [PhoenixFish] PhoenixFish başarıyla etkinleştirildi!
   [PhoenixCraft] Loaded language: tr
   [PhoenixCraft] PhoenixCraft v1.4.0 enabled.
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
| `/pcraft queue cancel [index]` | Cancel all queued crafts, or one entry by 1-based position |
| `/pcraft queue pause` / `resume` | Pause / resume your queue |
| `/pcraft queue repeat` | Toggle auto-repeat while materials last |
| `/pcraft queue reorder <from> <to>` | Move an entry within your queue (1-based positions) |
| `/pcraft orders` | Open the Artisan Board (daily & weekly orders) |
| `/pcraft spec` | Open the Crafting Specialization selection GUI |
| `/pcraft tree [recipe-id]` | Open the research / recipe tree list or a recipe's tree |
| `/pcraft seasons [xp\|crafts\|criticals]` | Open the Crafting Seasons leaderboard GUI |
| `/pcraft commissions [list]` | Open the Player Commission Board GUI |
| `/pcraft commissions post <recipe> <count> <reward>` | Post a commission (reward paid into escrow) |
| `/pcraft commissions cancel\|claim\|abandon <id>` | Cancel / claim / abandon a commission |
| `/pcraft events` | Open the Scheduled Crafting Events GUI |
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
| `/pcraft update` | Check GitHub Releases for a newer version immediately (admin, console-friendly, free) |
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

## 🔌 Integrations

### PlaceholderAPI (`%phoenixcraft_*%`)

Install PlaceholderAPI and keep `features.placeholderapi.enabled: true` (default). The expansion registers as `phoenixcraft` and supports `player`-relational placeholders as well as a player-independent black-market timer:

| Placeholder | Description |
|:--|:--|
| `%phoenixcraft_level%` | PhoenixFish crafting level |
| `%phoenixcraft_xp%` / `%phoenixcraft_xp_required%` | Current crafting XP / XP required for the next level |
| `%phoenixcraft_total_crafts%` | Total successful crafts (single + bulk) |
| `%phoenixcraft_criticals%` | Total critical successes rolled |
| `%phoenixcraft_discovered%` / `%phoenixcraft_discovered_total%` | Discovered recipes / total recipes in PhoenixFish |
| `%phoenixcraft_favorites%` | Number of favorited recipes |
| `%phoenixcraft_queue%` | Queued crafts for the player |
| `%phoenixcraft_rentals%` | Active recipe rentals |
| `%phoenixcraft_rental_time%` / `%phoenixcraft_rental_time_formatted%` | Seconds (`mm:ss` formatted) until the nearest active rental expires |
| `%phoenixcraft_rental_time_<recipe-id>%` | Seconds until that specific rented recipe expires |
| `%phoenixcraft_blackmarket_time%` / `%phoenixcraft_blackmarket_time_formatted%` | Seconds (`mm:ss` / `h:mm:ss` formatted) until the next black-market refresh |
| `%phoenixcraft_has_discovered_<recipe-id>%` | `1` if discovered, `0` otherwise |
| `%phoenixcraft_favorite_<recipe-id>%` | `1` if favorited, `0` otherwise |
| `%phoenixcraft_specialization%` | Selected specialization (`rodsmith`, `baitmaster`, `artisan`, `none`) |
| `%phoenixcraft_orders%` | Number of active Artisan Board orders |
| `%phoenixcraft_tracked%` | Number of recipes tracked in the research tree |
| `%phoenixcraft_season%` | Current season key (e.g. `2026-W52` / `2026-12`) |
| `%phoenixcraft_season_rank%` | Player's current-season rank on the default metric (0 = unranked) |
| `%phoenixcraft_season_xp%` / `_crafts%` / `_criticals%` | Player's current-season stats |
| `%phoenixcraft_commissions%` | Number of active commissions on the board |
| `%phoenixcraft_event%` / `%phoenixcraft_event_time%` | Active event id / seconds remaining (or `none` / `0`) |

All placeholders return `0`/`0:00` when the corresponding manager is disabled. Disable the integration entirely with `features.placeholderapi.enabled: false` (e.g. to remove the expansion on `/pcraft reload`).

### Public API & events

`PhoenixCraftAPI` is registered through Bukkit's `ServicesManager`:

```java
PhoenixCraftAPI api = Bukkit.getServicesManager().load(PhoenixCraftAPI.class);
int level = api.getCraftingLevel(player.getUniqueId());
int crits = api.getCriticalSuccesses(player.getUniqueId());
int queued = api.getQueuedCount(player.getUniqueId());
long refreshMs = api.getBlackMarketRefreshRemainingMillis();
```

> `api.isFeatureEnabled("crafting-queue")`, `api.getDiscoveredRecipes(uuid)`, `api.getFavorites(uuid)`, `api.getNearestRentalExpiry(uuid)` and `api.getPhoenixFishAPI()` are also available. See [`com.phoenix.craft.api.PhoenixCraftAPI`](src/main/java/com/phoenix/craft/api/PhoenixCraftAPI.java) for the full surface.

Events live in `com.phoenix.craft.api.event` and are fired on the main thread:

| Event | When | Extra |
|:--|:--|:--|
| `CraftStartEvent` | Before a single/bulk/queued craft is processed | **Cancellable** (`setCancelReason(...)`); has `count` + `bulk` |
| `CraftCompleteEvent` | After a successful craft (stats/XP applied) | `craftedCount`, `xpAwarded`, `critical` |
| `CraftFailEvent` | When a craft fails | `reason` (`missing-materials`, `low-level`, `roll-failed`, `insufficient-funds`, `not-allowed`, `cancelled`, `internal-error`, …) |
| `RecipeDiscoverEvent` | First-time craft of a recipe | `recipe`, `bonusXp` |
| `QueueCraftEvent` | A craft is added to the queue | `recipeId`, `queueSize`, `queuedAt` |
| `RentalCompleteEvent` | A rental offer is accepted and paid | `renter`, `ownerUuid`, `recipeId`, `price`, `expiresAt` |
| `BlackMarketPurchaseEvent` | A black-market purchase succeeds | `player`, `recipeId`, `price` |

### Compatibility notes

- Tested against **PhoenixFish 1.7.1** (1.7.x line) on **Paper 26.1.2** and **Paper 26.3**; minimum API dependency is still PhoenixFish `1.3.4` (`getCraftingLevel`, `getCraftingXp`, `getCraftingXpRequired`, `craft`, `craftBulk`, `addCraftingXp`).
- PhoenixFish's `ItemFixer` still scans custom CHEST-type GUI inventories on `InventoryOpenEvent` (the 1.7.1 fix only protected PhoenixFish's own Catalog button). PhoenixCraft therefore snapshots every GUI before opening (`openGui`) and restores it at `MONITOR` priority after `ItemFixer` runs — rod buttons, category tabs, the Rodsmith icon and cloned rod recipe icons keep their real name/lore/PDC without any `custom-model-data: -1` workaround.
- PlaceholderAPI is optional — PhoenixCraft enables and reloads normally without it, and logs `PlaceholderAPI expansion registered` only when the plugin is present and the flag is on.

### Optional GUI icon pack (combined with PhoenixFish)

PhoenixCraft ships 71 pixel-art GUI icons covering every screen (navigation arrows, category tabs, main-menu feature icons, craft buttons, queue/table/research/specialization icons, achievements/medals, recipes locked/learned, stats, Artisan Board cards, research conditions, batch preview, table states, seasons, commissions, crafting events and empty states) in the reserved range **custom-model-data `60000–60999`**. They are **merged into PhoenixFish's single resource pack** — one zip, one `resource-pack` URL, optional for players.

```bash
# 1) regenerate the PhoenixCraft fragment (textures, models, manifest, preview)
cd PhoenixCraft-source && python3 tools/iconpack/generate.py
# 2) build the combined pack (PhoenixFish auto-detects the sibling fragment)
cd ../PhoenixFish-repo && python3 tools/resourcepack/build.py
# → resourcepack/dist/PhoenixFish-ResourcePack-1.7.1.zip
```

- Build output in PhoenixCraft: `resourcepack/fragment/` (`assets/phoenixcraft/**` + `dispatcher_entries.json`), `resourcepack/preview/phoenixcraft_gui.png` and the ready-to-install combined pack **`resourcepack/dist/PhoenixCraft-1.4.0-ResourcePack.zip`**.
- `tools/resourcepack/build.py` merges the manifest into `assets/minecraft/items/*.json` (modern 1.21.4+/26.x) and `assets/minecraft/models/item/*.json` (legacy 1.21–1.21.3) inside the combined pack, next to PhoenixFish's own icons/symbols. After rebuilding, copy `../PhoenixFish-repo/resourcepack/dist/PhoenixFish-ResourcePack-1.7.1.zip` to `resourcepack/dist/PhoenixCraft-1.4.0-ResourcePack.zip`.
- Configure with `resource-pack.gui-icons.enabled: true` (default) and `features.gui.icon-pack.enabled: true`; per-icon overrides live under `resource-pack.gui-icons.custom-model-data.<icon-key>` (must stay inside `60000–60999`).
- Without the pack, vanilla clients simply ignore the unknown CMD values and render the configured materials — nothing breaks.
- Tests: `GuiIconPackTest` checks the Java registry against the generated fragment manifest so the two can never drift.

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
| `placeholderapi` | `true` | PlaceholderAPI expansion (only registers when PlaceholderAPI is installed) |
| `artisan-board` | `true` | Daily/weekly Artisan Board orders (`artisan-board:` section) |
| `specializations` | `true` | Rodsmith / Baitmaster / Artisan crafting specializations (`specializations:` section) |
| `research-tree` | `true` | Research / recipe tree GUI and recipe tracking |
| `missing-materials-helper` | `true` | Missing-material highlights + estimated cost on recipe detail (`missing-materials:` section) |
| `seasons` | `true` | Crafting seasons, leaderboards and season rewards (`seasons:` section) |
| `commissions` | `true` | Player Commission Board with escrow (`commissions:` section) |
| `crafting-events` | `true` | Scheduled crafting events (`crafting-events:` section) |
| `update-checker` | `true` | Free async GitHub Releases update notifier (`update-checker:` section) |
| `gui.icon-pack` | `true` | Assign reserved GUI icon CMDs (`60000–60999`); needs the combined pack to show icons |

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

### v1.3.0 systems

```yaml
# Daily / weekly Artisan Board orders (deterministic pick from the pool per reset)
artisan-board:
  enabled: true
  timezone: "UTC"
  daily-count: 3
  weekly-count: 2
  pool:
    - id: daily_craft_5
      period: daily            # daily | weekly
      type: craft-total        # craft-total | craft-recipe | craft-category | critical
      target: ""               # recipe id (craft-recipe) or category (craft-category)
      amount: 5
      xp: 60
      money: 150.0
      items:
        - material: STICK
          amount: 8

# Crafting specializations (first pick free, switching costs PhoenixFish balance)
specializations:
  enabled: true
  switch-cost: 100.0
  rodsmith:  { crit-bonus: 0.05, xp-bonus-percent: 10.0 }
  baitmaster: { extra-yield-chance: 0.25, extra-yield-amount: 1, material-save-chance: 0.25 }
  artisan:   { failure-reduction: 0.10, fee-discount-percent: 15.0 }

research-tree:
  enabled: true

missing-materials:
  enabled: true
  default-price: 5.0
  prices:
    STICK: 1.0
    STRING: 2.0
    DIAMOND: 50.0

resource-pack:
  gui-icons:
    enabled: true              # assign CMD 60000-60999; needs the combined pack
    # custom-model-data:
    #   craft: 60050           # optional per-icon overrides (60000-60999)
```

### v1.4.0 systems

```yaml
seasons:
  enabled: true
  mode: weekly                 # weekly (ISO week) | monthly
  timezone: "UTC"
  ranking-metric: xp           # xp | crafts | criticals
  leaderboard-top: 10
  broadcast-new-season: true
  check-interval-seconds: 300
  rewards:
    1: { xp: 2000, money: 5000.0, items: [{ material: DIAMOND, amount: 3 }] }
    2: { xp: 1200, money: 2500.0, items: [{ material: DIAMOND, amount: 2 }] }
    3: { xp: 800,  money: 1000.0, items: [{ material: DIAMOND, amount: 1 }] }
  participation-reward:
    min-crafts: 1
    xp: 250
    money: 500.0
    items: []

commissions:
  enabled: true
  commission-percent: 5.0
  min-reward: 10.0
  max-reward: 100000.0
  max-count: 64
  max-open-per-player: 5
  max-active-claims-per-player: 3
  post-cooldown-seconds: 10
  expire-minutes: 1440
  check-interval-seconds: 60

update-checker:
  enabled: true
  check-interval-hours: 6
  notify-admins-on-join: true
  api-url: "https://api.github.com/repos/SudoPH/PhoenixCraft/releases/latest"

crafting-events:
  enabled: true
  check-interval-seconds: 30
  broadcast: true
  events:
    - id: artisan_frenzy
      display-name: "<gold><bold>Artisan Frenzy</bold></gold>"
      material: BLAZE_POWDER
      interval-minutes: 120
      duration-minutes: 15
      offset-minutes: 0
      xp-bonus-percent: 50.0
      crit-bonus: 0.10
      fee-discount-percent: 25.0
      blueprint-drop-chance: 0.10   # requires features.recipe-sharing.enabled=true
      blueprint-pool: [hardwood_rod, iron_rod, gold_rod]
```

### Free update checker (`update-checker:`)

No API key, no paid service and no extra dependency — it calls GitHub's public Releases API (`/repos/SudoPH/PhoenixCraft/releases/latest`) with Java 21's built-in `HttpClient`:

- Async check on startup and every `check-interval-hours` (default `6`); GitHub allows 60 anonymous requests/hour per IP, so this uses ~4/day.
- If a newer stable release exists, logs to console:

  ```text
  [PhoenixCraft] Update available: v1.4.0 → v1.4.1!
  [PhoenixCraft] Download: https://github.com/SudoPH/PhoenixCraft/releases/tag/1.4.1
  ```

- Optional `notify-admins-on-join: true` → one reminder per session to players with `phoenixcraft.admin`.
- `/pcraft update` (admin, console-friendly) runs an immediate check and reports "update available" or "up to date".
- Offline/rate-limited requests fail silently; pre-releases are ignored (`releases/latest` returns stable releases only).
- **Security:** `api-url` is restricted to HTTPS GitHub hosts under `/repos/SudoPH/PhoenixCraft/`; release URLs are restricted to `https://github.com/SudoPH/PhoenixCraft/...` with quotes/control characters rejected (otherwise a fixed fallback URL), and version strings are sanitized to `[a-z0-9._+-]` (max 32 chars). No player-supplied value is ever used as a URL or link.
- Toggle live with `features.update-checker.enabled` or `update-checker.enabled` (`/pcraft reload`).

### Other config sections

`notifications`, `sounds`, `tier-sounds`, `particles`, `gui`, `pagination`, `search`, `filters`, `sort`, `economy`, `recipe-sharing`, `recipe-book-crafting`, `recipe-rental`, `discovery`, `blackmarket`, `stats`, `achievements`, `favorites`, `crafting-modifiers`, `artisan-board`, `specializations`, `research-tree`, `missing-materials`, `seasons`, `commissions`, `crafting-events`, `update-checker`, `resource-pack`.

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

- Bukkit ServicesManager delivers the `PhoenixFishAPI` instance and PhoenixCraft's own `PhoenixCraftAPI` service.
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
# → target/PhoenixCraft-1.4.0.jar
mvn test        # 36 pure-JVM JUnit 5 tests (no server required)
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
├── src/main/
    ├── java/com/phoenix/craft/
    │   ├── PhoenixCraft.java              # Lifecycle, feature-flag manager sync, reload
    │   ├── achievements/AchievementManager.java
    │   ├── api/                           # Public PhoenixCraftAPI + event/*.java
    │   ├── attributes/RecipeAttributesManager.java
    │   ├── batch/BatchPreviewManager.java
    │   ├── blackmarket/BlackMarketManager.java
    │   ├── command/CraftCommand.java + CraftTabCompleter.java
    │   ├── commissions/CommissionManager.java
    │   ├── coop/CoopManager.java
    │   ├── events/CraftingEventManager.java
    │   ├── crafting/ (Outcome, Tabs, MultiStep, Unlock, Animation, Decay, CraftFormulas)
    │   ├── economy/EconomyManager.java
    │   ├── favorites/FavoritesManager.java
    │   ├── gui/ (CraftingGUIManager, Holder, PlayerGUIState, GuiIconPack)
    │   ├── integration/ (PhoenixCraftExpansion, PlaceholderSupport)
    │   ├── listener/CraftingListener.java
    │   ├── orders/ArtisanBoardManager.java
    │   ├── queue/ (CraftingQueueManager, QueueCodec)
    │   ├── recipes/RecipeManager.java
    │   ├── rental/RentalManager.java
    │   ├── research/ResearchManager.java
    │   ├── seasons/SeasonManager.java
    │   ├── specialization/SpecializationManager.java
    │   ├── stats/StatsManager.java
    │   ├── steps/MultiStepManager.java
    │   ├── table/ (CraftingTableManager, GridMatcher)
    │   ├── update/UpdateChecker.java       # free GitHub Releases update notifier
    │   └── util/ (MessageManager, NotificationHelper)
    └── resources/
        ├── config.yml, plugin.yml
        ├── recipe_attributes.yml, custom-achievements*.yml
        ├── messages_{en,tr,zh_cn}.yml
        └── lang/{en,tr,zh_cn}/*.yml
└── src/test/java/com/phoenix/craft/
    ├── config/FeatureFlagsConfigTest.java # every system has an enabled flag in config.yml
    ├── config/ManagerLifecycleTest.java   # reload / enable / disable decisions
    ├── crafting/CraftFormulasTest.java    # success, crit & scaling formulas
    ├── gui/GuiIconPackTest.java           # icon registry ↔ generated pack fragment
    ├── orders/ArtisanBoardPeriodTest.java # daily/weekly order keys + spec parsing
    ├── queue/QueueCodecTest.java          # queue.yml persistence
    ├── seasons/SeasonAndEventScheduleTest.java # season keys + event windows
    ├── table/GridMatcherTest.java         # 3×3 recipe matching
    └── update/UpdateCheckerTest.java      # version compare + GitHub JSON parsing
├── tools/iconpack/generate.py             # 71 GUI icons → resourcepack/fragment/
└── resourcepack/                          # fragment (textures, models, manifest) + preview
```

</details>

<br>

## 🗺️ Roadmap

Plans are indicative and may change based on feedback and testing.

**1.2.1 — Maintenance & integration** ✅
- [x] PlaceholderAPI support: crafting level/XP, total crafts, critical successes, discovered recipes, favorites, queue length and active rental/black market timers
- [x] Public `PhoenixCraftAPI` and events: `CraftStartEvent` (cancellable), `CraftCompleteEvent`, `CraftFailEvent`, `RecipeDiscoverEvent`, `QueueCraftEvent`, `RentalCompleteEvent`, `BlackMarketPurchaseEvent`
- [x] Automated tests for recipe matching, material scaling, success/crit formulas, queue persistence and reload lifecycle
- [x] Hardening after the PhoenixFish `ItemFixer` fix: remove the temporary CMD `-1` GUI workaround
- [x] Keep README/version compatibility notes up to date (PhoenixFish 1.7.x, Paper 26.3)

**1.3.0 — Player experience** ✅
- [x] **Daily Crafting Orders / Artisan Board**: daily and weekly craft objectives with PhoenixFish XP, money and item rewards, a progress/claim GUI and a configurable order pool
- [x] **Crafting Specializations**: Rodsmith (rod crit/XP bonus), Baitmaster (bait yield/material efficiency) and Artisan (failure/fee reduction), with a selection GUI, switch cost, persistence and a feature flag
- [x] **Research / Recipe Tree GUI**: visual dependency tree for multi-step recipes, unlock conditions and discovery progress, with recipe tracking
- [x] **Queue improvements**: cancel individual entries, pause/resume, reorder, action-bar progress, completion notifications and auto-repeat while materials last
- [x] **Crafting Table QoL**: matching recipe preview inside the 3×3 grid, recipe picker, auto-fill/clear buttons and shift-click crafting
- [x] **Missing materials helper**: highlight missing ingredients on the detail screen with estimated PhoenixFish balance cost

**1.4.0 — Larger systems** ✅
- [x] **Crafting Seasons / Weekly Leaderboards**: weekly/monthly rankings by crafting XP, crafts and critical successes with season-end and participation rewards
- [x] **Player Commission Board**: players post recipe orders paid with PhoenixFish balance; other players fulfil them through the crafting workflow with escrow, commission and anti-abuse limits
- [x] **Scheduled crafting events**: 15-minute events such as "Artisan Frenzy" with bonus XP, increased crit chance, fee discounts or rare blueprint drops
- [x] **Optional GUI icon pack**: dedicated custom-model-data range and optional resource pack support for PhoenixCraft GUI buttons/tabs (vanilla fallback without the pack) — *shipped early in 1.3.0 (CMD 60000–60999, merged with PhoenixFish pack)*

**Future ideas**
- Crafting guilds / shared research (shared bonuses and recipe pools)
- Masterwork quality (cosmetic "Masterwork" prefix and bonus XP without changing balance)
- Blueprint collection, achievement and recipe book expansions

<br>

## 📌 Release Notes

### v1.4.0 — Larger Systems
- **Crafting Seasons / Leaderboards**: weekly (ISO week) or monthly seasons tracking XP, crafts and critical successes (`seasons.yml`); ranked + participation rewards are queued as pending deliveries and granted when players are next online; `/pcraft seasons` GUI with metric switch and reset countdown.
- **Player Commission Board**: post commissions with the reward paid into escrow from PhoenixFish balance (`/pcraft commissions post <recipe> <count> <reward>`); another player claims it and fulfils it through the normal crafting workflow (GUI/bulk/queue/table); completion pays the fulfiller minus `commission-percent`; expiry refunds escrow; anti-abuse limits (max open/claims, cooldown, one active claim per recipe, own-commission block).
- **Scheduled Crafting Events**: recurring time-window events (`crafting-events.events`) with bonus XP, crit chance, fee discount and rare blueprint drops (blueprint drops are recipe-book items and require `recipe-sharing` to be enabled; otherwise they are skipped with a startup warning); start/end broadcasts; `/pcraft events` GUI showing active, next start and bonuses.
- **Every system toggleable**: `seasons`, `commissions`, `crafting-events` feature flags (plus all v1.3.0 systems) create/shut down managers live on `/pcraft reload`; `FeatureFlagsConfigTest` enforces that every feature and GUI flag exists in `config.yml` with an `enabled:` switch.
- **Free update checker**: async GitHub Releases check (no key/paid service), console warning, optional admin join reminder, `/pcraft update`, toggleable via `update-checker`.
- **Icon pack**: 8 new icons (seasons/commissions/events/frenzy/metric + seasons/commissions/events empty states) → 71 total; combined pack rebuilt.
- 36 JUnit 5 tests.

### v1.3.0 — Player Experience
- **Artisan Board**: daily/weekly craft orders (`/pcraft orders`), progress/claim GUI, configurable order pool + XP/money/item rewards, `artisan_orders.yml`.
- **Crafting Specializations**: Rodsmith (rod crit + XP), Baitmaster (extra bait + material save), Artisan (failure/fee reduction) — `/pcraft spec`, switch cost, `specializations.yml`.
- **Research / Recipe Tree**: visual dependency tree for multi-step recipes, unlock conditions, discovery progress and recipe tracking — `/pcraft tree [recipe]`, `research_tracking.yml`.
- **Queue improvements**: cancel individual entries, pause/resume, reorder, action-bar progress, completion notifications and auto-repeat while materials last; new `/pcraft queue` subcommands and GUI controls.
- **Crafting Table QoL**: live matching-recipe preview, recipe picker, auto-fill, clear grid, shift-click repeat crafting.
- **Missing materials helper**: missing ingredients highlighted on recipe detail with estimated PhoenixFish balance cost.
- **Optional GUI icon pack**: 63 pixel-art icons covering every screen in reserved CMD `60000–60999`, merged into PhoenixFish's single pack via `tools/iconpack/generate.py`.
- **Hardening**: PhoenixCraft snapshots every GUI on open and restores it after PhoenixFish's `ItemFixer` runs, so rod buttons/icons keep their real name, lore and PDC.
- **API/placeholders**: `%phoenixcraft_specialization%`, `%phoenixcraft_orders%`, `%phoenixcraft_tracked%`; `PhoenixCraftAPI` getters for specialization/orders/tracked recipes. 29 JUnit 5 tests.

### v1.2.1 — Maintenance & integration
- PlaceholderAPI expansion (`%phoenixcraft_*%`), public `PhoenixCraftAPI` + 7 events, pure-JVM JUnit tests, queue codec, `ManagerLifecycle`, critical-success stat tracking and compatibility docs.

<br>

## 🤝 Contributing

- Open an [issue](https://github.com/SudoPH/PhoenixCraft/issues) for bug reports or feature requests.
- Pull requests are welcome. For major changes, please open an issue first.

<br>

## 📄 License

[![License: MITNC-1.1](https://img.shields.io/badge/License-MITNC--1.1-red.svg)](https://github.com/the-shop/mitnc/blob/v1.1/LICENSE)

PhoenixCraft is **source-available**, not OSI-approved open source or FSF free software. It is licensed under the **MIT + No Capture License (MITNC-1.1)** (`NC` means No Capture, not NonCommercial), which grants MIT-style permissions to everyone except Excluded Parties — labs that train on public knowledge and then restrict research or VIP-gate frontier models. See the [`LICENSE`](LICENSE) file for the complete license text.

<br>

## 📚 Related Projects

- 🎣 [**PhoenixFish**](https://github.com/SudoPH/PhoenixFish): the parent fishing plugin (required dependency)

<br>

<div align="center">

**Developed with passion. Built for Minecraft.**

Made by [SudoPH](https://github.com/SudoPH) · [Releases](https://github.com/SudoPH/PhoenixCraft/releases) · [Issues](https://github.com/SudoPH/PhoenixCraft/issues)

</div>
