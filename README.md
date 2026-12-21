<div align="center">

# PhoenixCraft

**Categorized crafting GUI for PhoenixFish.**

Craft custom fishing rods and bait through a clean menu, with a crafting level that unlocks better recipes.

<br>

[![Latest release](https://img.shields.io/github/v/release/SudoPH/PhoenixCraft?style=for-the-badge&color=38BDF8&label=Latest&include_prereleases)](https://github.com/SudoPH/PhoenixCraft/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/SudoPH/PhoenixCraft/total?style=for-the-badge&color=22C55E&label=Downloads)](https://github.com/SudoPH/PhoenixCraft/releases)
[![License: MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg?style=for-the-badge)](https://github.com/the-shop/mitnc/blob/main/LICENSE)

![Paper](https://img.shields.io/badge/Paper-1.21%2B-0EA5E9?style=flat-square)
![Java](https://img.shields.io/badge/Java-21%2B-ED8B00?style=flat-square)
![Requires](https://img.shields.io/badge/Requires-PhoenixFish%201.3.2%2B-38BDF8?style=flat-square)
![Status](https://img.shields.io/badge/Status-Early%20Stage-EAB308?style=flat-square)

<br>

[**Download**](https://github.com/SudoPH/PhoenixCraft/releases/latest) ·
[**Installation**](#-installation) ·
[**Usage**](#-usage) ·
[**Report a bug**](https://github.com/SudoPH/PhoenixCraft/issues)

</div>

<br>

> [!WARNING]
> **PhoenixCraft is in an early stage.** The core crafting pipeline works, but several features are still missing. Test it before using it on a production server, and please [open an issue](https://github.com/SudoPH/PhoenixCraft/issues) if you find a bug.

<br>

## ✨ What is it?

PhoenixCraft is a standalone **crafting GUI module** for the [PhoenixFish](https://github.com/SudoPH/PhoenixFish) fishing plugin. Players craft custom fishing rods and baits through a categorized menu, gated by a crafting-level progression system.

| | |
|:--|:--|
| 🎣 **Rods** | 8-tier progression, from Hardwood to Cosmic |
| 🪱 **Baits** | 13 baits, from Common to Legendary |
| 📈 **Crafting level & XP** | Every craft awards XP, and levels unlock higher-tier recipes |
| 🧩 **Clean separation** | PhoenixCraft only renders the GUI and forwards clicks. All data and game logic live in PhoenixFish |

<details>
<summary><b>See all rod tiers and baits</b></summary>

<br>

**Rod tiers**

| 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|:--:|:--:|:--:|:--:|:--:|:--:|:--:|:--:|
| Hardwood | Iron | Gold | Diamond | Netherite | Ocean | Legendary | Cosmic |

**Baits**

`worm` · `bread_crust` · `minnow_bait` · `seaweed_wrap` · `glowing_bait` · `bug_paste` · `enchanted_dough` · `bloodied_flesh` · `spider_silk` · `ocean_essence` · `golden_roe` · `void_leech` · `lunar_moth`

</details>

<br>

## 📦 Installation

### Requirements

| Requirement | Version |
|:--|:--|
| Server software | **Paper 1.21+** |
| Java | **21** |
| [PhoenixFish](https://github.com/SudoPH/PhoenixFish/releases/latest) | **1.3.2 or newer** (hard dependency, `depend: [PhoenixFish]` in `plugin.yml`) |

### Steps

1. Download **PhoenixFish** from its [releases page](https://github.com/SudoPH/PhoenixFish/releases/latest) and drop it into `plugins/`.
2. Download **PhoenixCraft** from the [latest release](https://github.com/SudoPH/PhoenixCraft/releases/latest) and drop it into `plugins/` too.
3. Start the server.
4. Check the console. You should see output like this:

   ```text
   [PhoenixFish] PhoenixFish başarıyla etkinleştirildi!
   [PhoenixCraft] PhoenixCraft v0.0.2 etkinleştirildi.
   [PhoenixCraft] Connected to PhoenixFishAPI: com.phoenix.fish.api.PhoenixFishAPI
   ```

5. Join the game and run `/pcraft`.

> [!NOTE]
> If PhoenixFish is missing, PhoenixCraft disables itself cleanly instead of throwing errors. Make sure both jars are in `plugins/`.

> [!TIP]
> Reload PhoenixFish with `/pf reload`. PhoenixCraft closes any open crafting menus automatically, so players never see stale data.

<br>

## 🎮 Usage

### Commands

| Command | Description |
|:--|:--|
| `/pcraft` | Opens the main menu (alias: `/pc`) |
| `/pcraft rods` | Jumps straight to the rods category |
| `/pcraft baits` | Jumps straight to the baits category |
| `/pcraft help` | Shows help text |

### Permissions

| Permission | Default | Description |
|:--|:--:|:--|
| `phoenixcraft.use` | everyone | Use the `/pcraft` command |
| `phoenixcraft.admin` | op | Administrative subcommands |

### How crafting works

1. Open the menu with `/pcraft` and pick **Rods** or **Baits**.
2. Click a recipe to open its detail screen.
3. Click the green **CRAFT** button. Red means something is missing.
4. The required materials are taken from your inventory automatically, and the crafted item is added to it. If your inventory is full, the item drops on the ground.
5. You earn crafting XP, and level-ups fire automatically.

### Menu flow

```mermaid
flowchart TD
    A["/pcraft"] --> B["Main menu (27 slots)"]
    B --> C["🎣 Rods"]
    B --> D["🪱 Baits"]
    B --> E["ℹ️ Info: crafting level and XP"]
    B --> X["❌ Close"]
    C --> F["Category menu (54 slots, paginated)"]
    D --> F
    F --> G["Recipe detail (27 slots)"]
    G --> H["✔ Craft"]
    G --> I["« Back"]
```

<details>
<summary><b>What each screen contains</b></summary>

<br>

| Screen | Slots | Contents |
|:--|:--:|:--|
| **Main menu** | 27 | Rods, Info (shows crafting level and XP), Baits, Close |
| **Category menu** | 54 | Recipe icons with the required materials in the lore, previous page, main menu, next page |
| **Recipe detail** | 27 | Required materials (book), result preview, **Craft** button (green = ready, red = blocked), back |

</details>

<br>

## 🏗️ Architecture

PhoenixCraft **only renders the GUI and forwards interactions**. All game logic (recipe loading, material checks, crafting, XP and levels) stays in PhoenixFish.

```text
┌─────────────────────────────────┐    ┌──────────────────────────────────┐
│      PhoenixFish (required)     │    │      PhoenixCraft (this plugin)  │
│  ─────────────────────────────  │    │  ──────────────────────────────  │
│  • custom_recipes.yml (recipes) │    │  • /pcraft command               │
│  • rods.yml, baits.yml          │    │  • Categorized crafting GUI      │
│  • FishingData (craftLevel/XP)  │    │  • Rods / Baits menus            │
│  • BaitManager, ItemFixer       │    │  • Craft button + material list  │
│  • PhoenixFishAPI (service)     │◄───┤  • PhoenixFishAPI consumer       │
│  • CraftingManager (game logic) │    │  • CraftingListener (click/drag) │
└─────────────────────────────────┘    └──────────────────────────────────┘
            ▲                                      │
            │   Bukkit ServicesManager             │
            └──────────────────────────────────────┘
```

This gives you:

- ✅ A single source of truth
- ✅ Database and cache in one place
- ✅ A single reload command (`/pf reload`)
- ✅ An API that other plugins can reuse

<br>

### Fixed in 0.0.2

| Problem | Fix |
|:--|:--|
| Materials were consumed in raw slot order | The main inventory (slots 9-35) is used first, then the hotbar (slots 0-8). Armor and off-hand are never touched. |
| Very rapid clicks could race the GUI refresh | 150 ms per-player cooldown, and the GUI refreshes on the next tick. |
| Crafting level-up was a chat message only | Title, subtitle and a milestone sound. Level 10 and above get a bonus chime. |
| Open GUIs showed stale data after `/pf reload` | PhoenixCraft listens for `PhoenixFishReloadEvent` and closes all crafting GUIs. |
| Disabling PhoenixFish at runtime left dangling GUIs | A `PluginDisableEvent` listener closes all GUIs. |

### Not tested yet

- Concurrent crafts by multiple players
- Open GUIs during a `/pf reload`
- Server start without PhoenixFish present (expected: a clean disable)

<br>

## 🔧 Development

<details>
<summary><b>Build from source</b></summary>

<br>

```bash
git clone https://github.com/SudoPH/PhoenixCraft.git
cd PhoenixCraft
mvn clean package
# → target/PhoenixCraft-0.0.2.jar
```

The build requires the PhoenixFish artifact (`com.Phoenix.Fish:PhoenixFish:1.3.2`) in your local Maven repository. Install it first with:

```bash
mvn install:install-file \
  -Dfile=PhoenixFish-1.3.2.jar \
  -DgroupId=com.Phoenix.Fish \
  -DartifactId=PhoenixFish \
  -Dversion=1.3.2 \
  -Dpackaging=jar \
  -DgeneratePom=true
```

</details>

<details>
<summary><b>Use PhoenixCraft as a dependency</b></summary>

<br>

```xml
<dependency>
    <groupId>com.phoenix</groupId>
    <artifactId>PhoenixCraft</artifactId>
    <version>0.0.2</version>
    <scope>provided</scope>
</dependency>
```

This only resolves if the artifact is available in a Maven repository your build can reach, for example your local one after running `mvn install`.

</details>

<details>
<summary><b>Project structure</b></summary>

<br>

```text
PhoenixCraft/
├── pom.xml
└── src/main/
    ├── java/com/phoenix/craft/
    │   ├── PhoenixCraft.java           # Main class
    │   ├── command/
    │   │   ├── CraftCommand.java       # /pcraft executor
    │   │   └── CraftTabCompleter.java  # Tab completer
    │   ├── gui/
    │   │   ├── CraftingGUIHolder.java  # InventoryHolder marker
    │   │   └── CraftingGUIManager.java # Screen builder + craft logic
    │   └── listener/
    │       └── CraftingListener.java   # InventoryClick/Drag events
    └── resources/
        └── plugin.yml
```

</details>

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
