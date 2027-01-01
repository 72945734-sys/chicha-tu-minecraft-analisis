#!/usr/bin/env python3
"""
Chicha tu Minecraft — Phase 3 Forge End-Game Asset Generator.

Genera texturas pixel-art Vanilla+ (CERO #000000, alfa binario):
  1. 3 iconos 16x16 de Shulkers Expandidas (T1 Titanio, T2 Tungsteno, T3 Iridio)
  2. 5 iconos 16x16 de Pecheras Aladas (Netherite, Tungsteno, Cobalto, Iridio, Iridio Oscuro)

Nota: Las texturas de alas 128x64 (entity/equipment/wings/*_winged.png) ahora se generan
exclusivamente en tools/generate_elytra_wings_assets.py. La pechera de Netherite alada
usa la textura vanilla minecraft:netherite en la capa humanoid.
"""

from __future__ import annotations

import shutil
from pathlib import Path
from typing import Dict, Tuple
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
RP_ASSETS = ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm"
TEX_ITEM = RP_ASSETS / "textures/item"
SRC_ARMOR = ROOT / "assets-source/06_ARMADURAS_CLASES/winged_and_shulkers"


def hx(s: str) -> Tuple[int, int, int, int]:
    if s == ".":
        return (0, 0, 0, 0)
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    if r == 0 and g == 0 and b == 0:
        r, g, b = 10, 10, 12
    return (r, g, b, 255)


def audit_img(img: Image.Image, label: str) -> None:
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            assert a in (0, 255), f"Non-binary alpha {a} in {label} at ({x},{y})"
            assert not (a == 255 and r == 0 and g == 0 and b == 0), f"Pure #000000 in {label} at ({x},{y})"


def save_dual(img: Image.Image, dest: Path) -> None:
    audit_img(img, dest.name)
    dest.parent.mkdir(parents=True, exist_ok=True)
    SRC_ARMOR.mkdir(parents=True, exist_ok=True)
    img.save(dest, format="PNG")
    shutil.copy2(dest, SRC_ARMOR / dest.name)


SHULKER_GRID = [
    "................",
    "..BBBBBBBBBBBB..",
    ".BHHHHHHHHHHHHB.",
    ".BHMMMMMMMMMMHB.",
    ".BHMTTTTTTTTMHB.",
    ".BHMTGGGGGGTMHB.",
    ".BHMTTTTTTTTMHB.",
    ".BBBBBBBBBBBBBB.",
    ".BDDDDCCCCDDDDB.",
    ".BDSSSSSSSSSSDB.",
    ".BDSMMMMMMMMSDB.",
    ".BDSMGGGGGGMSDB.",
    ".BDSMMMMMMMMSDB.",
    ".BDSSSSSSSSSSDB.",
    "..BBBBBBBBBBBB..",
    "................",
]


def make_shulker_icon(name: str, pal: Dict[str, str]) -> None:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(SHULKER_GRID):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hx(pal[ch])
    save_dual(img, TEX_ITEM / f"{name}.png")


WINGED_CHEST_GRID = [
    ".WW..........WW.",
    "WWWW........WWWW",
    "WLLWW.BBBB.WWLLW",
    ".WLLWBHHHHBWLLW.",
    ".WLLBHMMMMHBLLW.",
    "..WWBHMGGMHBWW..",
    ".WW.BMMMMMMB.WW.",
    "WLLWBMMCCMMBWLLW",
    "WLL.BMMCCMMB.LLW",
    "WL..BMMMMMMB..LW",
    "....BDDDDDDB....",
    "....BDDDDDDB....",
    ".....BBBBBB.....",
    "................",
    "................",
    "................",
]


def make_winged_chest_icon(name: str, pal: Dict[str, str]) -> None:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(WINGED_CHEST_GRID):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hx(pal[ch])
    save_dual(img, TEX_ITEM / f"{name}.png")


def make_wings_64x32(name: str, edge: str, body: str, feather_hi: str, rune_glow: str) -> None:
    """Genera textura 64x32 compatible con el modelo UV nativo de Elytra (box en UV 22,0 de 10x20x2)."""
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    ce, cb, cf, cg = hx(edge), hx(body), hx(feather_hi), hx(rune_glow)

    # Caras superior/inferior del ala (x: 24..43, y: 0..1)
    d.rectangle([24, 0, 43, 1], fill=ce)
    # Bordes laterales de grosor 2px (x: 22..23 y 34..35, y: 2..21)
    d.rectangle([22, 2, 23, 20], fill=ce)
    d.rectangle([34, 2, 35, 20], fill=ce)

    # Superficie frontal (x: 24..33, y: 2..21) y trasera (x: 36..45, y: 2..21) con silueta emplumada
    for x0 in (24, 36):
        for ry in range(20):
            # Recorte escalonado inferior interno para silueta de ala real
            max_w = 10
            if ry >= 16:
                max_w = max(4, 10 - (ry - 15) * 2)
            for rx in range(max_w):
                x, y = x0 + rx, 2 + ry
                if rx == 0 or rx == max_w - 1 or ry == 0 or ry == 19:
                    col = ce
                elif ry in (5, 10, 14) and 2 <= rx <= max_w - 2:
                    col = cf
                elif rx in (3, 4) and ry in (4, 7, 8, 12):
                    col = cg
                else:
                    col = cb
                img.putpixel((x, y), col)

    save_dual(img, TEX_WINGS / f"{name}.png")


def make_netherite_winged_humanoid() -> None:
    """Textura humanoid 64x32 oscura estilo Netherite con arnés dorsal de Titanio."""
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    dark, mid, hi, strap = hx("#272326"), hx("#3A3438"), hx("#574E54"), hx("#38BDF8")

    # Torso chestplate UV en 64x32 armor layer 1: (16, 16) box 8x12x4 -> x: 16..39, y: 16..31
    d.rectangle([16, 20, 39, 31], fill=mid)
    d.rectangle([16, 20, 39, 21], fill=dark)
    d.rectangle([16, 30, 39, 31], fill=dark)
    # Pecho frontal (20..27, 20..31) y espalda con arnés en X (32..39, 20..31)
    d.rectangle([21, 22, 26, 28], outline=hi)
    for i in range(6):
        img.putpixel((33 + i, 22 + i), strap)
        img.putpixel((38 - i, 22 + i), strap)
    # Hombreras (40, 16) box 4x12x4 -> x: 40..55, y: 16..31 (solo parte alta hombro y: 20..26)
    d.rectangle([40, 16, 55, 26], fill=mid)
    d.rectangle([40, 16, 55, 19], fill=hi)
    d.rectangle([40, 25, 55, 26], fill=dark)

    save_dual(img, TEX_HUMANOID / "netherite_winged.png")


def main() -> None:
    # 1. Shulkers Expandidas T1..T3
    make_shulker_icon("expanded_shulker_t1", {
        "B": "#1E293B", "H": "#BAE6FD", "M": "#38BDF8", "T": "#E2E8F0",
        "G": "#7DD3FC", "D": "#0F172A", "C": "#FACC15", "S": "#475569",
    })
    make_shulker_icon("expanded_shulker_t2", {
        "B": "#1C1917", "H": "#FDE047", "M": "#CA8A04", "T": "#475569",
        "G": "#2DD4BF", "D": "#0F172A", "C": "#38BDF8", "S": "#334155",
    })
    make_shulker_icon("expanded_shulker_t3", {
        "B": "#2E1065", "H": "#FEF08A", "M": "#A855F7", "T": "#FACC15",
        "G": "#F5D0FE", "D": "#1E1B4B", "C": "#E879F9", "S": "#4C1D95",
    })

    # 2. Iconos de Pecheras Aladas (5 variantes)
    make_winged_chest_icon("netherite_elytra_chestplate", {
        "W": "#475569", "L": "#94A3B8", "B": "#1C1917", "H": "#57534E",
        "M": "#3A3438", "G": "#38BDF8", "C": "#78716C", "D": "#272326",
    })
    make_winged_chest_icon("tungsten_elytra_chestplate", {
        "W": "#B45309", "L": "#FACC15", "B": "#1E293B", "H": "#94A3B8",
        "M": "#475569", "G": "#FDE047", "C": "#F59E0B", "D": "#334155",
    })
    make_winged_chest_icon("cobalt_elytra_chestplate", {
        "W": "#1D4ED8", "L": "#7DD3FC", "B": "#172554", "H": "#93C5FD",
        "M": "#2563EB", "G": "#E0F2FE", "C": "#C084FC", "D": "#1E3A8A",
    })
    make_winged_chest_icon("iridium_elytra_chestplate", {
        "W": "#CA8A04", "L": "#FEF08A", "B": "#3B0764", "H": "#FACC15",
        "M": "#E2E8F0", "G": "#E879F9", "C": "#A855F7", "D": "#94A3B8",
    })
    make_winged_chest_icon("iridium_dark_elytra_chestplate", {
        "W": "#581C87", "L": "#E879F9", "B": "#130924", "H": "#C084FC",
        "M": "#2E1065", "G": "#FACC15", "C": "#D946EF", "D": "#1E1B4B",
    })

    print("Generated 8 item icons (16x16). (128x64 wings live in tools/generate_elytra_wings_assets.py)")


if __name__ == "__main__":
    main()
