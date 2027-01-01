#!/usr/bin/env python3
"""
Phase 4 Sorcery Assets Generator — Chicha tu Minecraft
Generates:
- 2 new 32x32 carved runestone tablets matching generate_sorcery_assets.py:
  * rune_dmg_water.png (ctm:rune_dmg_water)
  * rune_weapon_slash.png (ctm:rune_weapon_slash)
- 1 new 16x16 faceted crystal core icon:
  * mana_crystal_core.png (ctm:mana_crystal_core)
"""

from pathlib import Path
from typing import Dict, List, Tuple
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
TEX_SORC = REPO_ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item/sorcery"


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), 255)


def audit_binary_no_black(img: Image.Image, label: str) -> None:
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a not in (0, 255):
                raise AssertionError(f"{label}: non-binary alpha {a} at ({x},{y})")
            if a == 255 and (r, g, b) == (0, 0, 0):
                raise AssertionError(f"{label}: pure black #000000 at ({x},{y})")


PHASE4_RUNE_GLYPHS: Dict[str, List[str]] = {
    # Crashing wave + droplet crest (14x14)
    "rune_dmg_water": [
        "......#+......",
        ".....#*+#.....",
        "....#**+*#....",
        "...#***+**#...",
        "..#**#..#*+#..",
        ".#**#...#**#..",
        ".#*+#..#***#..",
        ".#**+*#**+#...",
        "..#*****+#....",
        "...##**##..##.",
        ".##..##..##*+#",
        "#*+######**+#.",
        ".#********##..",
        "..########....",
    ],
    # Crescent Spellsword anime wind/blade slash + cross spark (14x14)
    "rune_weapon_slash": [
        ".........###..",
        ".......##*++#.",
        ".....##***++#.",
        "....#***+#..#.",
        "...#**+#......",
        "..#**+#...#...",
        "..#*+#...#*#..",
        ".#**+#..#*+*#.",
        ".#**+#...#*#..",
        "..#**+#...#...",
        "..#***+##.....",
        "...##****###..",
        ".....###***+#.",
        "........#####.",
    ],
}


def make_carved_runestone(name: str, trim_dark: str, glow_mid: str, glow_hi: str) -> Image.Image:
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    px = img.load()

    c_out = hx("#171A24")
    c_hi_bevel = hx("#64748B")
    c_sh_bevel = hx("#1E2433")
    c_stone_a = hx("#333C4F")
    c_stone_b = hx("#2B3345")
    c_stone_c = hx("#3C465C")
    c_groove = hx("#181C28")
    c_trim = hx(trim_dark)
    c_mid = hx(glow_mid)
    c_hi = hx(glow_hi)
    c_hot = hx("#F8FAFC")

    def inside_tablet(x: int, y: int) -> bool:
        if x < 4 or x > 27 or y < 2 or y > 29:
            return False
        d = 0
        if x < 7 and y < 5:
            d = (7 - x) + (5 - y)
        elif x > 24 and y < 5:
            d = (x - 24) + (5 - y)
        elif x < 7 and y > 26:
            d = (7 - x) + (y - 26)
        elif x > 24 and y > 26:
            d = (x - 24) + (y - 26)
        if d > 3:
            return False
        if (x == 4 and y in (11, 12)) or (x == 27 and y in (20, 21)):
            return False
        return True

    for y in range(32):
        for x in range(32):
            if not inside_tablet(x, y):
                continue
            h = (x * 17 + y * 31 + len(name) * 7) % 11
            px[x, y] = c_stone_c if h < 2 else (c_stone_b if h > 7 else c_stone_a)

    for y in range(32):
        for x in range(32):
            if not inside_tablet(x, y):
                continue
            neighbors_out = any(not inside_tablet(x + dx, y + dy) for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)))
            if neighbors_out:
                px[x, y] = c_out
            else:
                tl_edge = (not inside_tablet(x - 2, y)) or (not inside_tablet(x, y - 2))
                br_edge = (not inside_tablet(x + 2, y)) or (not inside_tablet(x, y + 2))
                if tl_edge:
                    px[x, y] = c_hi_bevel
                elif br_edge:
                    px[x, y] = c_sh_bevel

    for x in range(7, 25):
        px[x, 5] = c_trim
        px[x, 26] = c_trim
        px[x, 6] = c_groove
        px[x, 25] = c_groove
    for y in range(6, 26):
        px[6, y] = c_trim
        px[25, y] = c_trim
        px[7, y] = c_groove
        px[24, y] = c_groove
    for cx, cy in ((7, 6), (24, 6), (7, 25), (24, 25)):
        px[cx, cy] = c_mid
    px[7, 6] = c_hi

    glyph = PHASE4_RUNE_GLYPHS[name]
    ox, oy = 9, 9
    for gy, row in enumerate(glyph):
        for gx, ch in enumerate(row):
            if ch != ".":
                sx, sy = ox + gx + 1, oy + gy + 1
                if 7 <= sx <= 24 and 6 <= sy <= 25:
                    px[sx, sy] = c_groove
    for gy, row in enumerate(glyph):
        for gx, ch in enumerate(row):
            if ch == ".":
                continue
            tx, ty = ox + gx, oy + gy
            if ch == "#":
                px[tx, ty] = c_mid
            elif ch == "*":
                px[tx, ty] = c_hi
            elif ch == "+":
                px[tx, ty] = c_hot

    audit_binary_no_black(img, name)
    TEX_SORC.mkdir(parents=True, exist_ok=True)
    img.save(TEX_SORC / f"{name}.png")
    return img


def make_mana_crystal_core() -> Image.Image:
    """Renders a 16x16 faceted permanent mana crystal core with golden-iridium bezel."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()

    rows = [
        ".......OO.......",
        "......O++O......",
        ".....O+**+O.....",
        "....OG+**+GO....",
        "...OGB****BGO...",
        "..OGBB*++*BBGO..",
        "..O*BB*++*BB#O..",
        ".O+*BB****BB#+O.",
        ".O+*BB*##*BB#+O.",
        "..O#BB####BB#O..",
        "..OGBB####BBGO..",
        "...OGB####BGO...",
        "....OG####GO....",
        ".....O####O.....",
        "......O##O......",
        ".......OO.......",
    ]
    pal = {
        "O": hx("#172554"),
        "G": hx("#FACC15"),
        "#": hx("#0284C7"),
        "B": hx("#38BDF8"),
        "*": hx("#7DD3FC"),
        "+": hx("#F8FAFC"),
    }
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = pal[ch]

    audit_binary_no_black(img, "mana_crystal_core")
    TEX_SORC.mkdir(parents=True, exist_ok=True)
    img.save(TEX_SORC / "mana_crystal_core.png")
    return img


def main() -> None:
    make_carved_runestone("rune_dmg_water", "#075985", "#0EA5E9", "#BAE6FD")
    make_carved_runestone("rune_weapon_slash", "#0369A1", "#38BDF8", "#FDE047")
    make_mana_crystal_core()
    print("[Phase4] Generated rune_dmg_water.png, rune_weapon_slash.png, mana_crystal_core.png")


if __name__ == "__main__":
    main()
