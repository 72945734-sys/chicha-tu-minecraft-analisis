#!/usr/bin/env python3
"""
Chicha tu Minecraft — Sculpted 3D Stations & Orbital Display Pedestal Generator (Fase 2).

Genera texturas pixel-art Vanilla+ (Atlas 64x64 con tiles 16x16 detallados, CERO #000000,
alfa binario) y modelos 3D no-cúbicos compatibles con transparent_1x1x1 + non_tintable_leaves:
  1. ctm:runic_loom               — Mesa de Tejido Rúnico (telar de algarrobo + hilos rúnicos + pergamino)
  2. ctm:transmutation_table      — Mesa de Transmutación (pedestal alquímico + círculo + crisol cian)
  3. ctm:arcane_altar             — Altar Arcano (4 obeliscos esquinados + cáliz central, libre en y+1.35)
  4. ctm:blacksmith_station       — Yunque Mágico del Herrero (yunque con runas ígneas + martillo + brasero)
  5. ctm:genetics_table           — Estación de Alquimia Botánica (alambique + matraces verde/amatista + mortero)
  6. ctm:orbital_display_pedestal — Expositor Giratorio Configurable (pedestal esbelto + núcleo giroscópico)
"""

from __future__ import annotations

import json
import math
import shutil
from pathlib import Path
from typing import Dict, List, Optional, Tuple
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RP_ASSETS = ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm"

SRC_STATIONS = ROOT / "assets-source/14_BOTANICA/stations"
SRC_DECO = ROOT / "assets-source/04_DECORACION_Y_MUEBLES"

TEX_SORC_BLK = RP_ASSETS / "textures/block/sorcery"
MOD_SORC_BLK = RP_ASSETS / "models/block/sorcery"
MOD_SORC_ITM = RP_ASSETS / "models/item/sorcery"

TEX_BOT_BLK = RP_ASSETS / "textures/block/botany"
MOD_BOT_BLK = RP_ASSETS / "models/block/botany"
MOD_BOT_ITM = RP_ASSETS / "models/item/botany"

TEX_DEC_BLK = RP_ASSETS / "textures/block/decor"
MOD_DEC_BLK = RP_ASSETS / "models/block/decor"
MOD_DEC_ITM = RP_ASSETS / "models/item/decor"


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    if r == 0 and g == 0 and b == 0:
        r, g, b = 8, 8, 10
    return (r, g, b, 255)


def audit_texture(img: Image.Image, label: str) -> None:
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            assert a in (0, 255), f"Non-binary alpha {a} in {label} at ({x},{y})"
            assert not (a == 255 and r == 0 and g == 0 and b == 0), f"Pure #000000 in {label} at ({x},{y})"


class Atlas64x64:
    """Atlas 64x64 dividido en 4x4 tiles de 16x16 píxeles con patrones pixel-art."""

    def __init__(self, bg_hex: str = "#16141A"):
        self.img = Image.new("RGBA", (64, 64), hx(bg_hex))
        self.d = ImageDraw.Draw(self.img)
        self.tiles: Dict[str, Tuple[int, int]] = {}

    def _origin(self, name: str, tx: int, ty: int) -> Tuple[int, int]:
        assert 0 <= tx < 4 and 0 <= ty < 4, f"Tile out of 4x4 bounds: ({tx},{ty})"
        self.tiles[name] = (tx, ty)
        return tx * 16, ty * 16

    def tile_wood(self, name: str, tx: int, ty: int, base: str, hi: str, dark: str, grain: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cb, ch, cd, cg = hx(base), hx(hi), hx(dark), hx(grain)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cb)
        for ry in (0, 4, 8, 12):
            self.d.line([x0, y0 + ry, x0 + 15, y0 + ry], fill=ch)
            self.d.line([x0, y0 + ry + 3, x0 + 15, y0 + ry + 3], fill=cd)
            knot_x = (ry * 3 + 5) % 13 + 1
            self.d.point((x0 + knot_x, y0 + ry + 1), fill=cg)
            self.d.point((x0 + knot_x + 1, y0 + ry + 2), fill=cd)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cd)

    def tile_stone(self, name: str, tx: int, ty: int, base: str, hi: str, dark: str, crack: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cb, ch, cd, cc = hx(base), hx(hi), hx(dark), hx(crack)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cb)
        # Ladrillos / sillares biselados
        for by, off in ((0, 0), (8, 7)):
            self.d.line([x0, y0 + by, x0 + 15, y0 + by], fill=ch)
            self.d.line([x0, y0 + by + 7, x0 + 15, y0 + by + 7], fill=cd)
            sx = (off + 8) % 16
            self.d.line([x0 + sx, y0 + by, x0 + sx, y0 + by + 7], fill=cd)
            if sx + 1 < 16:
                self.d.line([x0 + sx + 1, y0 + by + 1, x0 + sx + 1, y0 + by + 6], fill=ch)
        for px_off, py_off in ((3, 3), (4, 4), (11, 11), (12, 10)):
            self.d.point((x0 + px_off, y0 + py_off), fill=cc)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cd)

    def tile_metal(self, name: str, tx: int, ty: int, base: str, hi: str, dark: str, spec: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cb, ch, cd, cs = hx(base), hx(hi), hx(dark), hx(spec)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cb)
        self.d.rectangle([x0 + 1, y0 + 1, x0 + 14, y0 + 14], outline=ch)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cd)
        # Brillo diagonal metálico y remaches
        for i in range(4, 12):
            self.d.point((x0 + i, y0 + 15 - i), fill=ch)
            if 6 <= i <= 9:
                self.d.point((x0 + i, y0 + 14 - i), fill=cs)
        for rx, ry in ((2, 2), (13, 2), (2, 13), (13, 13)):
            self.d.point((x0 + rx, y0 + ry), fill=cs)

    def tile_rune_band(self, name: str, tx: int, ty: int, bg: str, border: str, glow: str, core: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cbg, cbd, cgl, cco = hx(bg), hx(border), hx(glow), hx(core)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cbg)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 1], fill=cbd)
        self.d.rectangle([x0, y0 + 14, x0 + 15, y0 + 15], fill=cbd)
        # Glifos rúnicos luminosos repetidos
        glyphs = [
            (2, 5), (3, 4), (4, 5), (3, 6), (3, 7), (3, 8), (2, 9), (4, 9),
            (7, 4), (8, 5), (8, 6), (7, 7), (9, 7), (8, 8), (8, 10),
            (12, 4), (11, 6), (13, 6), (12, 7), (12, 8), (11, 10), (13, 10),
        ]
        for gx, gy in glyphs:
            self.d.point((x0 + gx, y0 + gy), fill=cgl)
        for gx, gy in ((3, 6), (8, 6), (12, 7)):
            self.d.point((x0 + gx, y0 + gy), fill=cco)

    def tile_circle_top(self, name: str, tx: int, ty: int, bg: str, frame: str, ring: str, core: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cbg, cfr, cri, cco = hx(bg), hx(frame), hx(ring), hx(core)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cbg)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cfr)
        self.d.rectangle([x0 + 1, y0 + 1, x0 + 14, y0 + 14], outline=cfr)
        self.d.ellipse([x0 + 2, y0 + 2, x0 + 13, y0 + 13], outline=cri)
        # Rombo / chakana central
        self.d.polygon([(x0 + 7, y0 + 3), (x0 + 12, y0 + 7), (x0 + 8, y0 + 12), (x0 + 3, y0 + 8)], outline=cri)
        self.d.rectangle([x0 + 6, y0 + 6, x0 + 9, y0 + 9], fill=cco)
        for px_off, py_off in ((2, 2), (13, 2), (2, 13), (13, 13)):
            self.d.point((x0 + px_off, y0 + py_off), fill=cco)

    def tile_crystal(self, name: str, tx: int, ty: int, mid: str, hi: str, dark: str, white: str = "#F8FAFC") -> None:
        x0, y0 = self._origin(name, tx, ty)
        cm, ch, cd, cw = hx(mid), hx(hi), hx(dark), hx(white)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cm)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cd)
        self.d.polygon([(x0 + 2, y0 + 2), (x0 + 13, y0 + 2), (x0 + 2, y0 + 13)], fill=ch)
        for i in range(3, 11):
            self.d.point((x0 + i, y0 + i), fill=cw)
        self.d.rectangle([x0 + 4, y0 + 4, x0 + 6, y0 + 6], fill=cw)

    def tile_liquid_glass(self, name: str, tx: int, ty: int, glass: str, liq_dark: str, liq_mid: str, liq_hi: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cgl, cld, clm, clh = hx(glass), hx(liq_dark), hx(liq_mid), hx(liq_hi)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cgl)
        self.d.rectangle([x0 + 1, y0 + 5, x0 + 14, y0 + 14], fill=clm)
        self.d.line([x0 + 1, y0 + 5, x0 + 14, y0 + 5], fill=clh)
        self.d.rectangle([x0 + 1, y0 + 12, x0 + 14, y0 + 14], fill=cld)
        # Burbujas brillantes y reflejo de vidrio
        for bx, by in ((4, 9), (9, 11), (11, 7), (6, 7)):
            self.d.point((x0 + bx, y0 + by), fill=clh)
        self.d.line([x0 + 2, y0 + 2, x0 + 2, y0 + 12], fill=hx("#E2E8F0"))
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cld)

    def tile_parchment(self, name: str, tx: int, ty: int, paper: str, shade: str, ink: str, glow: str) -> None:
        x0, y0 = self._origin(name, tx, ty)
        cp, cs, ci, cg = hx(paper), hx(shade), hx(ink), hx(glow)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=cp)
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], outline=cs)
        for ry in (3, 6, 9, 12):
            self.d.line([x0 + 2, y0 + ry, x0 + 12, y0 + ry], fill=ci)
        self.d.point((x0 + 5, y0 + 6), fill=cg)
        self.d.point((x0 + 9, y0 + 9), fill=cg)
        self.d.rectangle([x0 + 11, y0 + 3, x0 + 13, y0 + 5], fill=cg)

    def tile_embers(self, name: str, tx: int, ty: int) -> None:
        x0, y0 = self._origin(name, tx, ty)
        coal, red, ora, yel = hx("#292524"), hx("#DC2626"), hx("#F97316"), hx("#FEF08A")
        self.d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=coal)
        for y in range(16):
            for x in range(16):
                v = (x * 7 + y * 13 + (x ^ y) * 3) % 11
                if v in (0, 1):
                    self.d.point((x0 + x, y0 + y), fill=yel)
                elif v in (2, 3, 4):
                    self.d.point((x0 + x, y0 + y), fill=ora)
                elif v in (5, 6):
                    self.d.point((x0 + x, y0 + y), fill=red)

    def uv(self, name: str) -> List[float]:
        tx, ty = self.tiles[name]
        # 64x64 image -> each 16x16 tile spans 4.0 UV units in Minecraft's 0..16 UV space
        return [
            round(tx * 4.0 + 0.08, 3),
            round(ty * 4.0 + 0.08, 3),
            round((tx + 1) * 4.0 - 0.08, 3),
            round((ty + 1) * 4.0 - 0.08, 3),
        ]

    def save_dual(self, rp_path: Path, src_dir: Path) -> None:
        audit_texture(self.img, rp_path.name)
        rp_path.parent.mkdir(parents=True, exist_ok=True)
        src_dir.mkdir(parents=True, exist_ok=True)
        self.img.save(rp_path, format="PNG")
        shutil.copy2(rp_path, src_dir / rp_path.name)


def box(
    frm: List[float],
    to: List[float],
    uv_all: List[float],
    uv_overrides: Optional[Dict[str, List[float]]] = None,
    rot: Optional[Dict] = None,
    emit: int = 0,
    shade: bool = True,
) -> Dict:
    faces = {}
    for fn in ("north", "south", "east", "west", "up", "down"):
        uv = uv_overrides.get(fn, uv_all) if uv_overrides else uv_all
        faces[fn] = {"uv": uv, "texture": "#tex"}
    el: Dict = {"from": frm, "to": to, "faces": faces}
    if rot is not None:
        el["rotation"] = rot
    if emit > 0:
        el["light_emission"] = emit
    if not shade:
        el["shade"] = False
    return el


def standard_block_display() -> Dict:
    return {
        "gui": {"rotation": [30, 225, 0], "translation": [0, -0.75, 0], "scale": [0.58, 0.58, 0.58]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.35, 0.35, 0.35]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, -0.5, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1.5, 0], "scale": [0.40, 0.40, 0.40]},
        "head": {"rotation": [0, 180, 0], "translation": [0, 13, 0], "scale": [1.0, 1.0, 1.0]},
    }


def write_block_and_item(
    tex_ref: str,
    elements: List[Dict],
    block_json: Path,
    item_json: Path,
    parent_ref: str,
) -> None:
    block_json.parent.mkdir(parents=True, exist_ok=True)
    item_json.parent.mkdir(parents=True, exist_ok=True)
    bmodel = {
        "ambientocclusion": False,
        "textures": {"tex": tex_ref, "particle": tex_ref},
        "elements": elements,
        "display": standard_block_display(),
    }
    block_json.write_text(json.dumps(bmodel, indent=2) + "\n", encoding="utf-8")
    item_json.write_text(json.dumps({"parent": parent_ref}, indent=2) + "\n", encoding="utf-8")


# ==============================================================================
# 1. MESA DE TEJIDO RÚNICO (ctm:runic_loom)
# ==============================================================================
def build_runic_loom() -> None:
    a = Atlas64x64("#1C1524")
    a.tile_wood("wood", 0, 0, "#5C3A21", "#7C5233", "#382110", "#9A6B47")
    a.tile_wood("wood_dark", 1, 0, "#3F2615", "#5C3A21", "#26150A", "#7C5233")
    a.tile_metal("gold", 2, 0, "#D97706", "#FACC15", "#78350F", "#FEF08A")
    a.tile_circle_top("cloth", 3, 0, "#2E1065", "#4C1D95", "#A855F7", "#F0ABFC")
    a.tile_rune_band("trim", 0, 1, "#3B0764", "#D97706", "#C084FC", "#FAE8FF")
    a.tile_parchment("scroll", 1, 1, "#F5E6C8", "#C8A97E", "#4C1D95", "#D946EF")
    a.tile_crystal("amethyst", 2, 1, "#A855F7", "#E879F9", "#581C87", "#FAF5FF")
    a.tile_crystal("thread", 3, 1, "#D946EF", "#F5D0FE", "#86198F", "#FFFFFF")
    a.save_dual(TEX_SORC_BLK / "runic_loom.png", SRC_STATIONS)

    uw, uwd, ug = a.uv("wood"), a.uv("wood_dark"), a.uv("gold")
    ucl, utr, usc, uam, uth = a.uv("cloth"), a.uv("trim"), a.uv("scroll"), a.uv("amethyst"), a.uv("thread")

    els = [
        # 4 zapatas doradas y patas talladas de algarrobo
        box([1.0, 0.0, 1.0], [3.6, 1.5, 3.6], ug),
        box([12.4, 0.0, 1.0], [15.0, 1.5, 3.6], ug),
        box([1.0, 0.0, 12.4], [3.6, 1.5, 15.0], ug),
        box([12.4, 0.0, 12.4], [15.0, 1.5, 15.0], ug),
        box([1.4, 1.5, 1.4], [3.2, 10.0, 3.2], uw),
        box([12.8, 1.5, 1.4], [14.6, 10.0, 3.2], uw),
        box([1.4, 1.5, 12.8], [3.2, 10.0, 14.6], uw),
        box([12.8, 1.5, 12.8], [14.6, 10.0, 14.6], uw),
        # Travesaños inferiores + bobina de pergamino virgen
        box([1.6, 3.0, 2.0], [3.0, 4.2, 14.0], uwd),
        box([13.0, 3.0, 2.0], [14.4, 4.2, 14.0], uwd),
        box([3.0, 3.1, 7.0], [13.0, 4.5, 9.0], usc),
        # Cuerpo del tablero con cenefa rúnica y tapiz tejido superior
        box([0.4, 10.0, 0.4], [15.6, 12.4, 15.6], uw, uv_overrides={"north": utr, "south": utr, "east": utr, "west": utr}),
        box([1.4, 12.4, 1.4], [14.6, 12.9, 14.6], ucl),
        # Esquineros dorados del tablero
        box([0.2, 11.2, 0.2], [2.2, 13.1, 2.2], ug),
        box([13.8, 11.2, 0.2], [15.8, 13.1, 2.2], ug),
        box([0.2, 11.2, 13.8], [2.2, 13.1, 15.8], ug),
        box([13.8, 11.2, 13.8], [15.8, 13.1, 15.8], ug),
        # Bastidor/Telar vertical trasero con travesaño tallado y remates dorados
        box([2.0, 12.4, 12.2], [3.6, 19.2, 13.8], uwd),
        box([12.4, 12.4, 12.2], [14.0, 19.2, 13.8], uwd),
        box([1.5, 18.2, 12.0], [14.5, 19.6, 14.0], uw),
        box([1.8, 19.6, 12.0], [3.8, 20.4, 14.0], ug),
        box([12.2, 19.6, 12.0], [14.2, 20.4, 14.0], ug),
        # 4 Hilos rúnicos luminosos tensados en el telar
        box([4.8, 12.9, 12.7], [5.3, 18.2, 13.2], uth, emit=15, shade=False),
        box([6.8, 12.9, 12.7], [7.3, 18.2, 13.2], uth, emit=15, shade=False),
        box([8.7, 12.9, 12.7], [9.2, 18.2, 13.2], uth, emit=15, shade=False),
        box([10.7, 12.9, 12.7], [11.2, 18.2, 13.2], uth, emit=15, shade=False),
        # Pergamino abierto inclinado al frente + tintero arcano + cristal de amatista
        box([4.2, 13.1, 3.0], [11.8, 13.6, 9.5], usc, rot={"origin": [8.0, 13.3, 6.2], "axis": "x", "angle": 22.5}),
        box([1.8, 12.9, 3.5], [3.5, 14.7, 5.2], uwd),
        box([2.1, 14.7, 3.8], [3.2, 15.6, 4.9], uam, emit=13),
        box([12.3, 12.9, 4.2], [14.1, 15.7, 6.0], uam, rot={"origin": [13.2, 14.3, 5.1], "axis": "y", "angle": 22.5}, emit=15),
    ]
    write_block_and_item(
        "ctm:block/sorcery/runic_loom",
        els,
        MOD_SORC_BLK / "runic_loom.json",
        MOD_SORC_ITM / "runic_loom.json",
        "ctm:block/sorcery/runic_loom",
    )


# ==============================================================================
# 2. MESA DE TRANSMUTACIÓN (ctm:transmutation_table)
# ==============================================================================
def build_transmutation_table() -> None:
    a = Atlas64x64("#121820")
    a.tile_stone("slate", 0, 0, "#334155", "#475569", "#1E293B", "#64748B")
    a.tile_stone("slate_dark", 1, 0, "#1E293B", "#334155", "#0F172A", "#475569")
    a.tile_metal("copper", 2, 0, "#B45309", "#F59E0B", "#78350F", "#FDE68A")
    a.tile_metal("gold", 3, 0, "#CA8A04", "#FACC15", "#854D0E", "#FEF9C3")
    a.tile_circle_top("alchemy_top", 0, 1, "#0F2942", "#F59E0B", "#38BDF8", "#E0F2FE")
    a.tile_rune_band("cyan_band", 1, 1, "#172554", "#CA8A04", "#38BDF8", "#E0F2FE")
    a.tile_crystal("cyan_core", 2, 1, "#06B6D4", "#67E8F9", "#0E7490", "#ECFEFF")
    a.tile_crystal("amethyst", 3, 1, "#8B5CF6", "#C4B5FD", "#5B21B6", "#F5F3FF")
    a.save_dual(TEX_SORC_BLK / "transmutation_table.png", SRC_STATIONS)

    us, usd, ucu, ug = a.uv("slate"), a.uv("slate_dark"), a.uv("copper"), a.uv("gold")
    utop, uband, ucy, uam = a.uv("alchemy_top"), a.uv("cyan_band"), a.uv("cyan_core"), a.uv("amethyst")

    els = [
        # Base cruciforme pesada de pizarra con contrafuertes de cobre
        box([1.5, 0.0, 1.5], [14.5, 2.2, 14.5], usd),
        box([0.5, 0.0, 5.5], [15.5, 2.8, 10.5], us),
        box([5.5, 0.0, 0.5], [10.5, 2.8, 15.5], us),
        # Columna central con 4 conductos verticales de energía cian
        box([3.8, 2.2, 3.8], [12.2, 9.8, 12.2], usd),
        box([7.0, 2.8, 3.5], [9.0, 9.5, 4.0], ucy, emit=13, shade=False),
        box([7.0, 2.8, 12.0], [9.0, 9.5, 12.5], ucy, emit=13, shade=False),
        box([3.5, 2.8, 7.0], [4.0, 9.5, 9.0], ucy, emit=13, shade=False),
        box([12.0, 2.8, 7.0], [12.5, 9.5, 9.0], ucy, emit=13, shade=False),
        box([3.2, 5.5, 3.2], [12.8, 6.8, 12.8], ucu),
        # Tablero octogonalizado (núcleo + alas + cenefa rúnica cian)
        box([1.5, 9.8, 0.4], [14.5, 13.0, 15.6], us, uv_overrides={"north": uband, "south": uband}),
        box([0.4, 9.8, 1.5], [15.6, 13.0, 14.5], us, uv_overrides={"east": uband, "west": uband}),
        # Esquineros dorados
        box([0.6, 10.5, 0.6], [2.8, 13.5, 2.8], ug),
        box([13.2, 10.5, 0.6], [15.4, 13.5, 2.8], ug),
        box([0.6, 10.5, 13.2], [2.8, 13.5, 15.4], ug),
        box([13.2, 10.5, 13.2], [15.4, 13.5, 15.4], ug),
        # Placa superior con Círculo de Transmutación luminoso
        box([2.0, 13.0, 2.0], [14.0, 13.6, 14.0], utop, emit=12),
        # Crisol alquímico de cobre con líquido cian incandescente
        box([6.0, 13.6, 6.0], [10.0, 15.8, 10.0], ucu),
        box([6.5, 15.4, 6.5], [9.5, 16.3, 9.5], ucy, emit=15, shade=False),
        # Mortero con mano + cristales reactivos en esquinas opuestas
        box([2.4, 13.6, 2.6], [4.8, 15.0, 5.0], usd),
        box([3.3, 14.6, 3.3], [4.1, 16.4, 4.1], ug, rot={"origin": [3.7, 15.0, 3.7], "axis": "z", "angle": -22.5}),
        box([11.4, 13.6, 11.2], [13.2, 15.8, 13.0], uam, rot={"origin": [12.3, 14.7, 12.1], "axis": "y", "angle": 45}, emit=14),
        box([11.5, 13.6, 3.0], [13.5, 14.4, 4.4], ug),
    ]
    write_block_and_item(
        "ctm:block/sorcery/transmutation_table",
        els,
        MOD_SORC_BLK / "transmutation_table.json",
        MOD_SORC_ITM / "transmutation_table.json",
        "ctm:block/sorcery/transmutation_table",
    )


# ==============================================================================
# 3. ALTAR ARCANO (ctm:arcane_altar) — despejado arriba para órbitas en y+1.35
# ==============================================================================
def build_arcane_altar() -> None:
    a = Atlas64x64("#140F1F")
    a.tile_stone("obsidian", 0, 0, "#271B3D", "#3B285C", "#160E26", "#583E85")
    a.tile_stone("obsidian_dark", 1, 0, "#1A122B", "#2A1E45", "#0E091A", "#3F2E66")
    a.tile_metal("gold", 2, 0, "#D97706", "#FACC15", "#78350F", "#FEF08A")
    a.tile_circle_top("ritual_top", 3, 0, "#3B0764", "#FACC15", "#E879F9", "#FAF5FF")
    a.tile_rune_band("altar_runes", 0, 1, "#2E1065", "#D97706", "#E879F9", "#FFFFFF")
    a.tile_crystal("magenta_gem", 1, 1, "#D946EF", "#F5D0FE", "#86198F", "#FFFFFF")
    a.tile_crystal("void_pool", 2, 1, "#9333EA", "#E879F9", "#4C1D95", "#FAF5FF")
    a.save_dual(TEX_SORC_BLK / "arcane_altar.png", SRC_STATIONS)

    uo, uod, ug = a.uv("obsidian"), a.uv("obsidian_dark"), a.uv("gold")
    utop, urun, ugem, upool = a.uv("ritual_top"), a.uv("altar_runes"), a.uv("magenta_gem"), a.uv("void_pool")

    els = [
        # Doble escalinata ceremonial
        box([0.5, 0.0, 0.5], [15.5, 2.0, 15.5], uod),
        box([2.0, 2.0, 2.0], [14.0, 3.8, 14.0], uo),
        box([1.8, 1.8, 6.5], [14.2, 2.4, 9.5], ug),
        box([6.5, 1.8, 1.8], [9.5, 2.4, 14.2], ug),
        # Fuste central acanalado con placas rúnicas luminosas
        box([4.2, 3.8, 4.2], [11.8, 10.2, 11.8], uod, uv_overrides={"north": urun, "south": urun, "east": urun, "west": urun}),
        box([3.6, 3.8, 3.6], [5.0, 10.2, 5.0], uo),
        box([11.0, 3.8, 3.6], [12.4, 10.2, 5.0], uo),
        box([3.6, 3.8, 11.0], [5.0, 10.2, 12.4], uo),
        box([11.0, 3.8, 11.0], [12.4, 10.2, 12.4], uo),
        # Plataforma ritual superior
        box([1.0, 10.2, 1.0], [15.0, 12.6, 15.0], uo, uv_overrides={"north": urun, "south": urun, "east": urun, "west": urun}),
        box([2.2, 12.6, 2.2], [13.8, 13.1, 13.8], utop, emit=12),
        # 4 Obeliscos esquinados con gemas magenta luminosas (altura máx 16.0 para dejar libre y+1.35)
        box([0.6, 12.0, 0.6], [3.0, 14.8, 3.0], ug),
        box([13.0, 12.0, 0.6], [15.4, 14.8, 3.0], ug),
        box([0.6, 12.0, 13.0], [3.0, 14.8, 15.4], ug),
        box([13.0, 12.0, 13.0], [15.4, 14.8, 15.4], ug),
        box([1.1, 14.8, 1.1], [2.5, 16.4, 2.5], ugem, rot={"origin": [1.8, 15.6, 1.8], "axis": "y", "angle": 45}, emit=15),
        box([13.5, 14.8, 1.1], [14.9, 16.4, 2.5], ugem, rot={"origin": [14.2, 15.6, 1.8], "axis": "y", "angle": 45}, emit=15),
        box([1.1, 14.8, 13.5], [2.5, 16.4, 14.9], ugem, rot={"origin": [1.8, 15.6, 14.2], "axis": "y", "angle": 45}, emit=15),
        box([13.5, 14.8, 13.5], [14.9, 16.4, 14.9], ugem, rot={"origin": [14.2, 15.6, 14.2], "axis": "y", "angle": 45}, emit=15),
        # Cáliz / Cuenco central de ofrendas con pozo arcano (y máx = 14.9)
        box([5.5, 13.1, 5.5], [10.5, 14.5, 10.5], ug),
        box([6.2, 14.3, 6.2], [9.8, 14.9, 9.8], upool, emit=15, shade=False),
    ]
    write_block_and_item(
        "ctm:block/sorcery/arcane_altar",
        els,
        MOD_SORC_BLK / "arcane_altar.json",
        MOD_SORC_ITM / "arcane_altar.json",
        "ctm:block/sorcery/arcane_altar",
    )


# ==============================================================================
# 4. ESTACIÓN DEL HERRERO — YUNQUE MÁGICO (ctm:blacksmith_station)
# ==============================================================================
def build_blacksmith_station() -> None:
    a = Atlas64x64("#181412")
    a.tile_stone("basalt", 0, 0, "#292524", "#44403C", "#1C1917", "#57534E")
    a.tile_metal("dark_steel", 1, 0, "#334155", "#64748B", "#1E293B", "#94A3B8")
    a.tile_metal("anvil_face", 2, 0, "#475569", "#94A3B8", "#1E293B", "#E2E8F0")
    a.tile_metal("gold_bronze", 3, 0, "#B45309", "#F59E0B", "#78350F", "#FEF08A")
    a.tile_rune_band("fire_runes", 0, 1, "#27272A", "#B45309", "#F97316", "#FEF08A")
    a.tile_circle_top("anvil_rune_top", 1, 1, "#334155", "#64748B", "#F97316", "#FEF08A")
    a.tile_embers("embers", 2, 1)
    a.tile_wood("handle_wood", 3, 1, "#5C3A21", "#7C5233", "#382110", "#9A6B47")
    a.save_dual(TEX_BOT_BLK / "blacksmith_station.png", SRC_STATIONS)

    ubas, ust, uface, ugb = a.uv("basalt"), a.uv("dark_steel"), a.uv("anvil_face"), a.uv("gold_bronze")
    ufire, utop, uemb, uhw = a.uv("fire_runes"), a.uv("anvil_rune_top"), a.uv("embers"), a.uv("handle_wood")

    els = [
        # Zócalo pesado de piedra de fragua con abrazaderas de bronce
        box([1.0, 0.0, 1.5], [15.0, 2.5, 14.5], ubas),
        box([0.8, 0.0, 1.3], [3.0, 2.8, 3.5], ugb),
        box([13.0, 0.0, 1.3], [15.2, 2.8, 3.5], ugb),
        box([0.8, 0.0, 12.5], [3.0, 2.8, 14.7], ugb),
        box([13.0, 0.0, 12.5], [15.2, 2.8, 14.7], ugb),
        # Base escalonada del Yunque Mágico
        box([2.8, 2.5, 3.8], [12.8, 5.0, 10.8], ust),
        # Cintura del yunque con bandas rúnicas ígneas brillantes
        box([4.2, 5.0, 4.8], [11.4, 8.8, 9.8], ust, uv_overrides={"north": ufire, "south": ufire}, emit=13),
        box([4.0, 6.2, 4.6], [11.6, 7.6, 10.0], ufire, emit=15),
        # Cuerpo superior / cara de forja maciza con sello ígneo arriba
        box([2.2, 8.8, 3.4], [12.2, 13.4, 11.2], uface, uv_overrides={"up": utop, "north": ufire, "south": ufire}),
        # Talón trasero del yunque
        box([0.4, 10.2, 4.4], [2.2, 13.4, 10.2], uface),
        # Cuerno escalonado del yunque (hacia +X)
        box([12.2, 9.8, 4.6], [14.4, 13.0, 10.0], uface),
        box([14.4, 10.8, 5.8], [16.0, 12.8, 8.8], ugb),
        # Martillo de herrero mágico apoyado encima en ángulo
        box([4.2, 13.4, 6.4], [10.4, 14.3, 7.4], uhw, rot={"origin": [7.5, 13.8, 6.9], "axis": "y", "angle": -22.5}),
        box([8.8, 13.4, 5.2], [11.2, 15.4, 8.6], ust, rot={"origin": [7.5, 13.8, 6.9], "axis": "y", "angle": -22.5}),
        box([11.0, 13.6, 5.5], [11.5, 15.2, 8.3], ugb, rot={"origin": [7.5, 13.8, 6.9], "axis": "y", "angle": -22.5}, emit=12),
        # Pequeño brasero lateral de fragua con carbones incandescentes (z=11.2..14.4)
        box([4.5, 2.5, 11.0], [11.5, 6.2, 14.4], ubas),
        box([5.2, 6.0, 11.5], [10.8, 6.8, 13.9], uemb, emit=15, shade=False),
    ]
    write_block_and_item(
        "ctm:block/botany/blacksmith_station",
        els,
        MOD_BOT_BLK / "blacksmith_station.json",
        MOD_BOT_ITM / "blacksmith_station.json",
        "ctm:block/botany/blacksmith_station",
    )


# ==============================================================================
# 5. MESA DE BOTÁNICA — ESTACIÓN DE ALQUIMIA BOTÁNICA (ctm:genetics_table)
# ==============================================================================
def build_genetics_table() -> None:
    a = Atlas64x64("#131C17")
    a.tile_wood("wood", 0, 0, "#5C3A21", "#7C5233", "#382110", "#9A6B47")
    a.tile_wood("drawer", 1, 0, "#472B17", "#694124", "#2B180B", "#D97706")
    a.tile_metal("bronze", 2, 0, "#B45309", "#F59E0B", "#78350F", "#FDE68A")
    a.tile_circle_top("herb_mat", 3, 0, "#14532D", "#B45309", "#4ADE80", "#BBF7D0")
    a.tile_liquid_glass("flask_green", 0, 1, "#CBD5E1", "#15803D", "#22C55E", "#86EFAC")
    a.tile_liquid_glass("flask_purple", 1, 1, "#CBD5E1", "#6B21A8", "#A855F7", "#E9D5FF")
    a.tile_liquid_glass("flask_amber", 2, 1, "#CBD5E1", "#B45309", "#F59E0B", "#FEF08A")
    a.tile_stone("mortar", 3, 1, "#475569", "#64748B", "#1E293B", "#22C55E")
    a.tile_crystal("burner", 0, 2, "#A855F7", "#E879F9", "#581C87", "#FFFFFF")
    a.save_dual(TEX_BOT_BLK / "genetics_table.png", SRC_STATIONS)

    uw, udr, ubr, umat = a.uv("wood"), a.uv("drawer"), a.uv("bronze"), a.uv("herb_mat")
    ufg, ufp, ufa, umor, ubur = (
        a.uv("flask_green"),
        a.uv("flask_purple"),
        a.uv("flask_amber"),
        a.uv("mortar"),
        a.uv("burner"),
    )

    els = [
        # 4 patas de banco de boticario + repisa inferior con frasco ámbar
        box([1.0, 0.0, 1.0], [2.8, 10.5, 2.8], uw),
        box([13.2, 0.0, 1.0], [15.0, 10.5, 2.8], uw),
        box([1.0, 0.0, 13.2], [2.8, 10.5, 15.0], uw),
        box([13.2, 0.0, 13.2], [15.0, 10.5, 15.0], uw),
        box([2.0, 2.5, 2.0], [14.0, 3.4, 14.0], udr),
        box([4.0, 3.4, 6.0], [6.6, 6.6, 8.6], ufa, emit=10),
        # Cajonera de boticario bajo el tablero + tiradores de bronce
        box([1.8, 7.8, 1.6], [14.2, 10.5, 14.4], udr),
        box([4.5, 8.8, 1.1], [6.5, 9.5, 1.6], ubr),
        box([9.5, 8.8, 1.1], [11.5, 9.5, 1.6], ubr),
        # Tablero de laboratorio con tapete herbolario
        box([0.4, 10.5, 0.4], [15.6, 12.2, 15.6], uw),
        box([1.5, 12.2, 1.5], [14.5, 12.6, 14.5], umat),
        # Mechero arcano de amatista + soporte de alambique de bronce
        box([2.4, 12.6, 8.8], [5.8, 13.8, 12.2], ubr),
        box([3.1, 13.6, 9.5], [5.1, 14.6, 11.5], ubur, emit=15, shade=False),
        box([7.3, 12.6, 10.0], [8.5, 19.2, 11.2], ubr),
        box([4.0, 18.2, 10.1], [12.0, 19.0, 11.1], ubr),
        # Matraz principal de esencia botánica verde esmeralda (suspendido sobre el mechero)
        box([2.3, 14.8, 8.7], [5.9, 18.2, 12.3], ufg, emit=14),
        box([3.4, 18.2, 9.8], [4.8, 19.6, 11.2], ufg, emit=12),
        # Tubo condensador inclinado de cobre hacia el matraz receptor amatista
        box([4.6, 18.6, 10.2], [11.6, 19.3, 10.9], ubr, rot={"origin": [8.0, 18.9, 10.5], "axis": "z", "angle": -22.5}),
        # Matraz receptor derecho con destilado violeta amatista
        box([10.4, 12.6, 9.0], [13.6, 16.4, 12.2], ufp, emit=14),
        box([11.3, 16.4, 9.9], [12.7, 17.8, 11.3], ufp, emit=12),
        # Gradilla frontal con 2 viales luminosos (verde y ámbar)
        box([9.8, 12.6, 2.4], [14.0, 14.4, 4.8], uw),
        box([10.4, 13.0, 3.0], [11.5, 16.0, 4.1], ufg, emit=13),
        box([12.2, 13.0, 3.0], [13.3, 16.0, 4.1], ufa, emit=13),
        # Mortero herbolario con mano en la esquina frontal izquierda
        box([2.2, 12.6, 2.6], [5.4, 14.4, 5.8], umor),
        box([3.4, 14.0, 3.6], [4.3, 16.0, 4.5], uw, rot={"origin": [3.8, 14.2, 4.0], "axis": "z", "angle": 22.5}),
    ]
    write_block_and_item(
        "ctm:block/botany/genetics_table",
        els,
        MOD_BOT_BLK / "genetics_table.json",
        MOD_BOT_ITM / "genetics_table.json",
        "ctm:block/botany/genetics_table",
    )


# ==============================================================================
# 6. EXPOSITOR GIRATORIO CONFIGURABLE (ctm:orbital_display_pedestal)
# ==============================================================================
def build_orbital_display_pedestal() -> None:
    a = Atlas64x64("#12131C")
    a.tile_stone("puno_slate", 0, 0, "#27303F", "#3B475C", "#161C26", "#52607A")
    a.tile_stone("sillar_trim", 1, 0, "#CBD5E1", "#F1F5F9", "#94A3B8", "#64748B")
    a.tile_metal("inca_gold", 2, 0, "#D97706", "#FACC15", "#78350F", "#FEF9C3")
    a.tile_circle_top("pedestal_top", 3, 0, "#1E1B4B", "#FACC15", "#38BDF8", "#F5D0FE")
    a.tile_rune_band("pillar_conduit", 0, 1, "#1E293B", "#D97706", "#38BDF8", "#F8FAFC")
    a.tile_crystal("gyro_crystal", 1, 1, "#38BDF8", "#BAE6FD", "#0284C7", "#FFFFFF")
    a.tile_crystal("amethyst_accent", 2, 1, "#C084FC", "#F5D0FE", "#7E22CE", "#FFFFFF")
    a.save_dual(TEX_DEC_BLK / "orbital_display_pedestal.png", SRC_DECO)

    usl, usi, ug = a.uv("puno_slate"), a.uv("sillar_trim"), a.uv("inca_gold")
    utop, ucon, uob, uam = a.uv("pedestal_top"), a.uv("pillar_conduit"), a.uv("gyro_crystal"), a.uv("amethyst_accent")

    els = [
        # Base escalonada estilo andino-arcano con esquineros dorados
        box([1.5, 0.0, 1.5], [14.5, 2.0, 14.5], usl),
        box([1.2, 0.0, 1.2], [3.4, 2.3, 3.4], ug),
        box([12.6, 0.0, 1.2], [14.8, 2.3, 3.4], ug),
        box([1.2, 0.0, 12.6], [3.4, 2.3, 14.8], ug),
        box([12.6, 0.0, 12.6], [14.8, 2.3, 14.8], ug),
        box([3.0, 2.0, 3.0], [13.0, 3.5, 13.0], usi),
        # Columna esbelta (deja aire alrededor para órbitas verticales/diagonales)
        box([5.0, 3.5, 5.0], [11.0, 10.2, 11.0], usl, uv_overrides={"north": ucon, "south": ucon, "east": ucon, "west": ucon}),
        box([4.5, 6.4, 4.5], [11.5, 7.4, 11.5], ug),
        # Capitel receptor con espejo estelar superior
        box([3.0, 10.2, 3.0], [13.0, 12.0, 13.0], usl),
        box([2.6, 11.2, 2.6], [13.4, 12.3, 3.4], ug),
        box([2.6, 11.2, 12.6], [13.4, 12.3, 13.4], ug),
        box([2.6, 11.2, 3.4], [3.4, 12.3, 12.6], ug),
        box([12.6, 11.2, 3.4], [13.4, 12.3, 12.6], ug),
        box([3.4, 12.0, 3.4], [12.6, 12.4, 12.6], utop, emit=13),
        # 4 puntas receptoras de amatista en las esquinas del capitel
        box([2.8, 12.3, 2.8], [4.0, 13.6, 4.0], uam, emit=14),
        box([12.0, 12.3, 2.8], [13.2, 13.6, 4.0], uam, emit=14),
        box([2.8, 12.3, 12.0], [4.0, 13.6, 13.2], uam, emit=14),
        box([12.0, 12.3, 12.0], [13.2, 13.6, 13.2], uam, emit=14),
        # Núcleo giroscópico flotante (anillos cruzados dorados + cristal levitante)
        box([6.2, 13.4, 7.6], [9.8, 15.8, 8.4], ug, rot={"origin": [8.0, 14.6, 8.0], "axis": "y", "angle": 45}, emit=12),
        box([7.6, 13.4, 6.2], [8.4, 15.8, 9.8], ug, rot={"origin": [8.0, 14.6, 8.0], "axis": "y", "angle": 45}, emit=12),
        box([6.8, 13.8, 6.8], [9.2, 15.6, 9.2], uob, rot={"origin": [8.0, 14.7, 8.0], "axis": "y", "angle": 22.5}, emit=15, shade=False),
    ]
    write_block_and_item(
        "ctm:block/decor/orbital_display_pedestal",
        els,
        MOD_DEC_BLK / "orbital_display_pedestal.json",
        MOD_DEC_ITM / "orbital_display_pedestal.json",
        "ctm:block/decor/orbital_display_pedestal",
    )


def main() -> None:
    build_runic_loom()
    build_transmutation_table()
    build_arcane_altar()
    build_blacksmith_station()
    build_genetics_table()
    build_orbital_display_pedestal()
    print("Generated 6 sculpted 64x64 station/pedestal textures and 12 block/item JSON models.")


if __name__ == "__main__":
    main()
