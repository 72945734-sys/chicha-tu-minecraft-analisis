#!/usr/bin/env python3
"""
Chicha tu Minecraft — Sorcery Phase 1 / 1.5 Asset Generator (SPEC_SORCERY §6.1 & Vanilla+ 3D Pipeline)

Generates:
  1. 10 crisp 256x256 pure-white (#FFFFFF) alpha magic circle PNGs + tinted quad item JSONs
  2. Sculpted Vanilla+ 3D models (Atlas64, ZERO #000000, binary alpha) + 2D icons for:
       - ctm:algarrobo_wand
       - ctm:copper_amethyst_wand
       - ctm:grimoire_apprentice
  3. 3D block models + item models for:
       - ctm:runic_loom
       - ctm:transmutation_table
  4. Hand-crafted 32x32 carved runestone tablets with 30 unique glowing glyphs (ZERO #000000, binary alpha)
     + 16x16 icons for reagents, potions, scrolls + 3x QA contact sheet.
"""

import json
import math
from pathlib import Path
from typing import Dict, List, Tuple
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RP_ASSETS = ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm"
TEX_CIRCLES = RP_ASSETS / "textures/item/magic_circles"
MOD_CIRCLES = RP_ASSETS / "models/item/magic_circles"
TEX_SORC = RP_ASSETS / "textures/item/sorcery"
MOD_SORC = RP_ASSETS / "models/item/sorcery"
MOD_WEAP = RP_ASSETS / "models/item/weapons"
TEX_WEAP = RP_ASSETS / "textures/item/weapons"
MOD_BLK = RP_ASSETS / "models/block/sorcery"
TEX_BLK = RP_ASSETS / "textures/block/sorcery"
QA_PATH = Path("/home/elfr8d/.gemini/antigravity/brain/f0ceeac4-eea7-4a88-99ae-955be28d540b/scratch/sorcery_runes_qa.png")

for d in (TEX_CIRCLES, MOD_CIRCLES, TEX_SORC, MOD_SORC, MOD_WEAP, TEX_WEAP, MOD_BLK, TEX_BLK):
    d.mkdir(parents=True, exist_ok=True)


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    assert not (r == 0 and g == 0 and b == 0), "Pure #000000 is strictly forbidden!"
    return (r, g, b, 255)


def audit_binary_no_black(img: Image.Image, label: str):
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            assert a in (0, 255), f"Non-binary alpha {a} in {label} at ({x},{y})"
            assert not (a == 255 and r == 0 and g == 0 and b == 0), f"Pure #000000 in {label} at ({x},{y})"


# ==============================================================================
# 1. MAGIC CIRCLES (10x 256x256 pure white + alpha)
# ==============================================================================

def draw_ring(d: ImageDraw.ImageDraw, cx, cy, r, width):
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=(255, 255, 255, 255), width=width)


def draw_poly(d: ImageDraw.ImageDraw, cx, cy, r, sides, rot_deg, width):
    pts = []
    for i in range(sides):
        a = math.radians(rot_deg + i * 360.0 / sides)
        pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
    d.polygon(pts, outline=(255, 255, 255, 255), width=width)


def draw_ticks(d: ImageDraw.ImageDraw, cx, cy, r0, r1, count, width, rot_deg=0.0):
    for i in range(count):
        a = math.radians(rot_deg + i * 360.0 / count)
        d.line([
            (cx + math.cos(a) * r0, cy + math.sin(a) * r0),
            (cx + math.cos(a) * r1, cy + math.sin(a) * r1),
        ], fill=(255, 255, 255, 255), width=width)


def make_circle_png(pattern: str):
    size = 256
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cx = cy = 128

    if pattern == "fire":
        draw_ring(d, cx, cy, 118, 5)
        draw_ring(d, cx, cy, 102, 3)
        draw_poly(d, cx, cy, 102, 3, -90, 5)
        draw_poly(d, cx, cy, 102, 3, 90, 4)
        for i in range(12):
            a = math.radians(i * 30)
            a1 = math.radians(i * 30 - 6)
            a2 = math.radians(i * 30 + 6)
            d.polygon([
                (cx + math.cos(a) * 124, cy + math.sin(a) * 124),
                (cx + math.cos(a1) * 102, cy + math.sin(a1) * 102),
                (cx + math.cos(a2) * 102, cy + math.sin(a2) * 102),
            ], fill=(255, 255, 255, 220))
        draw_ring(d, cx, cy, 42, 3)
    elif pattern == "ice":
        draw_ring(d, cx, cy, 116, 4)
        draw_poly(d, cx, cy, 108, 6, 0, 4)
        draw_poly(d, cx, cy, 82, 6, 30, 3)
        for i in range(6):
            a = math.radians(i * 60)
            d.line([(cx, cy), (cx + math.cos(a) * 120, cy + math.sin(a) * 120)], fill=(255, 255, 255, 255), width=4)
            bx, by = cx + math.cos(a) * 76, cy + math.sin(a) * 76
            for da in (-45, 45):
                ba = a + math.radians(da)
                d.line([(bx, by), (bx + math.cos(ba) * 26, by + math.sin(ba) * 26)], fill=(255, 255, 255, 240), width=3)
    elif pattern == "lightning":
        draw_ring(d, cx, cy, 118, 4)
        draw_ring(d, cx, cy, 84, 3)
        pts = []
        for i in range(24):
            a = math.radians(i * 15)
            r = 114 if i % 2 == 0 else 92
            pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
        d.polygon(pts, outline=(255, 255, 255, 255), width=4)
        draw_poly(d, cx, cy, 82, 4, 0, 4)
        draw_poly(d, cx, cy, 82, 4, 45, 4)
    elif pattern == "life":
        draw_ring(d, cx, cy, 116, 4)
        draw_ring(d, cx, cy, 98, 2)
        for i in range(8):
            a = math.radians(i * 45)
            px, py = cx + math.cos(a) * 66, cy + math.sin(a) * 66
            d.ellipse([px - 28, py - 28, px + 28, py + 28], outline=(255, 255, 255, 240), width=3)
            nx, ny = cx + math.cos(a) * 107, cy + math.sin(a) * 107
            d.ellipse([nx - 5, ny - 5, nx + 5, ny + 5], fill=(255, 255, 255, 255))
        draw_ring(d, cx, cy, 34, 4)
    elif pattern == "umbra":
        draw_ring(d, cx, cy, 118, 5)
        draw_ring(d, cx, cy, 96, 2)
        draw_poly(d, cx, cy, 96, 5, -90, 4)
        draw_ticks(d, cx, cy, 96, 122, 16, 3, 11.25)
        for i in range(4):
            a = math.radians(i * 90)
            mx, my = cx + math.cos(a) * 58, cy + math.sin(a) * 58
            d.ellipse([mx - 14, my - 14, mx + 14, my + 14], outline=(255, 255, 255, 240), width=3)
        draw_ring(d, cx, cy, 24, 3)
    elif pattern == "gravity":
        draw_ring(d, cx, cy, 116, 4)
        d.ellipse([cx - 108, cy - 48, cx + 108, cy + 48], outline=(255, 255, 255, 250), width=4)
        d.ellipse([cx - 48, cy - 108, cx + 48, cy + 108], outline=(255, 255, 255, 250), width=4)
        draw_ring(d, cx, cy, 62, 3)
        draw_ticks(d, cx, cy, 62, 80, 12, 3)
    elif pattern == "condition":
        draw_ring(d, cx, cy, 116, 4)
        draw_poly(d, cx, cy, 108, 4, 0, 4)
        draw_poly(d, cx, cy, 108, 4, 45, 3)
        d.arc([cx - 64, cy - 38, cx + 64, cy + 38], 0, 360, fill=(255, 255, 255, 255), width=4)
        d.ellipse([cx - 18, cy - 18, cx + 18, cy + 18], outline=(255, 255, 255, 255), width=4)
    elif pattern == "loop":
        draw_ring(d, cx, cy, 118, 5)
        draw_ring(d, cx, cy, 104, 3)
        draw_ring(d, cx, cy, 82, 4)
        draw_ticks(d, cx, cy, 82, 104, 24, 3)
        draw_poly(d, cx, cy, 82, 6, 0, 3)
    elif pattern == "world":
        draw_ring(d, cx, cy, 116, 4)
        draw_poly(d, cx, cy, 110, 4, 45, 4)
        draw_poly(d, cx, cy, 78, 4, 0, 4)
        draw_ticks(d, cx, cy, 28, 118, 4, 4, 0)
        draw_ticks(d, cx, cy, 52, 116, 4, 3, 45)
    else:  # trigger
        draw_ring(d, cx, cy, 112, 4)
        pts = []
        for i in range(16):
            a = math.radians(i * 22.5)
            r = 122 if i % 2 == 0 else 56
            pts.append((cx + math.cos(a) * r, cy + math.sin(a) * r))
        d.polygon(pts, outline=(255, 255, 255, 255), width=4)
        draw_ring(d, cx, cy, 34, 3)

    img.save(TEX_CIRCLES / f"pattern_{pattern}.png")
    model = {
        "textures": {"circle": f"ctm:item/magic_circles/pattern_{pattern}"},
        "elements": [{
            "from": [0, 0, 7.9],
            "to": [16, 16, 8.1],
            "faces": {
                "north": {"uv": [0, 0, 16, 16], "texture": "#circle", "tintindex": 0},
                "south": {"uv": [0, 0, 16, 16], "texture": "#circle", "tintindex": 0},
            }
        }],
        "display": {
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
            "gui": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]}
        }
    }
    (MOD_CIRCLES / f"circle_{pattern}.json").write_text(json.dumps(model, indent=2))


# ==============================================================================
# 2. SCULPTED 3D WANDS, GRIMOIRE & STATIONS (Atlas64, Vanilla+ quality)
# ==============================================================================

class Atlas64:
    def __init__(self, bg_hex: str = "#1A1718"):
        self.img = Image.new("RGBA", (64, 64), hx(bg_hex))
        self.d = ImageDraw.Draw(self.img)
        self.tiles: Dict[str, Tuple[int, int]] = {}

    def tile(self, name: str, tx: int, ty: int, base: str, hi: str, shade: str, accent: str = None):
        x0, y0 = tx * 8, ty * 8
        c_b, c_h, c_s = hx(base), hx(hi), hx(shade)
        self.d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=c_b)
        self.d.rectangle([x0, y0, x0 + 7, y0 + 1], fill=c_h)
        self.d.rectangle([x0, y0, x0 + 1, y0 + 7], fill=c_h)
        self.d.rectangle([x0, y0 + 6, x0 + 7, y0 + 7], fill=c_s)
        self.d.rectangle([x0 + 6, y0, x0 + 7, y0 + 7], fill=c_s)
        if accent:
            c_a = hx(accent)
            self.d.rectangle([x0 + 2, y0 + 2, x0 + 4, y0 + 4], fill=c_a)
            self.d.point((x0 + 2, y0 + 2), fill=hx("#F8FAFC"))
        self.tiles[name] = (tx, ty)

    def uv(self, name: str) -> List[float]:
        tx, ty = self.tiles[name]
        return [round(tx * 2.0 + 0.05, 3), round(ty * 2.0 + 0.05, 3), round((tx + 1) * 2.0 - 0.05, 3), round((ty + 1) * 2.0 - 0.05, 3)]

    def save(self, path: Path):
        audit_binary_no_black(self.img, str(path))
        self.img.save(path)


def cube(frm, to, uv, tint=None, rot=None, emit=0):
    faces = {}
    for fn in ("north", "south", "east", "west", "up", "down"):
        f = {"uv": uv, "texture": "#tex"}
        if tint is not None:
            f["tintindex"] = tint
        faces[fn] = f
    el = {"from": frm, "to": to, "faces": faces}
    if rot is not None:
        el["rotation"] = rot
    if emit > 0:
        el["light_emission"] = emit
    return el


def wand_display():
    return {
        "thirdperson_righthand": {"rotation": [0, -90, 55], "translation": [0, 3.5, 0.5], "scale": [0.95, 0.95, 0.95]},
        "thirdperson_lefthand": {"rotation": [0, 90, -55], "translation": [0, 3.5, 0.5], "scale": [0.95, 0.95, 0.95]},
        "firstperson_righthand": {"rotation": [0, -90, 25], "translation": [1.13, 3.2, 1.13], "scale": [0.78, 0.78, 0.78]},
        "firstperson_lefthand": {"rotation": [0, 90, -25], "translation": [1.13, 3.2, 1.13], "scale": [0.78, 0.78, 0.78]},
        "gui": {"rotation": [30, 45, 0], "translation": [0, 0, 0], "scale": [0.9, 0.9, 0.9]},
    }


def make_wand_3d(name: str, wood_pal, metal_pal, gem_pal):
    a = Atlas64()
    a.tile("wood", 0, 0, *wood_pal)
    a.tile("grip", 1, 0, "#5C3A21", "#784D2E", "#3B2415")
    a.tile("metal", 2, 0, *metal_pal)
    a.tile("gem", 3, 0, *gem_pal, accent="#E0F2FE")
    a.save(TEX_WEAP / f"{name}_3d.png")

    uw, ug, um, ugem = a.uv("wood"), a.uv("grip"), a.uv("metal"), a.uv("gem")
    els = [
        cube([7.2, 0.8, 7.2], [8.8, 2.2, 8.8], um, tint=0),
        cube([7.4, 2.2, 7.4], [8.6, 5.2, 8.6], ug),
        cube([7.1, 5.2, 7.1], [8.9, 6.0, 8.9], um, tint=0),
        cube([7.5, 6.0, 7.5], [8.5, 11.4, 8.5], uw),
        cube([7.0, 11.2, 7.0], [9.0, 12.1, 9.0], um, tint=0),
        cube([6.5, 12.0, 7.5], [7.2, 13.8, 8.5], um, tint=0, rot={"origin": [7.0, 12.0, 8.0], "axis": "z", "angle": 22.5}),
        cube([8.8, 12.0, 7.5], [9.5, 13.8, 8.5], um, tint=0, rot={"origin": [9.0, 12.0, 8.0], "axis": "z", "angle": -22.5}),
        cube([7.1, 12.7, 7.1], [8.9, 14.9, 8.9], ugem, tint=1, rot={"origin": [8.0, 13.8, 8.0], "axis": "y", "angle": 45}, emit=15),
    ]
    model = {
        "textures": {"tex": f"ctm:item/weapons/{name}_3d", "particle": f"ctm:item/weapons/{name}_3d"},
        "elements": els,
        "display": wand_display(),
    }
    (MOD_WEAP / f"{name}_3d.json").write_text(json.dumps(model, indent=2))

    ico = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    idraw = ImageDraw.Draw(ico)
    c_w, c_m, c_g = hx(wood_pal[0]), hx(metal_pal[0]), hx(gem_pal[0])
    for i in range(2, 12):
        idraw.rectangle([i, 14 - i, i + 1, 15 - i], fill=c_w)
    idraw.rectangle([2, 12, 4, 14], fill=c_m)
    idraw.rectangle([9, 3, 12, 6], fill=c_m)
    idraw.rectangle([11, 1, 14, 4], fill=c_g)
    idraw.point((12, 2), fill=hx("#F8FAFC"))
    audit_binary_no_black(ico, name)
    ico.save(RP_ASSETS / f"textures/item/{name}.png")


def make_staff_3d(name: str, wood_pal, metal_pal, gem_pal):
    """Báculo largo ornamental 3D (T3–T4) con corona bífida y cristal flotante brillante."""
    a = Atlas64()
    a.tile("wood", 0, 0, *wood_pal)
    a.tile("grip", 1, 0, "#334155", "#475569", "#1E293B")
    a.tile("metal", 2, 0, *metal_pal)
    a.tile("gem", 3, 0, *gem_pal, accent="#F8FAFC")
    a.save(TEX_WEAP / f"{name}_3d.png")

    uw, ug, um, ugem = a.uv("wood"), a.uv("grip"), a.uv("metal"), a.uv("gem")
    els = [
        cube([7.0, 0.0, 7.0], [9.0, 1.8, 9.0], um, tint=0),
        cube([7.4, 1.8, 7.4], [8.6, 5.8, 8.6], ug),
        cube([7.0, 5.8, 7.0], [9.0, 6.7, 9.0], um, tint=0),
        cube([7.45, 6.7, 7.45], [8.55, 13.4, 8.55], uw),
        cube([6.8, 13.2, 6.8], [9.2, 14.3, 9.2], um, tint=0),
        cube([5.8, 14.2, 7.4], [6.8, 17.6, 8.6], um, tint=0, rot={"origin": [6.6, 14.2, 8.0], "axis": "z", "angle": 22.5}),
        cube([9.2, 14.2, 7.4], [10.2, 17.6, 8.6], um, tint=0, rot={"origin": [9.4, 14.2, 8.0], "axis": "z", "angle": -22.5}),
        cube([7.4, 14.2, 5.8], [8.6, 17.0, 6.8], um, tint=0, rot={"origin": [8.0, 14.2, 6.6], "axis": "x", "angle": -22.5}),
        cube([7.4, 14.2, 9.2], [8.6, 17.0, 10.2], um, tint=0, rot={"origin": [8.0, 14.2, 9.4], "axis": "x", "angle": 22.5}),
        cube([6.8, 15.2, 6.8], [9.2, 18.2, 9.2], ugem, tint=1, rot={"origin": [8.0, 16.7, 8.0], "axis": "y", "angle": 45}, emit=15),
    ]
    model = {
        "textures": {"tex": f"ctm:item/weapons/{name}_3d", "particle": f"ctm:item/weapons/{name}_3d"},
        "elements": els,
        "display": wand_display(),
    }
    (MOD_WEAP / f"{name}_3d.json").write_text(json.dumps(model, indent=2))

    ico = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    idraw = ImageDraw.Draw(ico)
    c_w, c_m, c_g = hx(wood_pal[0]), hx(metal_pal[0]), hx(gem_pal[0])
    for i in range(1, 12):
        idraw.rectangle([i, 14 - i, i + 1, 15 - i], fill=c_w)
    idraw.rectangle([1, 13, 3, 15], fill=c_m)
    idraw.rectangle([8, 4, 11, 7], fill=c_m)
    idraw.rectangle([10, 1, 14, 5], fill=c_g)
    idraw.point((12, 2), fill=hx("#F8FAFC"))
    idraw.point((11, 3), fill=hx(gem_pal[1]))
    audit_binary_no_black(ico, name)
    ico.save(RP_ASSETS / f"textures/item/{name}.png")


def make_grimoire_3d(name="grimoire_apprentice", cover_pal=("#5B21B6", "#7C3AED", "#3B0764"), gold_pal=("#D97706", "#FACC15", "#92400E"), gem_pal=("#38BDF8", "#7DD3FC", "#0284C7")):
    a = Atlas64()
    a.tile("cover", 0, 0, *cover_pal)
    a.tile("pages", 1, 0, "#E7E5E4", "#F5F5F4", "#A8A29E")
    a.tile("gold", 2, 0, *gold_pal)
    a.tile("gem", 3, 0, *gem_pal, accent="#E0F2FE")
    a.save(TEX_SORC / f"{name}_3d.png")

    uc, up, ug, ugem = a.uv("cover"), a.uv("pages"), a.uv("gold"), a.uv("gem")
    els = [
        cube([5.2, 4.0, 6.2], [10.8, 12.0, 6.9], uc),
        cube([5.2, 4.0, 9.1], [10.8, 12.0, 9.8], uc),
        cube([5.0, 4.0, 6.2], [5.8, 12.0, 9.8], uc),
        cube([5.6, 4.4, 6.8], [10.4, 11.6, 9.2], up),
        cube([10.1, 7.2, 6.6], [10.9, 8.8, 9.4], ug, tint=0),
        cube([7.2, 7.0, 6.0], [8.8, 9.0, 6.3], ugem, tint=1, emit=12),
    ]
    model = {
        "textures": {"tex": f"ctm:item/sorcery/{name}_3d", "particle": f"ctm:item/sorcery/{name}_3d"},
        "elements": els,
        "display": {
            "firstperson_lefthand": {"rotation": [0, 20, -10], "translation": [0, 2, 0], "scale": [0.7, 0.7, 0.7]},
            "thirdperson_lefthand": {"rotation": [15, 0, 0], "translation": [0, 2, 1], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [25, -35, 0], "translation": [0, 0, 0], "scale": [0.95, 0.95, 0.95]},
        },
    }
    (MOD_SORC / f"{name}_3d.json").write_text(json.dumps(model, indent=2))

    ico = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(ico)
    d.rectangle([3, 2, 12, 13], fill=hx(cover_pal[2]))
    d.rectangle([4, 3, 11, 12], fill=hx(cover_pal[0]))
    d.rectangle([11, 3, 13, 12], fill=hx("#E7E5E4"))
    d.rectangle([6, 6, 9, 9], fill=hx(gold_pal[1]))
    d.rectangle([7, 7, 8, 8], fill=hx(gem_pal[0]))
    audit_binary_no_black(ico, name)
    ico.save(TEX_SORC / f"{name}.png")


def make_altar_block(name: str):
    """Pedestal 3D de Altar Arcano con base escalonada, esquinas doradas y obelisco de amatista flotante."""
    a = Atlas64()
    a.tile("stone", 0, 0, "#1E1B4B", "#312E81", "#131133")
    a.tile("top", 1, 0, "#3B0764", "#581C87", "#23053C", accent="#C084FC")
    a.tile("gold", 2, 0, "#B45309", "#FACC15", "#78350F")
    a.tile("cry", 3, 0, "#A855F7", "#E879F9", "#6B21A8", accent="#F8FAFC")
    a.save(TEX_BLK / f"{name}.png")

    us, ut, ug, uc = a.uv("stone"), a.uv("top"), a.uv("gold"), a.uv("cry")
    els = [
        cube([0.5, 0, 0.5], [15.5, 3, 15.5], us),
        cube([3.5, 3, 3.5], [12.5, 10, 12.5], us),
        cube([1.0, 10, 1.0], [15.0, 13.5, 15.0], us),
        cube([1.5, 13.5, 1.5], [14.5, 14.5, 14.5], ut),
        cube([0.5, 12.5, 0.5], [3.0, 15.0, 3.0], ug),
        cube([13.0, 12.5, 0.5], [15.5, 15.0, 3.0], ug),
        cube([0.5, 12.5, 13.0], [3.0, 15.0, 15.5], ug),
        cube([13.0, 12.5, 13.0], [15.5, 15.0, 15.5], ug),
        cube([6.5, 15.2, 6.5], [9.5, 18.2, 9.5], uc, rot={"origin": [8.0, 16.7, 8.0], "axis": "y", "angle": 45}, emit=15),
    ]
    bmodel = {
        "textures": {"tex": f"ctm:block/sorcery/{name}", "particle": f"ctm:block/sorcery/{name}"},
        "elements": els,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, -1, 0], "scale": [0.6, 0.6, 0.6]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
        }
    }
    (MOD_BLK / f"{name}.json").write_text(json.dumps(bmodel, indent=2))
    (MOD_SORC / f"{name}.json").write_text(json.dumps({"parent": f"ctm:block/sorcery/{name}"}, indent=2))


def make_station_block(name: str, wood_pal, top_pal, crystal_pal):
    a = Atlas64()
    a.tile("wood", 0, 0, *wood_pal)
    a.tile("top", 1, 0, *top_pal, accent="#38BDF8")
    a.tile("gold", 2, 0, "#B45309", "#FACC15", "#78350F")
    a.tile("cry", 3, 0, *crystal_pal, accent="#F8FAFC")
    a.save(TEX_BLK / f"{name}.png")

    uw, ut, ug, uc = a.uv("wood"), a.uv("top"), a.uv("gold"), a.uv("cry")
    els = [
        cube([1, 0, 1], [3, 10, 3], uw),
        cube([13, 0, 1], [15, 10, 3], uw),
        cube([1, 0, 13], [3, 10, 15], uw),
        cube([13, 0, 13], [15, 10, 15], uw),
        cube([0, 10, 0], [16, 14, 16], uw),
        cube([0.5, 14, 0.5], [15.5, 15, 15.5], ut),
        cube([0, 13, 0], [2, 15.2, 2], ug),
        cube([14, 13, 0], [16, 15.2, 2], ug),
        cube([0, 13, 14], [2, 15.2, 16], ug),
        cube([14, 13, 14], [16, 15.2, 16], ug),
        cube([6, 15, 6], [10, 16.6, 10], uc, emit=14),
    ]
    bmodel = {
        "textures": {"tex": f"ctm:block/sorcery/{name}", "particle": f"ctm:block/sorcery/{name}"},
        "elements": els,
        "display": {
            "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
        }
    }
    (MOD_BLK / f"{name}.json").write_text(json.dumps(bmodel, indent=2))
    (MOD_SORC / f"{name}.json").write_text(json.dumps({"parent": f"ctm:block/sorcery/{name}"}, indent=2))


# ==============================================================================
# 3. HAND-CRAFTED 32x32 CARVED RUNESTONE TABLETS (30 UNIQUE GLYPHS!)
# ==============================================================================

# 14x14 center glyph bitmaps: '.' empty, '#' mid glow, '*' bright core, '+' white-hot accent
RUNE_GLYPHS: Dict[str, List[str]] = {
    "rune_self": [
        ".....****.....",
        "....*++++*....",
        "....*++++*....",
        ".....****.....",
        "......##......",
        "....******....",
        "...*#++++#*...",
        "...*#++++#*...",
        "...*##++##*...",
        "....*####*....",
        "....*#..#*....",
        "....*#..#*....",
        "...*#....#*...",
        "..............",
    ],
    "rune_look": [
        "..............",
        "..............",
        "....******....",
        "..**######**..",
        ".*###****###*.",
        "*##**++++**##*",
        "*##*++##++*##*",
        "*##**++++**##*",
        ".*###****###*.",
        "..**######**..",
        "....******....",
        "..............",
        "..............",
        "..............",
    ],
    "rune_move_pos": [
        "......++......",
        ".....*++*.....",
        "....*#++#*....",
        "......##......",
        "..*...##...*..",
        ".*#...##...#*.",
        "+*###*++*###*+",
        "+*###*++*###*+",
        ".*#...##...#*.",
        "..*...##...*..",
        "......##......",
        "....*#++#*....",
        ".....*++*.....",
        "......++......",
    ],
    "rune_rotate_dir": [
        "....******....",
        "..**######**..",
        ".*##......##*.",
        "*##........##*",
        "*#.........*+*",
        "*#........*++*",
        "*#.......*+++*",
        "*#........*##.",
        "*##...........",
        ".*##......**..",
        "..**######*...",
        "....******....",
        "..............",
        "..............",
    ],
    "rune_aim_at": [
        "......##......",
        "....**##**....",
        "..**..##..**..",
        ".*#...##...#*.",
        ".*....##....*.",
        ".....*++*.....",
        "#####++++#####",
        "#####++++#####",
        ".....*++*.....",
        ".*....##....*.",
        ".*#...##...#*.",
        "..**..##..**..",
        "....**##**....",
        "......##......",
    ],
    "rune_search": [
        "....******....",
        "..**......**..",
        ".*...****...*.",
        "*..**....**..*",
        "*.*..*++*..*.*",
        "*.*.*++++*.*.*",
        "*.*.*++++*.*.*",
        "*.*..*++*..*.*",
        "*..**....**..*",
        ".*...****..*+*",
        "..**......*++*",
        "....******..*.",
        "..............",
        "..............",
    ],
    "rune_mem_store": [
        "......++......",
        ".....*++*.....",
        "....*#++#*....",
        "......##......",
        "......##......",
        "....******....",
        "..**######**..",
        ".*##*++++*##*.",
        "*##*++++++*##*",
        ".*##*++++*##*.",
        "..**######**..",
        "....******....",
        "..............",
        "..............",
    ],
    "rune_mem_load": [
        "....******....",
        "..**######**..",
        ".*##*++++*##*.",
        "*##*++++++*##*",
        ".*##*++++*##*.",
        "..**######**..",
        "....******....",
        "......##......",
        "......##......",
        "....*#++#*....",
        ".....*++*.....",
        "......++......",
        "..............",
        "..............",
    ],
    "rune_projectile": [
        ".........***..",
        "........*+++*.",
        ".......*++++*.",
        "......*#++++*.",
        ".....*##*++*..",
        "....*###***...",
        "...*###*......",
        "..*##*..*.....",
        ".*#*...*#.....",
        "*#....*#......",
        ".....*#.......",
        "..**..........",
        ".*............",
        "..............",
    ],
    "rune_seal_visual": [
        "......++......",
        "....**##**....",
        "..**..##..**..",
        ".*..******..*.",
        "*..*##++##*..*",
        "*.*#.*++*.#*.*",
        "*.*#++**++#*.*",
        "*.*#.*++*.#*.*",
        "*..*##++##*..*",
        ".*..******..*.",
        "..**..##..**..",
        "....**##**....",
        "......++......",
        "..............",
    ],
    "rune_dmg_fire": [
        ".......*......",
        "......*+*.....",
        ".....*++*.....",
        "....*#++#*....",
        "...*##++##*...",
        "..*#*#++#*#*..",
        ".*##*++++*##*.",
        ".*##*++++*##*.",
        ".*###++++###*.",
        "..*##*++*##*..",
        "...*######*...",
        "....******....",
        "..............",
        "..............",
    ],
    "rune_dmg_ice": [
        "......++......",
        "....*.++.*....",
        ".....*##*.....",
        ".*....##....*.",
        "..*#..##..#*..",
        "....**++**....",
        "++##*++++*##++",
        "++##*++++*##++",
        "....**++**....",
        "..*#..##..#*..",
        ".*....##....*.",
        ".....*##*.....",
        "....*.++.*....",
        "......++......",
    ],
    "rune_dmg_lightning": [
        "........***...",
        ".......*++*...",
        "......*++*....",
        ".....*++*.....",
        "....*++*......",
        "...*++++++*...",
        "...*++++++*...",
        ".......*++*...",
        "......*++*....",
        ".....*++*.....",
        "....*++*......",
        "...*++*.......",
        "...**.........",
        "..............",
    ],
    "rune_dmg_arcane": [
        "......++......",
        "......++......",
        ".....*++*.....",
        "..*..*++*..*..",
        "....*#++#*....",
        "...*##++##*...",
        "++*###++###*++",
        "++*###++###*++",
        "...*##++##*...",
        "....*#++#*....",
        "..*..*++*..*..",
        ".....*++*.....",
        "......++......",
        "......++......",
    ],
    "rune_explosion": [
        ".*....**....*.",
        "..*..*++*..*..",
        "...*#*++*#*...",
        "....**++**....",
        ".**.*++++*.**.",
        "*++*++++++*++*",
        "*++*++++++*++*",
        ".**.*++++*.**.",
        "....**++**....",
        "...*#*++*#*...",
        "..*..*++*..*..",
        ".*....**....*.",
        "..............",
        "..............",
    ],
    "rune_impulse": [
        "..............",
        "..**....**....",
        "...*#*...*#*..",
        "....*#*...*#*.",
        ".....*+*...*+*",
        "......*+*...*+",
        ".......*+...*+",
        "......*+*...*+",
        ".....*+*...*+*",
        "....*#*...*#*.",
        "...*#*...*#*..",
        "..**....**....",
        "..............",
        "..............",
    ],
    "rune_status": [
        "....******....",
        "..**######**..",
        ".*##########*.",
        ".*##**##**##*.",
        ".*##+*##*+##*.",
        ".*##########*.",
        "..*###**###*..",
        "...*######*...",
        "...*#*##*#*...",
        "...*#*##*#*...",
        "....******....",
        "..............",
        "..............",
        "..............",
    ],
    "rune_support": [
        "..............",
        "..***....***..",
        ".*+++*..*+++*.",
        "*+++++**+++++*",
        "*++++++++++++*",
        "*++++####++++*",
        ".*+++####+++*.",
        "..*++++++++*..",
        "...*++++++*...",
        "....*++++*....",
        ".....*++*.....",
        "......**......",
        "..............",
        "..............",
    ],
    "rune_teleport": [
        "....******....",
        "..**######**..",
        ".*##......##*.",
        "*##..****..##*",
        "*#..*#++#*..#*",
        "*#.*#+..+#*.#*",
        "*#.*#+**+#*.#*",
        "*#.*#+..+#*.#*",
        "*#..*#++#*..#*",
        "*##..****..##*",
        ".*##......##*.",
        "..**######**..",
        "....******....",
        "..............",
    ],
    "rune_temp_block": [
        "......**......",
        "....**++**....",
        "..**++++++**..",
        ".*++++++++++*.",
        "*##++++++++##*",
        "*###**++**###*",
        "*#####++#####*",
        "*#####++#####*",
        "*#####++#####*",
        ".*####++####*.",
        "..*###++###*..",
        "....*#++#*....",
        "......**......",
        "..............",
    ],
    "rune_alter_block": [
        "......**......",
        "....**++**....",
        "..**++..++**..",
        ".*++++..++++*.",
        "*##+++..++###*",
        "*###**..**###*",
        "*#####..#####*",
        "*###..++..###*",
        "*###.++++.###*",
        ".*##..++..##*.",
        "..*###..###*..",
        "....*#..#*....",
        "......**......",
        "..............",
    ],
    "rune_on_hit": [
        ".*..........*.",
        "..*#..++..#*..",
        "...*#*++*#*...",
        ".....*++*.....",
        "..*..*++*..*..",
        ".*#*......*#*.",
        "++*+..++..+*++",
        "++*+..++..+*++",
        ".*#*......*#*.",
        "..*..*++*..*..",
        ".....*++*.....",
        "...*#*++*#*...",
        "..*#..++..#*..",
        ".*..........*.",
    ],
    "rune_wait": [
        "..**********..",
        "..*########*..",
        "...*#++++#*...",
        "....*#++#*....",
        ".....*++*.....",
        "......++......",
        "......++......",
        ".....*++*.....",
        "....*#..#*....",
        "...*##++##*...",
        "..*##++++##*..",
        "..**********..",
        "..............",
        "..............",
    ],
    "rune_repeat": [
        "..............",
        "..............",
        "..***....***..",
        ".*###*..*###*.",
        "*##+##**##+##*",
        "*#+..*++*..+#*",
        "*#+..*++*..+#*",
        "*##+##**##+##*",
        ".*###*..*###*.",
        "..***....***..",
        "..............",
        "..............",
        "..............",
        "..............",
    ],
    "rune_foreach": [
        ".....****.....",
        "....*++++*....",
        "....*++++*....",
        ".....****.....",
        ".....#..#.....",
        "....#....#....",
        "...#......#...",
        ".****....****.",
        "*++++*..*++++*",
        "*++++*..*++++*",
        ".****####****.",
        "..............",
        "..............",
        "..............",
    ],
    "rune_if": [
        "..*+......+*..",
        "..*+*....*+*..",
        "...*+*..*+*...",
        "....*+**+*....",
        ".....*++*.....",
        "......++......",
        "......++......",
        "......++......",
        "......++......",
        ".....*++*.....",
        "....*++++*....",
        ".....****.....",
        "..............",
        "..............",
    ],
    "rune_else": [
        "......++......",
        "......++......",
        "......++......",
        "......+++*....",
        "......++*++*..",
        "......++..*++*",
        "......##...*+*",
        "......##..*+*.",
        "......##......",
        "......##......",
        ".....*##*.....",
        "..............",
        "..............",
        "..............",
    ],
    "rune_end": [
        "....******....",
        "....*++++*....",
        "........++....",
        "........++....",
        "....*#..++....",
        "...*##..++....",
        "..*###..++....",
        "...*##..++....",
        "....*#..++....",
        "........++....",
        "........++....",
        "....*++++*....",
        "....******....",
        "..............",
    ],
    "rune_multicast": [
        "..*+..++..+*..",
        "..*+.*++*.+*..",
        "...*+.##.+*...",
        "....*+##+*....",
        ".....*++*.....",
        "......++......",
        "......++......",
        "......++......",
        "......++......",
        "......++......",
        ".....*++*.....",
        "......**......",
        "..............",
        "..............",
    ],
    "rune_efficiency": [
        "......++......",
        ".....*++*.....",
        "....*#++#*....",
        "...*##++##*...",
        "..*##*++*##*..",
        "..*#*++++*#*..",
        "..*#*++++*#*..",
        "..*##*++*##*..",
        "...*######*...",
        "....*####*....",
        ".....*++*.....",
        "......++......",
        "..............",
        "..............",
    ],
}


def make_carved_runestone(name: str, trim_dark: str, glow_mid: str, glow_hi: str) -> Image.Image:
    """Renders a 32x32 beveled ancient carved basalt runestone with unique glowing etched glyph."""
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

    # Organic beveled octagonal stone tablet silhouette (x=4..27, y=2..29)
    def inside_tablet(x: int, y: int) -> bool:
        if x < 4 or x > 27 or y < 2 or y > 29:
            return False
        # Chamfered corners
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
        # Subtle ancient stone notch on left/right edge
        if (x == 4 and y in (11, 12)) or (x == 27 and y in (20, 21)):
            return False
        return True

    # 1. Fill base stone + mottled texture
    for y in range(32):
        for x in range(32):
            if not inside_tablet(x, y):
                continue
            h = (x * 17 + y * 31 + len(name) * 7) % 11
            px[x, y] = c_stone_c if h < 2 else (c_stone_b if h > 7 else c_stone_a)

    # 2. Outer outline + 3D top-left / bottom-right stone bevels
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

    # 3. Recessed inner engraved border frame + 4 glowing corner gems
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

    # 4. Draw unique carved 14x14 glyph centered at (9, 9) with recessed shadow + luminous core
    glyph = RUNE_GLYPHS.get(name)
    if glyph:
        ox, oy = 9, 9
        # Pass 1: engraved dark groove shadow (+1, +1)
        for gy, row in enumerate(glyph):
            for gx, ch in enumerate(row):
                if ch != '.':
                    sx, sy = ox + gx + 1, oy + gy + 1
                    if 7 <= sx <= 24 and 6 <= sy <= 25:
                        px[sx, sy] = c_groove
        # Pass 2: glowing carved glyph
        for gy, row in enumerate(glyph):
            for gx, ch in enumerate(row):
                if ch == '.':
                    continue
                tx, ty = ox + gx, oy + gy
                if ch == '#':
                    px[tx, ty] = c_mid
                elif ch == '*':
                    px[tx, ty] = c_hi
                elif ch == '+':
                    px[tx, ty] = c_hot
    else:
        # Blank runestone: faint chiseled empty groove square
        for x in range(11, 21):
            px[x, 11] = c_groove
            px[x, 20] = c_groove
        for y in range(11, 21):
            px[11, y] = c_groove
            px[20, y] = c_groove

    audit_binary_no_black(img, name)
    img.save(TEX_SORC / f"{name}.png")
    return img


def make_gem_icon(path: Path, border: str, mid: str, hi: str, shape: str = "gem"):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    cb, cm, ch = hx(border), hx(mid), hx(hi)
    if shape == "potion":
        d.rectangle([6, 2, 9, 4], fill=hx("#A16207"))
        d.rectangle([5, 4, 10, 5], fill=hx("#CBD5E1"))
        d.rectangle([4, 6, 11, 12], fill=cb)
        d.rectangle([5, 7, 10, 11], fill=cm)
        d.rectangle([5, 7, 7, 9], fill=ch)
        d.point((6, 7), fill=hx("#F8FAFC"))
    elif shape == "scroll":
        d.rectangle([3, 2, 12, 13], fill=cb)
        d.rectangle([4, 3, 11, 12], fill=hx("#FEF3C7"))
        d.rectangle([2, 2, 13, 4], fill=cm)
        d.rectangle([2, 12, 13, 14], fill=cm)
        d.rectangle([6, 6, 9, 9], fill=ch)
    elif shape == "orb":
        d.ellipse([2, 2, 13, 13], fill=cb)
        d.ellipse([3, 3, 12, 12], fill=cm)
        d.ellipse([5, 4, 10, 9], fill=ch)
        d.point((6, 5), fill=hx("#F8FAFC"))
    elif shape == "seal":
        d.polygon([(8, 1), (14, 5), (14, 11), (8, 14), (2, 11), (2, 5)], fill=cb)
        d.polygon([(8, 3), (12, 6), (12, 10), (8, 12), (4, 10), (4, 6)], fill=cm)
        d.rectangle([6, 6, 9, 9], fill=ch)
        d.point((7, 7), fill=hx("#F8FAFC"))
    elif shape == "plate":
        d.rectangle([2, 3, 13, 12], fill=cb)
        d.rectangle([3, 4, 12, 11], fill=cm)
        d.rectangle([5, 6, 10, 9], fill=ch)
        d.point((6, 7), fill=hx("#F8FAFC"))
    elif shape == "frame":
        for i in range(2, 13):
            d.rectangle([i, 13 - i, i + 1, 14 - i], fill=cb)
        for i in range(3, 12):
            d.point((i, 13 - i), fill=cm)
        d.rectangle([10, 2, 13, 5], fill=ch)
        d.point((11, 3), fill=hx("#F8FAFC"))
    elif shape == "clasp":
        d.rectangle([3, 4, 12, 11], fill=cb)
        d.rectangle([4, 5, 11, 10], fill=cm)
        d.rectangle([6, 6, 9, 9], fill=hx("#1E293B"))
        d.rectangle([7, 7, 8, 8], fill=ch)
    elif shape == "root":
        d.line([(8, 2), (8, 13)], fill=cb, width=2)
        d.line([(8, 7), (4, 12)], fill=cb, width=2)
        d.line([(8, 8), (12, 12)], fill=cb, width=2)
        d.line([(8, 4), (5, 7)], fill=cm, width=1)
        d.rectangle([7, 3, 9, 6], fill=ch)
    else:
        d.polygon([(8, 2), (13, 7), (8, 13), (3, 7)], fill=cb)
        d.polygon([(8, 3), (12, 7), (8, 12), (4, 7)], fill=cm)
        d.polygon([(8, 4), (10, 7), (8, 9), (6, 7)], fill=ch)
        d.point((7, 5), fill=hx("#F8FAFC"))
    audit_binary_no_black(img, path.name)
    img.save(path)


def main():
    # 1. 10 Magic circles
    for pat in ("fire", "ice", "lightning", "life", "umbra", "gravity", "condition", "loop", "world", "trigger"):
        make_circle_png(pat)

    # 2. Wands, Staves, Grimoires & 3D Stations (Phase 1 + Phase 2)
    make_wand_3d("algarrobo_wand", ("#784D2E", "#9A6741", "#4A2E1B"), ("#B45309", "#D97706", "#78350F"), ("#A855F7", "#D8B4FE", "#6B21A8"))
    make_wand_3d("copper_amethyst_wand", ("#9A3412", "#EA580C", "#7C2D12"), ("#C2410C", "#FB923C", "#7C2D12"), ("#C084FC", "#F0ABFC", "#7E22CE"))
    make_staff_3d("sulfur_staff", ("#3B1A12", "#5C2618", "#240F0A"), ("#B45309", "#F59E0B", "#78350F"), ("#F97316", "#FDE047", "#C2410C"))
    make_staff_3d("tunche_staff", ("#1E1B4B", "#312E81", "#131133"), ("#475569", "#94A3B8", "#334155"), ("#38BDF8", "#BAE6FD", "#0284C7"))
    make_staff_3d("muki_scepter", ("#1E293B", "#334155", "#0F172A"), ("#0F766E", "#2DD4BF", "#115E59"), ("#22D3EE", "#A5F3FC", "#0891B2"))

    make_grimoire_3d("grimoire_apprentice", ("#5B21B6", "#7C3AED", "#3B0764"), ("#D97706", "#FACC15", "#92400E"), ("#38BDF8", "#7DD3FC", "#0284C7"))
    make_grimoire_3d("grimoire_cobalt", ("#1E3A8A", "#2563EB", "#172554"), ("#38BDF8", "#7DD3FC", "#0369A1"), ("#60A5FA", "#DBEAFE", "#1D4ED8"))
    make_grimoire_3d("grimoire_titanium", ("#334155", "#64748B", "#1E293B"), ("#94A3B8", "#E2E8F0", "#475569"), ("#22D3EE", "#A5F3FC", "#0E7490"))
    make_grimoire_3d("grimoire_osmium", ("#115E59", "#0D9488", "#042F2E"), ("#2DD4BF", "#99F6E4", "#0F766E"), ("#FACC15", "#FEF08A", "#CA8A04"))
    make_grimoire_3d("grimoire_eclipse_iridium", ("#2E1065", "#4C1D95", "#1E093F"), ("#D97706", "#FACC15", "#78350F"), ("#E879F9", "#FAE8FF", "#9333EA"))

    from generate_stations_and_pedestal_assets import (
        build_arcane_altar,
        build_runic_loom,
        build_transmutation_table,
    )
    build_runic_loom()
    build_transmutation_table()
    build_arcane_altar()

    # 3. Reagents, potions, scrolls, essences, hardware (Phase 1 + Phase 2)
    reagents = {
        "charged_amethyst": ("#6B21A8", "#A855F7", "#E9D5FF", "gem"),
        "arcane_ink": ("#1E3A8A", "#3B82F6", "#93C5FD", "potion"),
        "void_ink": ("#3B0764", "#7E22CE", "#E879F9", "potion"),
        "golden_nether_wart": ("#92400E", "#EAB308", "#FEF08A", "gem"),
        "recharged_diamond": ("#0369A1", "#38BDF8", "#E0F2FE", "gem"),
        "energized_redstone": ("#991B1B", "#EF4444", "#FCA5A5", "gem"),
        "arcane_quartz_clock": ("#B45309", "#F59E0B", "#FEF08A", "gem"),
        "memory_prism": ("#0E7490", "#22D3EE", "#CFFAFE", "gem"),
        "crystalline_blaze_ash": ("#9A3412", "#F97316", "#FDE047", "gem"),
        "eternal_andean_ice": ("#0369A1", "#7DD3FC", "#F0F9FF", "gem"),
        "resonant_lightning_rod": ("#B45309", "#FACC15", "#FEF9C3", "gem"),
        "corrupted_soul_dust": ("#4C1D95", "#8B5CF6", "#DDD6FE", "gem"),
        "blank_scroll": ("#78350F", "#D97706", "#38BDF8", "scroll"),
        "spell_scroll": ("#5B21B6", "#9333EA", "#FACC15", "scroll"),
        "mana_potion_minor": ("#0369A1", "#38BDF8", "#BAE6FD", "potion"),
        "mana_elixir_refined": ("#1D4ED8", "#60A5FA", "#E0F2FE", "potion"),
        "arcane_overload_nectar": ("#6B21A8", "#C084FC", "#FDE047", "potion"),
        "meditation_incense": ("#6B21A8", "#C084FC", "#FEF08A", "gem"),
        # Phase 2 Essences & Mana Seal
        "essence_fire": ("#991B1B", "#F97316", "#FDE047", "orb"),
        "essence_ice": ("#0369A1", "#38BDF8", "#E0F2FE", "orb"),
        "essence_lightning": ("#A16207", "#FACC15", "#FEF9C3", "orb"),
        "essence_life": ("#15803D", "#4ADE80", "#BBF7D0", "orb"),
        "essence_gravity": ("#0F766E", "#2DD4BF", "#99F6E4", "orb"),
        "essence_umbra": ("#581C87", "#A855F7", "#F3E8FF", "orb"),
        "mana_seal": ("#1E40AF", "#38BDF8", "#E0F2FE", "seal"),
        # Phase 2 Master Reagents & Boss Drops
        "resonant_echo_core": ("#0E7490", "#22D3EE", "#FDE047", "orb"),
        "chullachaqui_ancestral_root": ("#166534", "#4ADE80", "#BEF264", "root"),
        "void_sentinel_shard": ("#3B0764", "#9333EA", "#F0ABFC", "gem"),
        # Phase 2 Blacksmith Sorcery Hardware
        "osmium_rune_plate": ("#0F766E", "#2DD4BF", "#CCFBF1", "plate"),
        "iridium_rune_plate": ("#4C1D95", "#C084FC", "#FDE047", "plate"),
        "frame_cobalt_staff": ("#1E3A8A", "#3B82F6", "#93C5FD", "frame"),
        "frame_sulfur_staff": ("#7C2D12", "#EA580C", "#FDE047", "frame"),
        "frame_tunche_staff": ("#334155", "#38BDF8", "#E0F2FE", "frame"),
        "frame_muki_scepter": ("#115E59", "#2DD4BF", "#99F6E4", "frame"),
        "frame_amaru_staff": ("#4C1D95", "#FACC15", "#FEF08A", "frame"),
        "grimoire_clasp_titanium": ("#334155", "#94A3B8", "#E2E8F0", "clasp"),
        "grimoire_clasp_osmium": ("#0F766E", "#2DD4BF", "#99F6E4", "clasp"),
        "grimoire_clasp_iridium": ("#581C87", "#FACC15", "#FEF08A", "clasp"),
    }
    for name, (b, m, h, sh) in reagents.items():
        make_gem_icon(TEX_SORC / f"{name}.png", b, m, h, sh)

    # Blank runestone matches the 32x32 carved stone tablet aesthetic
    make_carved_runestone("blank_rune_stone", "#475569", "#64748B", "#94A3B8")

    # 4. 30 unique 32x32 carved glowing runestones + QA contact sheet
    runes = [
        ("rune_self", "#0E7490", "#22D3EE", "#A5F3FC"),
        ("rune_look", "#0369A1", "#38BDF8", "#BAE6FD"),
        ("rune_move_pos", "#0284C7", "#38BDF8", "#E0F2FE"),
        ("rune_rotate_dir", "#075985", "#0EA5E9", "#7DD3FC"),
        ("rune_aim_at", "#0E7490", "#67E8F9", "#ECFEFF"),
        ("rune_search", "#155E75", "#06B6D4", "#A5F3FC"),
        ("rune_mem_store", "#A16207", "#FACC15", "#FEF08A"),
        ("rune_mem_load", "#854D0E", "#FDE047", "#FEF9C3"),
        ("rune_projectile", "#1D4ED8", "#60A5FA", "#BFDBFE"),
        ("rune_seal_visual", "#1E40AF", "#60A5FA", "#DBEAFE"),
        ("rune_dmg_fire", "#991B1B", "#F97316", "#FDE047"),
        ("rune_dmg_ice", "#0369A1", "#38BDF8", "#E0F2FE"),
        ("rune_dmg_lightning", "#A16207", "#FACC15", "#FEF9C3"),
        ("rune_dmg_arcane", "#6B21A8", "#A855F7", "#E9D5FF"),
        ("rune_explosion", "#9A3412", "#F97316", "#FDE047"),
        ("rune_impulse", "#0F766E", "#2DD4BF", "#99F6E4"),
        ("rune_status", "#7E22CE", "#C084FC", "#F3E8FF"),
        ("rune_support", "#15803D", "#4ADE80", "#BBF7D0"),
        ("rune_teleport", "#A21CAF", "#E879F9", "#FAE8FF"),
        ("rune_temp_block", "#B45309", "#F59E0B", "#FDE68A"),
        ("rune_alter_block", "#92400E", "#D97706", "#FCD34D"),
        ("rune_on_hit", "#CA8A04", "#FDE047", "#FEF9C3"),
        ("rune_wait", "#A16207", "#FCD34D", "#FEF08A"),
        ("rune_repeat", "#BE185D", "#EC4899", "#FBCFE8"),
        ("rune_foreach", "#9D174D", "#DB2777", "#FBCFE8"),
        ("rune_if", "#6B21A8", "#A855F7", "#E9D5FF"),
        ("rune_else", "#581C87", "#9333EA", "#D8B4FE"),
        ("rune_end", "#475569", "#94A3B8", "#E2E8F0"),
        ("rune_multicast", "#4D7C0F", "#84CC16", "#D9F99D"),
        ("rune_efficiency", "#3F6212", "#A3E635", "#ECFCCB"),
    ]
    qa = Image.new("RGBA", (6 * 104 + 16, 5 * 104 + 16), hx("#0F172A"))
    for idx, (rname, td, gm, gh) in enumerate(runes):
        im = make_carved_runestone(rname, td, gm, gh)
        big = im.resize((96, 96), Image.NEAREST)
        gx, gy = (idx % 6) * 104 + 12, (idx // 6) * 104 + 12
        qa.paste(big, (gx, gy), big)
    QA_PATH.parent.mkdir(parents=True, exist_ok=True)
    qa.save(QA_PATH)
    print(f"Sorcery Phase 1.5 assets generated! 30 carved 32x32 runes QA sheet -> {QA_PATH}")
    import generate_phase4_sorcery_assets
    generate_phase4_sorcery_assets.main()


if __name__ == "__main__":
    main()
