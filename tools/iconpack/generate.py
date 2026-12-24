#!/usr/bin/env python3
"""Generate the optional PhoenixCraft GUI icon pack fragment (CMD 60000-60999).

Outputs (all under resourcepack/ in the PhoenixCraft repository):
  fragment/assets/phoenixcraft/textures/item/gui_*.png   32x32 pixel art
  fragment/assets/phoenixcraft/models/item/gui_*.json    item models
  fragment/dispatcher_entries.json                       merge manifest for the
                                                         PhoenixFish pack builder
  preview/phoenixcraft_gui.png                           contact sheet

The combined resource pack is produced by PhoenixFish's builder:
    python3 tools/iconpack/generate.py            # in PhoenixCraft-source
    python3 tools/resourcepack/build.py           # in PhoenixFish-repo

The fragment manifest is merged into PhoenixFish's pack (single pack, single
server.properties URL). Vanilla clients / clients without the pack ignore the
custom-model-data values, so the pack is fully optional.

Art direction: 32x32 chunky pixel art, dark tinted outlines, top-left lighting,
3-4 tone shading, glossy bevels, tiny specular sparkles — matching the
PhoenixFish pack's GUI icon sheet. All icons are drawn on a 32px canvas and
normalized into a centered 26px box (with a transparent margin), exactly like
PhoenixFish's item textures.

The icon keys / default CMDs MUST match GuiIconPack.java.
"""

from __future__ import annotations

import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

REPO_ROOT = Path(__file__).resolve().parents[2]
OUT_DIR = REPO_ROOT / "resourcepack" / "fragment"
PREVIEW_DIR = REPO_ROOT / "resourcepack" / "preview"
NS_DIR = OUT_DIR / "assets" / "phoenixcraft"
TEXTURES_DIR = NS_DIR / "textures" / "item"
MODELS_DIR = NS_DIR / "models" / "item"

SIZE = 32

# (key, cmd, materials) — keep in sync with GuiIconPack.java
REGISTRY = [
    ("nav_prev", 60001, ["ARROW"]),
    ("nav_next", 60002, ["ARROW"]),
    ("nav_back", 60003, ["ARROW"]),
    ("search", 60004, ["COMPASS"]),
    ("filter", 60005, ["HOPPER", "LIME_DYE", "RED_DYE"]),
    ("sort", 60006, ["PAPER", "EXPERIENCE_BOTTLE", "GOLD_INGOT", "DIAMOND"]),
    ("favorites", 60062, ["NETHER_STAR"]),
    ("favorite_on", 60060, ["NETHER_STAR"]),
    ("favorite_off", 60061, ["NETHER_STAR"]),
    ("tab_rod", 60010, ["FISHING_ROD"]),
    ("tab_bait", 60011, ["STICK"]),
    ("tab_category", 60012, ["PAPER"]),
    ("orders", 60020, ["WRITABLE_BOOK"]),
    ("spec", 60021, ["EXPERIENCE_BOTTLE"]),
    ("research", 60022, ["SPYGLASS"]),
    ("stats", 60023, ["BOOK"]),
    ("achievements", 60024, ["GOLDEN_APPLE"]),
    ("recipes", 60025, ["WRITTEN_BOOK"]),
    ("queue", 60026, ["HOPPER"]),
    ("table", 60027, ["CRAFTING_TABLE"]),
    ("coop", 60028, ["AMETHYST_SHARD"]),
    ("craft", 60050, ["LIME_CONCRETE", "CRAFTING_TABLE"]),
    ("craft_close", 60051, ["GREEN_CONCRETE"]),
    ("craft_max", 60052, ["YELLOW_CONCRETE"]),
    ("craft_disabled", 60053, ["RED_CONCRETE"]),
    ("batch_preview", 60054, ["CHEST"]),
    ("queue_add", 60055, ["HOPPER"]),
    ("queue_pause", 60080, ["GRAY_DYE"]),
    ("queue_resume", 60081, ["LIME_DYE"]),
    ("queue_repeat_off", 60083, ["GRAY_DYE"]),
    ("queue_repeat_on", 60082, ["LIME_DYE"]),
    ("table_picker", 60090, ["BOOK"]),
    ("table_autofill", 60091, ["HOPPER"]),
    ("table_clear", 60092, ["BUCKET"]),
    ("spec_rodsmith", 60100, ["FISHING_ROD"]),
    ("spec_baitmaster", 60101, ["TRIPWIRE_HOOK"]),
    ("spec_artisan", 60102, ["EXPERIENCE_BOTTLE"]),
    ("research_track_on", 60110, ["LIME_DYE"]),
    ("research_track_off", 60111, ["GRAY_DYE"]),
    ("research_discovery", 60112, ["BOOK"]),
    ("ach_locked", 60120, ["GRAY_DYE"]),
    ("ach_bronze", 60121, ["GOLD_INGOT"]),
    ("ach_silver", 60122, ["GOLD_INGOT"]),
    ("ach_gold", 60123, ["GOLD_INGOT"]),
    ("ach_diamond", 60124, ["GOLD_INGOT"]),
    ("ach_unlocked", 60125, ["GOLD_INGOT"]),
    ("info", 60130, ["CRAFTING_TABLE"]),
    ("recipe_locked", 60140, ["WRITTEN_BOOK"]),
    ("recipe_learned", 60141, ["KNOWLEDGE_BOOK"]),
    ("ingredients", 60142, ["BOOK"]),
    ("leaderboard", 60143, ["GOLDEN_APPLE"]),
    ("queue_empty", 60150, ["HOPPER"]),
    ("order_daily", 60151, ["PAPER"]),
    ("order_weekly", 60152, ["MAP"]),
    ("order_ready", 60153, ["PAPER", "MAP"]),
    ("order_claimed", 60154, ["LIME_DYE"]),
    ("research_cond_met", 60160, ["LIME_DYE"]),
    ("research_cond_unmet", 60161, ["RED_DYE"]),
    ("research_no_node", 60162, ["PAPER"]),
    ("table_empty", 60163, ["PAPER"]),
    ("batch_summary", 60164, ["BOOK"]),
    ("batch_status", 60165, ["EXPERIENCE_BOTTLE"]),
    ("batch_confirm", 60166, ["LIME_CONCRETE"]),
    # v1.4.0 — seasons / commissions / events
    ("seasons", 60170, ["CLOCK"]),
    ("commissions", 60171, ["EMERALD"]),
    ("events", 60172, ["FIREWORK_ROCKET"]),
    ("event_frenzy", 60173, ["BLAZE_POWDER"]),
    ("season_metric", 60174, ["COMPASS"]),
    # v1.4.0 — empty-state icons (seasons / commissions / events)
    ("seasons_empty", 60175, ["PAPER"]),
    ("commissions_empty", 60176, ["PAPER"]),
    ("events_empty", 60177, ["PAPER"]),
]

# Block-form materials need a block fallback rather than item/generated.
BLOCK_MATERIALS = {
    "HOPPER": "minecraft:block/hopper",
    "CRAFTING_TABLE": "minecraft:block/crafting_table",
    "CHEST": "minecraft:block/chest",
    "LIME_CONCRETE": "minecraft:block/lime_concrete",
    "GREEN_CONCRETE": "minecraft:block/green_concrete",
    "YELLOW_CONCRETE": "minecraft:block/yellow_concrete",
    "RED_CONCRETE": "minecraft:block/red_concrete",
}


# ─── painter ────────────────────────────────────────────────────────────────
def C(hex_color: str, alpha: int = 255):
    h = hex_color.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), alpha)


class Painter:
    """Tiny masked pixel canvas (crisp, no anti-aliasing)."""

    def __init__(self):
        self.im = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        self.px = self.im.load()

    def put(self, x, y, color):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.px[x, y] = color

    def _apply_mask(self, mask: Image.Image, color):
        mp = mask.load()
        for y in range(SIZE):
            for x in range(SIZE):
                if mp[x, y] > 0:
                    if callable(color):
                        c = color(x, y)
                        if c is not None:
                            self.put(x, y, c)
                    else:
                        self.put(x, y, color)

    def poly(self, points, color):
        mask = Image.new("L", (SIZE, SIZE), 0)
        ImageDraw.Draw(mask).polygon(points, fill=255)
        self._apply_mask(mask, color)

    def ellipse(self, bbox, color):
        mask = Image.new("L", (SIZE, SIZE), 0)
        ImageDraw.Draw(mask).ellipse(bbox, fill=255)
        self._apply_mask(mask, color)

    def rect(self, bbox, color):
        mask = Image.new("L", (SIZE, SIZE), 0)
        ImageDraw.Draw(mask).rectangle(bbox, fill=255)
        self._apply_mask(mask, color)

    def rrect(self, bbox, radius, color):
        mask = Image.new("L", (SIZE, SIZE), 0)
        ImageDraw.Draw(mask).rounded_rectangle(bbox, radius=radius, fill=255)
        self._apply_mask(mask, color)

    def line(self, points, color, width=1):
        mask = Image.new("L", (SIZE, SIZE), 0)
        d = ImageDraw.Draw(mask)
        d.line(points, fill=255, width=width, joint="curve")
        for p in points:
            r = max(0, width // 2)
            d.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=255)
        self._apply_mask(mask, color)

    def arc(self, bbox, start, end, color, width=1):
        mask = Image.new("L", (SIZE, SIZE), 0)
        ImageDraw.Draw(mask).arc(bbox, start, end, fill=255, width=width)
        self._apply_mask(mask, color)

    def add_outline(self, color):
        # Snapshot first — otherwise newly added outline pixels would flood
        # across the whole canvas (live pixel access).
        src = self.im.copy().load()
        for y in range(SIZE):
            for x in range(SIZE):
                if src[x, y][3] > 0:
                    continue
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                    nx, ny = x + dx, y + dy
                    if 0 <= nx < SIZE and 0 <= ny < SIZE and src[nx, ny][3] > 0:
                        self.px[x, y] = color
                        break

    def image(self, outline, normalize: bool = True) -> Image.Image:
        self.add_outline(outline)
        if not normalize:
            return self.im
        return normalize_frame(self.im, 26)


def normalize_frame(image: Image.Image, target: int = 26) -> Image.Image:
    """Fit drawn content into a centered 26px box (clean transparent margin)."""
    bbox = image.getbbox()
    if bbox is None:
        return image
    content = image.crop(bbox)
    w, h = content.size
    scale = target / float(max(w, h))
    nw, nh = max(1, int(round(w * scale))), max(1, int(round(h * scale)))
    small = content.resize((nw, nh), Image.NEAREST)
    canvas = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    canvas.alpha_composite(small, ((SIZE - nw) // 2, (SIZE - nh) // 2))
    return canvas


# ─── shared art helpers ─────────────────────────────────────────────────────
def sparkle(p: Painter, x: int, y: int, col, radius: int = 1):
    p.put(x, y, col)
    for i in range(1, radius + 1):
        for dx, dy in ((i, 0), (-i, 0), (0, i), (0, -i)):
            p.put(x + dx, y + dy, col)
    if radius >= 2:
        soft = (col[0], col[1], col[2], max(40, col[3] // 2))
        for dx, dy in ((1, 1), (-1, 1), (1, -1), (-1, -1)):
            p.put(x + dx, y + dy, soft)


def glint(p: Painter, x: int, y: int, w: int = 2):
    p.put(x, y, C("#ffffff"))
    for i in range(1, w):
        p.put(x + i, y, C("#ffffff"))
        p.put(x, y + i, C("#ffffff"))
        p.put(x + i, y + 1, (255, 255, 255, 150))


def star_poly(cx, cy, ro, ri, points=5, rot=-math.pi / 2):
    pts = []
    for i in range(points * 2):
        r = ro if i % 2 == 0 else ri
        a = rot + i * math.pi / points
        pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
    return pts


def star3d(p: Painter, cx: float, cy: float, ro: float, ri: float,
           dark, mid, light, hi):
    p.poly(star_poly(cx, cy, ro, ri), dark)
    p.poly(star_poly(cx - 0.3, cy - 0.4, ro * 0.88, ri * 0.88), mid)
    p.poly(star_poly(cx - 0.8, cy - 1.0, ro * 0.58, ri * 0.58), light)
    p.poly(star_poly(cx - 0.9, cy - 1.1, ro * 0.28, ri * 0.28), hi)


def disc3d(p: Painter, cx: float, cy: float, r: float,
           rim_d, rim_m, rim_l, in_d, in_m, in_l):
    p.ellipse([cx - r, cy - r, cx + r, cy + r], rim_d)
    p.ellipse([cx - r + 0.7, cy - r + 0.7, cx + r - 0.7, cy + r - 0.7], rim_m)
    p.ellipse([cx - r + 1.2, cy - r + 1.2, cx + r - 1.8, cy + r - 1.8], rim_l)
    p.ellipse([cx - r + 1.8, cy - r + 1.8, cx + r - 1.8, cy + r - 1.8], in_d)
    p.ellipse([cx - r + 2.4, cy - r + 2.4, cx + r - 2.4, cy + r - 2.4], in_m)
    p.ellipse([cx - r + 3.2, cy - r + 3.2, cx + r - 4.4, cy + r - 4.4], in_l)
    p.ellipse([cx - r + 2.4, cy - r + 2.4, cx + r - 2.4, cy + r - 2.4], in_m)
    # glare arc
    p.put(int(cx - r * 0.45), int(cy - r * 0.62), C("#ffffff"))
    p.put(int(cx - r * 0.25), int(cy - r * 0.72), C("#ffffff"))
    p.put(int(cx - r * 0.72), int(cy - r * 0.30), (255, 255, 255, 190))


def button_bg(p: Painter, fill, light, dark, hi, rivets: bool = True):
    """Glossy rounded-square button plate (for concrete/dye buttons)."""
    p.rrect([2, 2, 29, 29], 7, dark)
    p.rrect([3, 3, 28, 28], 6, fill)
    # bottom/right shade band
    p.rrect([4, 20, 27, 27], 5, dark)
    p.rrect([4, 4, 27, 23], 5, fill)
    p.rrect([5, 5, 25, 14], 4, light)
    p.rrect([7, 6, 23, 10], 3, hi)
    # corner rivets
    if rivets:
        for x, y in ((6, 6), (25, 6), (6, 25), (25, 25)):
            p.put(x, y, dark)
            p.put(x - 1, y, hi if (x < 16) else dark)
            p.put(x, y - 1, hi if (y < 16) else dark)
    # subtle pixel dither on the lower half
    for y in range(18, 27, 2):
        for x in range(5 + (y % 4), 28, 4):
            p.put(x, y, dark)


def dye_plate(p: Painter, fill, light, dark, hi):
    button_bg(p, fill, light, dark, hi, rivets=False)
    p.rrect([4, 4, 27, 27], 5, dark)
    p.rrect([5, 5, 26, 26], 4, fill)
    p.rrect([6, 6, 25, 14], 3, light)
    p.rrect([8, 7, 22, 10], 2, hi)


def book(p: Painter, cover, cover_l, cover_d, page, page_d, ribbon=None,
         corners=None, spine_l=None):
    # back cover shadow
    p.poly([(6, 4), (26, 4), (28, 8), (28, 27), (10, 29), (5, 26)], cover_d)
    # pages block (right edge)
    p.poly([(24, 5), (27, 7), (27, 26), (23, 27)], page)
    p.poly([(25, 6), (27, 8), (27, 25), (25, 26)], page_d)
    for y in (10, 14, 18, 22):
        p.line([(25, y), (27, y + 1)], page_d, 1)
    # front cover
    p.poly([(5, 4), (24, 4), (25, 26), (7, 28), (4, 25)], cover)
    p.poly([(5, 4), (23, 4), (23, 9), (5, 10)], cover_l)
    p.poly([(7, 25), (24, 23), (24, 26), (8, 28)], cover_d)
    # spine strip
    p.poly([(4, 5), (8, 4), (9, 27), (5, 25)], cover_d)
    p.line([(6, 6), (7, 25)], spine_l or cover_l, 1)
    # corner protectors
    if corners:
        p.poly([(5, 4), (10, 4), (6, 9)], corners)
        p.poly([(23, 22), (25, 18), (25, 26), (20, 27)], corners)
        p.put(7, 5, C("#ffffff"))
    if ribbon:
        p.poly([(13, 4), (18, 4), (17, 14), (15, 11), (13, 14)], ribbon)
        p.line([(14, 5), (14, 12)], C("#ffffff"), 1)


def check_badge(p: Painter, cx: float, cy: float, r: float,
                dark, mid, light, hi):
    p.ellipse([cx - r, cy - r, cx + r, cy + r], dark)
    p.ellipse([cx - r + 0.8, cy - r + 0.8, cx + r - 0.8, cy + r - 0.8], mid)
    p.ellipse([cx - r + 1.6, cy - r + 1.6, cx + r - 2.0, cy + r - 2.0], light)
    p.ellipse([cx - r + 2.4, cy - r + 2.4, cx + r - 2.4, cy + r - 2.4], mid)
    pts = [(cx - r * 0.45, cy + 0.1), (cx - r * 0.1, cy + r * 0.42), (cx + r * 0.5, cy - r * 0.42)]
    p.line(pts, dark, 3)
    p.line(pts, C("#ffffff"), 1)


def cross_badge(p: Painter, cx: float, cy: float, r: float,
                dark, mid, light):
    p.ellipse([cx - r, cy - r, cx + r, cy + r], dark)
    p.ellipse([cx - r + 0.8, cy - r + 0.8, cx + r - 0.8, cy + r - 0.8], mid)
    p.ellipse([cx - r + 1.6, cy - r + 1.6, cx + r - 2.0, cy + r - 2.0], light)
    p.ellipse([cx - r + 2.4, cy - r + 2.4, cx + r - 2.4, cy + r - 2.4], mid)
    k = r * 0.38
    p.line([(cx - k, cy - k), (cx + k, cy + k)], dark, 3)
    p.line([(cx + k, cy - k), (cx - k, cy + k)], dark, 3)
    p.line([(cx - k, cy - k), (cx + k, cy + k)], C("#ffffff"), 1)
    p.line([(cx + k, cy - k), (cx - k, cy + k)], C("#ffffff"), 1)


# ─── palettes ───────────────────────────────────────────────────────────────
NAVY_OUT = C("#0c1a30")
NAVY_D, NAVY, NAVY_L, NAVY_HI = C("#163a66"), C("#2764a8"), C("#54a6e8"), C("#a8dcff")
BLUE_D, BLUE, BLUE_L, BLUE_HI = C("#24528e"), C("#3c84d8"), C("#7cc4ff"), C("#d8f0ff")
BLUE_OUT = C("#0c1a30")
ARROW_D, ARROW, ARROW_L, ARROW_HI = C("#b87410"), C("#f2b430"), C("#ffe47a"), C("#fffbe0")

GREEN_OUT = C("#0e2a18")
GREEN_D, GREEN, GREEN_L, GREEN_HI = C("#1e6e3a"), C("#3ec46a"), C("#8ae89a"), C("#e4ffe6")
TEAL_D, TEAL, TEAL_L, TEAL_HI = C("#125a4c"), C("#2aa88a"), C("#7ee0c2"), C("#e0fff6")

RED_OUT = C("#2c0c12")
RED_D, RED, RED_L, RED_HI = C("#8a1e2a"), C("#dc4048"), C("#ff8080"), C("#ffe0d8")

GOLD_OUT = C("#2c1a04")
GOLD_D, GOLD, GOLD_L, GOLD_HI = C("#8a5a10"), C("#e8a828"), C("#ffd45a"), C("#fff6c0")

PURPLE_OUT = C("#1a0c2e")
PURPLE_D, PURPLE, PURPLE_L, PURPLE_HI = C("#4a2a88"), C("#8456d8"), C("#c4a2ff"), C("#f0e6ff")

CYAN_OUT = C("#082232")
CYAN_D, CYAN, CYAN_L, CYAN_HI = C("#164a6a"), C("#2c9ad0"), C("#6cd8f8"), C("#d8f8ff")

STEEL_OUT = C("#1a1e28")
STEEL_D, STEEL, STEEL_L, STEEL_HI = C("#4a5468"), C("#8c98ae"), C("#c8d4e4"), C("#ffffff")

WOOD_OUT = C("#24140a")
WOOD_D, WOOD, WOOD_L, WOOD_HI = C("#5a3618"), C("#9a6430"), C("#d09a54"), C("#f4d090")
PARCH_OUT = C("#2a2014")
PARCH_D, PARCH, PARCH_L, PARCH_HI = C("#a88a54"), C("#e2cc98"), C("#f8ebc4"), C("#fffbe8")


# ─── icons: navigation / action bar ─────────────────────────────────────────
def i_nav(direction: str):
    p = Painter()
    disc3d(p, 16, 16, 14.5, NAVY_D, NAVY, NAVY_L, NAVY_D, NAVY, NAVY_L)
    if direction == "prev":
        p.poly([(6, 16), (14, 8), (14, 12), (25, 12), (25, 20), (14, 20), (14, 24)], ARROW)
        p.poly([(7, 16), (14, 9.5), (14, 13), (23, 13), (23, 15), (14, 15), (14, 18.5)], ARROW_L)
        p.line([(15, 14), (22, 14)], ARROW_HI, 1)
        p.line([(10, 16), (14, 12)], ARROW_HI, 1)
    elif direction == "next":
        p.poly([(26, 16), (18, 8), (18, 12), (7, 12), (7, 20), (18, 20), (18, 24)], ARROW)
        p.poly([(25, 16), (18, 9.5), (18, 13), (9, 13), (9, 15), (18, 15), (18, 18.5)], ARROW_L)
        p.line([(17, 14), (10, 14)], ARROW_HI, 1)
        p.line([(22, 16), (18, 12)], ARROW_HI, 1)
    else:
        disc3d(p, 16, 16, 14.5, GOLD_D, GOLD, GOLD_L, C("#163a66"), C("#20548e"), NAVY_L)
        p.line([(24, 9), (20, 6), (13, 6), (8, 10), (6, 16), (8, 22), (13, 26), (20, 26)], GOLD_D, 5)
        p.line([(24, 9), (20, 6), (13, 6), (8, 10), (6, 16), (8, 22), (13, 26), (20, 26)], GOLD_L, 3)
        p.line([(23, 10), (19, 8), (14, 8)], GOLD_HI, 1)
        p.poly([(7, 16), (14, 10), (14, 22)], GOLD_D)
        p.poly([(8, 16), (13, 12), (13, 20)], GOLD_L)
        p.line([(10, 16), (13, 13)], GOLD_HI, 1)
    sparkle(p, 25, 6, C("#ffffff"), 1)
    sparkle(p, 5, 25, ARROW, 1)
    return p.image(NAVY_OUT)


def i_search():
    p = Painter()
    # handle
    p.line([(19, 19), (28, 28)], WOOD_D, 5)
    p.line([(19, 19), (27, 27)], WOOD, 3)
    p.line([(20, 19), (26, 25)], WOOD_HI, 1)
    p.put(23, 23, GOLD_D); p.put(24, 24, GOLD)
    # lens
    disc3d(p, 13, 13, 11, GOLD_D, GOLD, GOLD_L, CYAN_D, CYAN, CYAN_L)
    p.ellipse([8, 8, 18, 18], CYAN)
    p.ellipse([9, 9, 16, 16], CYAN_L)
    p.ellipse([10, 10, 13, 13], CYAN_HI)
    # tiny fish silhouette inside lens
    p.ellipse([10, 12, 16, 16], C("#0e2c44"))
    p.poly([(16, 14), (19, 12), (19, 16)], C("#0e2c44"))
    p.put(11, 13, C("#ffffff"))
    p.arc([4, 4, 22, 22], 195, 270, GOLD_HI, 1)
    sparkle(p, 22, 6, C("#ffffff"), 1)
    return p.image(GOLD_OUT)


def i_filter():
    p = Painter()
    # funnel body layered gold with cyan glow inside
    p.poly([(4, 5), (28, 5), (28, 11), (19, 19), (19, 28), (13, 25), (13, 19), (4, 11)], GOLD_D)
    p.poly([(5, 6), (26, 6), (26, 10), (18, 17), (18, 19), (14, 17), (14, 17), (5, 10)], GOLD)
    p.poly([(6, 7), (25, 7), (25, 9), (6, 9)], GOLD_L)
    p.line([(7, 8), (24, 8)], GOLD_HI, 1)
    p.line([(15, 18), (15, 23)], GOLD_L, 1)
    p.put(16, 19, GOLD_HI); p.put(16, 21, GOLD_HI)
    # glowing drops below
    p.put(9, 14, CYAN_L); p.put(10, 16, CYAN); p.put(22, 14, CYAN_L); p.put(21, 16, CYAN)
    sparkle(p, 25, 13, C("#ffffff"), 2)
    sparkle(p, 6, 18, GOLD_L, 1)
    return p.image(GOLD_OUT)


def i_sort():
    p = Painter()
    bars = [
        (8, C("#24528e"), C("#3c84d8"), C("#7cc4ff"), C("#d8f0ff")),
        (16, C("#1e6a72"), C("#2fa8b8"), C("#6ce0f0"), C("#d8fbff")),
        (24, C("#4a2a88"), C("#8456d8"), C("#c4a2ff"), C("#f0e6ff")),
    ]
    for y, dark, mid, light, hi in bars:
        p.rrect([3, y - 3, 20, y + 3], 3, dark)
        p.rrect([4, y - 3, 19, y + 2], 2, mid)
        p.rrect([5, y - 2, 18, y], 1, light)
        p.put(6, y - 2, hi); p.put(7, y - 2, hi)
        p.put(18, y + 1, dark)
    # up arrow
    p.poly([(25, 4), (30, 11), (27, 11), (27, 14), (23, 14), (23, 11), (20, 11)], GOLD_D)
    p.poly([(25, 6), (28, 10), (26, 10), (26, 13), (24, 13), (24, 10), (22, 10)], GOLD_L)
    p.put(25, 7, GOLD_HI); p.put(25, 8, GOLD_HI)
    # down arrow
    p.poly([(25, 28), (30, 21), (27, 21), (27, 18), (23, 18), (23, 21), (20, 21)], C("#8a8a98"))
    p.poly([(25, 26), (28, 22), (26, 22), (26, 19), (24, 19), (24, 22), (22, 22)], STEEL_L)
    p.put(24, 23, STEEL_HI)
    sparkle(p, 5, 5, C("#ffffff"), 1)
    return p.image(NAVY_OUT)


def i_favorites():
    p = Painter()
    # blue bookmark ribbon
    p.poly([(9, 16), (23, 16), (25, 30), (16, 26), (7, 30)], C("#1a3a78"))
    p.poly([(11, 18), (21, 18), (22, 27), (16, 24), (10, 27)], C("#2c62c8"))
    p.line([(13, 19), (13, 25)], C("#6aa8ff"), 1)
    p.line([(12, 19), (12, 22)], C("#b0d4ff"), 1)
    # big golden star
    star3d(p, 16, 13, 11, 4.8, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    p.put(12, 10, C("#ffffff")); p.put(11, 11, C("#ffffff"))
    sparkle(p, 26, 6, C("#ffffff"), 2)
    sparkle(p, 5, 8, GOLD_L, 1)
    return p.image(GOLD_OUT)


def i_favorite_on():
    p = Painter()
    disc3d(p, 16, 16, 14, GREEN_D, GREEN, GREEN_L, GREEN_D, GREEN, GREEN_L)
    star3d(p, 16, 15, 9.5, 4.2, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    # green check badge corner
    check_badge(p, 24, 24, 6.5, GREEN_OUT, GREEN_D, GREEN, GREEN_HI)
    sparkle(p, 6, 7, C("#ffffff"), 1)
    return p.image(GOLD_OUT)


def i_favorite_off():
    p = Painter()
    disc3d(p, 16, 16, 14, STEEL_D, STEEL, STEEL_L, C("#2a303c"), C("#4a5468"), C("#66708a"))
    # hollow/outlined gray star
    p.poly(star_poly(16, 16, 11, 4.8), C("#8a94a8"))
    p.poly(star_poly(16, 16, 9, 4.0), C("#3a4254"))
    p.poly(star_poly(16, 16.4, 6.6, 3.0), C("#586278"))
    p.poly(star_poly(16, 17.2, 3.6, 1.7), C("#2a303c"))
    # small dash = off
    p.line([(9, 26), (23, 26)], C("#2a303c"), 3)
    p.line([(10, 25), (22, 25)], C("#c8d4e4"), 1)
    return p.image(STEEL_OUT)


def i_tab_category():
    p = Painter()
    tiles = [
        (4, 4, CYAN_D, CYAN, CYAN_L, CYAN_HI),
        (17, 4, PURPLE_D, PURPLE, PURPLE_L, PURPLE_HI),
        (4, 17, PURPLE_D, PURPLE, PURPLE_L, PURPLE_HI),
        (17, 17, CYAN_D, CYAN, CYAN_L, CYAN_HI),
    ]
    for x, y, dark, mid, light, hi in tiles:
        p.rrect([x, y, x + 11, y + 11], 2, dark)
        p.rrect([x + 1, y + 1, x + 10, y + 10], 2, mid)
        p.rrect([x + 2, y + 2, x + 9, y + 6], 1, light)
        p.put(x + 3, y + 3, hi)
        p.put(x + 4, y + 3, hi)
        p.put(x + 9, y + 9, dark)
    sparkle(p, 26, 8, C("#ffffff"), 1)
    return p.image(NAVY_OUT)


# ─── icons: category cards / main menu ──────────────────────────────────────
def i_tab_rod():
    p = Painter()
    # rod shaft (wood with highlights)
    p.line([(5, 27), (23, 8)], WOOD_D, 5)
    p.line([(5, 27), (23, 8)], WOOD, 3)
    p.line([(6, 26), (22, 9)], WOOD_L, 1)
    p.line([(7, 25), (16, 15)], WOOD_HI, 1)
    # grip / reel
    p.ellipse([2, 24, 9, 31], WOOD_D)
    p.ellipse([3, 25, 8, 30], C("#3a2410"))
    p.ellipse([4, 26, 7, 29], STEEL_D)
    p.put(5, 27, STEEL_L)
    # line guides + cyan line + hook + bobber
    p.line([(23, 7), (28, 12), (27, 19), (24, 22)], CYAN_D, 2)
    p.line([(23, 7), (28, 12), (27, 19), (24, 22)], CYAN_L, 1)
    p.arc([21, 20, 27, 27], 350, 190, CYAN_L, 2)
    p.put(25, 9, C("#ffffff")); p.put(27, 14, C("#ffffff"))
    p.ellipse([22, 3, 26, 7], RED)
    p.put(23, 4, RED_L)
    # gold guide rings
    for x, y in ((18, 12), (22, 16), (25, 20)):
        p.put(x, y, GOLD_D); p.put(x + 1, y, GOLD_L)
    sparkle(p, 8, 7, C("#ffffff"), 1)
    return p.image(WOOD_OUT)


def i_tab_bait():
    p = Painter()
    # steel hook
    p.arc([11, 3, 25, 28], 270, 115, STEEL_D, 4)
    p.arc([11, 3, 25, 28], 270, 115, STEEL, 2)
    p.arc([12, 4, 24, 27], 280, 95, STEEL_HI, 1)
    p.ellipse([11, 3, 16, 8], STEEL_D)
    p.ellipse([12, 4, 15, 7], C("#d8e8f8"))
    # glossy red worm segments wrapped around hook
    for cx, cy, r, col, hi in (
        (19, 12, 3.0, RED, RED_L),
        (22, 17, 3.2, C("#c8343c"), RED_L),
        (21, 22, 3.0, RED, RED_L),
        (16, 25, 2.8, C("#c8343c"), RED_L),
        (12, 23, 2.4, RED, RED_L),
    ):
        p.ellipse([cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1], RED_D)
        p.ellipse([cx - r, cy - r, cx + r, cy + r], col)
        p.ellipse([cx - r * 0.6, cy - r * 0.7, cx + r * 0.1, cy - r * 0.1], hi)
        p.put(int(cx - r * 0.3), int(cy - r * 0.3), C("#ffffff"))
    # tiny water sparkles
    sparkle(p, 6, 9, CYAN_L, 2)
    sparkle(p, 27, 22, CYAN_L, 1)
    return p.image(C("#0e2030"))


def i_orders():
    p = Painter()
    # clipboard board
    p.rrect([4, 5, 28, 30], 3, WOOD_D)
    p.rrect([5, 6, 27, 29], 2, WOOD)
    p.rrect([6, 8, 26, 28], 1, C("#7a4e22"))
    # parchment
    p.poly([(7, 9), (25, 8), (26, 27), (8, 28)], PARCH_D)
    p.poly([(8, 10), (24, 9), (25, 26), (9, 27)], PARCH)
    p.poly([(8, 10), (24, 9), (24, 13), (8, 14)], PARCH_L)
    # clip
    p.rrect([11, 2, 21, 9], 2, STEEL_D)
    p.rrect([12, 3, 20, 7], 1, STEEL)
    p.rrect([14, 4, 18, 6], 1, STEEL_L)
    p.put(13, 4, C("#ffffff"))
    # checklist lines + green checks
    for y in (15, 20, 25):
        p.line([(11, y), (15, y)], GREEN_D, 3)
        p.line([(11, y), (15, y)], GREEN, 1)
        p.line([(17, y), (23, y)], PARCH_D, 2)
    # prominent green check
    p.line([(11, 15), (12, 16), (15, 12)], GREEN_D, 1)
    p.line([(11, 20), (12, 21), (15, 17)], GREEN_D, 1)
    p.line([(11, 25), (12, 26), (15, 22)], GREEN_D, 1)
    sparkle(p, 4, 9, PARCH_HI, 1)
    return p.image(WOOD_OUT)


def i_info():
    p = Painter()
    disc3d(p, 16, 16, 14.5, GOLD_D, GOLD, GOLD_L, NAVY_D, NAVY, NAVY_L)
    # glossy white 'i'
    p.rrect([14, 9, 18, 12], 2, C("#d8ecff"))
    p.rrect([14, 9, 17, 11], 1, C("#ffffff"))
    p.rrect([14, 13, 18, 23], 2, C("#d8ecff"))
    p.rrect([14, 14, 17, 22], 1, C("#ffffff"))
    p.put(14, 15, C("#ffffff"))
    # little sparkle on the dot
    p.put(15, 9, C("#ffffff"))
    sparkle(p, 24, 7, C("#ffffff"), 2)
    sparkle(p, 6, 22, CYAN_L, 1)
    return p.image(NAVY_OUT)


def i_spec():
    p = Painter()
    # ribbon straps with fold shading
    p.poly([(8, 1), (15, 1), (17, 11), (11, 13)], C("#6a1420"))
    p.poly([(9, 2), (14, 2), (16, 10), (12, 12)], RED)
    p.line([(11, 3), (13, 10)], RED_L, 1)
    p.line([(13, 3), (15, 9)], RED_HI, 1)
    p.poly([(24, 1), (17, 1), (15, 11), (21, 13)], C("#122a60"))
    p.poly([(23, 2), (18, 2), (16, 10), (20, 12)], BLUE)
    p.line([(21, 3), (19, 10)], BLUE_L, 1)
    p.line([(19, 3), (17, 9)], BLUE_L, 1)
    # knot
    p.poly([(12, 11), (20, 11), (22, 15), (10, 15)], GOLD_D)
    p.poly([(13, 12), (19, 12), (20, 15), (12, 15)], GOLD)
    # gold disc
    disc3d(p, 16, 21, 12.5, GOLD_D, GOLD, GOLD_L, C("#5a3a10"), GOLD_D, GOLD)
    star3d(p, 16, 21, 7.5, 3.2, GOLD_D, GOLD_L, GOLD_HI, C("#ffffff"))
    p.put(12, 18, C("#ffffff"))
    sparkle(p, 26, 15, C("#ffffff"), 1)
    sparkle(p, 5, 20, GOLD_L, 1)
    return p.image(GOLD_OUT)


def i_research():
    p = Painter()
    # brass magnifier frame
    disc3d(p, 14, 14, 13, GOLD_D, GOLD, GOLD_L, CYAN_D, CYAN, CYAN_L)
    p.ellipse([7, 7, 21, 21], C("#12324a"))
    p.ellipse([8, 8, 20, 20], C("#0e2638"))
    # tree nodes inside lens
    p.line([(14, 17), (14, 13), (9, 11)], CYAN, 1)
    p.line([(14, 13), (19, 11)], CYAN, 1)
    p.line([(14, 13), (14, 10)], CYAN, 1)
    for cx, cy, col in ((14, 17, GOLD_L), (14, 10, CYAN_L), (9, 11, GREEN_L), (19, 11, PURPLE_L)):
        p.ellipse([cx - 2, cy - 2, cx + 2, cy + 2], col)
        p.put(cx - 1, cy - 1, C("#ffffff"))
    # glass glare
    p.arc([7, 7, 21, 21], 195, 265, CYAN_HI, 2)
    p.put(9, 10, C("#ffffff"))
    # wooden handle with gold ferrule
    p.line([(21, 21), (29, 29)], WOOD_D, 5)
    p.line([(21, 21), (28, 28)], WOOD, 3)
    p.line([(22, 21), (27, 26)], WOOD_L, 1)
    p.line([(23, 22), (25, 24)], GOLD_D, 3)
    p.put(24, 23, GOLD_L)
    sparkle(p, 27, 7, C("#ffffff"), 2)
    return p.image(GOLD_OUT)


def i_stats():
    p = Painter()
    # metal-framed panel
    p.rrect([2, 3, 29, 29], 4, STEEL_D)
    p.rrect([3, 4, 28, 28], 3, C("#5a6078"))
    p.rrect([5, 6, 26, 26], 2, C("#1a2438"))
    p.rrect([6, 7, 25, 25], 1, C("#101a2c"))
    p.line([(6, 8), (24, 8)], C("#2c3a56"), 1)
    # grid lines
    for y in (13, 18, 23):
        for x in range(7, 25, 2):
            p.put(x, y, C("#1c2a42"))
    # glossy bars
    bars = [(8, 9, RED_D, RED, RED_L), (13, 14, GOLD_D, GOLD, GOLD_L),
            (18, 11, GREEN_D, GREEN, GREEN_L), (23, 16, CYAN_D, CYAN, CYAN_L)]
    for x, h, dark, mid, light in bars:
        p.rect([x, 24 - h, x + 3, 24], dark)
        p.rect([x + 1, 24 - h, x + 3, 24], mid)
        p.line([(x + 1, 25 - h), (x + 1, 23)], light, 1)
        p.put(x + 2, 25 - h, C("#ffffff"))
        p.put(x + 4, 23, dark)
    # frame rivets
    for x, y in ((4, 5), (26, 5), (4, 26), (26, 26)):
        p.put(x, y, STEEL_HI if (x < 16) else STEEL_D)
    sparkle(p, 25, 4, C("#ffffff"), 1)
    return p.image(STEEL_OUT)


def i_achievements():
    p = Painter()
    # handles (layered)
    for flip in (False, True):
        pts_outer = [(4, 6), (1, 10), (3, 16), (8, 19)]
        pts_inner = [(5, 8), (3, 11), (4, 15), (8, 17)]
        if flip:
            pts_outer = [(28, 6), (31, 10), (29, 16), (24, 19)]
            pts_inner = [(27, 8), (29, 11), (28, 15), (24, 17)]
        p.line(pts_outer, GOLD_D, 3)
        p.line(pts_inner, GOLD_L, 2)
    # cup
    p.poly([(8, 4), (24, 4), (23, 16), (16, 22), (9, 16)], GOLD_D)
    p.poly([(10, 5), (22, 5), (21, 15), (16, 20), (11, 15)], GOLD)
    p.poly([(11, 6), (15, 6), (14, 15), (12, 13)], GOLD_L)
    p.poly([(13, 6), (15, 6), (14, 13)], GOLD_HI)
    p.poly([(19, 6), (22, 6), (21, 14), (19, 15)], GOLD_D)
    # rim
    p.rrect([7, 3, 25, 6], 2, GOLD_D)
    p.line([(8, 4), (24, 4)], GOLD_HI, 1)
    # stem + base
    p.rect([14, 21, 18, 25], GOLD_D)
    p.line([(15, 21), (15, 24)], GOLD_L, 1)
    p.rrect([9, 24, 23, 28], 2, WOOD_D)
    p.rrect([10, 24, 22, 27], 1, WOOD)
    p.line([(11, 25), (21, 25)], GOLD_D, 2)
    p.put(12, 25, GOLD_L); p.put(20, 25, GOLD_L)
    # embossed star
    star3d(p, 16, 11, 5, 2.2, GOLD_D, GOLD_L, GOLD_HI, C("#ffffff"))
    sparkle(p, 26, 4, C("#ffffff"), 2)
    sparkle(p, 5, 20, GOLD_L, 1)
    return p.image(GOLD_OUT)


def i_recipes():
    p = Painter()
    book(p, BLUE, BLUE_L, BLUE_D, C("#e8e0cc"), C("#c8b890"),
         ribbon=GREEN, corners=GOLD, spine_l=C("#8cc8ff"))
    # cover page lines / emblem
    p.rrect([11, 11, 21, 23], 1, C("#d8e8ff"))
    p.rrect([12, 12, 20, 22], 1, C("#f4fbff"))
    for y in (14, 17, 20):
        p.line([(13, y), (19, y)], BLUE_L if y != 20 else CYAN, 1)
    p.line([(13, 17), (17, 17)], BLUE_L, 1)
    star3d(p, 21, 8, 4, 1.8, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    sparkle(p, 6, 21, C("#ffffff"), 1)
    return p.image(C("#0a1830"))


def i_queue():
    p = Painter()
    # wooden caps with metal bands
    for y, top in ((2, True), (26, False)):
        p.rrect([6, y, 26, y + 4], 2, WOOD_D)
        p.rrect([7, y + (0 if top else 1), 25, y + 3], 1, WOOD)
        p.line([(8, y + 1), (24, y + 1)], WOOD_HI, 1)
        for x in (9, 23):
            p.put(x, y + 2, GOLD_D); p.put(x + 1, y + 2, GOLD_L)
    # glass bulbs
    p.poly([(9, 6), (23, 6), (19, 16), (23, 26), (9, 26), (13, 16)], C("#8ad4f0"))
    p.poly([(10, 7), (22, 7), (18, 16), (22, 25), (10, 25), (14, 16)], CYAN)
    p.poly([(11, 8), (14, 8), (13, 15), (11, 12)], CYAN_L)
    # glass outlines sides
    p.line([(9, 6), (13, 16), (9, 26)], CYAN_HI, 1)
    p.line([(23, 6), (19, 16), (23, 26)], CYAN_D, 1)
    # sand: top bulb + falling stream + bottom mound
    p.poly([(12, 9), (20, 9), (16, 14)], GOLD)
    p.poly([(13, 9), (17, 9), (16, 12)], GOLD_L)
    p.line([(16, 14), (16, 20)], GOLD_HI, 1)
    p.poly([(10, 25), (22, 25), (16, 19)], GOLD_D)
    p.poly([(12, 24), (20, 24), (16, 20)], GOLD)
    p.line([(13, 22), (19, 22)], GOLD_L, 1)
    p.put(14, 21, GOLD_HI)
    sparkle(p, 26, 8, C("#ffffff"), 2)
    sparkle(p, 5, 22, GOLD_L, 1)
    return p.image(WOOD_OUT)


def i_table():
    p = Painter()
    # wooden frame
    p.rrect([2, 2, 29, 29], 3, WOOD_D)
    p.rrect([3, 3, 28, 28], 2, WOOD)
    p.line([(4, 4), (27, 4)], WOOD_L, 1)
    p.line([(4, 4), (4, 27)], WOOD_L, 1)
    p.line([(5, 27), (27, 27)], C("#5a3414"), 1)
    p.line([(27, 6), (27, 27)], C("#5a3414"), 1)
    # corner iron brackets
    for x, y in ((3, 3), (28, 3), (3, 28), (28, 28)):
        p.put(x, y, STEEL_D)
    # 3x3 grid cells
    for gy in range(3):
        for gx in range(3):
            x = 5 + gx * 8; y = 5 + gy * 8
            p.rrect([x, y, x + 5, y + 5], 1, C("#6a4220"))
            p.rrect([x + 1, y + 1, x + 4, y + 4], 1, C("#2c1a0c"))
            p.put(x + 1, y + 1, C("#7a4e28"))
            p.put(x + 4, y + 4, C("#1c1008"))
    # hint of tools: tiny saw + hammer silhouette in corner cells
    p.line([(8, 9), (11, 6)], GOLD_L, 1)
    p.put(9, 8, GOLD_D)
    sparkle(p, 26, 6, C("#ffffff"), 1)
    return p.image(WOOD_OUT)


def i_coop():
    p = Painter()
    # left bust (cyan/blue)
    p.ellipse([2, 6, 13, 17], NAVY_D)
    p.ellipse([4, 8, 11, 15], CYAN_L)
    p.ellipse([5, 9, 9, 12], CYAN_HI)
    p.put(7, 11, C("#123a52")); p.put(10, 11, C("#123a52"))
    p.rrect([1, 17, 15, 29], 4, NAVY_D)
    p.rrect([3, 19, 13, 28], 3, NAVY)
    p.line([(5, 21), (8, 21)], NAVY_L, 1)
    p.line([(5, 21), (5, 26)], NAVY_L, 1)
    # right bust (purple)
    p.ellipse([19, 6, 30, 17], PURPLE_D)
    p.ellipse([21, 8, 28, 15], PURPLE_L)
    p.ellipse([22, 9, 26, 12], PURPLE_HI)
    p.put(24, 11, C("#2a1650")); p.put(27, 11, C("#2a1650"))
    p.rrect([17, 17, 31, 29], 4, PURPLE_D)
    p.rrect([19, 19, 29, 28], 3, PURPLE)
    p.line([(21, 21), (24, 21)], PURPLE_L, 1)
    p.line([(21, 21), (21, 26)], PURPLE_L, 1)
    # green plus badge center
    disc3d(p, 16, 22, 7.5, GREEN_D, GREEN, GREEN_L, GREEN_D, GREEN, GREEN_L)
    p.line([(16, 18), (16, 26)], GREEN_OUT, 3)
    p.line([(12, 22), (20, 22)], GREEN_OUT, 3)
    p.line([(16, 19), (16, 25)], C("#ffffff"), 1)
    p.line([(13, 22), (19, 22)], C("#ffffff"), 1)
    sparkle(p, 26, 5, C("#ffffff"), 1)
    return p.image(NAVY_OUT)


# ─── icons: craft buttons (full colored plates) ─────────────────────────────
def i_craft():
    p = Painter()
    button_bg(p, C("#5cc868"), C("#8ae898"), C("#2a7a42"), C("#c8ffd0"))
    # hammer handle
    p.line([(8, 24), (18, 14)], GOLD_D, 5)
    p.line([(8, 24), (18, 14)], GOLD_L, 3)
    p.line([(9, 23), (17, 15)], GOLD_HI, 1)
    # hammer head
    p.poly([(15, 7), (25, 15), (22, 20), (12, 12)], STEEL_D)
    p.poly([(16, 8), (24, 15), (22, 18), (14, 11)], STEEL_L)
    p.poly([(17, 8), (21, 11), (19, 13), (16, 10)], STEEL_HI)
    p.line([(18, 9), (23, 13)], C("#ffffff"), 1)
    sparkle(p, 8, 8, GOLD_HI, 2)
    return p.image(GREEN_OUT)


def i_craft_close():
    p = Painter()
    button_bg(p, C("#42c8a4"), C("#7ee8cc"), C("#1a7a62"), C("#c8fff2"))
    p.line([(7, 23), (17, 13)], GOLD_D, 5)
    p.line([(7, 23), (17, 13)], GOLD_L, 3)
    p.poly([(14, 6), (24, 14), (21, 19), (11, 11)], STEEL_D)
    p.poly([(15, 7), (23, 14), (21, 17), (13, 10)], STEEL_L)
    p.line([(17, 8), (22, 12)], C("#ffffff"), 1)
    check_badge(p, 22, 22, 7.2, GREEN_OUT, C("#145a2e"), C("#2fa858"), GREEN_HI)
    sparkle(p, 7, 7, GOLD_HI, 1)
    return p.image(GREEN_OUT)


def i_craft_max():
    p = Painter()
    button_bg(p, C("#f2c44a"), C("#ffe07a"), C("#a4781c"), C("#fff6c8"))
    for i, y in enumerate((24, 18, 12)):
        col = GOLD_HI if i == 2 else C("#fff2b0")
        p.line([(7, y), (16, y - 8), (25, y)], C("#6a4410"), 5)
        p.line([(7, y), (16, y - 8), (25, y)], col, 3)
        p.line([(10, y - 2), (16, y - 8)], C("#ffffff"), 1)
    star3d(p, 25, 8, 5, 2.2, GOLD_D, GOLD, GOLD_L, C("#ffffff"))
    sparkle(p, 7, 7, C("#ffffff"), 1)
    return p.image(GOLD_OUT)


def i_craft_disabled():
    p = Painter()
    button_bg(p, C("#e05858"), C("#ff8a82"), C("#8a2028"), C("#ffd0c8"))
    p.line([(9, 9), (23, 23)], C("#5a1418"), 6)
    p.line([(23, 9), (9, 23)], C("#5a1418"), 6)
    p.line([(10, 10), (22, 22)], C("#ffffff"), 2)
    p.line([(22, 10), (10, 22)], C("#ffffff"), 2)
    p.put(9, 9, C("#ffb0a8")); p.put(23, 23, C("#ffb0a8"))
    return p.image(RED_OUT)


def i_batch_preview():
    p = Painter()
    # chest body
    p.rrect([3, 12, 22, 29], 2, WOOD_D)
    p.rrect([4, 13, 21, 28], 2, WOOD)
    p.rrect([5, 20, 20, 27], 1, C("#7a4e22"))
    p.line([(4, 19), (21, 19)], GOLD_D, 2)
    p.line([(4, 18), (21, 18)], GOLD_L, 1)
    p.rrect([10, 16, 14, 21], 1, GOLD_D)
    p.rrect([11, 17, 13, 20], 1, GOLD_L)
    p.put(12, 18, C("#6a4410"))
    # lid top edge highlight
    p.line([(5, 13), (20, 13)], WOOD_HI, 1)
    # floating preview card + stack
    p.rrect([14, 3, 29, 17], 2, NAVY_D)
    p.rrect([15, 4, 28, 16], 1, BLUE)
    p.rrect([17, 6, 26, 9], 1, BLUE_L)
    for y in (11, 14):
        p.line([(18, y), (25, y)], BLUE_L, 1)
    star3d(p, 24, 23, 5.5, 2.4, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    sparkle(p, 6, 7, C("#ffffff"), 1)
    return p.image(WOOD_OUT)


# ─── icons: queue / table / research controls ───────────────────────────────
def i_queue_add():
    p = Painter()
    # stacked queue rows (hoppers)
    for i, (y, dark, mid, light) in enumerate((
        (9, C("#1a4a6a"), CYAN, CYAN_L),
        (16, C("#1a4a6a"), CYAN, CYAN_L),
        (23, C("#1a4a6a"), CYAN, CYAN_L),
    )):
        p.rrect([3, y - 2, 21, y + 3], 2, dark)
        p.rrect([4, y - 2, 20, y + 2], 1, mid)
        p.line([(5, y - 1), (19, y - 1)], light, 1)
        p.put(6, y - 1, C("#ffffff"))
    # green plus medallion
    disc3d(p, 23, 21, 8, GREEN_OUT, GREEN_D, GREEN, GREEN_D, GREEN, GREEN_L)
    p.line([(23, 17), (23, 25)], GREEN_OUT, 3)
    p.line([(19, 21), (27, 21)], GREEN_OUT, 3)
    p.line([(23, 18), (23, 24)], C("#ffffff"), 1)
    p.line([(20, 21), (26, 21)], C("#ffffff"), 1)
    sparkle(p, 13, 6, CYAN_L, 1)
    return p.image(NAVY_OUT)


def i_queue_pause():
    p = Painter()
    dye_plate(p, C("#6a7080"), C("#9aa2b4"), C("#3a3e4c"), C("#c8d0e0"))
    for x in (10, 18):
        p.rrect([x, 8, x + 5, 24], 2, C("#3a3e4c"))
        p.rrect([x + 1, 9, x + 4, 23], 1, GOLD_L)
        p.rrect([x + 1, 9, x + 2, 22], 1, C("#fff8d0"))
        p.put(x + 3, 23, GOLD_D)
    return p.image(GOLD_OUT)


def i_queue_resume():
    p = Painter()
    dye_plate(p, C("#4cc86c"), C("#8ae69a"), C("#226a3a"), C("#c8ffd0"))
    p.poly([(9, 6), (25, 16), (9, 26)], GREEN_OUT)
    p.poly([(11, 9), (22, 16), (11, 23)], GREEN_L)
    p.poly([(12, 12), (19, 16), (12, 20)], C("#ffffff"))
    p.put(12, 14, C("#ffffff")); p.put(13, 15, C("#ffffff"))
    sparkle(p, 26, 7, C("#ffffff"), 1)
    return p.image(GREEN_OUT)


def i_queue_repeat(on: bool):
    p = Painter()
    if on:
        dye_plate(p, C("#4cc86c"), C("#8ae69a"), C("#226a3a"), C("#c8ffd0"))
        sym_d, sym, sym_hi, slash = C("#145a2e"), C("#eafff0"), C("#ffffff"), None
    else:
        dye_plate(p, C("#6a7080"), C("#9aa2b4"), C("#3a3e4c"), C("#c8d0e0"))
        sym_d, sym, sym_hi, slash = C("#2a2e3a"), C("#c8d0e0"), C("#ffffff"), C("#c83a44")
    # two curved arrows circle
    p.arc([7, 7, 25, 25], 200, 345, sym_d, 5)
    p.arc([7, 7, 25, 25], 20, 165, sym_d, 5)
    p.arc([7, 7, 25, 25], 200, 345, sym, 2)
    p.arc([7, 7, 25, 25], 20, 165, sym, 2)
    p.arc([8, 8, 24, 24], 205, 280, sym_hi, 1)
    # arrow heads
    p.poly([(19, 3), (27, 9), (18, 11)], sym_d)
    p.poly([(20, 5), (25, 8), (19, 10)], sym)
    p.poly([(13, 29), (5, 23), (14, 21)], sym_d)
    p.poly([(12, 27), (7, 24), (13, 22)], sym)
    if slash is not None:
        p.line([(8, 8), (24, 24)], slash, 3)
    else:
        sparkle(p, 25, 6, C("#ffffff"), 1)
    return p.image(GREEN_OUT if on else STEEL_OUT)


def i_table_picker():
    p = Painter()
    book(p, C("#b4782a"), GOLD_L, WOOD_D, C("#f2e4c4"), C("#c8b088"),
         ribbon=PURPLE, corners=GOLD, spine_l=GOLD_L)
    # list lines + green ticks
    for y in (11, 15, 19, 23):
        p.line([(13, y), (21, y)], PARCH_D, 1)
        p.put(11, y, GREEN)
    p.rrect([9, 10, 13, 24], 1, C("#fff2cc"))
    p.line([(10, 11), (10, 23)], PARCH_D, 1)
    star3d(p, 21, 8, 4, 1.8, GOLD_D, GOLD_L, GOLD_HI, C("#ffffff"))
    sparkle(p, 5, 8, C("#ffffff"), 1)
    return p.image(WOOD_OUT)


def i_table_autofill():
    p = Painter()
    # 2x2 mini grid right-bottom
    for gy in range(2):
        for gx in range(2):
            x = 15 + gx * 8; y = 15 + gy * 8
            p.rrect([x, y, x + 6, y + 6], 1, WOOD_D)
            p.rrect([x + 1, y + 1, x + 5, y + 5], 1, WOOD)
            p.put(x + 1, y + 1, WOOD_HI)
    # magic wand
    p.line([(4, 27), (17, 12)], GOLD_D, 5)
    p.line([(4, 27), (17, 12)], GOLD_L, 3)
    p.line([(5, 26), (16, 13)], GOLD_HI, 1)
    p.ellipse([13, 7, 20, 14], GOLD_D)
    p.ellipse([14, 8, 19, 13], CYAN_L)
    p.ellipse([15, 9, 17, 11], C("#ffffff"))
    sparkle(p, 8, 8, CYAN_L, 2)
    sparkle(p, 25, 8, GOLD_HI, 2)
    sparkle(p, 25, 27, CYAN_L, 1)
    return p.image(GOLD_OUT)


def i_table_clear():
    p = Painter()
    # broom handle
    p.line([(24, 4), (13, 19)], WOOD_D, 5)
    p.line([(24, 4), (13, 19)], WOOD, 3)
    p.line([(23, 5), (14, 17)], WOOD_HI, 1)
    p.rrect([11, 16, 17, 20], 1, GOLD_D)
    p.line([(12, 17), (16, 17)], GOLD_L, 1)
    # broom head with layered bristles
    p.poly([(5, 20), (19, 18), (22, 29), (3, 29)], WOOD_D)
    p.poly([(7, 21), (17, 20), (19, 27), (5, 27)], GOLD)
    p.poly([(8, 21), (15, 20), (16, 23), (7, 23)], GOLD_L)
    for x in (8, 11, 14, 17):
        p.line([(x, 23), (x - 1, 28)], GOLD_D, 1)
    # sparkle
    sparkle(p, 6, 7, CYAN_L, 2)
    sparkle(p, 26, 22, CYAN_L, 1)
    return p.image(WOOD_OUT)


# ─── icons: specializations ─────────────────────────────────────────────────
def _spec_badge(p: Painter, key: str):
    if key == "rodsmith":
        disc3d(p, 23, 23, 8.5, GOLD_D, GOLD, GOLD_L, GOLD_D, GOLD, GOLD_L)
        star3d(p, 23, 23, 5.4, 2.3, GOLD_D, GOLD_L, GOLD_HI, C("#ffffff"))
    elif key == "baitmaster":
        disc3d(p, 23, 23, 8.5, GREEN_D, GREEN, GREEN_L, GREEN_D, GREEN, GREEN_L)
        p.line([(23, 19), (23, 27)], GREEN_OUT, 3)
        p.line([(19, 23), (27, 23)], GREEN_OUT, 3)
        p.line([(23, 20), (23, 26)], C("#ffffff"), 1)
        p.line([(20, 23), (26, 23)], C("#ffffff"), 1)
    else:
        disc3d(p, 23, 23, 8.5, CYAN_D, CYAN, CYAN_L, CYAN_D, CYAN, CYAN_L)
        # gear
        for i in range(8):
            a = i * math.pi / 4
            x = 23 + math.cos(a) * 3.8; y = 23 + math.sin(a) * 3.8
            p.rect([round(x) - 1, round(y) - 1, round(x) + 1, round(y) + 1], C("#0e4a68"))
        p.ellipse([19, 19, 27, 27], C("#0e4a68"))
        p.ellipse([20, 20, 26, 26], C("#e8fbff"))
        p.ellipse([22, 22, 24, 24], C("#0e4a68"))


def i_spec_rodsmith():
    p = Painter()
    # rod base
    p.line([(4, 27), (22, 7)], WOOD_D, 5)
    p.line([(4, 27), (22, 7)], WOOD, 3)
    p.line([(5, 26), (21, 8)], WOOD_L, 1)
    p.ellipse([2, 25, 8, 31], C("#3a2410"))
    p.ellipse([3, 26, 7, 30], STEEL_D)
    p.line([(22, 7), (27, 12), (26, 17)], CYAN_D, 2)
    p.line([(22, 7), (27, 12), (26, 17)], CYAN_L, 1)
    p.put(25, 9, C("#ffffff"))
    _spec_badge(p, "rodsmith")
    return p.image(GOLD_OUT)


def i_spec_baitmaster():
    p = Painter()
    p.arc([9, 2, 23, 27], 270, 115, STEEL_D, 4)
    p.arc([9, 2, 23, 27], 270, 115, STEEL, 2)
    p.arc([10, 3, 22, 26], 280, 95, STEEL_HI, 1)
    p.ellipse([9, 2, 14, 7], STEEL_D)
    p.ellipse([10, 3, 13, 6], C("#e8f4ff"))
    for cx, cy, r, col in ((17, 11, 3.0, RED), (20, 16, 3.2, RED), (19, 21, 3.0, RED), (14, 23, 2.6, RED)):
        p.ellipse([cx - r - 1, cy - r - 1, cx + r + 1, cy + r + 1], RED_D)
        p.ellipse([cx - r, cy - r, cx + r, cy + r], col)
        p.put(cx - 1, cy - 1, RED_L); p.put(cx - 1, cy - 2, C("#ffffff"))
    _spec_badge(p, "baitmaster")
    return p.image(C("#0e2030"))


def i_spec_artisan():
    p = Painter()
    # steel wrench
    p.line([(6, 26), (18, 13)], STEEL_D, 6)
    p.line([(6, 26), (18, 13)], STEEL, 3)
    p.line([(7, 25), (17, 14)], STEEL_HI, 1)
    # wrench jaw
    p.ellipse([14, 3, 28, 17], STEEL_D)
    p.ellipse([16, 5, 26, 15], STEEL)
    p.ellipse([17, 6, 25, 14], C("#6a768c"))
    p.poly([(20, 3), (27, 3), (27, 10), (23, 7), (20, 9)], C("#1a1e28"))
    p.put(18, 7, C("#ffffff"))
    # sparkle
    sparkle(p, 8, 8, CYAN_L, 2)
    _spec_badge(p, "artisan")
    return p.image(STEEL_OUT)


# ─── icons: research / achievements / orders / batch ────────────────────────
def i_research_track(on: bool):
    p = Painter()
    if on:
        dye_plate(p, C("#5cc868"), C("#8ae69a"), C("#226a3a"), C("#c8ffd0"))
        star3d(p, 16, 15, 9.5, 4.2, GOLD_D, GOLD, GOLD_L, GOLD_HI)
        check_badge(p, 24, 24, 6.2, GREEN_OUT, C("#145a2e"), C("#2fa858"), GREEN_HI)
    else:
        dye_plate(p, C("#6a7080"), C("#9aa2b4"), C("#3a3e4c"), C("#c8d0e0"))
        star3d(p, 16, 16, 9.5, 4.2, C("#3a3e4c"), C("#6a7080"), C("#9aa2b4"), C("#c8d0e0"))
        p.line([(7, 7), (25, 25)], C("#3a1418"), 4)
        p.line([(7, 7), (25, 25)], C("#e05858"), 2)
    return p.image(STEEL_OUT if not on else GREEN_OUT)


def i_research_discovery():
    p = Painter()
    book(p, C("#2a5e9c"), BLUE_L, NAVY_D, C("#e8f2ff"), C("#b8cce8"),
         ribbon=PURPLE, corners=GOLD, spine_l=BLUE_L)
    # map / chart page
    p.rrect([11, 10, 23, 24], 1, C("#f4fbff"))
    p.rrect([12, 11, 22, 23], 1, C("#d8ecff"))
    p.line([(14, 21), (17, 15), (20, 18), (22, 12)], BLUE, 1)
    p.line([(14, 21), (17, 15), (20, 18), (22, 12)], CYAN, 1)
    for x, y in ((14, 21), (17, 15), (20, 18), (22, 12)):
        p.put(x, y, GOLD_L)
    star3d(p, 22, 8, 4, 1.8, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    sparkle(p, 6, 8, C("#ffffff"), 1)
    return p.image(C("#0a1c34"))


ACH_PALETTES = {
    "bronze": (C("#6a3820"), C("#c07840"), C("#f0b078"), C("#ffe0c0"), C("#4a2412"), C("#8a4a24"), C("#c07a3a"), C("#ffe8c8")),
    "silver": (C("#4a5264"), C("#9aa8bc"), C("#d8e4f2"), C("#ffffff"), C("#3a4254"), C("#7a889e"), C("#b8c8dc"), C("#ffffff")),
    "gold": (C("#7a520e"), C("#d89c24"), C("#ffd45a"), C("#fff6c0"), C("#5a3a0c"), C("#b47a1e"), C("#f0c040"), C("#fffbe0")),
    "diamond": (C("#145a72"), C("#38b4dc"), C("#8ae6ff"), C("#e8fbff"), C("#0e3e54"), C("#2490b8"), C("#58d8ff"), C("#ffffff")),
    "locked": (C("#3a3e4c"), C("#6a7080"), C("#9aa2b4"), C("#d0d8e8"), C("#2a2e3a"), C("#545a6a"), C("#7a8294"), C("#c8d0e0")),
}


def i_achievement(tier: str):
    r_d, r_m, r_l, r_hi, d_d, d_m, d_l, acc = ACH_PALETTES[tier]
    p = Painter()
    # folded ribbon tails
    p.poly([(8, 1), (15, 1), (17, 11), (11, 13)], r_d)
    p.poly([(9, 2), (14, 2), (16, 10), (12, 12)], r_m)
    p.line([(11, 3), (13, 10)], r_l, 1)
    p.line([(13, 3), (15, 9)], r_hi, 1)
    p.poly([(24, 1), (17, 1), (15, 11), (21, 13)], r_d)
    p.poly([(23, 2), (18, 2), (16, 10), (20, 12)], r_l)
    p.line([(21, 3), (19, 10)], r_hi, 1)
    p.line([(19, 3), (17, 9)], r_m, 1)
    # knot
    p.poly([(12, 11), (20, 11), (22, 15), (10, 15)], r_d)
    p.poly([(13, 12), (19, 12), (20, 15), (12, 15)], r_m)
    p.line([(14, 12), (15, 14)], r_hi, 1)
    # medal disc
    disc3d(p, 16, 21, 12.5, d_d, d_m, d_l, d_d, d_m, d_l)
    if tier == "locked":
        # padlock
        p.arc([11, 13, 21, 23], 180, 360, d_d, 3)
        p.arc([12, 14, 20, 22], 180, 360, C("#c8d0e0"), 1)
        p.rrect([10, 18, 22, 27], 2, d_d)
        p.rrect([11, 19, 21, 26], 1, C("#8a94a8"))
        p.rrect([12, 20, 20, 22], 1, C("#c8d0e0"))
        p.put(16, 23, d_d); p.put(16, 24, d_d); p.put(15, 24, d_d); p.put(17, 24, d_d)
    else:
        star3d(p, 16, 21, 7.2, 3.2, d_d, d_l, acc, C("#ffffff"))
        p.put(15, 19, C("#ffffff"))
    sparkle(p, 26, 14, acc, 2)
    sparkle(p, 5, 18, acc, 1)
    return p.image(C("#140c06"))


def i_recipe_locked():
    p = Painter()
    book(p, C("#4a5264"), C("#7a869c"), C("#2a303c"), C("#d8d0bc"), C("#b0a890"),
         ribbon=STEEL, corners=STEEL_L, spine_l=STEEL_L)
    # padlock medallion
    disc3d(p, 16, 16, 8.5, STEEL_D, STEEL, STEEL_L, C("#2a303c"), C("#4a5468"), C("#66708a"))
    p.arc([12, 9, 20, 17], 180, 360, C("#2a303c"), 3)
    p.arc([13, 10, 19, 16], 180, 360, GOLD_L, 1)
    p.rrect([10, 14, 22, 24], 2, C("#2a303c"))
    p.rrect([12, 16, 20, 22], 1, GOLD)
    p.rrect([13, 17, 19, 18], 1, GOLD_HI)
    p.put(16, 19, C("#3a2410")); p.put(16, 20, C("#3a2410"))
    sparkle(p, 25, 7, C("#ffffff"), 1)
    return p.image(STEEL_OUT)


def i_recipe_learned():
    p = Painter()
    book(p, GREEN_D, GREEN_L, C("#124a28"), C("#e8f4e0"), C("#b8cca8"),
         ribbon=GOLD, corners=GOLD, spine_l=GREEN_L)
    check_badge(p, 16, 17, 9.5, GREEN_OUT, C("#145a2e"), GREEN, GREEN_HI)
    sparkle(p, 25, 7, GOLD_HI, 2)
    sparkle(p, 6, 22, C("#ffffff"), 1)
    return p.image(GREEN_OUT)


def i_ingredients():
    p = Painter()
    # wooden spoon + leaf sticking out of a woven basket
    p.line([(11, 13), (6, 3)], WOOD_D, 4)
    p.line([(11, 13), (6, 3)], WOOD_L, 2)
    p.ellipse([3, 1, 9, 7], WOOD_D)
    p.ellipse([4, 2, 8, 6], WOOD)
    p.put(5, 3, WOOD_HI)
    p.ellipse([19, 4, 28, 14], C("#164a28"))
    p.ellipse([20, 5, 27, 13], GREEN)
    p.ellipse([21, 6, 25, 10], GREEN_L)
    p.line([(22, 7), (25, 11)], C("#1a5a30"), 1)
    p.line([(24, 6), (23, 10)], C("#1a5a30"), 1)
    # basket body with weave
    p.rrect([4, 12, 28, 29], 5, WOOD_D)
    p.rrect([6, 14, 26, 28], 4, WOOD)
    p.rrect([7, 15, 17, 27], 3, WOOD_L)
    p.rrect([6, 13, 26, 17], 2, GOLD_D)
    p.line([(7, 15), (25, 15)], GOLD_L, 1)
    p.line([(8, 16), (24, 16)], GOLD_HI, 1)
    # weave pattern
    for y in (20, 24, 27):
        for x in range(8 + (y % 2), 26, 4):
            p.rect([x, y, x + 1, y + 1], WOOD_D)
            p.put(x, y, GOLD_L)
    p.rrect([13, 18, 19, 23], 1, GOLD_D)
    p.rrect([14, 19, 18, 22], 1, GOLD_L)
    p.put(16, 20, C("#6a4410"))
    sparkle(p, 26, 9, C("#ffffff"), 1)
    return p.image(WOOD_OUT)


def i_leaderboard():
    p = Painter()
    # podium blocks
    blocks = [
        (2, 19, 11, 29, C("#6a7080"), C("#9aa2b4"), C("#c8d0e0")),
        (11, 12, 21, 29, C("#d89c24"), C("#ffd45a"), C("#fff6c0")),
        (21, 21, 30, 29, C("#9a6430"), C("#d09a54"), C("#f4d090")),
    ]
    for x0, y0, x1, y1, dark, mid, light in blocks:
        p.rrect([x0, y0, x1, y1], 2, dark)
        p.rrect([x0 + 1, y0 + 1, x1 - 1, y1 - 1], 1, mid)
        p.rrect([x0 + 2, y0 + 2, x1 - 2, y0 + 5], 1, light)
        p.line([(x1 - 1, y0 + 2), (x1 - 1, y1 - 1)], dark, 1)
    # crown / star on center
    star3d(p, 16, 7, 6.5, 2.8, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    # rank marks
    p.line([(6, 23), (8, 23)], C("#ffffff"), 2)
    p.line([(6, 26), (8, 26)], C("#d8e0f0"), 1)
    p.line([(24, 24), (27, 24)], C("#fff2c8"), 2)
    p.line([(24, 27), (27, 27)], C("#ffe0a0"), 1)
    sparkle(p, 27, 5, C("#ffffff"), 2)
    return p.image(C("#241c10"))


def i_queue_empty():
    p = Painter()
    for y, top in ((2, True), (26, False)):
        p.rrect([6, y, 26, y + 4], 2, STEEL_D)
        p.rrect([7, y + (0 if top else 1), 25, y + 3], 1, STEEL)
        p.line([(8, y + 1), (24, y + 1)], STEEL_L, 1)
    p.poly([(9, 6), (23, 6), (19, 16), (23, 26), (9, 26), (13, 16)], STEEL_D)
    p.poly([(10, 7), (22, 7), (18, 16), (22, 25), (10, 25), (14, 16)], C("#3a4050"))
    p.poly([(11, 8), (14, 8), (13, 15), (11, 12)], C("#6a7488"))
    p.line([(16, 10), (16, 14)], C("#8a94a8"), 1)
    p.line([(14, 12), (18, 12)], C("#8a94a8"), 1)
    p.line([(14, 22), (18, 22)], C("#8a94a8"), 1)
    # faded star = nothing
    star3d(p, 24, 22, 4.5, 2.0, STEEL_D, STEEL, STEEL_L, C("#ffffff"))
    sparkle(p, 6, 8, C("#d8e0f0"), 1)
    return p.image(STEEL_OUT)


def _scroll_base(p: Painter, parch_d, parch, parch_l):
    # wooden rollers
    for y in (4, 27):
        p.line([(5, y), (27, y)], WOOD_D, 4)
        p.line([(6, y - 1), (26, y - 1)], WOOD_L, 1)
        p.ellipse([2, y - 3, 7, y + 3], WOOD_D)
        p.ellipse([4, y - 2, 6, y + 2], GOLD)
        p.ellipse([25, y - 3, 30, y + 3], WOOD_D)
        p.ellipse([26, y - 2, 28, y + 2], GOLD)
        p.put(4, y - 1, C("#ffffff")); p.put(27, y - 1, C("#ffffff"))
    # parchment
    p.poly([(6, 7), (26, 7), (26, 25), (6, 25)], parch_d)
    p.poly([(7, 8), (25, 8), (25, 24), (7, 24)], parch)
    p.poly([(7, 8), (25, 8), (25, 12), (7, 12)], parch_l)
    for y in (14, 17, 20):
        p.line([(9, y), (15, y)], parch_d, 1)


def i_order_daily():
    p = Painter()
    _scroll_base(p, PARCH_D, PARCH, PARCH_L)
    # sun emblem
    p.ellipse([14, 10, 23, 19], GOLD_D)
    p.ellipse([15, 11, 22, 18], GOLD)
    p.ellipse([16, 12, 21, 17], GOLD_L)
    p.ellipse([17, 13, 20, 16], GOLD_HI)
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        pass
    for x, y in ((18, 8), (24, 14), (18, 21), (12, 14)):
        p.rect([x - 1, y - 1, x + 1, y + 1], GOLD_L)
    # lines below
    p.line([(10, 22), (22, 22)], PARCH_D, 1)
    sparkle(p, 27, 6, C("#ffffff"), 1)
    return p.image(PARCH_OUT)


def i_order_weekly():
    p = Painter()
    # tear-off calendar
    p.rrect([4, 6, 28, 29], 3, PARCH_D)
    p.rrect([5, 7, 27, 28], 2, C("#f4f0e0"))
    p.rrect([5, 7, 27, 13], 2, RED_D)
    p.rrect([6, 7, 26, 12], 1, RED)
    p.line([(7, 8), (25, 8)], RED_L, 1)
    # spiral rings
    for x in (9, 15, 21):
        p.rrect([x, 2, x + 3, 9], 1, STEEL_D)
        p.rect([x + 1, 3, x + 2, 8], STEEL_L)
        p.put(x + 1, 3, C("#ffffff"))
    # weekday dots grid
    for gy in range(2):
        for gx in range(4):
            x = 8 + gx * 5; y = 16 + gy * 5
            p.rrect([x, y, x + 3, y + 3], 1, BLUE if (gx + gy) < 5 else C("#c8c0a8"))
            p.put(x, y, C("#d8ecff"))
    # big check medallion
    check_badge(p, 22, 24, 7.2, GREEN_OUT, C("#145a2e"), GREEN, GREEN_HI)
    sparkle(p, 7, 10, C("#ffffff"), 1)
    return p.image(PARCH_OUT)


def i_order_ready():
    p = Painter()
    _scroll_base(p, PARCH_D, PARCH, PARCH_L)
    check_badge(p, 16, 16, 9.5, GREEN_OUT, C("#145a2e"), GREEN, GREEN_HI)
    star3d(p, 25, 8, 4.5, 2.0, GOLD_D, GOLD, GOLD_L, GOLD_HI)
    sparkle(p, 6, 21, GOLD_L, 1)
    return p.image(PARCH_OUT)


def i_order_claimed():
    p = Painter()
    # rosette ribbon tails
    p.poly([(10, 16), (16, 16), (13, 31), (9, 27)], GOLD_D)
    p.poly([(11, 18), (15, 18), (12, 27), (10, 25)], GOLD)
    p.poly([(16, 16), (22, 16), (23, 27), (19, 31)], GOLD_D)
    p.poly([(17, 18), (21, 18), (21, 25), (19, 27)], GOLD)
    # scalloped rosette
    for i in range(10):
        a = i * math.pi / 5
        x = 16 + math.cos(a) * 12; y = 12 + math.sin(a) * 12
        p.ellipse([x - 3, y - 3, x + 3, y + 3], GREEN_D)
    disc3d(p, 16, 12, 13, GREEN_OUT, GREEN_D, GREEN, GREEN_D, GREEN, GREEN_L)
    check_badge(p, 16, 12, 8.2, GREEN_OUT, C("#145a2e"), C("#2fa858"), GREEN_HI)
    sparkle(p, 26, 5, C("#ffffff"), 1)
    return p.image(GREEN_OUT)


def i_research_cond_met():
    p = Painter()
    disc3d(p, 16, 16, 14.5, GREEN_D, GREEN, GREEN_L, GREEN_D, GREEN, GREEN_L)
    check_badge(p, 16, 16, 9.5, GREEN_OUT, C("#145a2e"), C("#2fa858"), GREEN_HI)
    sparkle(p, 25, 6, C("#ffffff"), 2)
    return p.image(GREEN_OUT)


def i_research_cond_unmet():
    p = Painter()
    disc3d(p, 16, 16, 14.5, RED_D, RED, RED_L, RED_D, RED, RED_L)
    cross_badge(p, 16, 16, 9.5, RED_OUT, C("#8a1e2a"), C("#dc4048"))
    sparkle(p, 25, 6, C("#ffffff"), 1)
    return p.image(RED_OUT)


def i_research_no_node():
    p = Painter()
    # parchment note with blank lines and a gray star
    p.poly([(5, 4), (23, 4), (28, 9), (28, 28), (5, 28)], PARCH_D)
    p.poly([(6, 5), (22, 5), (26, 9), (26, 27), (6, 27)], PARCH)
    p.poly([(7, 6), (21, 6), (24, 9), (7, 9)], PARCH_L)
    p.poly([(22, 5), (26, 9), (22, 9)], C("#c8ac78"))
    p.line([(22, 6), (25, 9)], PARCH_D, 1)
    for y in (13, 16, 19):
        p.line([(9, y), (15, y)], PARCH_D, 1)
    star3d(p, 20, 21, 6.5, 2.8, STEEL_D, STEEL, STEEL_L, C("#ffffff"))
    sparkle(p, 8, 23, PARCH_HI, 1)
    return p.image(PARCH_OUT)


def i_table_empty():
    p = Painter()
    # ghost 3x3 grid on parchment-ish dark plate
    p.rrect([3, 3, 28, 28], 3, C("#2a3244"))
    p.rrect([4, 4, 27, 27], 2, C("#3a445a"))
    for gy in range(3):
        for gx in range(3):
            x = 6 + gx * 7; y = 6 + gy * 7
            p.rrect([x, y, x + 5, y + 5], 1, C("#1e2636"))
            p.rrect([x + 1, y + 1, x + 4, y + 4], 1, C("#4a5672"))
            p.put(x + 1, y + 1, C("#7a88a8"))
    # golden plus in center
    p.line([(16, 13), (16, 19)], GOLD_D, 2)
    p.line([(13, 16), (19, 16)], GOLD_D, 2)
    p.put(16, 13, GOLD_HI); p.put(16, 19, GOLD_HI)
    p.put(13, 16, GOLD_HI); p.put(19, 16, GOLD_HI)
    sparkle(p, 24, 8, C("#ffffff"), 1)
    return p.image(NAVY_OUT)


def i_batch_summary():
    p = Painter()
    book(p, PURPLE_D, PURPLE_L, C("#2a1650"), C("#f2e8ff"), C("#c8b4e8"),
         ribbon=GOLD, corners=GOLD, spine_l=PURPLE_L)
    # checklist page overlay
    p.rrect([11, 10, 23, 24], 1, C("#f8f0ff"))
    p.rrect([12, 11, 22, 23], 1, C("#e4d4ff"))
    for y in (14, 18, 22):
        p.line([(13, y), (16, y)], GREEN_D, 2)
        p.line([(17, y), (21, y)], C("#9a88c8"), 1)
    check_badge(p, 22, 8, 5.5, GREEN_OUT, C("#145a2e"), GREEN, GREEN_HI)
    sparkle(p, 6, 9, GOLD_HI, 1)
    return p.image(C("#140a28"))


def i_batch_status():
    p = Painter()
    # glass potion bottle
    p.rrect([13, 2, 19, 7], 1, WOOD_D)
    p.line([(14, 3), (18, 3)], WOOD_L, 1)
    p.line([(14, 6), (18, 6)], GOLD_D, 1)
    p.poly([(12, 7), (20, 7), (27, 17), (27, 27), (5, 27), (5, 17)], CYAN_D)
    p.poly([(13, 8), (19, 8), (26, 18), (26, 26), (6, 26), (6, 18)], CYAN)
    p.poly([(8, 18), (24, 18), (24, 25), (8, 25)], C("#3ad8c8"))
    p.poly([(9, 21), (23, 21), (23, 25), (9, 25)], C("#7cf0dc"))
    # glass glare
    p.line([(8, 15), (8, 24)], CYAN_HI, 2)
    p.line([(10, 12), (12, 9)], CYAN_HI, 1)
    p.put(9, 15, C("#ffffff")); p.put(9, 16, C("#ffffff"))
    # glowing star inside
    star3d(p, 16, 22, 5.5, 2.4, GOLD_D, GOLD, GOLD_L, C("#ffffff"))
    sparkle(p, 25, 9, CYAN_L, 2)
    sparkle(p, 5, 10, GOLD_HI, 1)
    return p.image(CYAN_OUT)


def i_batch_confirm():
    p = Painter()
    button_bg(p, C("#5cc868"), C("#8ae898"), C("#2a7a42"), C("#c8ffd0"))
    # chunky white check with dark outline
    p.line([(7, 16), (13, 23), (25, 8)], C("#145a2e"), 7)
    p.line([(8, 16), (13, 22), (24, 9)], C("#ffffff"), 3)
    p.line([(14, 21), (23, 10)], C("#c8ffd0"), 1)
    sparkle(p, 8, 8, GOLD_HI, 2)
    return p.image(GREEN_OUT)


# ─── icons: v1.4.0 seasons / commissions / events ───────────────────────────
def i_seasons():
    p = Painter()
    # calendar page with golden trophy / star medal
    p.rrect([4, 5, 28, 30], 3, C("#8a2a2a"))
    p.rrect([5, 6, 27, 29], 2, C("#c8483c"))
    p.rrect([5, 6, 27, 12], 2, C("#8a1e22"))
    p.line([(6, 7), (26, 7)], C("#ff8a7a"), 1)
    p.rrect([6, 12, 26, 28], 2, PARCH_D)
    p.rrect([7, 12, 25, 27], 1, PARCH)
    p.poly([(7, 12), (25, 12), (25, 16), (7, 16)], PARCH_L)
    # binding rings
    for x in (9, 15, 21):
        p.rrect([x, 2, x + 4, 9], 1, STEEL_D)
        p.rect([x + 1, 3, x + 3, 8], STEEL_L)
        p.put(x + 1, 3, C("#ffffff"))
    # day dots grid
    for gy in range(2):
        for gx in range(4):
            x = 8 + gx * 4; y = 19 + gy * 4
            p.rrect([x, y, x + 2, y + 2], 1, BLUE if (gx + gy) < 4 else C("#c8b890"))
    # gold star medal overlay
    disc3d(p, 21, 18, 8.5, GOLD_D, GOLD, GOLD_L, GOLD_D, GOLD, GOLD_L)
    star3d(p, 21, 18, 5.4, 2.3, GOLD_D, GOLD_L, GOLD_HI, C("#ffffff"))
    sparkle(p, 6, 22, GOLD_L, 1)
    sparkle(p, 26, 6, C("#ffffff"), 1)
    return p.image(PARCH_OUT)


def i_commissions():
    p = Painter()
    # parchment contract with wooden rollers
    p.rrect([5, 4, 27, 7], 2, WOOD_D)
    p.line([(6, 5), (26, 5)], WOOD_L, 1)
    p.rrect([5, 24, 27, 29], 2, WOOD_D)
    p.line([(6, 26), (26, 26)], WOOD, 1)
    p.ellipse([2, 3, 7, 9], WOOD_D); p.ellipse([3, 4, 6, 8], GOLD_L)
    p.ellipse([25, 3, 30, 9], WOOD_D); p.ellipse([26, 4, 29, 8], GOLD_L)
    p.ellipse([2, 23, 7, 29], WOOD_D); p.ellipse([3, 25, 6, 28], GOLD_L)
    p.ellipse([25, 23, 30, 29], WOOD_D); p.ellipse([26, 25, 29, 28], GOLD_L)
    # parchment sheet
    p.poly([(6, 6), (26, 6), (26, 26), (6, 26)], PARCH_D)
    p.poly([(7, 7), (25, 7), (25, 25), (7, 25)], PARCH)
    p.poly([(7, 7), (25, 7), (25, 12), (7, 12)], PARCH_L)
    # text lines + green check
    for y in (12, 15, 18):
        p.line([(9, y), (18, y)], PARCH_D, 1)
    p.line([(9, 12), (11, 14), (16, 9)], GREEN_D, 2)
    p.line([(9, 12), (11, 14), (16, 9)], GREEN, 1)
    # gold coin with star + emerald seal
    disc3d(p, 21, 20, 8.5, GOLD_D, GOLD, GOLD_L, GOLD_D, GOLD, GOLD_L)
    p.ellipse([17, 18, 25, 26], C("#c83a52"))
    p.ellipse([18, 19, 24, 25], C("#2ecc71"))
    p.ellipse([19, 20, 22, 22], C("#a8ffc8"))
    p.put(20, 21, C("#ffffff"))
    star3d(p, 21, 20, 4.2, 1.8, C("#145a2e"), GREEN_L, C("#e8fff0"), C("#ffffff"))
    sparkle(p, 13, 8, C("#ffffff"), 1)
    return p.image(PARCH_OUT)


def i_events():
    p = Painter()
    # firework burst
    rays = [
        ((16, 16), (16, 3)), ((16, 16), (16, 29)),
        ((16, 16), (3, 16)), ((16, 16), (29, 16)),
        ((16, 16), (6, 6)), ((16, 16), (26, 6)),
        ((16, 16), (6, 26)), ((16, 16), (26, 26)),
    ]
    cols = [GOLD_L, CYAN_L, PURPLE_L, RED_L, GREEN_L, GOLD_L, CYAN_L, RED_L]
    for i, ((x0, y0), (x1, y1)) in enumerate(rays):
        p.line([(x0, y0), (x1, y1)], cols[i % len(cols)], 1)
        ex = x1 + (1 if x1 > 16 else -1 if x1 < 16 else 0)
        ey = y1 + (1 if y1 > 16 else -1 if y1 < 16 else 0)
        p.put(x1, y1, C("#ffffff"))
        p.put(ex, ey, cols[(i + 2) % len(cols)])
    # colored spark dots around
    for x, y, c in ((16, 2, RED), (30, 16, GOLD), (16, 30, CYAN_L), (2, 16, PURPLE_L),
                    (4, 4, RED_L), (28, 4, GOLD_L), (4, 28, CYAN_L), (28, 28, PURPLE_L)):
        p.put(x, y, c); p.put(x + 1, y, c)
    # central star burst
    star3d(p, 16, 16, 8.5, 3.6, GOLD_D, GOLD, GOLD_L, C("#ffffff"))
    p.ellipse([12, 12, 20, 20], C("#fff6c0"))
    star3d(p, 16, 16, 5.0, 2.0, GOLD_D, CYAN_L, C("#ffffff"), C("#ffffff"))
    return p.image(C("#14203a"))


def i_event_frenzy():
    p = Painter()
    # orange/red flame behind the hammer
    flame_out = [(6, 29), (3, 22), (7, 18), (5, 12), (10, 14), (11, 7), (15, 12),
                 (18, 4), (20, 12), (25, 9), (23, 16), (27, 20), (23, 26), (22, 29)]
    p.poly(flame_out, RED_D)
    flame_mid = [(8, 27), (6, 22), (9, 19), (8, 15), (12, 17), (13, 11), (16, 15),
                 (18, 9), (19, 15), (23, 13), (21, 19), (24, 22), (21, 26), (20, 27)]
    p.poly(flame_mid, RED)
    flame_inner = [(10, 26), (9, 22), (12, 20), (12, 16), (15, 19), (16, 14),
                   (18, 19), (21, 18), (19, 23), (20, 26)]
    p.poly(flame_inner, GOLD)
    p.poly([(12, 26), (12, 22), (15, 21), (16, 18), (17, 22), (18, 26)], GOLD_L)
    # silver hammer on top
    p.line([(9, 22), (20, 11)], WOOD_D, 5)
    p.line([(9, 22), (20, 11)], WOOD_L, 3)
    p.poly([(17, 4), (28, 13), (24, 18), (13, 9)], STEEL_D)
    p.poly([(18, 6), (26, 13), (23, 16), (15, 9)], STEEL_L)
    p.line([(19, 7), (25, 12)], C("#ffffff"), 1)
    sparkle(p, 6, 8, GOLD_HI, 2)
    sparkle(p, 27, 22, GOLD_L, 1)
    return p.image(C("#2a0c06"))


def i_season_metric():
    p = Painter()
    # circular refresh arrows around a compass star
    p.arc([3, 3, 28, 28], 200, 345, GOLD_D, 5)
    p.arc([3, 3, 28, 28], 200, 345, GOLD_L, 3)
    p.arc([3, 3, 28, 28], 20, 165, GOLD_D, 5)
    p.arc([3, 3, 28, 28], 20, 165, GOLD_L, 3)
    p.poly([(20, 2), (29, 8), (19, 11)], GOLD_D)
    p.poly([(21, 4), (27, 8), (20, 10)], GOLD_L)
    p.poly([(12, 30), (3, 24), (13, 21)], GOLD_D)
    p.poly([(11, 28), (5, 24), (12, 22)], GOLD_L)
    # compass disc center
    disc3d(p, 16, 16, 9.5, NAVY_D, NAVY, NAVY_L, CYAN_D, CYAN, CYAN_L)
    # compass needle (red north / white south)
    p.poly([(16, 8), (19, 16), (13, 16)], RED_D)
    p.poly([(16, 9), (18, 15), (14, 15)], RED_L)
    p.poly([(16, 24), (13, 16), (19, 16)], STEEL_L)
    p.ellipse([14, 14, 18, 18], GOLD_D)
    p.ellipse([15, 15, 17, 17], GOLD_HI)
    sparkle(p, 6, 6, C("#ffffff"), 1)
    return p.image(GOLD_OUT)


# ─── icons: v1.4.0 empty states ─────────────────────────────────────────────
def i_seasons_empty():
    p = Painter()
    # muted empty podium (no ranked crafters yet)
    bars = [
        (2, 20, 11, 29, C("#2c3446"), C("#4a5672"), C("#7a88a8")),
        (11, 14, 21, 29, C("#34405a"), C("#5a6a8e"), C("#9aa8c8")),
        (21, 22, 30, 29, C("#2c3446"), C("#4a5672"), C("#7a88a8")),
    ]
    for x0, y0, x1, y1, dark, mid, light in bars:
        p.rrect([x0, y0, x1, y1], 2, dark)
        p.rrect([x0 + 1, y0 + 1, x1 - 1, y1 - 1], 1, mid)
        p.rrect([x0 + 2, y0 + 2, x1 - 2, y0 + 5], 1, light)
        # dashed podium face
        for y in range(y0 + 8, y1 - 2, 3):
            for x in range(x0 + 3, x1 - 2, 3):
                p.put(x, y, light)
    # dashed crown outline above center bar
    p.line([(11, 8), (13, 4), (16, 7), (19, 4), (21, 8)], C("#5a6a8e"), 2)
    p.line([(12, 9), (20, 9)], C("#9aa8c8"), 1)
    p.put(16, 7, GOLD_L); p.put(16, 8, GOLD_D)
    # hourglass hint (waiting for first crafter)
    sparkle(p, 26, 7, C("#ffffff"), 2)
    sparkle(p, 5, 9, STEEL_L, 1)
    return p.image(NAVY_OUT)


def i_commissions_empty():
    p = Painter()
    # pinned empty parchment with dashed text lines and muted coin
    p.rrect([5, 4, 27, 29], 3, C("#3a445a"))
    p.rrect([6, 5, 26, 28], 2, C("#5a6a8e"))
    p.poly([(8, 7), (24, 7), (24, 25), (8, 25)], PARCH_D)
    p.poly([(9, 8), (23, 8), (23, 24), (9, 24)], C("#e8e4d8"))
    p.poly([(9, 8), (23, 8), (23, 11), (9, 11)], C("#f6f4ec"))
    # push pin
    p.ellipse([13, 2, 19, 7], RED_D)
    p.ellipse([14, 2, 18, 6], RED)
    p.put(15, 3, RED_L); p.put(15, 4, C("#ffffff"))
    # dashed text lines
    for y in (14, 17, 20):
        for x in range(11, 21, 3):
            p.line([(x, y), (x + 1, y)], C("#a8a294"), 1)
    # muted coin with minus (no commission)
    disc3d(p, 21, 22, 7.5, STEEL_D, STEEL, STEEL_L, C("#3a4254"), C("#5a667e"), C("#8a98b4"))
    p.line([(17, 22), (25, 22)], C("#2a3244"), 3)
    p.line([(18, 21), (24, 21)], C("#c8d4e4"), 1)
    sparkle(p, 6, 7, C("#ffffff"), 1)
    return p.image(STEEL_OUT)


def i_events_empty():
    p = Painter()
    # faded calendar with muted firework / star = no events scheduled
    p.rrect([4, 5, 28, 29], 3, C("#2c3446"))
    p.rrect([5, 6, 27, 28], 2, C("#5a6a8e"))
    p.rrect([5, 6, 27, 12], 2, C("#3a4664"))
    p.line([(6, 7), (26, 7)], C("#9aa8c8"), 1)
    p.rrect([7, 12, 25, 26], 1, C("#e8e4d8"))
    for x in (9, 15, 21):
        p.rrect([x, 2, x + 4, 9], 1, STEEL_D)
        p.rect([x + 1, 3, x + 3, 8], STEEL_L)
        p.put(x + 1, 3, C("#ffffff"))
    # faint day grid
    for gy in range(2):
        for gx in range(3):
            x = 10 + gx * 5; y = 16 + gy * 5
            p.rrect([x, y, x + 2, y + 2], 1, C("#c8c4b8"))
    # faded firework burst in center
    for dx, dy in ((0, -4), (0, 4), (-4, 0), (4, 0), (-3, -3), (3, -3), (-3, 3), (3, 3)):
        p.line([(16, 21), (16 + dx, 21 + dy)], C("#8a98b4"), 1)
        p.put(16 + dx, 21 + dy, C("#c8d4e4"))
    p.ellipse([14, 19, 18, 23], GOLD_D)
    p.ellipse([15, 20, 17, 22], GOLD_L)
    sparkle(p, 6, 8, C("#ffffff"), 1)
    sparkle(p, 26, 22, STEEL_L, 1)
    return p.image(NAVY_OUT)


# ─── registry of drawing functions ──────────────────────────────────────────
DRAWERS = {
    "nav_prev": lambda: i_nav("prev"),
    "nav_next": lambda: i_nav("next"),
    "nav_back": lambda: i_nav("back"),
    "search": i_search,
    "filter": i_filter,
    "sort": i_sort,
    "favorites": i_favorites,
    "favorite_on": i_favorite_on,
    "favorite_off": i_favorite_off,
    "tab_rod": i_tab_rod,
    "tab_bait": i_tab_bait,
    "tab_category": i_tab_category,
    "orders": i_orders,
    "spec": i_spec,
    "research": i_research,
    "stats": i_stats,
    "achievements": i_achievements,
    "recipes": i_recipes,
    "queue": i_queue,
    "table": i_table,
    "coop": i_coop,
    "craft": i_craft,
    "craft_close": i_craft_close,
    "craft_max": i_craft_max,
    "craft_disabled": i_craft_disabled,
    "batch_preview": i_batch_preview,
    "queue_add": i_queue_add,
    "queue_pause": i_queue_pause,
    "queue_resume": i_queue_resume,
    "queue_repeat_on": lambda: i_queue_repeat(True),
    "queue_repeat_off": lambda: i_queue_repeat(False),
    "table_picker": i_table_picker,
    "table_autofill": i_table_autofill,
    "table_clear": i_table_clear,
    "spec_rodsmith": i_spec_rodsmith,
    "spec_baitmaster": i_spec_baitmaster,
    "spec_artisan": i_spec_artisan,
    "research_track_on": lambda: i_research_track(True),
    "research_track_off": lambda: i_research_track(False),
    "research_discovery": i_research_discovery,
    "ach_locked": lambda: i_achievement("locked"),
    "ach_bronze": lambda: i_achievement("bronze"),
    "ach_silver": lambda: i_achievement("silver"),
    "ach_gold": lambda: i_achievement("gold"),
    "ach_diamond": lambda: i_achievement("diamond"),
    "ach_unlocked": lambda: i_achievement("gold"),
    "info": i_info,
    "recipe_locked": i_recipe_locked,
    "recipe_learned": i_recipe_learned,
    "ingredients": i_ingredients,
    "leaderboard": i_leaderboard,
    "queue_empty": i_queue_empty,
    "order_daily": i_order_daily,
    "order_weekly": i_order_weekly,
    "order_ready": i_order_ready,
    "order_claimed": i_order_claimed,
    "research_cond_met": i_research_cond_met,
    "research_cond_unmet": i_research_cond_unmet,
    "research_no_node": i_research_no_node,
    "table_empty": i_table_empty,
    "batch_summary": i_batch_summary,
    "batch_status": i_batch_status,
    "batch_confirm": i_batch_confirm,
    "seasons": i_seasons,
    "commissions": i_commissions,
    "events": i_events,
    "event_frenzy": i_event_frenzy,
    "season_metric": i_season_metric,
    "seasons_empty": i_seasons_empty,
    "commissions_empty": i_commissions_empty,
    "events_empty": i_events_empty,
}


def write_json(path: Path, payload: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")


def main() -> None:
    for folder in (TEXTURES_DIR, MODELS_DIR, PREVIEW_DIR):
        folder.mkdir(parents=True, exist_ok=True)

    images: dict[str, Image.Image] = {}
    for key, cmd, _materials in REGISTRY:
        drawer = DRAWERS.get(key)
        if drawer is None:
            raise KeyError(f"Missing drawer for icon {key}")
        img = drawer()
        assert img.size == (SIZE, SIZE) and img.mode == "RGBA"
        assert img.getbbox() is not None, f"empty icon {key}"
        # icons must keep a clean transparent border (validated by PhoenixFish builder)
        bbox = img.getbbox()
        assert bbox[0] > 0 and bbox[1] > 0 and bbox[2] < SIZE and bbox[3] < SIZE, f"icon {key} touches border"
        img.save(TEXTURES_DIR / f"gui_{key}.png", "PNG")
        write_json(MODELS_DIR / f"gui_{key}.json", {
            "parent": "minecraft:item/generated",
            "textures": {"layer0": f"phoenixcraft:item/gui_{key}"},
        })
        images[key] = img

    # dispatcher manifest for the PhoenixFish pack builder
    materials: dict[str, dict] = {}
    for key, cmd, mats in REGISTRY:
        for mat in mats:
            entry = materials.setdefault(mat, {
                "is_item_form": mat not in BLOCK_MATERIALS,
                "entries": [],
            })
            if mat in BLOCK_MATERIALS:
                entry["modern_fallback"] = BLOCK_MATERIALS[mat]
                entry["legacy_parent"] = BLOCK_MATERIALS[mat]
            entry["entries"].append({
                "threshold": cmd,
                "model": f"phoenixcraft:item/gui_{key}",
            })

    for mat, entry in materials.items():
        entry["entries"].sort(key=lambda e: e["threshold"])
        seen = set()
        for e in entry["entries"]:
            assert e["threshold"] not in seen, f"duplicate CMD {e['threshold']} on {mat}"
            seen.add(e["threshold"])
            assert e["model"].split("/")[-1] in {f"gui_{k}" for k, _, _ in REGISTRY}

    manifest = {
        "namespace": "phoenixcraft",
        "pack_version": "1.3.0",
        "range": [60000, 60999],
        "materials": materials,
    }
    write_json(OUT_DIR / "dispatcher_entries.json", manifest)

    # contact sheet preview
    cols = 8
    cell, pad, label_h = 96, 10, 16
    rows = (len(REGISTRY) + cols - 1) // cols
    width = cols * (cell + pad) + pad
    height = rows * (cell + label_h + pad) + pad
    sheet = Image.new("RGBA", (width, height), (22, 26, 36, 255))
    sd = ImageDraw.Draw(sheet)
    for i, (key, cmd, _mats) in enumerate(REGISTRY):
        cx = pad + (i % cols) * (cell + pad)
        cy = pad + (i // cols) * (cell + label_h + pad)
        # checker cell backdrop like PhoenixFish previews
        for yy in range(0, cell, 8):
            for xx in range(0, cell, 8):
                col = (42, 48, 62, 255) if ((xx // 8 + yy // 8) % 2 == 0) else (34, 40, 52, 255)
                sd.rectangle([cx + xx, cy + yy, cx + xx + 7, cy + yy + 7], fill=col)
        sd.rectangle([cx, cy, cx + cell - 1, cy + cell - 1], outline=(70, 80, 104, 255))
        big = images[key].resize((cell - 16, cell - 16), Image.NEAREST)
        sheet.alpha_composite(big, (cx + 8, cy + 8))
        sd.text((cx + 2, cy + cell + 2), f"{cmd} {key}", fill=(210, 222, 238, 255))
    sheet.save(PREVIEW_DIR / "phoenixcraft_gui.png", "PNG")

    print(f"Generated {len(REGISTRY)} icons for {len(materials)} materials")
    print(f"Fragment: {OUT_DIR}")
    print(f"Preview:  {PREVIEW_DIR / 'phoenixcraft_gui.png'}")


if __name__ == "__main__":
    main()
