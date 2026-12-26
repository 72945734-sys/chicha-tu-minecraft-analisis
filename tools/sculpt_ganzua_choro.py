#!/usr/bin/env python3
"""
Chicha tu Minecraft — Ganzúa de Choro (ctm:ganzua_choro) Hybrid 2D + 3D Asset Builder

Generates:
  1. 64x64 pixel-art atlas (ganzua_choro_3d.png, ZERO #000000, binary alpha {0,255})
  2. Java Block/Item 3D handheld model (ganzua_choro_3d.json, 20 cubes, tintindex:0 on metal)
  3. Crisp 16x16 Vanilla+ 2D inventory sprite (ganzua_choro.png)

Writes master sources to assets-source/07_ARMAS_Y_HERRAMIENTAS/ganzua_choro/
and deploys copies to server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/.
"""

import json
import os
from typing import Dict, List, Tuple
from PIL import Image, ImageDraw

ROOT = str(__import__("pathlib").Path(__file__).resolve().parent.parent)
SRC_DIR = f"{ROOT}/assets-source/07_ARMAS_Y_HERRAMIENTAS/ganzua_choro"
RP_MOD = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/models/item/weapons"
RP_TEX = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item/weapons"
RP_ICO = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item"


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
    def __init__(self, bg_hex: str = "#1B1A1F"):
        self.img = Image.new("RGBA", (64, 64), hx(bg_hex))
        self.d = ImageDraw.Draw(self.img)
        self.tiles: Dict[str, Tuple[int, int, int, int]] = {}

    def add_tile(self, name: str, tx: int, ty: int, paint_fn, tw: int = 1, th: int = 1):
        paint_fn(self.d, tx * 8, ty * 8, tw * 8, th * 8)
        self.tiles[name] = (tx, ty, tw, th)

    def uv_of(self, name: str) -> List[float]:
        tx, ty, tw, th = self.tiles[name]
        return [round(tx * 2.0 + 0.05, 3), round(ty * 2.0 + 0.05, 3),
                round((tx + tw) * 2.0 - 0.05, 3), round((ty + th) * 2.0 - 0.05, 3)]


def paint_metal(c_out, c_shd, c_bas, c_lit, c_spc, seamless_v=False):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        if seamless_v:
            d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_shd)
            d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
            d.line([(x0 + 2, y0), (x0 + 2, y0 + h - 1)], fill=c_lit)
            d.line([(x0 + 3, y0), (x0 + 4, y0 + h - 1)], fill=c_spc)
        else:
            d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_lit)
            d.line([(x0 + 1, y0 + 1), (x0 + w - 2, y0 + 1)], fill=c_spc)
            d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
            d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_shd)
            d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
            d.point((x0 + 2, y0 + 2), fill=c_spc)
            d.point((x0 + w - 3, y0 + h - 3), fill=c_shd)
    return fn


def paint_grip(c_out, c_dark, c_mid, c_hi, band_col):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_mid)
        for y in range(h):
            if y % 3 == 0:
                d.line([(x0, y0 + y), (x0 + w - 1, y0 + y)], fill=c_dark)
            elif y % 3 == 1:
                d.line([(x0 + 1, y0 + y), (x0 + w - 2, y0 + y)], fill=c_hi)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_out)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        d.line([(x0, y0 + h // 2), (x0 + w - 1, y0 + h // 2)], fill=band_col)
    return fn


def make_box(name: str, frm, to, tile: str, atlas: Atlas64, tint: int = None, rot=None, origin=None):
    uv = atlas.uv_of(tile)
    faces = {}
    for fname in ("north", "east", "south", "west", "up", "down"):
        fd = {"uv": uv, "texture": "#0"}
        if tint is not None:
            fd["tintindex"] = tint
        faces[fname] = fd
    el = {
        "name": name,
        "from": [round(v, 3) for v in frm],
        "to": [round(v, 3) for v in to],
        "faces": faces,
    }
    if rot is not None and any(abs(a) > 1e-4 for a in rot):
        el["rotation"] = {
            "angle": round(rot[0], 3),
            "axis": rot[1],
            "origin": [round(v, 3) for v in (origin if origin else [8, 8, 8])],
        }
    return el


def build_ganzua_choro():
    os.makedirs(SRC_DIR, exist_ok=True)
    os.makedirs(RP_MOD, exist_ok=True)
    os.makedirs(RP_TEX, exist_ok=True)
    os.makedirs(RP_ICO, exist_ok=True)

    # Palette (ZERO #000000!)
    ST_O = hx("#232830"); ST_S = hx("#4B5563"); ST_B = hx("#7C8899"); ST_L = hx("#B4C0D0"); ST_H = hx("#E6EEF7")
    BR_O = hx("#472C0C"); BR_S = hx("#8B5B17"); BR_B = hx("#CFA02E"); BR_L = hx("#F0CA5E"); BR_H = hx("#FFF0AD")
    DK_O = hx("#1E191B"); DK_S = hx("#33292D"); DK_B = hx("#4D3B40"); DK_L = hx("#695259")
    RD_B = hx("#9C2F38")

    atlas = Atlas64("#1B1A1F")
    atlas.add_tile("steel_v", 0, 0, paint_metal(ST_O, ST_S, ST_B, ST_L, ST_H, seamless_v=True))
    atlas.add_tile("steel",   1, 0, paint_metal(ST_O, ST_S, ST_B, ST_L, ST_H, seamless_v=False))
    atlas.add_tile("brass",   2, 0, paint_metal(BR_O, BR_S, BR_B, BR_L, BR_H, seamless_v=False))
    atlas.add_tile("grip",    3, 0, paint_grip(DK_O, DK_S, DK_B, DK_L, BR_B))
    atlas.add_tile("band_r",  4, 0, paint_grip(DK_O, hx("#6B1E24"), RD_B, hx("#C94A54"), BR_L))
    audit_img(atlas.img, "ganzua_choro_3d.png")

    # 3D Model: Hooked steel lockpick + wrapped handle + gold collar + clipped L-tension wrench
    elements = [
        # Main Lockpick handle (wrapped dark leather + gold pommel ring + red stealth band)
        make_box("pommel_cap",   [7.35, 2.0, 7.35], [8.65, 2.8, 8.65], "brass", atlas, tint=0),
        make_box("pommel_ring",  [7.6,  1.2, 7.6],  [8.4,  2.1, 8.4],  "steel", atlas, tint=0),
        make_box("handle_bot",   [7.4,  2.8, 7.4],  [8.6,  5.0, 8.6],  "grip",  atlas),
        make_box("handle_band",  [7.35, 5.0, 7.35], [8.65, 5.8, 8.65], "band_r", atlas),
        make_box("handle_top",   [7.4,  5.8, 7.4],  [8.6,  7.8, 8.6],  "grip",  atlas),
        make_box("collar_low",   [7.2,  7.8, 7.2],  [8.8,  8.5, 8.8],  "brass", atlas, tint=0),
        make_box("collar_top",   [7.45, 8.5, 7.45], [8.55, 9.2, 8.55], "steel", atlas, tint=0),

        # Slim pick shaft rising straight up
        make_box("shaft_low",    [7.72, 9.2,  7.65], [8.28, 12.6, 8.2],  "steel_v", atlas, tint=0),
        make_box("shaft_mid",    [7.76, 12.4, 7.6],  [8.24, 15.0, 8.05], "steel_v", atlas, tint=0),
        # Signature curved hook tip (points forward -Z)
        make_box("hook_bend",    [7.78, 14.6, 6.7],  [8.22, 15.4, 7.95], "steel", atlas, tint=0,
                 rot=(22.5, "x", [8.0, 14.9, 7.7])),
        make_box("hook_tip",     [7.82, 15.3, 5.8],  [8.18, 16.0, 6.9],  "steel", atlas, tint=0,
                 rot=(45.0, "x", [8.0, 15.3, 6.8])),
        make_box("hook_tooth",   [7.84, 14.3, 5.65], [8.16, 15.4, 6.25], "brass", atlas, tint=0),

        # Companion L-shaped tension wrench strapped beside the grip
        make_box("wrench_clip",  [8.5,  6.2, 7.6],  [9.3,  7.2, 8.5],  "brass", atlas, tint=0),
        make_box("wrench_stem",  [9.05, 4.0, 7.75], [9.45, 11.4, 8.3], "steel_v", atlas, tint=0),
        make_box("wrench_knee",  [9.05, 10.9, 6.7], [9.45, 11.55, 8.3], "steel", atlas, tint=0),
        make_box("wrench_foot",  [9.05, 10.9, 6.2], [9.45, 11.55, 6.8], "brass", atlas, tint=0),

        # Small decorative brass key-ring loop dangling at pommel
        make_box("ring_l",       [7.15, 0.7, 7.85], [7.45, 1.5, 8.15], "brass", atlas, tint=0),
        make_box("ring_r",       [8.55, 0.7, 7.85], [8.85, 1.5, 8.15], "brass", atlas, tint=0),
        make_box("ring_b",       [7.25, 0.45, 7.85],[8.75, 0.75, 8.15],"brass", atlas, tint=0),
    ]

    model_json = {
        "credit": "Chicha tu Minecraft — ctm:ganzua_choro 3D (Vanilla+ CraftEngine + Core Shader)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/weapons/ganzua_choro_3d",
            "particle": "ctm:item/weapons/ganzua_choro_3d",
        },
        "elements": elements,
        "display": {
            "thirdperson_righthand": {"rotation": [12, 0, 0],   "translation": [0, 3.0, 0.8],    "scale": [0.85, 0.85, 0.85]},
            "thirdperson_lefthand":  {"rotation": [12, 0, 0],   "translation": [0, 3.0, 0.8],    "scale": [0.85, 0.85, 0.85]},
            "firstperson_righthand": {"rotation": [6, 22, -12], "translation": [1.8, 2.2, -0.4], "scale": [0.75, 0.75, 0.75]},
            "firstperson_lefthand":  {"rotation": [6, -22, 12], "translation": [1.8, 2.2, -0.4], "scale": [0.75, 0.75, 0.75]},
            "ground":                {"rotation": [0, 0, 45],   "translation": [0, 3.8, 0],      "scale": [0.65, 0.65, 0.65]},
            "gui":                   {"rotation": [0, 90, -45], "translation": [0, -0.5, 0],     "scale": [0.85, 0.85, 0.85]},
            "head":                  {"rotation": [0, 90, 0],   "translation": [0, 12.0, 0],     "scale": [0.80, 0.80, 0.80]},
            "fixed":                 {"rotation": [0, -90, 45], "translation": [0, -0.5, 0],     "scale": [0.90, 0.90, 0.90]},
        },
    }

    # Save 3D model + atlas (source + production)
    for tp in (f"{SRC_DIR}/ganzua_choro_3d.png", f"{RP_TEX}/ganzua_choro_3d.png"):
        atlas.img.save(tp)
    for mp in (f"{SRC_DIR}/ganzua_choro_3d.json", f"{RP_MOD}/ganzua_choro_3d.json"):
        with open(mp, "w", encoding="utf-8") as f:
            json.dump(model_json, f, indent=2)

    # Crisp 16x16 Vanilla+ 2D Inventory Icon (curved pick + brass collar + L tension wrench)
    palette = {
        "o": "#232830",  # dark steel outline
        "s": "#7C8899",  # steel mid
        "l": "#C7D2E0",  # steel light
        "w": "#EFF4FA",  # steel gleam
        "g": "#CFA02E",  # brass gold
        "y": "#F2CF66",  # brass gleam
        "b": "#6B4214",  # brass shadow
        "d": "#3A2C30",  # dark leather grip
        "m": "#5E484F",  # grip mid
        "r": "#B53844",  # crimson wrap band
    }
    grid = [
        "........oo......",
        ".......oowlo....",
        "......ool.ogoo..",
        "......oo..oybo..",
        ".....oow..o..o..",
        ".....olo..o.....",
        "....ool..oo.....",
        "....os..oslo....",
        "...og...os..o...",
        "..oyg..oso..o...",
        "..obm.ogso..o...",
        ".odrm.oybo..o...",
        ".odm...o...oo...",
        "odmo......oyo...",
        "obgo......obo...",
        ".oo........o....",
    ]
    assert len(grid) == 16 and all(len(r) == 16 for r in grid)
    ico = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = ico.load()
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hx(palette[ch])
    audit_img(ico, "ganzua_choro.png")
    ico.save(f"{SRC_DIR}/ganzua_choro_icon.png")
    ico.save(f"{RP_ICO}/ganzua_choro.png")
    print(f"[ITEM QA PASS] ctm:ganzua_choro | cubes={len(elements)} | 64x64 atlas + 16x16 icon")


if __name__ == "__main__":
    build_ganzua_choro()
