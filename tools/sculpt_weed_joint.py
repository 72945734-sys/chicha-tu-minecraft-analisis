#!/usr/bin/env python3
"""
Chicha tu Minecraft — Cigarro / Porro Botánico (ctm:weed_joint) 3D + 2D Asset Builder

Generates:
  1. 64x64 Vanilla+ pixel-art atlas (weed_joint_3d.png, ZERO #000000, binary alpha {0,255})
  2. 3 Java Block/Item 3D handheld models with progressive burn stages:
     - weed_joint_full_3d.json (3/3 puffs: full rolled cone + tinted herb crown + twisted paper tip)
     - weed_joint_half_3d.json (2/3 puffs: half-burned + charred ring + glowing ember + ash + 3D smoke wisps)
     - weed_joint_stub_3d.json (1/3 puffs: short lit stub near filter + ember + ash + 3D smoke wisps)
  3. 3 crisp 16x16 Vanilla+ 2D inventory sprites (layer0 base + layer1 genetic tint mask)
     for full, half, and stub stages, plus their item model JSONs.

Writes master sources to:
  assets-source/14_BOTANICA/joint/
and deploys copies to:
  server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/{models,textures}/item/botany/
"""

import json
import math
import os
import sys
from pathlib import Path
from typing import Dict, List, Optional, Tuple
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SRC_DIR = ROOT / "assets-source" / "14_BOTANICA" / "joint"
RP_MOD = ROOT / "server-local" / "plugins" / "CraftEngine" / "resources" / "ctm" / "resourcepack" / "assets" / "ctm" / "models" / "item" / "botany"
RP_TEX = ROOT / "server-local" / "plugins" / "CraftEngine" / "resources" / "ctm" / "resourcepack" / "assets" / "ctm" / "textures" / "item" / "botany"


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    assert not (r == 0 and g == 0 and b == 0), "Pure #000000 strictly forbidden!"
    return (r, g, b, 255)


def audit_img(img: Image.Image, label: str):
    w, h = img.size
    px = img.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            assert a in (0, 255), f"Non-binary alpha {a} in {label} at ({x},{y})"
            assert not (a == 255 and r == 0 and g == 0 and b == 0), f"Pure #000000 in {label} at ({x},{y})"


class Atlas64:
    """64x64 atlas subdivided into an 8x8 grid of 8x8 tiles (2x2 Minecraft UV units each)."""

    def __init__(self, bg_hex: str = "#221E1B"):
        self.img = Image.new("RGBA", (64, 64), hx(bg_hex))
        self.d = ImageDraw.Draw(self.img)
        self.tiles: Dict[str, Tuple[int, int, int, int]] = {}

    def add_tile(self, name: str, tx: int, ty: int, paint_fn, tw: int = 1, th: int = 1):
        paint_fn(self.d, tx * 8, ty * 8, tw * 8, th * 8)
        self.tiles[name] = (tx, ty, tw, th)

    def uv_of(self, name: str) -> List[float]:
        tx, ty, tw, th = self.tiles[name]
        return [
            round(tx * 2.0 + 0.06, 3),
            round(ty * 2.0 + 0.06, 3),
            round((tx + tw) * 2.0 - 0.06, 3),
            round((ty + th) * 2.0 - 0.06, 3),
        ]


def paint_filter(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Kraft cardboard filter tip with rolled spiral grain."""
    base = hx("#C9A675")
    dark = hx("#9C794C")
    light = hx("#DEC090")
    out = hx("#7A5C36")
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=base)
    for y in range(h):
        if y % 3 == 0:
            d.line([(x0, y0 + y), (x0 + w - 1, y0 + y)], fill=dark)
        elif y % 3 == 1:
            d.line([(x0 + 1, y0 + y), (x0 + w - 2, y0 + y)], fill=light)
    d.line([(x0, y0), (x0, y0 + h - 1)], fill=out)
    d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=out)


def paint_filter_end(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Spiral M-fold cardboard filter mouth view."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#B58E5B"))
    d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=hx("#755632"))
    d.line([(x0 + 2, y0 + 2), (x0 + 2, y0 + h - 3)], fill=hx("#DEC090"))
    d.line([(x0 + w - 3, y0 + 2), (x0 + w - 3, y0 + h - 3)], fill=hx("#DEC090"))
    d.line([(x0 + 2, y0 + 2), (x0 + 4, y0 + 4)], fill=hx("#C9A675"))
    d.line([(x0 + 4, y0 + 4), (x0 + w - 3, y0 + 2)], fill=hx("#C9A675"))


def paint_paper(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Unbleached rolling paper with subtle diagonal seam and organic fiber pixels."""
    base = hx("#EFE7D4")
    hi = hx("#F9F5E8")
    shd = hx("#DDD1B8")
    seam = hx("#C6B79A")
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=base)
    d.line([(x0, y0), (x0, y0 + h - 1)], fill=shd)
    d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=seam)
    d.line([(x0 + 2, y0), (x0 + 3, y0 + h - 1)], fill=hi)
    for i in range(w):
        yy = (i * 2) % h
        d.point((x0 + i, y0 + yy), fill=seam)
    d.point((x0 + 5, y0 + 2), fill=shd)
    d.point((x0 + 4, y0 + 6), fill=shd)


def paint_paper_singed(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Rolling paper transitioning into warm toasted brown near the burn line."""
    paint_paper(d, x0, y0, w, h)
    d.rectangle([x0, y0, x0 + w - 1, y0 + 2], fill=hx("#8C623E"))
    d.line([(x0, y0), (x0 + w - 1, y0)], fill=hx("#543A26"))
    for x in range(w):
        if x % 2 == 0:
            d.point((x0 + x, y0 + 3), fill=hx("#B5895A"))


def paint_char(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Charred paper line (dark charcoal, strictly NO #000000)."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#2F2A28"))
    for y in range(h):
        for x in range(w):
            if (x + y) % 3 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#4A423F"))
            elif (x * 3 + y) % 5 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#1F1B1A"))


def paint_ember(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Glowing orange-red ember ring."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#EA580C"))
    d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=hx("#F97316"))
    for x in range(w):
        if x % 2 == 0:
            d.point((x0 + x, y0), fill=hx("#B91C1C"))
            d.point((x0 + x, y0 + h - 1), fill=hx("#DC2626"))
    d.point((x0 + 2, y0 + 3), fill=hx("#FACC15"))
    d.point((x0 + 5, y0 + 4), fill=hx("#FDE047"))


def paint_ember_core(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Hot golden-orange inner ember core."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#FB923C"))
    d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=hx("#FACC15"))
    d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=hx("#FEF08A"))


def paint_ash(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Flaky light-gray ash tip."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#9CA3AF"))
    for y in range(h):
        for x in range(w):
            if (x + y) % 3 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#D1D5DB"))
            elif (x + 2 * y) % 4 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#6B7280"))


def paint_herb_tintable(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """High-value neutral grayscale texture for tintindex=1 (receives exact genetic weed_tint_rgb)."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#DCDCDC"))
    for y in range(h):
        for x in range(w):
            if (x + y) % 3 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#F5F5F5"))
            elif (x * 2 + y) % 4 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#ADADAD"))
            elif (x + y * 3) % 7 == 0:
                d.point((x0 + x, y0 + y), fill=hx("#8C8C8C"))


def paint_band_tintable(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Clean strain-colored ring band around the filter (tintindex=1)."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#E6E6E6"))
    d.line([(x0, y0), (x0 + w - 1, y0)], fill=hx("#BDBDBD"))
    d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=hx("#A6A6A6"))
    d.line([(x0 + 2, y0 + 1), (x0 + 3, y0 + h - 2)], fill=hx("#FAFAFA"))


def paint_smoke(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
    """Soft pearl-gray stylized smoke wisp."""
    d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=hx("#D5DCE4"))
    d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=hx("#E8EEF5"))
    d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=hx("#B5C0CC"))


def make_box(
    name: str,
    frm: List[float],
    to: List[float],
    tile: str,
    atlas: Atlas64,
    tint: Optional[int] = None,
    rot: Optional[Tuple[float, str, List[float]]] = None,
    shade: bool = True,
    up_tile: Optional[str] = None,
    down_tile: Optional[str] = None,
) -> dict:
    side_uv = atlas.uv_of(tile)
    up_uv = atlas.uv_of(up_tile) if up_tile else side_uv
    down_uv = atlas.uv_of(down_tile) if down_tile else side_uv
    faces = {}
    for fname in ("north", "east", "south", "west", "up", "down"):
        uv = up_uv if fname == "up" else (down_uv if fname == "down" else side_uv)
        fd = {"uv": uv, "texture": "#0"}
        if tint is not None:
            fd["tintindex"] = tint
        faces[fname] = fd
    el: dict = {
        "name": name,
        "from": [round(v, 3) for v in frm],
        "to": [round(v, 3) for v in to],
        "faces": faces,
    }
    if not shade:
        el["shade"] = False
    if rot is not None and abs(rot[0]) > 1e-4:
        el["rotation"] = {
            "angle": round(rot[0], 3),
            "axis": rot[1],
            "origin": [round(v, 3) for v in rot[2]],
        }
    return el


DISPLAY_3D = {
    "thirdperson_righthand": {"rotation": [66, 4, -8],    "translation": [0.0, 2.4, 1.8],   "scale": [0.84, 0.84, 0.84]},
    "thirdperson_lefthand":  {"rotation": [66, -4, 8],    "translation": [0.0, 2.4, 1.8],   "scale": [0.84, 0.84, 0.84]},
    "firstperson_righthand": {"rotation": [-18, 22, -16], "translation": [1.8, 2.6, -1.2],  "scale": [0.86, 0.86, 0.86]},
    "firstperson_lefthand":  {"rotation": [-18, -22, 16], "translation": [1.8, 2.6, -1.2],  "scale": [0.86, 0.86, 0.86]},
    "ground":                {"rotation": [0, 0, 68],     "translation": [0.0, 2.2, 0.0],   "scale": [0.68, 0.68, 0.68]},
    "gui":                   {"rotation": [18, 40, -38],  "translation": [0.0, -0.4, 0.0],  "scale": [1.15, 1.15, 1.15]},
    "head":                  {"rotation": [78, 0, 0],     "translation": [0.0, -1.8, -6.2], "scale": [0.62, 0.62, 0.62]},
    "fixed":                 {"rotation": [0, -90, 42],   "translation": [0.0, -0.2, 0.0],  "scale": [1.05, 1.05, 1.05]},
}


def build_base_filter(atlas: Atlas64) -> List[dict]:
    """Shared ergonomic kraft filter + strain-tinted identification ring."""
    return [
        make_box("filter_core", [7.34, 3.0, 7.34], [8.66, 5.15, 8.66], "filter", atlas, down_tile="filter_end"),
        make_box("filter_lip",  [7.42, 2.75, 7.42], [8.58, 3.05, 8.58], "filter", atlas, down_tile="filter_end"),
        make_box("strain_band", [7.28, 5.10, 7.28], [8.72, 5.62, 8.72], "band", atlas, tint=1),
    ]


def build_model_full(atlas: Atlas64) -> dict:
    """3/3 puffs: full rolled cone + tinted herb crown + twisted paper tip."""
    els = build_base_filter(atlas) + [
        # Tapered rolled paper cone (3 gentle steps)
        make_box("paper_low",   [7.24, 5.60, 7.24], [8.76, 8.10, 8.76], "paper", atlas),
        make_box("paper_mid",   [7.16, 8.05, 7.16], [8.84, 10.55, 8.84], "paper", atlas),
        make_box("paper_top",   [7.08, 10.50, 7.08], [8.92, 12.65, 8.92], "paper", atlas),
        # Smooth rolled paper wrap accent bands along the cone transitions
        make_box("seam_rib_a",  [7.18, 7.90, 7.18], [8.82, 8.22, 8.82], "paper", atlas),
        make_box("seam_rib_b",  [7.10, 10.35, 7.10], [8.90, 10.68, 8.90], "paper", atlas),
        # Tinted botanical herb peeking from the cone mouth (tintindex=1)
        make_box("herb_crown",  [7.20, 12.50, 7.20], [8.80, 13.15, 8.80], "herb", atlas, tint=1),
        make_box("herb_tuft_a", [7.35, 12.85, 7.35], [8.35, 13.45, 8.35], "herb", atlas, tint=1, rot=(22.5, "y", [8, 13.1, 8])),
        make_box("herb_tuft_b", [7.70, 12.75, 7.65], [8.65, 13.38, 8.65], "herb", atlas, tint=1, rot=(-22.5, "y", [8, 13.0, 8])),
        # Classic twisted paper tip on top
        make_box("twist_base",  [7.58, 13.20, 7.58], [8.42, 13.95, 8.42], "paper", atlas, rot=(22.5, "z", [8, 13.4, 8])),
        make_box("twist_tip",   [7.72, 13.85, 7.72], [8.28, 14.55, 8.28], "paper", atlas, rot=(45.0, "z", [8, 14.0, 8])),
    ]
    return {
        "credit": "Chicha tu Minecraft — ctm:weed_joint (3/3 full) 3D Vanilla+",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/botany/weed_joint_3d",
            "particle": "ctm:item/botany/weed_joint_3d",
        },
        "elements": els,
        "display": DISPLAY_3D,
    }


def build_model_half(atlas: Atlas64) -> dict:
    """2/3 puffs: half-smoked joint with singed paper, glowing ember, ash cap, and 3D smoke wisps."""
    els = build_base_filter(atlas) + [
        make_box("paper_low",   [7.24, 5.60, 7.24], [8.76, 8.05, 8.76], "paper", atlas),
        make_box("paper_singed",[7.16, 8.00, 7.16], [8.84, 9.75, 8.84], "paper_singed", atlas),
        make_box("char_ring",   [7.14, 9.70, 7.14], [8.86, 10.12, 8.86], "char", atlas),
        # Glowing live ember (shade=False so it glows in dim light)
        make_box("ember_outer", [7.22, 10.08, 7.22], [8.78, 10.68, 8.78], "ember", atlas, shade=False),
        make_box("ember_core",  [7.44, 10.35, 7.44], [8.56, 10.95, 8.56], "ember_core", atlas, shade=False),
        # Flaky ash crown
        make_box("ash_main",    [7.28, 10.62, 7.28], [8.72, 11.18, 8.72], "ash", atlas, rot=(22.5, "y", [8, 10.9, 8])),
        make_box("ash_flake",   [7.52, 11.08, 7.48], [8.48, 11.48, 8.48], "ash", atlas, rot=(-22.5, "z", [8, 11.2, 8])),
        # Stylized subtle 3D smoke wisps rising above the lit tip
        make_box("smoke_1",     [7.72, 11.95, 7.72], [8.28, 12.50, 8.28], "smoke", atlas, shade=False, rot=(22.5, "y", [8, 12.2, 8])),
        make_box("smoke_2",     [7.92, 12.78, 7.55], [8.55, 13.35, 8.18], "smoke", atlas, shade=False, rot=(-22.5, "y", [8.2, 13.0, 7.9])),
    ]
    return {
        "credit": "Chicha tu Minecraft — ctm:weed_joint (2/3 half lit) 3D Vanilla+",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/botany/weed_joint_3d",
            "particle": "ctm:item/botany/weed_joint_3d",
        },
        "elements": els,
        "display": DISPLAY_3D,
    }


def build_model_stub(atlas: Atlas64) -> dict:
    """1/3 puffs: short burning stub right above the filter + bright ember + smoke wisps."""
    els = build_base_filter(atlas) + [
        make_box("paper_stub",  [7.24, 5.60, 7.24], [8.76, 7.15, 8.76], "paper_singed", atlas),
        make_box("char_ring",   [7.20, 7.10, 7.20], [8.80, 7.48, 8.80], "char", atlas),
        make_box("ember_outer", [7.28, 7.44, 7.28], [8.72, 8.02, 8.72], "ember", atlas, shade=False),
        make_box("ember_core",  [7.48, 7.68, 7.48], [8.52, 8.25, 8.52], "ember_core", atlas, shade=False),
        make_box("ash_cap",     [7.35, 7.96, 7.35], [8.65, 8.46, 8.65], "ash", atlas, rot=(22.5, "y", [8, 8.2, 8])),
        make_box("smoke_1",     [7.72, 8.95, 7.72], [8.28, 9.50, 8.28], "smoke", atlas, shade=False, rot=(22.5, "y", [8, 9.2, 8])),
        make_box("smoke_2",     [7.48, 9.75, 7.82], [8.12, 10.35, 8.46], "smoke", atlas, shade=False, rot=(-22.5, "y", [7.8, 10.0, 8.1])),
    ]
    return {
        "credit": "Chicha tu Minecraft — ctm:weed_joint (1/3 stub lit) 3D Vanilla+",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/botany/weed_joint_3d",
            "particle": "ctm:item/botany/weed_joint_3d",
        },
        "elements": els,
        "display": DISPLAY_3D,
    }


def paint_grid_16(grid: List[str], palette: Dict[str, str], label: str) -> Image.Image:
    assert len(grid) == 16 and all(len(r) == 16 for r in grid), f"Invalid 16x16 grid for {label}"
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hx(palette[ch])
    audit_img(img, label)
    return img


def build_2d_icons() -> Dict[str, Tuple[Image.Image, Image.Image]]:
    """Crisp 16x16 Vanilla+ 2D inventory sprites (layer0 untinted + layer1 genetic tint mask)."""
    pal0 = {
        "o": "#3D3128",  # warm dark outline (no #000000!)
        "p": "#EFE7D4",  # paper mid
        "w": "#FBF8EE",  # paper highlight
        "s": "#CFC2A7",  # paper shadow
        "k": "#C9A675",  # kraft filter
        "d": "#967247",  # kraft dark
        "c": "#383230",  # charred ring
        "r": "#EA580C",  # ember orange-red
        "y": "#FACC15",  # ember bright core
        "a": "#9CA3AF",  # ash gray
        "g": "#D8E0E8",  # smoke wisp
    }
    pal1 = {
        "l": "#F5F5F5",  # tint highlight
        "m": "#DCDCDC",  # tint mid
        "d": "#B0B0B0",  # tint shadow
    }

    # FULL (3/3): diagonal rolled cone bottom-left (filter) -> top-right (herb crown + twist tip)
    full_l0 = [
        "..............o.",
        ".............owo",
        "............opso",
        "...........o..so",
        "..........o...o.",
        ".........owpo...",
        "........owpso...",
        ".......owpso....",
        "......owpso.....",
        ".....owpso......",
        "....o..so.......",
        "...ok.oo........",
        "..okdo..........",
        ".okdo...........",
        ".odo............",
        "..o.............",
    ]
    full_l1 = [
        "................",
        "................",
        "................",
        "...........lm...",
        "..........lmd...",
        "................",
        "................",
        "................",
        "................",
        "................",
        ".....lm.........",
        ".....md.........",
        "................",
        "................",
        "................",
        "................",
    ]

    # HALF (2/3): medium length, lit ember + ash + rising smoke curl
    half_l0 = [
        "...........gg...",
        "..........g..g..",
        "............g...",
        "..........gg....",
        ".........g......",
        "........ooa.....",
        ".......oryao....",
        "......ocrro.....",
        ".....owpso......",
        "....owpso.......",
        "...o..so........",
        "..ok.oo.........",
        ".okdo...........",
        ".odo............",
        "..o.............",
        "................",
    ]
    half_l1 = [
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "....lm..........",
        "....md..........",
        "................",
        "................",
        "................",
        "................",
    ]

    # STUB (1/3): short burning stub near filter + bright ember + smoke
    stub_l0 = [
        ".........gg.....",
        "........g..g....",
        "..........g.....",
        "........gg......",
        ".......g........",
        "................",
        ".......ooa......",
        "......oryao.....",
        ".....ocrro......",
        "....o..so.......",
        "...ok.oo........",
        "..okdo..........",
        ".okdo...........",
        ".odo............",
        "..o.............",
        "................",
    ]
    stub_l1 = [
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        ".....lm.........",
        ".....md.........",
        "................",
        "................",
        "................",
        "................",
        "................",
    ]

    return {
        "full": (paint_grid_16(full_l0, pal0, "weed_joint_full_layer0"), paint_grid_16(full_l1, pal1, "weed_joint_full_layer1")),
        "half": (paint_grid_16(half_l0, pal0, "weed_joint_half_layer0"), paint_grid_16(half_l1, pal1, "weed_joint_half_layer1")),
        "stub": (paint_grid_16(stub_l0, pal0, "weed_joint_stub_layer0"), paint_grid_16(stub_l1, pal1, "weed_joint_stub_layer1")),
    }


def render_preview_sheet(models: Dict[str, dict], atlas: Atlas64, icons: Dict[str, Tuple[Image.Image, Image.Image]], out_path: Path):
    """Renders an isometric + front + 2D sprite contact sheet for visual QA inspection."""
    canvas = Image.new("RGBA", (900, 420), hx("#1A1D24"))
    draw = ImageDraw.Draw(canvas)
    sample_tint = (110, 231, 130)  # vibrant mint-green strain preview

    # Helper: sample center color of a face's UV tile
    atlas_px = atlas.img.load()

    def face_color(face_dict: dict, shade_factor: float) -> Tuple[int, int, int, int]:
        u0, v0, u1, v1 = face_dict["uv"]
        cx = int(((u0 + u1) * 0.5) / 16.0 * 64)
        cy = int(((v0 + v1) * 0.5) / 16.0 * 64)
        cx = max(0, min(63, cx))
        cy = max(0, min(63, cy))
        r, g, b, _ = atlas_px[cx, cy]
        if face_dict.get("tintindex") == 1:
            r = int(r * sample_tint[0] / 255)
            g = int(g * sample_tint[1] / 255)
            b = int(b * sample_tint[2] / 255)
        r = max(1, min(255, int(r * shade_factor)))
        g = max(1, min(255, int(g * shade_factor)))
        b = max(1, min(255, int(b * shade_factor)))
        return (r, g, b, 255)

    def draw_iso_model(model: dict, ox: int, oy: int, scale: float = 16.0):
        # Simple painter's-algorithm isometric projection
        ang_y = math.radians(38)
        ang_x = math.radians(24)
        cos_y, sin_y = math.cos(ang_y), math.sin(ang_y)
        cos_x, sin_x = math.cos(ang_x), math.sin(ang_x)

        def proj(x: float, y: float, z: float) -> Tuple[float, float, float]:
            dx, dy, dz = x - 8.0, y - 8.0, z - 8.0
            rx = dx * cos_y - dz * sin_y
            rz = dx * sin_y + dz * cos_y
            ry = dy * cos_x - rz * sin_x
            depth = dy * sin_x + rz * cos_x
            return (ox + rx * scale, oy - ry * scale, depth)

        quads = []
        for el in model["elements"]:
            x0, y0, z0 = el["from"]
            x1, y1, z1 = el["to"]
            unshaded = el.get("shade") is False
            face_defs = [
                ("up",    [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], 1.00),
                ("south", [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], 0.90 if not unshaded else 1.0),
                ("east",  [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], 0.78 if not unshaded else 1.0),
            ]
            for fname, pts, sh in face_defs:
                p2 = [proj(*p) for p in pts]
                avg_depth = sum(p[2] for p in p2) / 4.0
                col = face_color(el["faces"][fname], sh)
                quads.append((avg_depth, [(p[0], p[1]) for p in p2], col))

        quads.sort(key=lambda q: q[0])
        for _, poly, col in quads:
            draw.polygon(poly, fill=col, outline=hx("#262A34"))

    stages = [("full", "3/3 FULL"), ("half", "2/3 HALF (LIT)"), ("stub", "1/3 STUB (LIT)")]
    for idx, (key, title) in enumerate(stages):
        cx = 150 + idx * 300
        draw.rectangle([cx - 135, 16, cx + 135, 290], fill=hx("#232833"), outline=hx("#3B4252"))
        draw_iso_model(models[key], cx, 170, scale=18.0)
        draw.text((cx - 50, 24), title, fill=hx("#F8FAFC"))

        # Composite 2D icon (layer0 + tinted layer1) zoomed 6x below
        l0, l1 = icons[key]
        comp = l0.copy()
        l1_px = l1.load()
        comp_px = comp.load()
        for y in range(16):
            for x in range(16):
                r, g, b, a = l1_px[x, y]
                if a == 255:
                    comp_px[x, y] = (
                        int(r * sample_tint[0] / 255),
                        int(g * sample_tint[1] / 255),
                        int(b * sample_tint[2] / 255),
                        255,
                    )
        zoomed = comp.resize((96, 96), Image.Resampling.NEAREST)
        draw.rectangle([cx - 52, 304, cx + 52, 408], fill=hx("#232833"), outline=hx("#3B4252"))
        canvas.alpha_composite(zoomed, (cx - 48, 308))

    out_path.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(out_path)


def build_weed_joint(preview_path: Optional[Path] = None):
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    RP_MOD.mkdir(parents=True, exist_ok=True)
    RP_TEX.mkdir(parents=True, exist_ok=True)

    atlas = Atlas64("#221E1B")
    atlas.add_tile("filter",       0, 0, paint_filter)
    atlas.add_tile("filter_end",   1, 0, paint_filter_end)
    atlas.add_tile("paper",        2, 0, paint_paper)
    atlas.add_tile("paper_singed", 3, 0, paint_paper_singed)
    atlas.add_tile("char",         4, 0, paint_char)
    atlas.add_tile("ember",        5, 0, paint_ember)
    atlas.add_tile("ember_core",   6, 0, paint_ember_core)
    atlas.add_tile("ash",          7, 0, paint_ash)
    atlas.add_tile("herb",         0, 1, paint_herb_tintable)
    atlas.add_tile("band",         1, 1, paint_band_tintable)
    atlas.add_tile("smoke",        2, 1, paint_smoke)
    audit_img(atlas.img, "weed_joint_3d.png")

    for target in (SRC_DIR / "weed_joint_3d.png", RP_TEX / "weed_joint_3d.png"):
        atlas.img.save(target)

    models_3d = {
        "full": build_model_full(atlas),
        "half": build_model_half(atlas),
        "stub": build_model_stub(atlas),
    }
    for stage, data in models_3d.items():
        fname = f"weed_joint_{stage}_3d.json"
        for target in (SRC_DIR / fname, RP_MOD / fname):
            with open(target, "w", encoding="utf-8") as f:
                json.dump(data, f, indent=2)

    icons = build_2d_icons()
    for stage, (l0, l1) in icons.items():
        f0 = f"weed_joint_{stage}_layer0.png"
        f1 = f"weed_joint_{stage}_layer1.png"
        for target in (SRC_DIR / f0, RP_TEX / f0):
            l0.save(target)
        for target in (SRC_DIR / f1, RP_TEX / f1):
            l1.save(target)

        icon_model = {
            "parent": "minecraft:item/generated",
            "textures": {
                "layer0": f"ctm:item/botany/weed_joint_{stage}_layer0",
                "layer1": f"ctm:item/botany/weed_joint_{stage}_layer1",
            },
        }
        mname = f"weed_joint_{stage}_gui.json"
        for target in (SRC_DIR / mname, RP_MOD / mname):
            with open(target, "w", encoding="utf-8") as f:
                json.dump(icon_model, f, indent=2)

    if preview_path is not None:
        render_preview_sheet(models_3d, atlas, icons, preview_path)

    counts = {k: len(v["elements"]) for k, v in models_3d.items()}
    print(f"[ITEM QA PASS] ctm:weed_joint | 3D cubes={counts} | 64x64 atlas + 3x 16x16 dual-layer icons")


if __name__ == "__main__":
    prev = Path(sys.argv[1]) if len(sys.argv) > 1 else None
    build_weed_joint(prev)
