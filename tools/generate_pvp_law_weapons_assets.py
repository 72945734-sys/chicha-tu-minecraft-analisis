#!/usr/bin/env python3
"""
Chicha tu Minecraft — PvP & Law Weapons Hybrid 2D + 3D Asset Builder

Generates for each of:
  - ctm:daga_asesino       (Assassin's Dagger: dark obsidian steel blade, crimson fuller, brass guard)
  - ctm:san_martin_rondero (Andean Rondero Whip: algarrobo handle, aguayo band, braided leather + 3 tails)
  - ctm:macana_policia     (Police Tonfa: matte tactical body, steel collars, side handle, police band)

Each asset produces:
  1. 64x64 pixel-art atlas (<name>_3d.png, ZERO #000000, binary alpha {0,255})
  2. Java Block/Item 3D handheld model (<name>_3d.json, valid MC angles, coords in [-16, 32])
  3. Crisp 16x16 Vanilla+ 2D inventory sprite (<name>.png)

Writes master sources to assets-source/07_ARMAS_Y_HERRAMIENTAS/<name>/
and deploys copies to server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/.
"""

import json
import os
from typing import Dict, List, Tuple
from PIL import Image, ImageDraw

ROOT = str(__import__("pathlib").Path(__file__).resolve().parent.parent)
SRC_BASE = f"{ROOT}/assets-source/07_ARMAS_Y_HERRAMIENTAS"
RP_MOD = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/models/item/weapons"
RP_TEX = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item/weapons"
RP_ICO = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item"

VALID_ANGLES = {-45.0, -22.5, 0.0, 22.5, 45.0}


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
        return [
            round(tx * 2.0 + 0.05, 3),
            round(ty * 2.0 + 0.05, 3),
            round((tx + tw) * 2.0 - 0.05, 3),
            round((ty + th) * 2.0 - 0.05, 3),
        ]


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


def paint_wood(c_out, c_dark, c_mid, c_hi):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_mid)
        for x in range(w):
            if x % 3 == 0:
                d.line([(x0 + x, y0), (x0 + x, y0 + h - 1)], fill=c_dark)
            elif x == 2 or x == 5:
                d.line([(x0 + x, y0), (x0 + x, y0 + h - 1)], fill=c_hi)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_out)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
    return fn


def paint_aguayo(c_red, c_gold, c_blue, c_dark):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        rows = [c_dark, c_red, c_gold, c_blue, c_blue, c_gold, c_red, c_dark]
        for y in range(h):
            col = rows[y % len(rows)]
            d.line([(x0, y0 + y), (x0 + w - 1, y0 + y)], fill=col)
        for x in range(0, w, 2):
            d.point((x0 + x, y0 + 3), fill=c_gold)
            d.point((x0 + x, y0 + 4), fill=c_red)
    return fn


def paint_braided_leather(c_out, c_dark, c_mid, c_hi):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_mid)
        for y in range(h):
            for x in range(w):
                if (x + y) % 3 == 0:
                    d.point((x0 + x, y0 + y), fill=c_dark)
                elif (x - y) % 4 == 0:
                    d.point((x0 + x, y0 + y), fill=c_hi)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_out)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
    return fn


def paint_emissive(c_edge, c_mid, c_core):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_edge)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=c_mid)
        d.line([(x0 + w // 2 - 1, y0 + 1), (x0 + w // 2 - 1, y0 + h - 2)], fill=c_core)
        d.line([(x0 + w // 2, y0 + 1), (x0 + w // 2, y0 + h - 2)], fill=c_core)
    return fn


def make_box(name: str, frm, to, tile: str, atlas: Atlas64, tint: int = None, rot=None, origin=None):
    for c in list(frm) + list(to):
        assert -16.0 <= c <= 32.0, f"Coord {c} out of MC bounds [-16,32] in {name}"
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
    if rot is not None and abs(rot[0]) > 1e-4:
        angle = float(rot[0])
        assert angle in VALID_ANGLES, f"Invalid MC rotation angle {angle} in {name}"
        el["rotation"] = {
            "angle": angle,
            "axis": rot[1],
            "origin": [round(v, 3) for v in (origin if origin else [8, 8, 8])],
        }
    return el


def save_icon(name: str, grid: List[str], palette: Dict[str, str], src_dir: str):
    assert len(grid) == 16 and all(len(r) == 16 for r in grid), f"Icon {name} must be 16x16"
    ico = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = ico.load()
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hx(palette[ch])
    audit_img(ico, f"{name}.png")
    ico.save(f"{src_dir}/{name}_icon.png")
    ico.save(f"{RP_ICO}/{name}.png")


def save_asset(name: str, atlas: Atlas64, elements: List[dict], display: dict, grid: List[str], palette: Dict[str, str]):
    src_dir = f"{SRC_BASE}/{name}"
    os.makedirs(src_dir, exist_ok=True)
    os.makedirs(RP_MOD, exist_ok=True)
    os.makedirs(RP_TEX, exist_ok=True)
    os.makedirs(RP_ICO, exist_ok=True)

    audit_img(atlas.img, f"{name}_3d.png")
    model_json = {
        "credit": f"Chicha tu Minecraft — ctm:{name} 3D (Vanilla+ CraftEngine + Core Shader)",
        "texture_size": [64, 64],
        "textures": {
            "0": f"ctm:item/weapons/{name}_3d",
            "particle": f"ctm:item/weapons/{name}_3d",
        },
        "elements": elements,
        "display": display,
    }
    for tp in (f"{src_dir}/{name}_3d.png", f"{RP_TEX}/{name}_3d.png"):
        atlas.img.save(tp)
    for mp in (f"{src_dir}/{name}_3d.json", f"{RP_MOD}/{name}_3d.json"):
        with open(mp, "w", encoding="utf-8") as f:
            json.dump(model_json, f, indent=2)
    save_icon(name, grid, palette, src_dir)
    print(f"[ITEM QA PASS] ctm:{name} | cubes={len(elements)} | 64x64 atlas + 16x16 icon")


def build_daga_asesino():
    # Obsidian dark steel + crimson blood fuller + antique dark brass guard
    OB_O = hx("#14151C"); OB_S = hx("#282C3A"); OB_B = hx("#434A5E"); OB_L = hx("#758099"); OB_H = hx("#B8C4DB")
    BR_O = hx("#3E280E"); BR_S = hx("#734C1A"); BR_B = hx("#B5812B"); BR_L = hx("#E3B452"); BR_H = hx("#FFE89E")
    DK_O = hx("#1A1316"); DK_S = hx("#2F2026"); DK_B = hx("#4A313B"); DK_L = hx("#694654")
    RD_E = hx("#7A1620"); RD_M = hx("#D62839"); RD_C = hx("#FF6B73")

    atlas = Atlas64("#18141A")
    atlas.add_tile("blade_v", 0, 0, paint_metal(OB_O, OB_S, OB_B, OB_L, OB_H, seamless_v=True))
    atlas.add_tile("blade",   1, 0, paint_metal(OB_O, OB_S, OB_B, OB_L, OB_H, seamless_v=False))
    atlas.add_tile("brass",   2, 0, paint_metal(BR_O, BR_S, BR_B, BR_L, BR_H, seamless_v=False))
    atlas.add_tile("grip",    3, 0, paint_grip(DK_O, DK_S, DK_B, DK_L, RD_M))
    atlas.add_tile("crimson", 4, 0, paint_emissive(RD_E, RD_M, RD_C))
    atlas.add_tile("band_r",  5, 0, paint_grip(DK_O, RD_E, RD_M, hx("#E85D6A"), BR_L))

    elements = [
        # Pommel spike + ring
        make_box("pommel_spike", [7.65, 0.3, 7.65], [8.35, 1.3, 8.35], "blade", atlas, tint=0),
        make_box("pommel_cap",   [7.2,  1.2, 7.2],  [8.8,  2.1, 8.8],  "brass", atlas, tint=0),
        make_box("pommel_gem",   [7.6,  1.35, 7.1], [8.4,  1.95, 8.9], "crimson", atlas, tint=1),
        # Leather wrapped grip with crimson band
        make_box("grip_bot",     [7.4,  2.1, 7.4],  [8.6,  4.1, 8.6],  "grip", atlas),
        make_box("grip_band",    [7.32, 4.1, 7.32], [8.68, 4.9, 8.68], "band_r", atlas),
        make_box("grip_top",     [7.4,  4.9, 7.4],  [8.6,  6.7, 8.6],  "grip", atlas),
        # Crossguard (swept assassin brass wings)
        make_box("guard_center", [7.0,  6.6, 7.1],  [9.0,  7.6, 8.9],  "brass", atlas, tint=0),
        make_box("guard_l",      [7.3,  6.75, 5.1], [8.7,  7.45, 7.2], "brass", atlas, tint=0,
                 rot=(22.5, "x", [8.0, 7.1, 7.2])),
        make_box("guard_r",      [7.3,  6.75, 8.8], [8.7,  7.45, 10.9],"brass", atlas, tint=0,
                 rot=(-22.5, "x", [8.0, 7.1, 8.8])),
        make_box("guard_pin_l",  [7.45, 7.1, 4.8],  [8.55, 7.85, 5.4], "blade", atlas, tint=0),
        make_box("guard_pin_r",  [7.45, 7.1, 10.6], [8.55, 7.85, 11.2],"blade", atlas, tint=0),
        # Curved obsidian steel blade with glowing crimson blood fuller
        make_box("blade_base",   [7.62, 7.6, 6.7],  [8.38, 11.2, 9.3], "blade_v", atlas, tint=0),
        make_box("fuller_low",   [7.52, 8.0, 7.6],  [8.48, 11.0, 8.4], "crimson", atlas, tint=1),
        make_box("blade_mid",    [7.66, 11.0, 6.9], [8.34, 14.4, 9.0], "blade_v", atlas, tint=0,
                 rot=(22.5, "x", [8.0, 11.0, 8.0])),
        make_box("fuller_mid",   [7.58, 11.2, 7.65],[8.42, 14.0, 8.35],"crimson", atlas, tint=1,
                 rot=(22.5, "x", [8.0, 11.0, 8.0])),
        make_box("blade_curve",  [7.72, 13.8, 7.3], [8.28, 16.8, 9.1], "blade", atlas, tint=0,
                 rot=(22.5, "x", [8.0, 13.8, 8.2])),
        make_box("blade_tip",    [7.78, 16.3, 8.1], [8.22, 18.6, 9.3], "blade", atlas, tint=0,
                 rot=(45.0, "x", [8.0, 16.3, 8.6])),
        make_box("blade_tooth",  [7.78, 12.1, 6.2], [8.22, 13.3, 7.2], "brass", atlas, tint=0,
                 rot=(22.5, "x", [8.0, 12.5, 6.8])),
    ]

    display = {
        "thirdperson_righthand": {"rotation": [0, -90, 55],  "translation": [0, 3.8, 0.5],    "scale": [0.85, 0.85, 0.85]},
        "thirdperson_lefthand":  {"rotation": [0, 90, -55],  "translation": [0, 3.8, 0.5],    "scale": [0.85, 0.85, 0.85]},
        "firstperson_righthand": {"rotation": [0, -90, 25],  "translation": [1.5, 3.2, 0.8],  "scale": [0.78, 0.78, 0.78]},
        "firstperson_lefthand":  {"rotation": [0, 90, -25],  "translation": [1.5, 3.2, 0.8],  "scale": [0.78, 0.78, 0.78]},
        "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.0, 0],      "scale": [0.65, 0.65, 0.65]},
        "gui":                   {"rotation": [0, 90, -45],  "translation": [-0.5, -0.5, 0],  "scale": [0.80, 0.80, 0.80]},
        "head":                  {"rotation": [0, 90, 0],    "translation": [0, 13.0, 0],     "scale": [0.80, 0.80, 0.80]},
        "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -0.5, 0],     "scale": [0.88, 0.88, 0.88]},
    }

    palette = {
        "o": "#14151C",
        "s": "#434A5E",
        "l": "#8A95B0",
        "w": "#D3DCED",
        "r": "#D62839",
        "p": "#FF6B73",
        "g": "#B5812B",
        "y": "#F0C869",
        "d": "#2F2026",
        "m": "#5E3E4B",
    }
    grid = [
        ".............oo.",
        "............owo.",
        "...........owlo.",
        "..........olpro.",
        ".........olpro..",
        "........ospro...",
        ".......ospro....",
        "......ospro.....",
        "...oo.osro......",
        "...oyosgo.......",
        "....oyyo........",
        "...odgoyo.......",
        "..odm..oo.......",
        ".odmo...........",
        "ogro............",
        ".oo.............",
    ]
    save_asset("daga_asesino", atlas, elements, display, grid, palette)


def build_san_martin_rondero():
    # Algarrobo wood handle + aguayo Andean woven band + brass ferrule + braided dark leather 3-tail whip
    WD_O = hx("#2B1A10"); WD_D = hx("#4A2D1B"); WD_M = hx("#75482B"); WD_H = hx("#A66C44")
    BR_O = hx("#472C0C"); BR_S = hx("#8B5B17"); BR_B = hx("#CFA02E"); BR_L = hx("#F0CA5E"); BR_H = hx("#FFF0AD")
    LT_O = hx("#1E1512"); LT_D = hx("#36231C"); LT_M = hx("#57382C"); LT_H = hx("#7D5443")
    AG_R = hx("#C9323B"); AG_G = hx("#F2C249"); AG_B = hx("#2A6DB0"); AG_D = hx("#2B1B24")

    atlas = Atlas64("#1F1916")
    atlas.add_tile("wood",    0, 0, paint_wood(WD_O, WD_D, WD_M, WD_H))
    atlas.add_tile("aguayo",  1, 0, paint_aguayo(AG_R, AG_G, AG_B, AG_D))
    atlas.add_tile("brass",   2, 0, paint_metal(BR_O, BR_S, BR_B, BR_L, BR_H, seamless_v=False))
    atlas.add_tile("leather", 3, 0, paint_braided_leather(LT_O, LT_D, LT_M, LT_H))

    elements = [
        # Algarrobo wooden handle + pommel + Andean aguayo wrap
        make_box("pommel_cap",   [7.2,  1.2, 7.2],  [8.8,  2.1, 8.8],  "brass", atlas, tint=0),
        make_box("wrist_loop_l", [7.1,  0.4, 7.8],  [7.4,  1.3, 8.2],  "leather", atlas),
        make_box("wrist_loop_r", [8.6,  0.4, 7.8],  [8.9,  1.3, 8.2],  "leather", atlas),
        make_box("wrist_loop_b", [7.2,  0.15, 7.8], [8.8,  0.5, 8.2],  "leather", atlas),
        make_box("handle_bot",   [7.3,  2.1, 7.3],  [8.7,  4.8, 8.7],  "wood", atlas),
        make_box("aguayo_band",  [7.18, 4.8, 7.18], [8.82, 6.2, 8.82], "aguayo", atlas),
        make_box("handle_top",   [7.3,  6.2, 7.3],  [8.7,  8.6, 8.7],  "wood", atlas),
        make_box("ferrule_mid",  [7.15, 8.6, 7.15], [8.85, 9.5, 8.85], "brass", atlas, tint=0),
        make_box("ferrule_ring", [7.35, 9.5, 7.35], [8.65, 10.1, 8.65],"brass", atlas, tint=0),
        # Thick braided leather core curving forward
        make_box("braid_1",      [7.45, 10.0, 7.45],[8.55, 12.8, 8.55],"leather", atlas),
        make_box("braid_knot1",  [7.32, 12.4, 7.32],[8.68, 13.0, 8.68],"brass", atlas, tint=0),
        make_box("braid_2",      [7.5,  12.8, 7.2], [8.5,  15.6, 8.2], "leather", atlas,
                 rot=(22.5, "x", [8.0, 12.8, 7.8])),
        make_box("braid_knot2",  [7.38, 15.2, 6.2], [8.62, 15.85, 7.45],"aguayo", atlas),
        # Classic 3-tail San Martín whip split!
        make_box("tail_c1",      [7.72, 15.5, 6.1], [8.28, 19.2, 6.7], "leather", atlas,
                 rot=(22.5, "x", [8.0, 15.5, 6.6])),
        make_box("tail_c_tip",   [7.68, 18.6, 4.7], [8.32, 19.4, 5.4], "brass", atlas, tint=0),
        make_box("tail_l1",      [6.95, 15.4, 6.15],[7.48, 18.6, 6.7], "leather", atlas,
                 rot=(22.5, "z", [7.4, 15.5, 6.4])),
        make_box("tail_l_tip",   [5.65, 18.2, 6.12],[6.28, 18.9, 6.72],"brass", atlas, tint=0),
        make_box("tail_r1",      [8.52, 15.4, 6.15],[9.05, 18.6, 6.7], "leather", atlas,
                 rot=(-22.5, "z", [8.6, 15.5, 6.4])),
        make_box("tail_r_tip",   [9.72, 18.2, 6.12],[10.35, 18.9, 6.72],"brass", atlas, tint=0),
    ]

    display = {
        "thirdperson_righthand": {"rotation": [14, 0, 0],    "translation": [0, 3.2, 0.8],    "scale": [0.88, 0.88, 0.88]},
        "thirdperson_lefthand":  {"rotation": [14, 0, 0],    "translation": [0, 3.2, 0.8],    "scale": [0.88, 0.88, 0.88]},
        "firstperson_righthand": {"rotation": [10, 20, -10], "translation": [1.8, 2.5, -0.3], "scale": [0.76, 0.76, 0.76]},
        "firstperson_lefthand":  {"rotation": [10, -20, 10], "translation": [1.8, 2.5, -0.3], "scale": [0.76, 0.76, 0.76]},
        "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.0, 0],      "scale": [0.65, 0.65, 0.65]},
        "gui":                   {"rotation": [0, 90, -45],  "translation": [0, -0.5, 0],     "scale": [0.78, 0.78, 0.78]},
        "head":                  {"rotation": [0, 90, 0],    "translation": [0, 13.0, 0],     "scale": [0.80, 0.80, 0.80]},
        "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -0.5, 0],     "scale": [0.88, 0.88, 0.88]},
    }

    palette = {
        "o": "#1E1512",
        "d": "#4A2D1B",
        "m": "#75482B",
        "h": "#A66C44",
        "l": "#57382C",
        "k": "#7D5443",
        "g": "#CFA02E",
        "y": "#F0CA5E",
        "r": "#C9323B",
        "b": "#2A6DB0",
    }
    grid = [
        "...........oyo..",
        "..........olko..",
        ".......oyo.olo..",
        "......olko..lo..",
        ".....olo.olko...",
        "....o.o.olyo.o..",
        "........o.o.ogo.",
        "........olko..o.",
        ".......olgo.....",
        "......orbo......",
        ".....oggo.......",
        "....ohmo........",
        "...odmo.........",
        "..orbo..........",
        ".odmo...........",
        "oggo............",
    ]
    save_asset("san_martin_rondero", atlas, elements, display, grid, palette)


def build_macana_policia():
    # Tactical dark polymer tonfa + brushed steel collars + police sky-blue/gold badge band
    PL_O = hx("#161A22"); PL_S = hx("#28303D"); PL_B = hx("#3E495C"); PL_L = hx("#5C6B85"); PL_H = hx("#8394B2")
    ST_O = hx("#232830"); ST_S = hx("#4B5563"); ST_B = hx("#7C8899"); ST_L = hx("#B4C0D0"); ST_H = hx("#E6EEF7")
    DK_O = hx("#171A21"); DK_D = hx("#262C38"); DK_M = hx("#394252"); DK_H = hx("#505C73")
    BL_E = hx("#1E5A8A"); BL_M = hx("#38BDF8"); BL_C = hx("#BAE6FD")
    GD_B = hx("#EAB308")

    atlas = Atlas64("#161B24")
    atlas.add_tile("polymer", 0, 0, paint_metal(PL_O, PL_S, PL_B, PL_L, PL_H, seamless_v=True))
    atlas.add_tile("steel",   1, 0, paint_metal(ST_O, ST_S, ST_B, ST_L, ST_H, seamless_v=False))
    atlas.add_tile("grip",    2, 0, paint_grip(DK_O, DK_D, DK_M, DK_H, BL_M))
    atlas.add_tile("badge",   3, 0, paint_emissive(BL_E, BL_M, BL_C))
    atlas.add_tile("band_b",  4, 0, paint_grip(DK_O, BL_E, BL_M, BL_C, GD_B))

    elements = [
        # Rear butt cap + steel collar
        make_box("butt_cap",     [7.05, 1.5, 7.05], [8.95, 2.3, 8.95], "steel", atlas, tint=0),
        make_box("rear_shaft",   [7.2,  2.3, 7.2],  [8.8,  5.6, 8.8],  "grip", atlas),
        # Central T-junction hub with police blue/gold insignia band
        make_box("hub_ring_bot", [7.0,  5.6, 7.0],  [9.0,  6.3, 9.0],  "steel", atlas, tint=0),
        make_box("hub_core",     [7.08, 6.3, 7.08], [8.92, 7.8, 8.92], "band_b", atlas),
        make_box("hub_ring_top", [7.0,  7.8, 7.0],  [9.0,  8.5, 9.0],  "steel", atlas, tint=0),
        # Perpendicular tonfa side handle (extends toward -Z)
        make_box("side_collar",  [7.35, 6.45, 5.9], [8.65, 7.65, 7.1], "steel", atlas, tint=0),
        make_box("side_grip",    [7.4,  6.5,  3.1], [8.6,  7.6,  6.0], "grip", atlas),
        make_box("side_cap",     [7.2,  6.3,  2.2], [8.8,  7.8,  3.2], "steel", atlas, tint=0),
        # Main long tactical baton shaft rising straight up
        make_box("shaft_low",    [7.25, 8.5,  7.25],[8.75, 13.0, 8.75],"polymer", atlas),
        make_box("badge_stripe", [7.18, 12.8, 7.18],[8.82, 13.6, 8.82],"badge", atlas, tint=1),
        make_box("shaft_mid",    [7.28, 13.6, 7.28],[8.72, 17.6, 8.72],"polymer", atlas),
        # Reinforced steel impact tip + dome cap
        make_box("tip_collar",   [7.15, 17.5, 7.15],[8.85, 18.6, 8.85],"steel", atlas, tint=0),
        make_box("tip_cap",      [7.38, 18.6, 7.38],[8.62, 19.3, 8.62],"polymer", atlas),
        # Subtle steel knuckle rail along front side
        make_box("rail_clip",    [7.72, 9.4,  6.95],[8.28, 12.0, 7.3], "steel", atlas, tint=0),
    ]

    display = {
        "thirdperson_righthand": {"rotation": [6, 0, 0],     "translation": [0, 3.0, 0.4],    "scale": [0.85, 0.85, 0.85]},
        "thirdperson_lefthand":  {"rotation": [6, 0, 0],     "translation": [0, 3.0, 0.4],    "scale": [0.85, 0.85, 0.85]},
        "firstperson_righthand": {"rotation": [4, 18, -10],  "translation": [1.6, 2.5, -0.3], "scale": [0.76, 0.76, 0.76]},
        "firstperson_lefthand":  {"rotation": [4, -18, 10],  "translation": [1.6, 2.5, -0.3], "scale": [0.76, 0.76, 0.76]},
        "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.0, 0],      "scale": [0.65, 0.65, 0.65]},
        "gui":                   {"rotation": [0, 90, -45],  "translation": [0, -0.5, 0],     "scale": [0.78, 0.78, 0.78]},
        "head":                  {"rotation": [0, 90, 0],    "translation": [0, 13.0, 0],     "scale": [0.80, 0.80, 0.80]},
        "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -0.5, 0],     "scale": [0.88, 0.88, 0.88]},
    }

    palette = {
        "o": "#161A22",
        "d": "#28303D",
        "m": "#4B5563",
        "l": "#9AA8BD",
        "w": "#E6EEF7",
        "b": "#38BDF8",
        "c": "#BAE6FD",
        "y": "#EAB308",
    }
    grid = [
        ".............oo.",
        "............owo.",
        "...........olwo.",
        "..........odmo..",
        ".........odmo...",
        "........obco....",
        ".......obco.....",
        "......odmo......",
        ".....odmo.......",
        "..oo.omo........",
        ".olwoyo.........",
        ".omobyoo........",
        "..oo.omo........",
        "....odmo........",
        "...odlo.........",
        "..oowo..........",
    ]
    save_asset("macana_policia", atlas, elements, display, grid, palette)


if __name__ == "__main__":
    build_daga_asesino()
    build_san_martin_rondero()
    build_macana_policia()
