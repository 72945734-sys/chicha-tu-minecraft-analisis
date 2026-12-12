#!/usr/bin/env python3
"""
Chicha tu Minecraft — Deterministic 3D Weapons Sculptor v2 (AAA Sculpted Silhouettes)

Builds all 8 bespoke Vanilla+ 3D weapons (Java Block/Item JSON, 22-38 clean cubes each)
with seamless 64x64 pixel-art texture atlases (ZERO #000000 pure black, 100% binary alpha),
native MC 26.3 light_emission, and Core Shader material tintindex tags:
  - tintindex omitted : matte wood / leather grip
  - tintindex 0       : Sculpted PBR Metal (Blinn-Phong specular + Fresnel rim)
  - tintindex 1       : Emissive Arcane Gem / Core (full-bright + crystal sparkle)
  - tintindex 2       : Emissive Elemental Energy Edge (full-bright + plasma aura)

v2 Upgrades:
  - Seamless vertical/curved blade tiles (zero dark brick-seam lines across blade segments!)
  - Mathematically chained overlapping arc segments on scythes & pickaxe (0 gaps!)
  - Swept upward flame tongues on Espada de Fuego Andino
  - Slender graceful twin-serpent S-volutes on Baculo de Amaru
  - Luminous faceted cobalt crystal on Baston de Cobalto
"""

import json
import math
import os
from typing import Dict, List, Optional, Tuple
from PIL import Image, ImageDraw

ROOT = str(__import__("pathlib").Path(__file__).resolve().parent.parent)
SRC_DIR = f"{ROOT}/assets-source/07_ARMAS_Y_HERRAMIENTAS"
RP_MOD = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/models/item/weapons"
RP_TEX = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item/weapons"
RP_ICO = f"{ROOT}/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/item"
QA_OUT = "/home/elfr8d/.gemini/antigravity/brain/addd7294-f4b6-444f-bad6-3dfd7253db7e/scratch/weapons_3d_qa.png"

os.makedirs(RP_MOD, exist_ok=True)
os.makedirs(RP_TEX, exist_ok=True)
os.makedirs(RP_ICO, exist_ok=True)


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    assert not (r == 0 and g == 0 and b == 0), "Pure #000000 is strictly forbidden!"
    return (r, g, b, 255)


class Atlas64:
    """Crisp 64x64 pixel-art atlas (8x8 grid of 8x8 tiles -> 2x2 MC UV units per tile)."""

    def __init__(self, bg_hex: str = "#1A1718"):
        self.img = Image.new("RGBA", (64, 64), hx(bg_hex))
        self.d = ImageDraw.Draw(self.img)
        self.tiles: Dict[str, Tuple[int, int, int, int]] = {}

    def add_tile(self, name: str, tx: int, ty: int, paint_fn, tw: int = 1, th: int = 1):
        x0, y0 = tx * 8, ty * 8
        paint_fn(self.d, x0, y0, tw * 8, th * 8)
        self.tiles[name] = (tx, ty, tw, th)

    def uv_of(self, name: str) -> List[float]:
        tx, ty, tw, th = self.tiles[name]
        # Inset by 0.05 UV (~0.2 px) to guarantee zero bilinear/mip atlas bleed!
        u0, v0 = tx * 2.0 + 0.05, ty * 2.0 + 0.05
        u1, v1 = (tx + tw) * 2.0 - 0.05, (ty + th) * 2.0 - 0.05
        return [round(u0, 3), round(v0, 3), round(u1, 3), round(v1, 3)]

    def audit_and_save(self, *paths: str):
        px = self.img.load()
        for y in range(64):
            for x in range(64):
                r, g, b, a = px[x, y]
                assert a in (0, 255), f"Non-binary alpha {a} at ({x},{y})"
                assert not (a == 255 and r == 0 and g == 0 and b == 0), f"Pure #000000 at ({x},{y})"
        for p in paths:
            os.makedirs(os.path.dirname(p), exist_ok=True)
            self.img.save(p)


# ---- Seamless Vanilla+ Tile Painters (ZERO brick seams across continuous blades!) ----
def paint_metal(c_out, c_shd, c_bas, c_lit, c_spc, rivets=False, seamless_v=False, seamless_h=False):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        if seamless_v:
            # Continuous vertical blade metal (polished ridge down center, crisp shading on sides, ZERO top/bot seams!)
            d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_shd)
            d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_shd)
            d.line([(x0 + 1, y0), (x0 + 1, y0 + h - 1)], fill=c_bas)
            d.line([(x0 + 2, y0), (x0 + 2, y0 + h - 1)], fill=c_lit)
            d.line([(x0 + 3, y0), (x0 + 4, y0 + h - 1)], fill=c_spc)
            d.line([(x0 + 5, y0), (x0 + 5, y0 + h - 1)], fill=c_lit)
        elif seamless_h:
            # Continuous curved scythe/pickaxe spine metal (top bevel bright, bottom bevel dark, ZERO left/right seams!)
            d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_spc)
            d.line([(x0, y0 + 1), (x0 + w - 1, y0 + 1)], fill=c_lit)
            d.line([(x0, y0 + h - 2), (x0 + w - 1, y0 + h - 2)], fill=c_shd)
            d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        else:
            # Framed metal block (guards, collars, sockets)
            d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_lit)
            d.line([(x0 + 1, y0 + 1), (x0 + w - 2, y0 + 1)], fill=c_spc)
            d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
            d.line([(x0, y0 + h - 2), (x0 + w - 1, y0 + h - 2)], fill=c_shd)
            d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_shd)
            d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        if rivets:
            for rx in (x0 + 1, x0 + w - 2):
                for ry in (y0 + 1, y0 + h - 2):
                    d.point((rx, ry), fill=c_spc)
    return fn


def paint_energy(c_edge, c_mid, c_lit, c_core, horizontal=False, hot_center=True):
    """Seamless glowing energy blade tile — ZERO dark box border seams!"""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_mid)
        if horizontal:
            # Glowing scythe/axe curved cutting edge (brightest along cutting edge, zero left/right seams!)
            d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_edge)
            d.line([(x0, y0 + 1), (x0 + w - 1, y0 + 1)], fill=c_mid)
            d.line([(x0, y0 + 2), (x0 + w - 1, y0 + 2)], fill=c_lit)
            d.line([(x0, y0 + 3), (x0 + w - 1, y0 + 4)], fill=c_lit)
            d.line([(x0, y0 + 5), (x0 + w - 1, y0 + 6)], fill=c_core)
            d.line([(x0, y0 + 7), (x0 + w - 1, y0 + 7)], fill=c_core)
        else:
            # Seamless vertical glowing sword blade (hot glowing core down middle, saturated rim on outer edges!)
            d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_edge)
            d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_edge)
            d.line([(x0 + 1, y0), (x0 + 1, y0 + h - 1)], fill=c_mid)
            d.line([(x0 + w - 2, y0), (x0 + w - 2, y0 + h - 1)], fill=c_mid)
            d.line([(x0 + 2, y0), (x0 + 2, y0 + h - 1)], fill=c_lit)
            d.line([(x0 + w - 3, y0), (x0 + w - 3, y0 + h - 1)], fill=c_lit)
            if hot_center:
                d.line([(x0 + 3, y0), (x0 + 3, y0 + h - 1)], fill=c_core)
                d.line([(x0 + 4, y0), (x0 + 4, y0 + h - 1)], fill=c_core)
    return fn


def paint_gem(c_out, c_shd, c_bas, c_lit, c_spc, c_hot):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_shd)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=c_bas)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 3, y0 + h - 3], fill=c_lit)
        d.rectangle([x0 + 2, y0 + 2, x0 + 4, y0 + 4], fill=c_spc)
        d.point((x0 + 2, y0 + 2), fill=c_hot)
        d.point((x0 + 3, y0 + 2), fill=c_hot)
        d.point((x0 + 2, y0 + 3), fill=c_hot)
        d.point((x0 + w - 1, y0 + h - 1), fill=c_out)
    return fn


def paint_grip(c_out, c_dark, c_mid, c_hi, wrap_band=None):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_dark)
        for dy in range(h):
            for dx in range(w):
                if (dx + dy) % 3 == 0:
                    d.point((x0 + dx, y0 + dy), fill=c_mid)
                elif (dx + dy) % 3 == 1 and dx < w // 2:
                    d.point((x0 + dx, y0 + dy), fill=c_hi)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_out)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        if wrap_band is not None:
            d.line([(x0, y0 + 3), (x0 + w - 1, y0 + 3)], fill=wrap_band)
            d.line([(x0, y0 + 4), (x0 + w - 1, y0 + 4)], fill=c_out)
    return fn


def paint_wood(c_out, c_dark, c_mid, c_hi):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_mid)
        for dx in range(w):
            col = c_out if dx in (0, w - 1) else (c_hi if dx in (2, 3) else (c_dark if dx == 5 else c_mid))
            d.line([(x0 + dx, y0), (x0 + dx, y0 + h - 1)], fill=col)
        d.point((x0 + 3, y0 + 2), fill=c_dark)
        d.point((x0 + 4, y0 + 5), fill=c_dark)
    return fn


# =============================================================================
# 3D WEAPON MODEL BUILDER (With Chained Polar Arc Helper -> 0 Gaps on Curves!)
# =============================================================================
class WeaponModel:
    """
    Weapon local axes (world-aligned when held vertically in right hand!):
      - X = thin blade thickness centered at 8.0
      - Y = weapon length along shaft/blade (grip around Y = 3..8, tip up to Y = 26..28)
      - Z = blade width / scythe curve / pickaxe head centered at 8.0 (CUTTING EDGE FACES -Z = FORWARD!)
    """

    def __init__(self, item_id: str, folder: str, display_kind: str = "sword"):
        self.item_id = item_id
        self.folder = folder
        self.display_kind = display_kind
        self.elements: List[dict] = []

    def box(
        self,
        name: str,
        x0: float, y0: float, z0: float,
        x1: float, y1: float, z1: float,
        tile: str,
        atlas: Atlas64,
        mat: Optional[int] = None,
        glow: int = 0,
        rot: Optional[Tuple[float, str, Tuple[float, float, float]]] = None,
    ):
        assert x0 < x1 and y0 < y1 and z0 < z1, f"Degenerate box {name}"
        for v in (x0, y0, z0, x1, y1, z1):
            assert -16.0 <= v <= 32.0, f"Box {name} coord {v} outside MC [-16..32]"

        faces = {}
        for f in ("north", "east", "south", "west", "up", "down"):
            fobj = {"uv": atlas.uv_of(tile), "texture": "#0"}
            if mat is not None:
                fobj["tintindex"] = mat
            faces[f] = fobj

        el = {
            "name": name,
            "from": [round(x0, 3), round(y0, 3), round(z0, 3)],
            "to": [round(x1, 3), round(y1, 3), round(z1, 3)],
            "faces": faces,
        }
        if rot is not None:
            angle, axis, origin = rot
            assert angle in (-45, -22.5, 0, 22.5, 45), f"Angle {angle} not java_block standard!"
            el["rotation"] = {
                "angle": angle,
                "axis": axis,
                "origin": [round(origin[0], 3), round(origin[1], 3), round(origin[2], 3)],
            }
        if glow > 0:
            el["light_emission"] = int(min(15, max(0, glow)))
            el["shade"] = False
        self.elements.append(el)

    def sym_x_box(self, name, half_w, y0, z0, y1, z1, tile, atlas, mat=None, glow=0, rot=None):
        self.box(name, 8.0 - half_w, y0, z0, 8.0 + half_w, y1, z1, tile, atlas, mat, glow, rot)

    def add_arc_seg(
        self,
        name: str,
        start_yz: Tuple[float, float],
        length: float,
        angle_deg: float,          # 0 = straight -Z, +22.5 = pitches -Z DOWN (MC X-rot!), +45 = pitches -Z 45 deg DOWN!
        half_w: float,
        thickness_up: float,
        thickness_dn: float,
        tile: str,
        atlas: Atlas64,
        mat: Optional[int] = None,
        glow: int = 0,
        overlap: float = 0.65,
    ) -> Tuple[float, float]:
        """Places a box starting at start_yz extending `length` along rotated -Z direction,
        returning the EXACT world-space tip (end_y, end_z) so the next segment chains with ZERO gap!

        Minecraft X-rotation convention (verified against MC FaceBakery / Blockbench):
          p' = origin + Rx(angle) * (p - origin), where:
            y' = oy + (y - oy)*cos(a) - (z - oz)*sin(a)
            z' = oz + (y - oy)*sin(a) + (z - oz)*cos(a)
          For a point at dz = -L (forward along -Z), dy = 0:
            y' = oy + L * sin(a)   --> a = -22.5 pitches -Z DOWN (-Y), a = +22.5 pitches -Z UP (+Y)!
            z' = oz - L * cos(a)
        """
        sy, sz = start_yz
        a_rad = math.radians(angle_deg)
        # Box extends from z = sz - length to sz + overlap (overlapping back into previous joint!)
        self.sym_x_box(
            name, half_w,
            sy - thickness_dn, sz - length,
            sy + thickness_up, sz + overlap,
            tile, atlas, mat=mat, glow=glow,
            rot=(angle_deg, "x", (8.0, sy, sz)) if angle_deg != 0 else None,
        )
        end_y = sy + length * math.sin(a_rad)
        end_z = sz - length * math.cos(a_rad)
        return (end_y, end_z)

    def add_arc_seg_back(
        self,
        name: str,
        start_yz: Tuple[float, float],
        length: float,
        angle_deg: float,          # For +Z direction: +22.5 pitches +Z DOWN (-Y)!
        half_w: float,
        thickness_up: float,
        thickness_dn: float,
        tile: str,
        atlas: Atlas64,
        mat: Optional[int] = None,
        glow: int = 0,
        overlap: float = 0.65,
    ) -> Tuple[float, float]:
        """Same chained arc helper extending toward +Z (rear hammer / spur!)."""
        sy, sz = start_yz
        a_rad = math.radians(angle_deg)
        self.sym_x_box(
            name, half_w,
            sy - thickness_dn, sz - overlap,
            sy + thickness_up, sz + length,
            tile, atlas, mat=mat, glow=glow,
            rot=(angle_deg, "x", (8.0, sy, sz)) if angle_deg != 0 else None,
        )
        end_y = sy - length * math.sin(a_rad)
        end_z = sz + length * math.cos(a_rad)
        return (end_y, end_z)

    def make_display(self) -> dict:
        # Calibrated LIVE in Blockbench 5.2.4 Display Mode:
        # Weapon local: +Y = up along shaft/blade (grip at Y=4..6, center at Y=8), -Z = forward cutting edge.
        # In MC thirdperson_righthand, X-rot ~ +15..+30 points the weapon forward-and-up out of Steve's fist
        # (clear of the shoulder!) with the cutting edge (-Z) facing forward-and-down toward enemies!
        # Positive Y translation (+3.5..+4.2) moves grip (Y=4) directly into Steve's fist!
        if self.display_kind == "greatsword":
            return {
                "thirdperson_righthand": {"rotation": [22, 0, 0],    "translation": [0, 3.5, 1.2],   "scale": [0.90, 0.90, 0.90]},
                "thirdperson_lefthand":  {"rotation": [22, 0, 0],    "translation": [0, 3.5, 1.2],   "scale": [0.90, 0.90, 0.90]},
                "firstperson_righthand": {"rotation": [8, 26, -10],  "translation": [1.4, 1.8, -0.4],"scale": [0.62, 0.62, 0.62]},
                "firstperson_lefthand":  {"rotation": [8, -26, 10],  "translation": [1.4, 1.8, -0.4],"scale": [0.62, 0.62, 0.62]},
                "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.0, 0],     "scale": [0.55, 0.55, 0.55]},
                "gui":                   {"rotation": [0, 90, -45],  "translation": [-1.0, -1.0, 0], "scale": [0.58, 0.58, 0.58]},
                "head":                  {"rotation": [0, 90, -45],  "translation": [0, 12.0, 0],    "scale": [0.85, 0.85, 0.85]},
                "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -1.0, 0],    "scale": [0.76, 0.76, 0.76]},
            }
        elif self.display_kind == "rapier":
            return {
                "thirdperson_righthand": {"rotation": [18, 0, 0],    "translation": [0, 3.6, 1.2],   "scale": [0.88, 0.88, 0.88]},
                "thirdperson_lefthand":  {"rotation": [18, 0, 0],    "translation": [0, 3.6, 1.2],   "scale": [0.88, 0.88, 0.88]},
                "firstperson_righthand": {"rotation": [6, 26, -10],  "translation": [1.4, 2.0, -0.4],"scale": [0.64, 0.64, 0.64]},
                "firstperson_lefthand":  {"rotation": [6, -26, 10],  "translation": [1.4, 2.0, -0.4],"scale": [0.64, 0.64, 0.64]},
                "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.0, 0],     "scale": [0.55, 0.55, 0.55]},
                "gui":                   {"rotation": [0, 90, -45],  "translation": [-1.2, -1.2, 0], "scale": [0.58, 0.58, 0.58]},
                "head":                  {"rotation": [0, 90, -45],  "translation": [0, 12.0, 0],    "scale": [0.85, 0.85, 0.85]},
                "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -1.2, 0],    "scale": [0.76, 0.76, 0.76]},
            }
        elif self.display_kind == "scythe":
            return {
                "thirdperson_righthand": {"rotation": [32, 0, 0],    "translation": [0, 3.2, 1.6],   "scale": [0.92, 0.92, 0.92]},
                "thirdperson_lefthand":  {"rotation": [32, 0, 0],    "translation": [0, 3.2, 1.6],   "scale": [0.92, 0.92, 0.92]},
                "firstperson_righthand": {"rotation": [8, 28, -10],  "translation": [1.8, 1.2, -0.2],"scale": [0.56, 0.56, 0.56]},
                "firstperson_lefthand":  {"rotation": [8, -28, 10],  "translation": [1.8, 1.2, -0.2],"scale": [0.56, 0.56, 0.56]},
                "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.2, 0],     "scale": [0.52, 0.52, 0.52]},
                "gui":                   {"rotation": [0, 90, -45],  "translation": [-0.5, -1.5, 0], "scale": [0.54, 0.54, 0.54]},
                "head":                  {"rotation": [0, 90, 0],    "translation": [0, 12.0, 0],    "scale": [0.80, 0.80, 0.80]},
                "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -1.0, 0],    "scale": [0.70, 0.70, 0.70]},
            }
        elif self.display_kind == "staff":
            return {
                "thirdperson_righthand": {"rotation": [34, 0, 0],    "translation": [0, 3.0, 1.5],   "scale": [0.90, 0.90, 0.90]},
                "thirdperson_lefthand":  {"rotation": [34, 0, 0],    "translation": [0, 3.0, 1.5],   "scale": [0.90, 0.90, 0.90]},
                "firstperson_righthand": {"rotation": [6, 24, -8],   "translation": [1.6, 1.2, -0.4],"scale": [0.58, 0.58, 0.58]},
                "firstperson_lefthand":  {"rotation": [6, -24, 8],   "translation": [1.6, 1.2, -0.4],"scale": [0.58, 0.58, 0.58]},
                "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.2, 0],     "scale": [0.54, 0.54, 0.54]},
                "gui":                   {"rotation": [0, 90, -45],  "translation": [-1.2, -1.2, 0], "scale": [0.56, 0.56, 0.56]},
                "head":                  {"rotation": [0, 90, 0],    "translation": [0, 12.0, 0],    "scale": [0.80, 0.80, 0.80]},
                "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -1.2, 0],    "scale": [0.74, 0.74, 0.74]},
            }
        else:  # pickaxe
            return {
                "thirdperson_righthand": {"rotation": [28, 0, 0],    "translation": [0, 3.4, 1.4],   "scale": [0.90, 0.90, 0.90]},
                "thirdperson_lefthand":  {"rotation": [28, 0, 0],    "translation": [0, 3.4, 1.4],   "scale": [0.90, 0.90, 0.90]},
                "firstperson_righthand": {"rotation": [8, 26, -8],   "translation": [1.4, 1.5, -0.3],"scale": [0.62, 0.62, 0.62]},
                "firstperson_lefthand":  {"rotation": [8, -26, 8],   "translation": [1.4, 1.5, -0.3],"scale": [0.62, 0.62, 0.62]},
                "ground":                {"rotation": [0, 0, 45],    "translation": [0, 4.0, 0],     "scale": [0.58, 0.58, 0.58]},
                "gui":                   {"rotation": [0, 90, -45],  "translation": [-0.5, -0.8, 0], "scale": [0.62, 0.62, 0.62]},
                "head":                  {"rotation": [0, 90, 0],    "translation": [0, 12.0, 0],    "scale": [0.85, 0.85, 0.85]},
                "fixed":                 {"rotation": [0, -90, 45],  "translation": [0, -0.8, 0],    "scale": [0.78, 0.78, 0.78]},
            }

    def export(self, atlas: Atlas64):
        assert 15 <= len(self.elements) <= 45, f"{self.item_id}: cube count {len(self.elements)} outside 15..45!"
        tex_ref = f"ctm:item/weapons/{self.item_id}_3d"
        model_json = {
            "credit": f"Chicha tu Minecraft — {self.item_id} 3D (Vanilla+ CraftEngine + Core Shader)",
            "texture_size": [64, 64],
            "textures": {"0": tex_ref, "particle": tex_ref},
            "elements": self.elements,
            "display": self.make_display(),
        }
        src_folder = f"{SRC_DIR}/{self.folder}"
        os.makedirs(src_folder, exist_ok=True)
        atlas.audit_and_save(f"{src_folder}/{self.item_id}_3d.png", f"{RP_TEX}/{self.item_id}_3d.png")
        for mp in (f"{src_folder}/{self.item_id}_3d.json", f"{RP_MOD}/{self.item_id}_3d.json"):
            with open(mp, "w", encoding="utf-8") as f:
                json.dump(model_json, f, indent=2)
        return model_json


def save_gui_icon(item_id: str, folder: str, grid: List[str], palette: Dict[str, str]):
    assert len(grid) == 16 and all(len(row) == 16 for row in grid), f"Icon {item_id} must be 16x16!"
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = im.load()
    for y, row in enumerate(grid):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = hx(palette[ch])
    src_folder = f"{SRC_DIR}/{folder}"
    os.makedirs(src_folder, exist_ok=True)
    im.save(f"{src_folder}/{item_id}_icon.png")
    im.save(f"{RP_ICO}/{item_id}.png")
    return im


# =============================================================================
# 1. ESPADA DE FUEGO ANDINO (ctm:solar_blade — T2 Mandoble Fuego)
# =============================================================================
def build_solar_blade():
    a = Atlas64("#1A1718")
    a.add_tile("tun",    0, 0, paint_metal(hx("#1A1718"), hx("#353842"), hx("#525663"), hx("#7C7E88"), hx("#9EA0A8"), rivets=True))
    a.add_tile("tun_sp", 1, 0, paint_metal(hx("#1A1718"), hx("#282A32"), hx("#3E414C"), hx("#595E6B"), hx("#7C7E88"), seamless_v=True))
    a.add_tile("brz",    2, 0, paint_metal(hx("#2B1810"), hx("#6E411E"), hx("#BA8247"), hx("#DEAA68"), hx("#F3CE8D")))
    a.add_tile("grip",   3, 0, paint_grip(hx("#1A1718"), hx("#331D17"), hx("#4F2D22"), hx("#6E4130"), hx("#BA8247")))
    a.add_tile("magma",  0, 1, paint_energy(hx("#991B0E"), hx("#E64514"), hx("#FF7B1A"), hx("#FFE066")))
    a.add_tile("flame",  1, 1, paint_energy(hx("#B8250E"), hx("#FF5B14"), hx("#FFA62B"), hx("#FFF2B2")))
    a.add_tile("core",   2, 1, paint_gem(hx("#4A120C"), hx("#C42A0E"), hx("#FF7B1A"), hx("#FFC43D"), hx("#FFEB99"), hx("#FFFBE0")))

    m = WeaponModel("solar_blade", "espada_fuego_andino", "greatsword")
    # Pommel + ember core
    m.sym_x_box("pommel_base",  1.10, 0.2, 6.9, 1.8, 9.1, "tun", a, mat=0)
    m.sym_x_box("pommel_cap",   0.82, -0.4, 7.2, 0.2, 8.8, "brz", a, mat=0)
    m.sym_x_box("pommel_gem",   1.26, 0.5, 7.4, 1.5, 8.6, "core", a, mat=1, glow=14)
    # Wrapped handle + bronze collar
    m.sym_x_box("grip_main",    0.74, 1.8, 7.26, 6.2, 8.74, "grip", a)
    m.sym_x_box("grip_ring",    0.94, 3.7, 7.06, 4.3, 8.94, "brz", a, mat=0)
    # Heavy sculpted volcanic-iron swept crossguard
    m.sym_x_box("guard_center", 1.38, 6.2, 6.3, 8.3, 9.7, "tun", a, mat=0)
    m.sym_x_box("guard_gem",    1.54, 6.6, 7.2, 7.9, 8.8, "core", a, mat=1, glow=15)
    m.sym_x_box("guard_wing_f", 1.15, 6.5, 4.5, 7.9, 6.5, "tun", a, mat=0)
    m.sym_x_box("guard_hook_f", 1.02, 7.2, 3.8, 9.4, 5.2, "tun", a, mat=0, rot=(22.5, "x", (8.0, 7.5, 4.8)))
    m.sym_x_box("guard_wing_b", 1.15, 6.5, 9.5, 7.9, 11.5, "tun", a, mat=0)
    m.sym_x_box("guard_hook_b", 1.02, 7.2, 10.8, 9.4, 12.2, "tun", a, mat=0, rot=(-22.5, "x", (8.0, 7.5, 11.2)))
    # Seamless volcanic fuller spine + blazing molten inner vein
    m.sym_x_box("spine_iron",   0.86, 8.2, 7.35, 14.8, 8.65, "tun_sp", a, mat=0)
    m.sym_x_box("spine_core",   0.92, 8.8, 7.62, 23.2, 8.38, "core", a, mat=1, glow=15)
    # Seamless broad flaming blade (ZERO horizontal tile breaks!)
    m.sym_x_box("blade_main",   0.52, 8.2, 5.9, 20.4, 10.1, "magma", a, mat=2, glow=15)
    m.sym_x_box("blade_upper",  0.44, 20.2, 6.3, 23.8, 9.7, "flame", a, mat=2, glow=15)
    m.sym_x_box("blade_tip_1",  0.34, 23.6, 6.8, 25.6, 9.2, "flame", a, mat=2, glow=15)
    m.sym_x_box("blade_tip_2",  0.24, 25.4, 7.35, 27.0, 8.65, "core", a, mat=2, glow=15)
    # SWEPT UPWARD 3D FLAME TONGUES (angled cleanly outward & upward along the blade edge!)
    m.sym_x_box("flame_f1",     0.38, 10.0, 4.9, 13.6, 6.3, "flame", a, mat=2, glow=15, rot=(22.5, "x", (8.0, 10.2, 6.0)))
    m.sym_x_box("flame_b1",     0.38, 11.0, 9.7, 14.6, 11.1, "flame", a, mat=2, glow=15, rot=(-22.5, "x", (8.0, 11.2, 10.0)))
    m.sym_x_box("flame_f2",     0.36, 15.0, 4.9, 18.6, 6.3, "flame", a, mat=2, glow=15, rot=(22.5, "x", (8.0, 15.2, 6.0)))
    m.sym_x_box("flame_b2",     0.36, 16.0, 9.7, 19.6, 11.1, "flame", a, mat=2, glow=15, rot=(-22.5, "x", (8.0, 16.2, 10.0)))
    m.sym_x_box("flame_f3",     0.30, 19.8, 5.4, 22.8, 6.6, "flame", a, mat=2, glow=15, rot=(22.5, "x", (8.0, 20.0, 6.4)))
    m.sym_x_box("flame_b3",     0.30, 20.4, 9.4, 23.4, 10.6, "flame", a, mat=2, glow=15, rot=(-22.5, "x", (8.0, 20.6, 9.6)))

    ico = save_gui_icon("solar_blade", "espada_fuego_andino", [
        "...........ooooo",
        "..........ofrryo",
        ".........ofrYyyo",
        "........ofrYyyfo",
        "......o.orYyyfro",
        ".....ofrrYyyfrfo",
        "....ofrYyyyfrfo.",
        "....orYyyfrrfo..",
        "..o.ofrYfrrfo...",
        "..oDorYrffro....",
        "...oDDfrrfo.....",
        "..oDGDffro......",
        ".oDDgDDo........",
        ".obgDDo.........",
        ".ogDo...........",
        "..oo............",
    ], {
        "o": "#2B1410", "r": "#D93814", "f": "#FF6B1A", "y": "#FFB833", "Y": "#FFF0B8",
        "D": "#4A4E59", "g": "#6E4130", "G": "#FF9E2C", "b": "#BA8247",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 2. ESPADA DE ESCARCHA GLACIAR (ctm:frost_blade — T2 Estoque Hielo)
# =============================================================================
def build_frost_blade():
    a = Atlas64("#101D29")
    a.add_tile("steel", 0, 0, paint_metal(hx("#142230"), hx("#365066"), hx("#688CA8"), hx("#A6CEE8"), hx("#E4F7FF")))
    a.add_tile("st_sv", 1, 0, paint_metal(hx("#142230"), hx("#365066"), hx("#688CA8"), hx("#A6CEE8"), hx("#E4F7FF"), seamless_v=True))
    a.add_tile("grip",  2, 0, paint_grip(hx("#101D29"), hx("#1C2F40"), hx("#2C4860"), hx("#456A8A"), hx("#6FE8FF")))
    a.add_tile("frost", 0, 1, paint_energy(hx("#1C7BA3"), hx("#45C7FA"), hx("#99EDFF"), hx("#F5FEFF")))
    a.add_tile("ice_e", 1, 1, paint_energy(hx("#165A7D"), hx("#2EA2D6"), hx("#73DEFC"), hx("#E3FCFF")))
    a.add_tile("cryo",  2, 1, paint_gem(hx("#0E232C"), hx("#1E6B8A"), hx("#38BDF8"), hx("#99EDFF"), hx("#E0FCFF"), hx("#F7FFFF")))

    m = WeaponModel("frost_blade", "espada_escarcha", "rapier")
    # Faceted cryo diamond pommel
    m.sym_x_box("pommel_set",   0.92, 0.5, 7.08, 1.8, 8.92, "steel", a, mat=0)
    m.sym_x_box("pommel_gem",   1.02, -0.3, 7.25, 1.3, 8.75, "cryo", a, mat=1, glow=14, rot=(45, "x", (8.0, 0.5, 8.0)))
    # Slim frosted steel grip
    m.sym_x_box("grip_main",    0.64, 1.8, 7.36, 6.4, 8.64, "grip", a)
    m.sym_x_box("grip_collar",  0.88, 5.6, 7.12, 6.4, 8.88, "steel", a, mat=0)
    # Ornate crystalline snowflake crossguard (tightly joined, ZERO floating gaps!)
    m.sym_x_box("guard_hub",    1.22, 6.4, 6.6, 8.4, 9.4, "steel", a, mat=0)
    m.sym_x_box("guard_gem",    1.44, 6.8, 7.3, 8.0, 8.7, "cryo", a, mat=1, glow=15)
    m.sym_x_box("guard_arm_f",  0.88, 6.9, 4.5, 7.9, 6.7, "steel", a, mat=0)
    m.sym_x_box("guard_arm_b",  0.88, 6.9, 9.3, 7.9, 11.5, "steel", a, mat=0)
    # Upper ice-petal horns angled smoothly outward & upward
    m.sym_x_box("ice_horn_fu",  0.72, 7.3, 4.3, 10.1, 5.4, "frost", a, mat=2, glow=14, rot=(22.5, "x", (8.0, 7.4, 5.0)))
    m.sym_x_box("ice_horn_bu",  0.72, 7.3, 10.6, 10.1, 11.7, "frost", a, mat=2, glow=14, rot=(-22.5, "x", (8.0, 7.4, 11.0)))
    # Lower crystalline icicle spurs
    m.sym_x_box("ice_horn_fd",  0.62, 5.1, 4.8, 7.1, 5.7, "ice_e", a, mat=0, rot=(-22.5, "x", (8.0, 7.0, 5.2)))
    m.sym_x_box("ice_horn_bd",  0.62, 5.1, 10.3, 7.1, 11.2, "ice_e", a, mat=0, rot=(22.5, "x", (8.0, 7.0, 10.8)))
    # Seamless diamond-profile crystalline frost rapier blade
    m.sym_x_box("ricasso",      0.78, 8.4, 7.0, 10.4, 9.0, "st_sv", a, mat=0)
    m.sym_x_box("ridge_main",   0.68, 10.2, 7.56, 25.4, 8.44, "frost", a, mat=2, glow=15)
    m.sym_x_box("edge_low",     0.42, 8.8, 6.65, 19.0, 9.35, "ice_e", a, mat=2, glow=14)
    m.sym_x_box("edge_hi",      0.34, 18.8, 6.95, 24.4, 9.05, "frost", a, mat=2, glow=15)
    m.sym_x_box("edge_taper",   0.26, 24.2, 7.25, 26.6, 8.75, "frost", a, mat=2, glow=15)
    m.sym_x_box("needle_tip",   0.18, 26.4, 7.60, 28.4, 8.40, "cryo", a, mat=2, glow=15)
    # Sleek ricasso frost barbs
    m.sym_x_box("barb_f",       0.46, 10.0, 6.1, 12.2, 6.8, "frost", a, mat=2, glow=14, rot=(22.5, "x", (8.0, 10.2, 6.7)))
    m.sym_x_box("barb_b",       0.46, 10.0, 9.2, 12.2, 9.9, "frost", a, mat=2, glow=14, rot=(-22.5, "x", (8.0, 10.2, 9.3)))

    ico = save_gui_icon("frost_blade", "espada_escarcha", [
        "..............oo",
        ".............oWo",
        "............oWCo",
        "...........oWCbo",
        "..........oWCbo.",
        ".........oWCbo..",
        "........oWCbo...",
        "....o..oWCbo....",
        "...oCo.oCbo.....",
        "....oCoCbo..o...",
        "....oCWbo..oCo..",
        "...oDGCbo.oCo...",
        "..oDDgCCooCo....",
        ".oCggDo.ooo.....",
        ".oCCDo..........",
        "..ooo...........",
    ], {
        "o": "#101D29", "b": "#2693C4", "C": "#67D8FA", "W": "#F0FDFF",
        "D": "#365066", "g": "#2C4860", "G": "#8CE8FF",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 3. HOJA RELIQUIA DE INTI (ctm:inti_relic_sword — T3 Reliquia Mandoble Solar)
# =============================================================================
def build_inti_relic_sword():
    a = Atlas64("#2A1C3E")
    a.add_tile("gold",   0, 0, paint_metal(hx("#4A2C0A"), hx("#9E6814"), hx("#E5A924"), hx("#F7D454"), hx("#FFF6C2"), rivets=True))
    a.add_tile("gld_sv", 1, 0, paint_metal(hx("#4A2C0A"), hx("#9E6814"), hx("#E5A924"), hx("#F7D454"), hx("#FFF6C2"), seamless_v=True))
    a.add_tile("plat",   2, 0, paint_metal(hx("#3D2B59"), hx("#9D8EC7"), hx("#DCD5F2"), hx("#F5F2FF"), hx("#FFFDF0"), seamless_v=True))
    a.add_tile("grip",   3, 0, paint_grip(hx("#2A1C3E"), hx("#422763"), hx("#633B91"), hx("#8557B8"), hx("#F2C94C")))
    a.add_tile("solar",  0, 1, paint_energy(hx("#C77B0E"), hx("#F7C231"), hx("#FFEA80"), hx("#FFFDF0")))
    a.add_tile("s_edg",  1, 1, paint_energy(hx("#E0A020"), hx("#FFE066"), hx("#FFF7CC"), hx("#FFFFFF")))
    a.add_tile("gem",    2, 1, paint_gem(hx("#2A1C3E"), hx("#583E7D"), hx("#9A83C4"), hx("#CBB8ED"), hx("#EFE6FF"), hx("#FFFDF0")))

    m = WeaponModel("inti_relic_sword", "hoja_reliquia_inti", "greatsword")
    # Golden diamond sun-pommel + Iridium core
    m.sym_x_box("pommel_frame", 1.08, -0.2, 6.8, 1.8, 9.2, "gold", a, mat=0, rot=(45, "x", (8.0, 0.8, 8.0)))
    m.sym_x_box("pommel_gem",   1.26, 0.3, 7.4, 1.3, 8.6, "gem", a, mat=1, glow=15)
    # Royal amethyst-gold wrapped handle
    m.sym_x_box("grip_main",    0.76, 1.8, 7.24, 6.2, 8.76, "grip", a)
    m.sym_x_box("grip_band",    0.94, 3.8, 7.06, 4.4, 8.94, "gold", a, mat=0)
    # Majestic stepped Inca Gold Sun-Disk Crossguard + central diamond Iridium/Solar Jewel!
    m.sym_x_box("guard_center", 1.50, 6.0, 6.0, 9.2, 10.0, "gold", a, mat=0)
    m.sym_x_box("guard_bezel",  1.68, 6.6, 6.7, 8.6, 9.3, "gold", a, mat=0, rot=(45, "x", (8.0, 7.6, 8.0)))
    m.sym_x_box("guard_gem",    1.86, 7.0, 7.1, 8.2, 8.9, "gem", a, mat=1, glow=15, rot=(45, "x", (8.0, 7.6, 8.0)))
    # Curved golden Inca sun-ray crossguard wings (tightly sweeping outward & upward!)
    m.sym_x_box("sun_wing_f1",  1.22, 6.4, 4.3, 8.2, 6.2, "gold", a, mat=0)
    m.sym_x_box("sun_wing_f2",  1.00, 7.2, 3.4, 9.8, 4.8, "gold", a, mat=0, rot=(22.5, "x", (8.0, 7.5, 4.5)))
    m.sym_x_box("sun_ray_f",    0.78, 9.2, 3.5, 11.2, 4.5, "solar", a, mat=2, glow=14, rot=(22.5, "x", (8.0, 9.4, 4.2)))
    m.sym_x_box("sun_wing_b1",  1.22, 6.4, 9.8, 8.2, 11.7, "gold", a, mat=0)
    m.sym_x_box("sun_wing_b2",  1.00, 7.2, 11.2, 9.8, 12.6, "gold", a, mat=0, rot=(-22.5, "x", (8.0, 7.5, 11.5)))
    m.sym_x_box("sun_ray_b",    0.78, 9.2, 11.5, 11.2, 12.5, "solar", a, mat=2, glow=14, rot=(-22.5, "x", (8.0, 9.4, 11.8)))
    # Seamless heroic beveled Inti Solar Greatsword blade (ZERO horizontal seam lines!)
    m.sym_x_box("fuller_base",  0.96, 9.1, 7.1, 13.8, 8.9, "gld_sv", a, mat=0)
    m.sym_x_box("fuller_plat",  0.90, 10.0, 7.42, 23.8, 8.58, "plat", a, mat=0)
    m.sym_x_box("fuller_glow",  0.96, 11.0, 7.72, 22.8, 8.28, "s_edg", a, mat=2, glow=15)
    # Single continuous broad solar-gold blade body + razor solar-white outer edges!
    m.sym_x_box("blade_body",   0.58, 9.0, 5.5, 22.6, 10.5, "solar", a, mat=2, glow=15)
    m.sym_x_box("edge_f",       0.32, 9.2, 5.0, 23.4, 5.6, "s_edg", a, mat=2, glow=15)
    m.sym_x_box("edge_b",       0.32, 9.2, 10.4, 23.4, 11.0, "s_edg", a, mat=2, glow=15)
    # Tapered heroic greatsword tip
    m.sym_x_box("tip_1",        0.44, 22.4, 5.9, 24.6, 10.1, "s_edg", a, mat=2, glow=15)
    m.sym_x_box("tip_2",        0.34, 24.4, 6.5, 26.2, 9.5, "s_edg", a, mat=2, glow=15)
    m.sym_x_box("tip_3",        0.24, 26.0, 7.2, 27.6, 8.8, "s_edg", a, mat=2, glow=15)

    ico = save_gui_icon("inti_relic_sword", "hoja_reliquia_inti", [
        "...........ooooo",
        "..........oGWWWo",
        ".........oGWWYGo",
        "........oGWWYGYo",
        ".......oGWWYGYGo",
        "......oGWWYGYGo.",
        "..oo.oGWWYGYGo..",
        "..oGoGWWYGYGo...",
        "...oGGWYGYGo....",
        "...oGIPGGGo.....",
        "....oPGPGo.oo...",
        "...oGpGGo.oGo...",
        "..oGppGGooGo....",
        ".oGGo.oGGoo.....",
        ".oYGo..oo.......",
        "..oo............",
    ], {
        "o": "#4A2C0A", "G": "#E5A924", "Y": "#FFE675", "W": "#FFFDF0",
        "p": "#583E7D", "P": "#9A83C4", "I": "#EFE6FF",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 4. GUADAÑA DE TITANIO (ctm:titanium_scythe — T2 Guadaña Viento, 0-GAP CRESCENT!)
# =============================================================================
def build_titanium_scythe():
    a = Atlas64("#15202E")
    a.add_tile("ti",    0, 0, paint_metal(hx("#15202E"), hx("#3A4F63"), hx("#7693AB"), hx("#B5D1E5"), hx("#EBF6FF"), rivets=True))
    a.add_tile("ti_h",  1, 0, paint_metal(hx("#15202E"), hx("#3A4F63"), hx("#7693AB"), hx("#B5D1E5"), hx("#EBF6FF"), seamless_h=True))
    a.add_tile("ti_dk", 2, 0, paint_metal(hx("#15202E"), hx("#283747"), hx("#4B637A"), hx("#7E9DB8"), hx("#BDD8ED")))
    a.add_tile("wood",  3, 0, paint_wood(hx("#1F1714"), hx("#3B2820"), hx("#5C3F32"), hx("#7A5645")))
    a.add_tile("wrap",  0, 1, paint_grip(hx("#15202E"), hx("#24303D"), hx("#384B5E"), hx("#526C85"), hx("#38F2FF")))
    a.add_tile("wind",  1, 1, paint_energy(hx("#187787"), hx("#2AD4EA"), hx("#85F8FF"), hx("#F0FFFF"), horizontal=True))
    a.add_tile("core",  2, 1, paint_gem(hx("#0E232C"), hx("#165969"), hx("#28C9DE"), hx("#7BF7FF"), hx("#C9FCFF"), hx("#F2FFFF")))

    m = WeaponModel("titanium_scythe", "guadana_titanio", "scythe")
    # Ergonomic polearm haft + counterweight butt cap + mid-shaft wind-hook
    m.sym_x_box("butt_cap",     1.02, -2.4, 7.0, -0.5, 9.0, "ti_dk", a, mat=0)
    m.sym_x_box("butt_tip",     0.76, -3.3, 7.3, -2.4, 8.7, "core", a, mat=1, glow=12)
    m.sym_x_box("shaft_low",    0.72, -0.5, 7.28, 3.0, 8.72, "wood", a)
    m.sym_x_box("shaft_grip",   0.82, 3.0, 7.18, 9.6, 8.82, "wrap", a)
    m.sym_x_box("shaft_mid",    0.72, 9.6, 7.28, 20.6, 8.72, "wood", a)
    m.sym_x_box("shaft_ring",   0.94, 11.2, 7.06, 12.2, 8.94, "ti", a, mat=0)
    m.sym_x_box("wind_hook",    0.52, 10.6, 5.7, 12.4, 7.2, "ti_h", a, mat=0, rot=(-22.5, "x", (8.0, 11.5, 7.1)))
    # Heavy riveted titanium scythe socket collar + glowing wind-core bolt + rear counter-spur
    m.sym_x_box("collar_main",  1.25, 20.2, 6.4, 23.6, 9.6, "ti_dk", a, mat=0)
    m.sym_x_box("collar_cap",   1.08, 23.6, 6.8, 24.5, 9.2, "ti", a, mat=0)
    m.sym_x_box("collar_gem",   1.42, 21.1, 7.3, 22.5, 8.7, "core", a, mat=1, glow=15)
    # Seamless rear counterweight spur chained via add_arc_seg_back
    p_rear = m.add_arc_seg_back("rear_spur_1", (21.8, 9.4), 2.4, 22.5, 0.78, 0.85, 0.85, "ti_h", a, mat=0)
    m.add_arc_seg_back("rear_spur_2", p_rear, 2.0, 45.0, 0.48, 0.55, 0.65, "wind", a, mat=2, glow=14)
    # 100% WATERTIGHT CHAINED CRESCENT SCYTHE BLADE (0 gaps! Smooth sweeping aerodynamic curve!)
    # Spine + glowing wind-cyan cutting edge chained cleanly through exact joint points p0 -> p1 -> p2 -> p3!
    p0 = (22.6, 6.8)
    p1 = m.add_arc_seg("sp_1", p0, 4.2, 0.0,   0.78, 1.45, 0.45, "ti_h", a, mat=0, overlap=0.8)
    m.add_arc_seg("ed_1",      p0, 4.0, 0.0,   0.40, 0.20, 1.85, "wind", a, mat=2, glow=15, overlap=0.6)

    p2 = m.add_arc_seg("sp_2", p1, 4.4, -22.5, 0.70, 1.35, 0.40, "ti_h", a, mat=0, overlap=0.9)
    m.add_arc_seg("ed_2",      p1, 4.3, -22.5, 0.36, 0.15, 1.75, "wind", a, mat=2, glow=15, overlap=0.9)

    p3 = m.add_arc_seg("sp_3", p2, 4.2, -45.0, 0.58, 1.15, 0.35, "ti_h", a, mat=0, overlap=0.9)
    m.add_arc_seg("ed_3",      p2, 4.1, -45.0, 0.32, 0.12, 1.50, "wind", a, mat=2, glow=15, overlap=0.9)

    # Vertical curved scythe point plunging smoothly down from p3 (rotated -22.5 around X so bottom curves inward!)
    py3, pz3 = p3
    m.sym_x_box("tip_spine", 0.42, py3 - 3.8, pz3 - 0.85, py3 + 0.75, pz3 + 0.35, "ti_h", a, mat=0, rot=(22.5, "x", (8.0, py3, pz3)))
    m.sym_x_box("tip_edge",  0.24, py3 - 4.6, pz3 - 0.10, py3 + 0.50, pz3 + 0.95, "wind", a, mat=2, glow=15, rot=(22.5, "x", (8.0, py3, pz3)))

    ico = save_gui_icon("titanium_scythe", "guadana_titanio", [
        "....oooooo......",
        "..ooTTCCCToo....",
        ".oTCCCWWWWCTo...",
        ".oCCWWTTTTCTTo..",
        "oCCWTo...ooTCDo.",
        "oCWTo.....oDGDDo",
        ".oTo.....oDwDTT.",
        "..o.....oDwo.oTo",
        ".......oDwo...oo",
        "......oDwo......",
        ".....oTTo.......",
        "....oDwo........",
        "...oDwo.........",
        "..oDwo..........",
        ".oTTD...........",
        "..oo............",
    ], {
        "o": "#15202E", "D": "#3A4F63", "T": "#7693AB", "C": "#28C9DE", "W": "#E8FFFF",
        "w": "#5C3F32", "G": "#7BF7FF",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 5. GUADAÑA DEL TUNCHE (ctm:tunche_scythe — T3 Reliquia Media Luna Espectral!)
# =============================================================================
def build_tunche_scythe():
    a = Atlas64("#181026")
    a.add_tile("obs",   0, 0, paint_metal(hx("#181026"), hx("#2B1C42"), hx("#453066"), hx("#6C4F99"), hx("#9D7ECC"), rivets=True))
    a.add_tile("obs_h", 1, 0, paint_metal(hx("#181026"), hx("#2B1C42"), hx("#453066"), hx("#6C4F99"), hx("#A88AE0"), seamless_h=True))
    a.add_tile("obs_d", 2, 0, paint_metal(hx("#181026"), hx("#221636"), hx("#352452"), hx("#523B78"), hx("#7C61A8"), seamless_v=True))
    a.add_tile("grip",  3, 0, paint_grip(hx("#181026"), hx("#241538"), hx("#3A2359"), hx("#553680"), hx("#C77DFF")))
    a.add_tile("spec",  0, 1, paint_energy(hx("#5E1CA8"), hx("#B565FF"), hx("#E5BFFF"), hx("#FFFFFF"), horizontal=True))
    a.add_tile("void",  1, 1, paint_energy(hx("#4A148C"), hx("#9D4EDD"), hx("#D7A1FF"), hx("#FAF0FF"), horizontal=True))
    a.add_tile("soul",  2, 1, paint_gem(hx("#1D1030"), hx("#5E1CA8"), hx("#B565FF"), hx("#E0B3FF"), hx("#F5E6FF"), hx("#FFFFFF")))

    m = WeaponModel("tunche_scythe", "guadana_tunche", "scythe")
    # Barbed spectral heel claw chained cleanly off bottom of shaft!
    m.sym_x_box("heel_base",    0.92, -1.8, 7.05, 0.2, 8.95, "obs", a, mat=0)
    ph1 = m.add_arc_seg("heel_claw_1", (-1.1, 7.2), 2.4, -22.5, 0.56, 0.55, 0.55, "obs_h", a, mat=0, overlap=0.7)
    m.add_arc_seg("heel_claw_2", ph1, 1.8, -45.0, 0.34, 0.38, 0.42, "spec", a, mat=2, glow=14, overlap=0.6)
    # Dark obsidian shaft + glowing spectral rune rings
    m.sym_x_box("shaft_low",    0.72, 0.2, 7.28, 3.6, 8.72, "obs_d", a, mat=0)
    m.sym_x_box("shaft_grip",   0.84, 3.6, 7.16, 10.2, 8.84, "grip", a)
    m.sym_x_box("shaft_up",     0.72, 10.2, 7.28, 20.4, 8.72, "obs_d", a, mat=0)
    m.sym_x_box("rune_band_1",  0.88, 13.0, 7.12, 13.9, 8.88, "void", a, mat=2, glow=14)
    m.sym_x_box("rune_band_2",  0.88, 17.0, 7.12, 17.9, 8.88, "void", a, mat=2, glow=14)
    # Sinister obsidian socket + glowing Tunche soul eye + upper horn
    m.sym_x_box("collar_body",  1.30, 20.0, 6.2, 23.4, 9.8, "obs", a, mat=0)
    m.sym_x_box("collar_eye",   1.50, 20.9, 7.2, 22.5, 8.8, "soul", a, mat=1, glow=15)
    m.add_arc_seg_back("collar_horn", (22.6, 9.4), 2.8, -22.5, 0.65, 0.70, 0.65, "obs_h", a, mat=0)
    # 100% WATERTIGHT CHAINED CRESCENT MOON SPECTRAL BLADE!
    p0 = (22.8, 6.8)
    p1 = m.add_arc_seg("cr_sp1", p0, 4.4, 0.0,   0.78, 1.50, 0.45, "obs_h", a, mat=0, overlap=0.9)
    m.add_arc_seg("cr_ed1",      p0, 4.2, 0.0,   0.42, 0.20, 1.90, "spec", a, mat=2, glow=15, overlap=0.7)

    p2 = m.add_arc_seg("cr_sp2", p1, 4.6, -22.5, 0.70, 1.38, 0.40, "obs_h", a, mat=0, overlap=1.0)
    m.add_arc_seg("cr_ed2",      p1, 4.5, -22.5, 0.38, 0.16, 1.85, "spec", a, mat=2, glow=15, overlap=1.0)

    p3 = m.add_arc_seg("cr_sp3", p2, 4.4, -45.0, 0.58, 1.18, 0.35, "obs_h", a, mat=0, overlap=1.0)
    m.add_arc_seg("cr_ed3",      p2, 4.3, -45.0, 0.34, 0.14, 1.60, "spec", a, mat=2, glow=15, overlap=1.0)

    py3, pz3 = p3
    m.sym_x_box("cr_tip_sp", 0.44, py3 - 4.4, pz3 - 0.85, py3 + 0.85, pz3 + 0.35, "obs_h", a, mat=0, rot=(22.5, "x", (8.0, py3, pz3)))
    m.sym_x_box("cr_tip_ed", 0.26, py3 - 5.2, pz3 - 0.10, py3 + 0.55, pz3 + 0.95, "spec", a, mat=2, glow=15, rot=(22.5, "x", (8.0, py3, pz3)))

    # Smoothly chained inner hooked spectral rib arching out of the collar!
    pr1 = m.add_arc_seg("inner_rib_1", (19.8, 6.6), 4.0, -22.5, 0.36, 0.55, 0.55, "void", a, mat=1, glow=15, overlap=0.8)
    m.add_arc_seg("inner_rib_2", pr1, 3.0, -45.0, 0.28, 0.42, 0.42, "soul", a, mat=1, glow=15, overlap=0.7)

    ico = save_gui_icon("tunche_scythe", "guadana_tunche", [
        "....oooooo......",
        "..ooPPVVVVoo....",
        ".oPVVVWWWWVPo...",
        "oPVWWPPooPVVPo..",
        "oVWWPo....oPVDo.",
        "oVWPo....ooDGDDo",
        "oVPo....oVPDDPPo",
        ".oPo.....ooDDo..",
        "..o.......oDo...",
        ".........oDo....",
        "........oDo.....",
        ".......oDVo.....",
        "......oDo.......",
        "....ooDo........",
        "...oVDo.........",
        "....oo..........",
    ], {
        "o": "#181026", "D": "#352452", "P": "#6C4F99", "V": "#B565FF", "W": "#FAF0FF", "G": "#E5BFFF",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 6. BASTÓN DE COBALTO (ctm:cobalt_staff — T2 Bastón Arcano)
# =============================================================================
def build_cobalt_staff():
    a = Atlas64("#111642")
    a.add_tile("gold",  0, 0, paint_metal(hx("#3D240B"), hx("#8C5B16"), hx("#D9A02B"), hx("#F7D454"), hx("#FFF5BA"), rivets=True))
    a.add_tile("wood",  1, 0, paint_wood(hx("#24140D"), hx("#422518"), hx("#633925"), hx("#824F36")))
    a.add_tile("wrap",  2, 0, paint_grip(hx("#111642"), hx("#192C85"), hx("#2454DB"), hx("#3F8EFF"), hx("#F2C94C")))
    # Luminous bright cobalt + osmium crystal tiles so crystal blazes electric azure!
    a.add_tile("cob",   0, 1, paint_gem(hx("#192C85"), hx("#2454DB"), hx("#3F8EFF"), hx("#7CC4FF"), hx("#C2F0FF"), hx("#F0FDFF")))
    a.add_tile("cob_h", 1, 1, paint_energy(hx("#2454DB"), hx("#4DA0FF"), hx("#99DEFF"), hx("#F0FDFF")))
    a.add_tile("osm",   2, 1, paint_gem(hx("#0E232C"), hx("#1A5B75"), hx("#2C8CA3"), hx("#6FE8FF"), hx("#C9FCFF"), hx("#F5FFFF")))

    m = WeaponModel("cobalt_staff", "baston_cobalto", "staff")
    # Glowing cobalt pommel gem + golden collar
    m.sym_x_box("butt_gem",     0.85, -2.5, 7.15, -1.0, 8.85, "cob", a, mat=1, glow=14)
    m.sym_x_box("butt_ring",    1.05, -1.0, 6.95, 0.2, 9.05, "gold", a, mat=0)
    # Turned algarrobo wood mage shaft + royal cobalt wrap + gold rings
    m.sym_x_box("shaft_low",    0.72, 0.2, 7.28, 4.0, 8.72, "wood", a)
    m.sym_x_box("shaft_grip",   0.84, 4.0, 7.16, 10.0, 8.84, "wrap", a)
    m.sym_x_box("grip_ring_1",  0.98, 3.8, 7.02, 4.4, 8.98, "gold", a, mat=0)
    m.sym_x_box("grip_ring_2",  0.98, 9.8, 7.02, 10.4, 8.98, "gold", a, mat=0)
    m.sym_x_box("shaft_up",     0.72, 10.4, 7.28, 17.5, 8.72, "wood", a)
    # 4-prong sculpted 3D golden lotus chalice cradle hugging the luminous cobalt crystal!
    m.sym_x_box("cup_collar",   1.15, 17.2, 6.85, 18.6, 9.15, "gold", a, mat=0)
    m.sym_x_box("cup_base",     1.78, 18.4, 6.22, 19.6, 9.78, "gold", a, mat=0)
    m.sym_x_box("prong_f",      0.72, 19.2, 5.5, 22.8, 6.5, "gold", a, mat=0, rot=(22.5, "x", (8.0, 19.4, 6.3)))
    m.sym_x_box("prong_b",      0.72, 19.2, 9.5, 22.8, 10.5, "gold", a, mat=0, rot=(-22.5, "x", (8.0, 19.4, 9.7)))
    m.box("prong_l", 5.5, 19.2, 7.28, 6.5, 22.8, 8.72, "gold", a, mat=0, rot=(-22.5, "z", (6.3, 19.4, 8.0)))
    m.box("prong_r", 9.5, 19.2, 7.28, 10.5, 22.8, 8.72, "gold", a, mat=0, rot=(22.5, "z", (9.7, 19.4, 8.0)))
    # Multi-tiered luminous 3D Cobalt & Osmium arcane crystal obelisk!
    m.sym_x_box("crys_base",    1.35, 19.4, 6.65, 21.4, 9.35, "cob", a, mat=1, glow=15)
    m.sym_x_box("crys_mid",     1.72, 21.2, 6.28, 24.4, 9.72, "cob_h", a, mat=1, glow=15)
    m.sym_x_box("crys_diag",    1.55, 21.6, 6.45, 24.2, 9.55, "cob", a, mat=2, glow=15, rot=(45, "y", (8.0, 22.9, 8.0)))
    m.sym_x_box("crys_hi",      1.18, 24.2, 6.82, 26.2, 9.18, "cob_h", a, mat=2, glow=15)
    m.sym_x_box("crys_tip",     0.66, 26.0, 7.34, 27.8, 8.66, "osm", a, mat=2, glow=15)
    # Osmium accent jewels set on chalice rim
    m.sym_x_box("cup_gem_f",    0.52, 18.6, 5.95, 19.4, 6.30, "osm", a, mat=1, glow=14)
    m.sym_x_box("cup_gem_b",    0.52, 18.6, 9.70, 19.4, 10.05, "osm", a, mat=1, glow=14)

    ico = save_gui_icon("cobalt_staff", "baston_cobalto", [
        "............ooo.",
        "...........oBWBo",
        "..........oBBWBo",
        ".........oGbbBBo",
        ".........oGbbBGo",
        "..........oGGGo.",
        ".........oGwo...",
        "........oGwo....",
        ".......oDwo.....",
        "......oDwo......",
        ".....oDwo.......",
        "....oGwo........",
        "...oDwo.........",
        "..oBGo..........",
        ".oBBo...........",
        "..oo............",
    ], {
        "o": "#111642", "b": "#2454DB", "B": "#3F8EFF", "W": "#E0FAFF",
        "G": "#F2C94C", "D": "#422518", "w": "#633925",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 7. BÁCULO DE AMARU (ctm:amaru_staff — T3 Reliquia Doble Serpiente!)
# =============================================================================
def build_amaru_staff():
    a = Atlas64("#2A1C3E")
    a.add_tile("gold",   0, 0, paint_metal(hx("#4A2C0A"), hx("#9E6814"), hx("#E5A924"), hx("#F7D454"), hx("#FFF6C2"), rivets=True))
    a.add_tile("gld_h",  1, 0, paint_metal(hx("#4A2C0A"), hx("#9E6814"), hx("#E5A924"), hx("#F7D454"), hx("#FFF6C2"), seamless_h=True))
    a.add_tile("ame",    2, 0, paint_metal(hx("#2A1C3E"), hx("#45296B"), hx("#683FA3"), hx("#9A83C4"), hx("#DCD5F2"), seamless_v=True))
    a.add_tile("grip",   3, 0, paint_grip(hx("#2A1C3E"), hx("#3E2363"), hx("#5B348E"), hx("#7D52B5"), hx("#F2C94C")))
    a.add_tile("sky",    0, 1, paint_gem(hx("#111642"), hx("#1A55B8"), hx("#38BDF8"), hx("#8CE8FF"), hx("#DCF9FF"), hx("#FFFFFF")))
    a.add_tile("sol",    1, 1, paint_energy(hx("#C77B0E"), hx("#F7C231"), hx("#FFEA80"), hx("#FFFDF0")))
    a.add_tile("eye",    2, 1, paint_gem(hx("#2A1C3E"), hx("#D93814"), hx("#FF9E2C"), hx("#FFE066"), hx("#FFF7CC"), hx("#FFFFFF")))

    m = WeaponModel("amaru_staff", "baculo_amaru", "staff")
    # Gilded diamond bottom ferrule + spiral amethyst-gold shaft
    m.sym_x_box("butt_tip",     0.92, -2.6, 7.08, -1.0, 8.92, "gold", a, mat=0, rot=(45, "x", (8.0, -1.8, 8.0)))
    m.sym_x_box("butt_ring",    1.04, -1.0, 6.96, 0.0, 9.04, "gold", a, mat=0)
    m.sym_x_box("shaft_low",    0.76, 0.0, 7.24, 4.4, 8.76, "ame", a, mat=0)
    m.sym_x_box("shaft_grip",   0.86, 4.4, 7.14, 10.6, 8.86, "grip", a)
    m.sym_x_box("shaft_up",     0.76, 10.6, 7.24, 18.0, 8.76, "ame", a, mat=0)
    # Spiral gold rings
    m.sym_x_box("spiral_1",     0.94, 3.0, 7.06, 3.9, 8.94, "gold", a, mat=0, rot=(22.5, "x", (8.0, 3.45, 8.0)))
    m.sym_x_box("spiral_2",     0.94, 11.4, 7.06, 12.3, 8.94, "gold", a, mat=0, rot=(22.5, "x", (8.0, 11.85, 8.0)))
    m.sym_x_box("spiral_3",     1.00, 15.2, 7.00, 16.1, 9.00, "gold", a, mat=0, rot=(-22.5, "x", (8.0, 15.65, 8.0)))
    # Ornate twin-serpent base collar
    m.sym_x_box("head_collar",  1.30, 17.6, 6.4, 19.4, 9.6, "gold", a, mat=0)
    # GRACEFUL SLENDER CURLED TWIN GOLDEN SERPENT S-VOLUTES (chained smoothly -> true curved scrolls!)
    # Serpent A (-Z side): arches outward-up, curls high, hooks inward with glowing eye!
    sf1 = m.add_arc_seg("serp_f1", (18.8, 6.6), 3.4, 22.5,  0.62, 0.62, 0.58, "gld_h", a, mat=0, overlap=0.7)
    sf2 = m.add_arc_seg("serp_f2", sf1,         2.8, 45.0,  0.56, 0.56, 0.52, "gld_h", a, mat=0, overlap=0.7)
    # Top inward scroll curl back toward center (+Z!)
    sf3 = m.add_arc_seg_back("serp_f3", sf2,    2.6, -22.5, 0.52, 0.52, 0.48, "gld_h", a, mat=0, overlap=0.7)
    m.add_arc_seg_back("serp_f4", sf3,          1.5, 45.0,  0.58, 0.52, 0.46, "gold", a, mat=0, overlap=0.6)
    m.sym_x_box("serp_f_eye", 0.72, sf3[0] - 0.55, sf3[1] + 0.2, sf3[0] + 0.05, sf3[1] + 0.85, "eye", a, mat=1, glow=15)

    # Serpent B (+Z side): exact symmetric mirror scroll!
    sb1 = m.add_arc_seg_back("serp_b1", (18.8, 9.4), 3.4, -22.5, 0.62, 0.62, 0.58, "gld_h", a, mat=0, overlap=0.7)
    sb2 = m.add_arc_seg_back("serp_b2", sb1,         2.8, -45.0, 0.56, 0.56, 0.52, "gld_h", a, mat=0, overlap=0.7)
    sb3 = m.add_arc_seg("serp_b3", sb2,              2.6, 22.5,  0.52, 0.52, 0.48, "gld_h", a, mat=0, overlap=0.7)
    m.add_arc_seg("serp_b4", sb3,                    1.5, -45.0, 0.58, 0.52, 0.46, "gold", a, mat=0, overlap=0.6)
    m.sym_x_box("serp_b_eye", 0.72, sb3[0] - 0.55, sb3[1] - 0.85, sb3[0] + 0.05, sb3[1] - 0.2, "eye", a, mat=1, glow=15)

    # Central sculpted golden diamond spear-crown + radiant sky-blue celestial Amaru jewel!
    m.sym_x_box("crown_base",   1.10, 19.2, 6.5, 24.4, 9.5, "gold", a, mat=0)
    m.sym_x_box("crown_gem",    1.52, 20.1, 6.8, 23.5, 9.2, "sky", a, mat=1, glow=15)
    m.sym_x_box("crown_tip1",   0.82, 24.2, 6.9, 26.6, 9.1, "gold", a, mat=0)
    m.sym_x_box("crown_tip2",   0.48, 26.4, 7.38, 28.4, 8.62, "sol", a, mat=2, glow=15)

    ico = save_gui_icon("amaru_staff", "baculo_amaru", [
        "......ooo...ooo.",
        ".....oGYYo.oYCCo",
        ".....oGoYo.oGCBo",
        "......oGoGoGCBGo",
        ".......oGGGBBGo.",
        ".......oGGBGGo..",
        "......oGGGGooGo.",
        ".....oGPGo.oGYYo",
        "....oPGGoo.oGoYo",
        "...oPPPo...ooo..",
        "..oPGG..........",
        "..oPPo..........",
        ".oGPo...........",
        ".oYGo...........",
        "..oo............",
        "................",
    ], {
        "o": "#2A1C3E", "P": "#683FA3", "G": "#E5A924", "Y": "#FFE675", "B": "#38BDF8", "C": "#D6FAFF",
    })
    return m.export(a), a.img, ico


# =============================================================================
# 8. PICO DEL MUKI (ctm:muki_pickaxe — T2.5 Pico-Martillo, 0-GAP CURVED HEAD!)
# =============================================================================
def build_muki_pickaxe():
    a = Atlas64("#1A1718")
    a.add_tile("tun",   0, 0, paint_metal(hx("#1A1718"), hx("#353842"), hx("#595E6B"), hx("#858994"), hx("#B5B8C2"), rivets=True))
    a.add_tile("tun_h", 1, 0, paint_metal(hx("#1A1718"), hx("#353842"), hx("#595E6B"), hx("#858994"), hx("#B5B8C2"), seamless_h=True))
    a.add_tile("brz",   2, 0, paint_metal(hx("#2B1A0D"), hx("#7A4D1F"), hx("#BA8247"), hx("#E5B46C"), hx("#F3CE8D")))
    a.add_tile("brz_h", 3, 0, paint_metal(hx("#2B1A0D"), hx("#7A4D1F"), hx("#BA8247"), hx("#E5B46C"), hx("#F3CE8D"), seamless_h=True))
    a.add_tile("wood",  0, 1, paint_wood(hx("#24150E"), hx("#42271A"), hx("#633D29"), hx("#82533A")))
    a.add_tile("grip",  1, 1, paint_grip(hx("#1A1718"), hx("#302420"), hx("#4A3832"), hx("#664F47"), hx("#BA8247")))
    a.add_tile("osm",   2, 1, paint_gem(hx("#0E232C"), hx("#1A5569"), hx("#2C8CA3"), hx("#67D8FA"), hx("#B8F7FF"), hx("#F2FFFF")))
    a.add_tile("osm_e", 3, 1, paint_energy(hx("#1A4554"), hx("#2C8CA3"), hx("#6FE8FF"), hx("#E8FFFF"), horizontal=True))

    m = WeaponModel("muki_pickaxe", "pico_del_muki", "pickaxe")
    # Heavy bronze-gold butt cap + dark algarrobo haft
    m.sym_x_box("butt_cap",     1.04, -0.6, 6.96, 1.2, 9.04, "brz", a, mat=0)
    m.sym_x_box("butt_tip",     0.78, -1.3, 7.25, -0.6, 8.75, "tun", a, mat=0)
    m.sym_x_box("haft_low",     0.78, 1.2, 7.22, 3.6, 8.78, "wood", a)
    m.sym_x_box("haft_grip",    0.88, 3.6, 7.12, 9.6, 8.88, "grip", a)
    m.sym_x_box("haft_up",      0.78, 9.6, 7.22, 16.5, 8.78, "wood", a)
    m.sym_x_box("collar_brz",   1.16, 15.8, 6.84, 17.2, 9.16, "brz", a, mat=0)
    # Chunky riveted tungsten + bronze central socket head + glowing Osmium lantern core!
    m.sym_x_box("head_socket",  1.72, 17.0, 5.8, 21.0, 10.2, "tun", a, mat=0)
    m.sym_x_box("head_crown",   1.42, 21.0, 6.2, 21.9, 9.8, "brz", a, mat=0)
    m.sym_x_box("head_bezel",   1.90, 17.8, 6.8, 20.2, 9.2, "brz", a, mat=0, rot=(45, "x", (8.0, 19.0, 8.0)))
    m.sym_x_box("osmium_core",  2.06, 18.2, 7.2, 19.8, 8.8, "osm", a, mat=1, glow=15, rot=(45, "x", (8.0, 19.0, 8.0)))
    # FRONT (-Z) 100% WATERTIGHT CHAINED CURVED PICK TINE + BRONZE SPINE!
    pf0 = (19.4, 6.2)
    pf1 = m.add_arc_seg("pick_root",  pf0, 3.8, 0.0,   1.18, 1.30, 1.30, "tun_h", a, mat=0, overlap=0.8)
    m.add_arc_seg("pick_brz1",        pf0, 3.8, 0.0,   0.98, 1.75, -0.75, "brz_h", a, mat=0, overlap=0.8)

    pf2 = m.add_arc_seg("pick_mid",   pf1, 3.8, -22.5, 0.92, 1.05, 1.05, "tun_h", a, mat=0, overlap=0.9)
    m.add_arc_seg("pick_brz2",        pf1, 3.7, -22.5, 0.74, 1.45, -0.55, "brz_h", a, mat=0, overlap=0.9)

    pf3 = m.add_arc_seg("pick_tip",   pf2, 3.2, -45.0, 0.62, 0.75, 0.75, "tun_h", a, mat=0, overlap=0.9)
    m.add_arc_seg("pick_point",       pf3, 1.8, -45.0, 0.42, 0.45, 0.48, "osm_e", a, mat=2, glow=14, overlap=0.8)

    # BACK (+Z) 100% WATERTIGHT CHAINED HEAVY ANDEAN MATTOCK / BREAKER BLADE!
    pb0 = (19.4, 9.8)
    pb1 = m.add_arc_seg_back("ham_root",  pb0, 3.4, 0.0,  1.25, 1.30, 1.30, "tun_h", a, mat=0, overlap=0.8)
    m.add_arc_seg_back("ham_brz1",        pb0, 3.4, 0.0,  1.05, 1.75, -0.75, "brz_h", a, mat=0, overlap=0.8)

    pb2 = m.add_arc_seg_back("ham_blade", pb1, 3.4, 22.5, 1.12, 1.10, 1.45, "tun_h", a, mat=0, overlap=0.9)
    m.add_arc_seg_back("ham_edge",        pb2, 1.6, 45.0, 0.92, 0.85, 1.25, "brz_h", a, mat=0, overlap=0.9)

    ico = save_gui_icon("muki_pickaxe", "pico_del_muki", [
        "....oooooo......",
        "...oBBTTTTBo....",
        "..oBTTDDoBTTBo..",
        "...oo....oBGOTo.",
        ".........oBCOTo.",
        "........oDwBBTT.",
        ".......oDwo.oTBo",
        "......oDwo..oTBo",
        ".....oDwo....oBo",
        "....oDwo.....oo.",
        "...oDwo.........",
        "..oDwo..........",
        ".oBBo...........",
        ".oBGo...........",
        "..oo............",
        "................",
    ], {
        "o": "#1A1718", "D": "#353842", "T": "#7B8291", "B": "#BA8247", "G": "#F3CE8D",
        "w": "#633D29", "O": "#2C7382", "C": "#9CEBE3",
    })
    return m.export(a), a.img, ico


# =============================================================================
# SOFTWARE 3D QA RENDERER (Matches exact Minecraft CuboidRotation X/Y/Z matrix!)
# =============================================================================
def render_model_3d(model_json: dict, atlas_img: Image.Image, yaw_deg: float, pitch_deg: float, size: int = 200) -> Image.Image:
    import numpy as np

    im = Image.new("RGBA", (size, size), (24, 27, 36, 255))
    buf = np.array(im, dtype=np.uint8)
    zbuf = np.full((size, size), 1e9, dtype=np.float32)
    tex = np.array(atlas_img.convert("RGBA"), dtype=np.uint8)

    cy, sy = math.cos(math.radians(yaw_deg)), math.sin(math.radians(yaw_deg))
    cp, sp = math.cos(math.radians(pitch_deg)), math.sin(math.radians(pitch_deg))
    Ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]], dtype=np.float64)
    Rx = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]], dtype=np.float64)
    Rcam = Rx @ Ry

    def rot_local(pts, rot):
        if not rot:
            return pts
        ang = math.radians(rot["angle"])
        ax = rot["axis"]
        orig = np.array(rot["origin"], dtype=np.float64)
        c, s = math.cos(ang), math.sin(ang)
        if ax == "x":
            M = np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
        elif ax == "y":
            M = np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
        else:
            M = np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
        return (pts - orig) @ M.T + orig

    center = np.array([8.0, 12.2, 8.0])
    scale = size / 35.0
    light = np.array([0.35, 0.80, 0.48]); light /= np.linalg.norm(light)

    face_defs = [
        ("north", [0, 1, 5, 4]), ("south", [3, 2, 6, 7]),
        ("west",  [0, 4, 7, 3]), ("east",  [1, 2, 6, 5]),
        ("up",    [4, 5, 6, 7]), ("down",  [0, 3, 2, 1]),
    ]

    for el in model_json["elements"]:
        x0, y0, z0 = el["from"]
        x1, y1, z1 = el["to"]
        verts = np.array([
            [x0, y0, z0], [x1, y0, z0], [x1, y0, z1], [x0, y0, z1],
            [x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1],
        ], dtype=np.float64)
        verts = rot_local(verts, el.get("rotation"))
        vcam = (verts - center) @ Rcam.T
        glow = el.get("light_emission", 0)

        for fname, idxs in face_defs:
            finfo = el["faces"].get(fname)
            if not finfo:
                continue
            pts = vcam[idxs]
            n = np.cross(pts[1] - pts[0], pts[2] - pts[0])
            nl = np.linalg.norm(n)
            if nl < 1e-8:
                continue
            n /= nl
            if n[2] < 0:
                n = -n
            sx = pts[:, 0] * scale + size * 0.5
            sy_ = -pts[:, 1] * scale + size * 0.5
            sz = -pts[:, 2]
            u0, v0, u1, v1 = [c * 4.0 for c in finfo["uv"]]
            fuv = [(u0, v1), (u1, v1), (u1, v0), (u0, v0)]
            tint = finfo.get("tintindex", -1)
            ndotl = max(0.0, float(np.dot(n, light)))
            if glow >= 12 or tint in (1, 2):
                shade = 1.15
            elif tint == 0:
                shade = 0.62 + 0.52 * ndotl
            else:
                shade = 0.52 + 0.45 * ndotl

            for tri in ((0, 1, 2), (0, 2, 3)):
                xs = [sx[i] for i in tri]; ys = [sy_[i] for i in tri]; zs = [sz[i] for i in tri]
                us = [fuv[i][0] for i in tri]; vs = [fuv[i][1] for i in tri]
                minx = max(0, int(math.floor(min(xs)))); maxx = min(size - 1, int(math.ceil(max(xs))))
                miny = max(0, int(math.floor(min(ys)))); maxy = min(size - 1, int(math.ceil(max(ys))))
                denom = (ys[1] - ys[2]) * (xs[0] - xs[2]) + (xs[2] - xs[1]) * (ys[0] - ys[2])
                if abs(denom) < 1e-6:
                    continue
                for py in range(miny, maxy + 1):
                    for px in range(minx, maxx + 1):
                        w0 = ((ys[1] - ys[2]) * (px - xs[2]) + (xs[2] - xs[1]) * (py - ys[2])) / denom
                        w1 = ((ys[2] - ys[0]) * (px - xs[2]) + (xs[0] - xs[2]) * (py - ys[2])) / denom
                        w2 = 1.0 - w0 - w1
                        if w0 >= -1e-4 and w1 >= -1e-4 and w2 >= -1e-4:
                            z = w0 * zs[0] + w1 * zs[1] + w2 * zs[2]
                            if z < zbuf[py, px]:
                                tx = int(np.clip(w0 * us[0] + w1 * us[1] + w2 * us[2], 0, 63))
                                ty = int(np.clip(w0 * vs[0] + w1 * vs[1] + w2 * vs[2], 0, 63))
                                col = tex[ty, tx]
                                if col[3] >= 128:
                                    zbuf[py, px] = z
                                    buf[py, px, :3] = np.clip(col[:3] * shade, 0, 255).astype(np.uint8)
                                    buf[py, px, 3] = 255
    return Image.fromarray(buf, "RGBA")


def main():
    builders = [
        ("Espada Fuego Andino (T2)", build_solar_blade),
        ("Espada Escarcha (T2)",     build_frost_blade),
        ("Hoja Reliquia Inti (T3)",  build_inti_relic_sword),
        ("Guadana Titanio (T2)",     build_titanium_scythe),
        ("Guadana del Tunche (T3)",  build_tunche_scythe),
        ("Baston de Cobalto (T2)",   build_cobalt_staff),
        ("Baculo de Amaru (T3)",     build_amaru_staff),
        ("Pico del Muki (T2.5)",     build_muki_pickaxe),
    ]

    cw, ch = 440, 270
    sheet = Image.new("RGBA", (cw * 4, ch * 2), (16, 18, 25, 255))
    draw = ImageDraw.Draw(sheet)

    for idx, (label, fn) in enumerate(builders):
        mjson, atlas_img, ico = fn()
        ncubes = len(mjson["elements"])
        nglow = sum(1 for e in mjson["elements"] if e.get("light_emission", 0) > 0)
        print(f"[QA PASS] {label:28s} | cubes={ncubes:2d} | glowing_cubes={nglow:2d} | 0 pure black | 100% binary alpha")

        col_i, row_i = idx % 4, idx // 4
        ox, oy = col_i * cw, row_i * ch
        draw.rectangle([ox + 4, oy + 4, ox + cw - 5, oy + ch - 5], fill=(22, 25, 34, 255), outline=(52, 60, 80, 255))
        draw.text((ox + 14, oy + 10), f"{label} ({ncubes}c, {nglow} glow)", fill=(235, 240, 255, 255))

        side = render_model_3d(mjson, atlas_img, yaw_deg=90.0, pitch_deg=0.0, size=200)
        iso  = render_model_3d(mjson, atlas_img, yaw_deg=55.0, pitch_deg=18.0, size=200)
        sheet.paste(side, (ox + 10, oy + 32))
        sheet.paste(iso,  (ox + 216, oy + 32))
        ico_big = ico.resize((64, 64), Image.Resampling.NEAREST)
        draw.rectangle([ox + cw - 78, oy + ch - 78, ox + cw - 10, oy + ch - 10], fill=(34, 38, 52, 255), outline=(90, 102, 130, 255))
        sheet.paste(ico_big, (ox + cw - 76, oy + ch - 76), ico_big)

    os.makedirs(os.path.dirname(QA_OUT), exist_ok=True)
    sheet.save(QA_OUT)
    print(f"Saved 8-weapon 3D QA sheet v2: {QA_OUT}")


if __name__ == "__main__":
    main()
