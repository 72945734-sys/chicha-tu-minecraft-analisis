#!/usr/bin/env python3
"""
Generador de modelos JSON 3D y texturas 64x64 Vanilla+ (Bloque B6A) para CraftEngine 26.11:
  - Fix completo de textura/UVs y altura exacta y=16 en ctm:chicheria_table
  - Nuevo ctm:bandera_peru_xl (mástil reforzado + Escudo Nacional)
  - 10 nuevos decorativos peruanos 3D

Sincroniza copias idénticas en:
  assets-source/04_DECORACION_Y_MUEBLES/
  server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/{models,textures}/item/furniture/
"""

from __future__ import annotations

import json
import random
import shutil
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC_DIR = ROOT / "assets-source" / "04_DECORACION_Y_MUEBLES"
RP_MOD = ROOT / "server-local" / "plugins" / "CraftEngine" / "resources" / "ctm" / "resourcepack" / "assets" / "ctm" / "models" / "item" / "furniture"
RP_TEX = ROOT / "server-local" / "plugins" / "CraftEngine" / "resources" / "ctm" / "resourcepack" / "assets" / "ctm" / "textures" / "item" / "furniture"

DEFAULT_DISPLAY = {
    "thirdperson_righthand": {"rotation": [55, 45, 0], "translation": [0, 2.0, 0.5], "scale": [0.42, 0.42, 0.42]},
    "thirdperson_lefthand": {"rotation": [55, 45, 0], "translation": [0, 2.0, 0.5], "scale": [0.42, 0.42, 0.42]},
    "firstperson_righthand": {"rotation": [0, 135, 0], "translation": [0.5, 2.5, 0], "scale": [0.42, 0.42, 0.42]},
    "firstperson_lefthand": {"rotation": [0, 135, 0], "translation": [0.5, 2.5, 0], "scale": [0.42, 0.42, 0.42]},
    "ground": {"translation": [0, 2.5, 0], "scale": [0.35, 0.35, 0.35]},
    "gui": {"rotation": [28, 145, 0], "translation": [0, -0.5, 0], "scale": [0.58, 0.58, 0.58]},
    "fixed": {"rotation": [0, 180, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
}


def hex_rgba(h: str, alpha: int = 255) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), alpha)


class Atlas64:
    """Atlas de textura 64x64 con asignador simple de regiones UV [0..16] sin solapamiento."""

    def __init__(self, seed: int = 42) -> None:
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.px = self.img.load()
        self.rng = random.Random(seed)
        self.cur_x = 0
        self.cur_y = 0
        self.row_h = 0

    def alloc_uv(self, w: int, h: int, painter) -> list[float]:
        assert 1 <= w <= 64 and 1 <= h <= 64
        if self.cur_x + w > 64:
            self.cur_x = 0
            self.cur_y += self.row_h
            self.row_h = 0
        assert self.cur_y + h <= 64, f"Atlas 64x64 overflow allocating {w}x{h} at y={self.cur_y}"
        ox, oy = self.cur_x, self.cur_y
        self.cur_x += w
        self.row_h = max(self.row_h, h)

        for dy in range(h):
            for dx in range(w):
                self.px[ox + dx, oy + dy] = painter(dx, dy, w, h, self.rng)

        return [ox / 4.0, oy / 4.0, (ox + w) / 4.0, (oy + h) / 4.0]

    def solid(self, color_hex: str, jitter: int = 6):
        r, g, b, a = hex_rgba(color_hex)

        def fn(dx, dy, w, h, rng):
            d = rng.randint(-jitter, jitter) if jitter > 0 else 0
            return (
                max(0, min(255, r + d)),
                max(0, min(255, g + d)),
                max(0, min(255, b + d)),
                a,
            )

        return fn

    def wood_grain(self, base_hex: str, dark_hex: str, light_hex: str, vertical: bool = True, border: bool = False):
        c_base = hex_rgba(base_hex)
        c_dark = hex_rgba(dark_hex)
        c_light = hex_rgba(light_hex)

        def fn(dx, dy, w, h, rng):
            if border and (dx == 0 or dy == 0 or dx == w - 1 or dy == h - 1):
                return c_dark
            coord = dx if vertical else dy
            if coord % 3 == 0 and rng.random() < 0.55:
                return c_dark
            if coord % 4 == 2 and rng.random() < 0.45:
                return c_light
            d = rng.randint(-5, 5)
            return (
                max(0, min(255, c_base[0] + d)),
                max(0, min(255, c_base[1] + d)),
                max(0, min(255, c_base[2] + d)),
                255,
            )

        return fn

    def andean_runner(self):
        c_red = hex_rgba("#B91C1C")
        c_dark = hex_rgba("#7F1D1D")
        c_gold = hex_rgba("#FACC15")
        c_cyan = hex_rgba("#0EA5E9")
        c_cream = hex_rgba("#FEF3C7")

        def fn(dx, dy, w, h, rng):
            if dx == 0 or dx == w - 1:
                return c_gold
            if dx == 1 or dx == w - 2:
                return c_dark
            if dy == 0 or dy == h - 1:
                return c_cream if (dx % 2 == 0) else c_gold
            # Rombo andino central
            cx = (w - 1) / 2.0
            cy = dy % 8
            dist = abs(dx - cx) + abs(cy - 3.5)
            if dist < 1.6:
                return c_gold
            if dist < 2.6:
                return c_cyan
            if dist < 3.6:
                return c_cream
            return c_red if (dx + dy) % 2 == 0 else c_dark

        return fn

    def aguayo_weave(self):
        stripes = [
            hex_rgba("#DC2626"),
            hex_rgba("#FACC15"),
            hex_rgba("#16A34A"),
            hex_rgba("#2563EB"),
            hex_rgba("#EC4899"),
            hex_rgba("#F8FAFC"),
            hex_rgba("#7C3AED"),
        ]
        c_dark = hex_rgba("#450A0A")

        def fn(dx, dy, w, h, rng):
            if dx == 0 or dy == 0 or dx == w - 1 or dy == h - 1:
                return hex_rgba("#FACC15") if (dx + dy) % 2 == 0 else c_dark
            band = dy % 14
            if band in (5, 6, 7, 8):
                # Banda central con rombos
                cx = dx % 6
                cy = band - 5
                if abs(cx - 2.5) + abs(cy - 1.5) < 2.0:
                    return hex_rgba("#F8FAFC")
                return hex_rgba("#7F1D1D")
            return stripes[(dy // 2) % len(stripes)]

        return fn


def make_box(
    frm: list[float],
    to: list[float],
    uv_map: dict[str, list[float]],
    rotation: dict | None = None,
) -> dict:
    faces = {
        name: {"uv": uv, "texture": "#0"}
        for name, uv in uv_map.items()
    }
    el: dict = {"from": frm, "to": to, "faces": faces}
    if rotation:
        el["rotation"] = rotation
    return el


def uniform_box(
    atlas: Atlas64,
    frm: list[float],
    to: list[float],
    painter,
    px_scale: int = 1,
    top_painter=None,
    side_painter=None,
    rotation: dict | None = None,
) -> dict:
    """Crea un cubo con UVs proporcionales a sus dimensiones reales en el atlas."""
    sx = max(1, min(20, int(round((to[0] - frm[0]) * px_scale))))
    sy = max(1, min(20, int(round((to[1] - frm[1]) * px_scale))))
    sz = max(1, min(20, int(round((to[2] - frm[2]) * px_scale))))

    sp = side_painter or painter
    tp = top_painter or painter
    uv_ns = atlas.alloc_uv(sx, sy, sp)
    uv_ew = atlas.alloc_uv(sz, sy, sp)
    uv_ud = atlas.alloc_uv(sx, sz, tp)

    return make_box(frm, to, {
        "north": uv_ns,
        "south": uv_ns,
        "east": uv_ew,
        "west": uv_ew,
        "up": uv_ud,
        "down": uv_ud,
    }, rotation=rotation)


def save_furniture_asset(name: str, elements: list[dict], atlas: Atlas64, display: dict | None = None) -> None:
    model = {
        "credit": "Chicha tu Minecraft — 04_DECORACION_Y_MUEBLES (Vanilla+ CraftEngine 26.11)",
        "texture_size": [64, 64],
        "textures": {
            "0": f"ctm:item/furniture/{name}",
            "particle": f"ctm:item/furniture/{name}",
        },
        "elements": elements,
        "display": display or DEFAULT_DISPLAY,
    }
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    RP_MOD.mkdir(parents=True, exist_ok=True)
    RP_TEX.mkdir(parents=True, exist_ok=True)

    json_txt = json.dumps(model, indent=2) + "\n"
    (SRC_DIR / f"{name}.json").write_text(json_txt, encoding="utf-8")
    (RP_MOD / f"{name}.json").write_text(json_txt, encoding="utf-8")

    src_png = SRC_DIR / f"{name}.png"
    atlas.img.save(src_png, format="PNG")
    shutil.copy2(src_png, RP_TEX / f"{name}.png")


# ==================== 1. FIX MESA DE CHICHERÍA (y=16 exacto + UVs limpias) ====================

def build_chicheria_table() -> None:
    atlas = Atlas64(101)
    wood_leg = atlas.wood_grain("#7C4A26", "#542E15", "#9C6238", vertical=True, border=False)
    wood_plank = atlas.wood_grain("#8B542C", "#5C3317", "#A96B3D", vertical=False, border=True)
    wood_trim = atlas.wood_grain("#6E3F1E", "#4A2710", "#8A532B", vertical=False, border=False)
    runner_tex = atlas.andean_runner()

    # Compartir UVs limpias para patas y faldones simétricos
    uv_leg_side = atlas.alloc_uv(3, 14, wood_leg)
    uv_leg_cap = atlas.alloc_uv(3, 3, wood_trim)
    uv_apron_ns = atlas.alloc_uv(9, 3, wood_trim)
    uv_apron_ew = atlas.alloc_uv(9, 3, wood_trim)
    uv_apron_cap = atlas.alloc_uv(3, 3, wood_trim)

    els = []
    for x1, z1 in [(1.0, 1.0), (12.5, 1.0), (1.0, 12.5), (12.5, 12.5)]:
        els.append(make_box([x1, 0.0, z1], [x1 + 2.5, 14.0, z1 + 2.5], {
            "north": uv_leg_side, "south": uv_leg_side, "east": uv_leg_side, "west": uv_leg_side,
            "up": uv_leg_cap, "down": uv_leg_cap,
        }))

    # Faldones bajo tablero
    for z1, z2 in [(1.5, 3.0), (13.0, 14.5)]:
        els.append(make_box([3.5, 11.5, z1], [12.5, 14.0, z2], {
            "north": uv_apron_ns, "south": uv_apron_ns, "east": uv_apron_cap, "west": uv_apron_cap,
            "up": uv_apron_ns, "down": uv_apron_ns,
        }))
    for x1, x2 in [(1.5, 3.0), (13.0, 14.5)]:
        els.append(make_box([x1, 11.5, 3.5], [x2, 14.0, 12.5], {
            "north": uv_apron_cap, "south": uv_apron_cap, "east": uv_apron_ew, "west": uv_apron_ew,
            "up": uv_apron_ew, "down": uv_apron_ew,
        }))

    # Travesaños bajos
    for x1, x2 in [(1.5, 3.0), (13.0, 14.5)]:
        els.append(make_box([x1, 3.0, 3.5], [x2, 4.5, 12.5], {
            "north": uv_apron_cap, "south": uv_apron_cap, "east": uv_apron_ew, "west": uv_apron_ew,
            "up": uv_apron_ew, "down": uv_apron_ew,
        }))
    els.append(make_box([3.0, 3.0, 7.0], [13.0, 4.5, 9.0], {
        "north": uv_apron_ns, "south": uv_apron_ns, "east": uv_apron_cap, "west": uv_apron_cap,
        "up": uv_apron_ns, "down": uv_apron_ns,
    }))

    # Tablero de algarrobo al ras de y=16.0 (alas izq/der + núcleo central bajo el mantel)
    uv_wing_top = atlas.alloc_uv(4, 16, wood_plank)
    uv_wing_side = atlas.alloc_uv(16, 2, wood_trim)
    uv_wing_end = atlas.alloc_uv(4, 2, wood_trim)
    for x1, x2 in [(0.0, 4.0), (12.0, 16.0)]:
        els.append(make_box([x1, 14.0, 0.0], [x2, 16.0, 16.0], {
            "north": uv_wing_end, "south": uv_wing_end,
            "east": uv_wing_side, "west": uv_wing_side,
            "up": uv_wing_top, "down": uv_wing_top,
        }))

    # Base central de madera (14.0..15.75) + Mantel andino plano EXACTAMENTE hasta y=16.0
    uv_core_top = atlas.alloc_uv(8, 16, wood_plank)
    uv_core_end = atlas.alloc_uv(8, 2, wood_trim)
    els.append(make_box([4.0, 14.0, 0.0], [12.0, 15.75, 16.0], {
        "north": uv_core_end, "south": uv_core_end,
        "east": uv_core_end, "west": uv_core_end,
        "up": uv_core_top, "down": uv_core_top,
    }))

    uv_run_top = atlas.alloc_uv(8, 16, runner_tex)
    uv_run_edge = atlas.alloc_uv(8, 1, runner_tex)
    els.append(make_box([4.0, 15.75, 0.0], [12.0, 16.0, 16.0], {
        "north": uv_run_edge, "south": uv_run_edge,
        "east": uv_run_edge, "west": uv_run_edge,
        "up": uv_run_top, "down": uv_run_top,
    }))

    # Caídas del mantel por delante y detrás (top exactamente en y=16.0)
    uv_drop = atlas.alloc_uv(8, 5, runner_tex)
    uv_drop_edge = atlas.alloc_uv(1, 5, atlas.solid("#B91C1C", 8))
    for z1, z2 in [(-0.3, 0.0), (16.0, 16.3)]:
        els.append(make_box([4.0, 11.2, z1], [12.0, 16.0, z2], {
            "north": uv_drop, "south": uv_drop,
            "east": uv_drop_edge, "west": uv_drop_edge,
            "up": uv_run_edge, "down": uv_run_edge,
        }))

    save_furniture_asset("chicheria_table", els, atlas)


# ==================== 2. BANDERA DEL PERÚ XL ====================

def build_bandera_peru_xl() -> None:
    atlas = Atlas64(202)
    stone_base = atlas.solid("#64748B", 10)
    gold = atlas.solid("#FACC15", 8)
    pole_wood = atlas.wood_grain("#78350F", "#451A03", "#92400E", vertical=True)
    red_cloth = atlas.solid("#DC2626", 8)
    white_cloth = atlas.solid("#F8FAFC", 4)

    def escudo_painter(dx, dy, w, h, rng):
        # Escudo nacional pixel-art en franja blanca (6x10)
        if dy in (0, 1):
            return hex_rgba("#22C55E") if 1 <= dx <= 4 else hex_rgba("#F8FAFC")  # corona laurel
        if 2 <= dy <= 8 and 1 <= dx <= 4:
            if dy in (2, 8) or dx in (1, 4):
                return hex_rgba("#FACC15")  # borde dorado
            if dy <= 4:
                return hex_rgba("#38BDF8") if dx == 2 else hex_rgba("#F8FAFC")  # vicuña/quina
            return hex_rgba("#B45309")  # cornucopia
        return hex_rgba("#F8FAFC")

    els = [
        # Pedestal reforzado
        uniform_box(atlas, [0.5, 0.0, 5.0], [5.5, 2.0, 11.0], stone_base, px_scale=1),
        uniform_box(atlas, [1.25, 2.0, 5.75], [4.75, 4.0, 10.25], gold, px_scale=1),
        # Mástil grueso hasta y=31.0 + remate dorado hasta y=32.0 (con scale 1.75 => 3.5 bloques)
        uniform_box(atlas, [2.0, 4.0, 7.0], [4.0, 30.8, 9.0], pole_wood, px_scale=1),
        uniform_box(atlas, [1.5, 30.8, 6.5], [4.5, 32.0, 9.5], gold, px_scale=1),
        # Argollas de sujeción
        uniform_box(atlas, [4.0, 29.0, 7.5], [4.6, 29.8, 8.5], gold, px_scale=1),
        uniform_box(atlas, [4.0, 18.2, 7.5], [4.6, 19.0, 8.5], gold, px_scale=1),
    ]

    # Paño amplio Rojo - Blanco (con Escudo) - Rojo con ligera ondulación Z
    uv_red = atlas.alloc_uv(6, 12, red_cloth)
    uv_white_plain = atlas.alloc_uv(6, 12, white_cloth)
    uv_white_shield = atlas.alloc_uv(6, 12, escudo_painter)

    els.append(make_box([4.6, 18.0, 7.55], [10.6, 30.0, 8.45], {
        "north": uv_red, "south": uv_red, "east": uv_red, "west": uv_red, "up": uv_red, "down": uv_red,
    }))
    els.append(make_box([10.6, 18.0, 7.2], [16.6, 30.0, 8.1], {
        "north": uv_white_shield, "south": uv_white_shield,
        "east": uv_white_plain, "west": uv_white_plain, "up": uv_white_plain, "down": uv_white_plain,
    }))
    els.append(make_box([16.6, 18.0, 7.55], [22.6, 30.0, 8.45], {
        "north": uv_red, "south": uv_red, "east": uv_red, "west": uv_red, "up": uv_red, "down": uv_red,
    }))

    display = dict(DEFAULT_DISPLAY)
    display["gui"] = {"rotation": [22, 145, 0], "translation": [-1.5, -3.5, 0], "scale": [0.35, 0.35, 0.35]}
    save_furniture_asset("bandera_peru_xl", els, atlas, display=display)


# ==================== 3. SILLA DE ALGARROBO ====================

def build_silla_algarrobo() -> None:
    atlas = Atlas64(301)
    wood_leg = atlas.wood_grain("#7C4A26", "#542E15", "#9C6238", vertical=True)
    wood_seat = atlas.wood_grain("#8B542C", "#5C3317", "#A96B3D", vertical=False, border=True)
    cushion = atlas.andean_runner()

    els = [
        # 4 patas
        uniform_box(atlas, [2.5, 0.0, 2.5], [4.5, 7.5, 4.5], wood_leg),
        uniform_box(atlas, [11.5, 0.0, 2.5], [13.5, 7.5, 4.5], wood_leg),
        uniform_box(atlas, [2.5, 0.0, 11.5], [4.5, 17.5, 13.5], wood_leg),  # postes respaldo
        uniform_box(atlas, [11.5, 0.0, 11.5], [13.5, 17.5, 13.5], wood_leg),
        # Asiento + cojín andino
        uniform_box(atlas, [2.0, 7.5, 2.0], [14.0, 9.0, 14.0], wood_seat),
        uniform_box(atlas, [3.2, 9.0, 3.0], [12.8, 9.6, 12.0], cushion),
        # Travesaños del respaldo
        uniform_box(atlas, [4.5, 11.5, 11.8], [11.5, 13.2, 13.2], wood_seat),
        uniform_box(atlas, [4.5, 15.0, 11.8], [11.5, 17.0, 13.2], wood_seat),
        # Travesaños inferiores laterales
        uniform_box(atlas, [3.0, 2.5, 4.5], [4.0, 3.5, 11.5], wood_leg),
        uniform_box(atlas, [12.0, 2.5, 4.5], [13.0, 3.5, 11.5], wood_leg),
    ]
    save_furniture_asset("silla_algarrobo", els, atlas)


# ==================== 4. TORITO DE PUCARÁ ====================

def build_torito_pucara() -> None:
    atlas = Atlas64(302)
    clay = atlas.solid("#B45309", 8)
    clay_red = atlas.solid("#9A3412", 8)
    cream = atlas.solid("#FEF3C7", 4)
    gold = atlas.solid("#FACC15", 6)
    dark = atlas.solid("#1E293B", 4)

    def saddle_painter(dx, dy, w, h, rng):
        if dx == 0 or dx == w - 1:
            return hex_rgba("#FACC15")
        if (dx + dy) % 2 == 0:
            return hex_rgba("#DC2626")
        return hex_rgba("#22C55E") if dy % 2 == 0 else hex_rgba("#F8FAFC")

    els = [
        # Base cerámica + 4 patitas
        uniform_box(atlas, [4.5, 0.0, 3.5], [11.5, 1.0, 12.5], clay_red),
        uniform_box(atlas, [5.0, 1.0, 4.5], [6.5, 3.5, 6.0], clay),
        uniform_box(atlas, [9.5, 1.0, 4.5], [11.0, 3.5, 6.0], clay),
        uniform_box(atlas, [5.0, 1.0, 10.0], [6.5, 3.5, 11.5], clay),
        uniform_box(atlas, [9.5, 1.0, 10.0], [11.0, 3.5, 11.5], clay),
        # Cuerpo robusto + manto ceremonial
        uniform_box(atlas, [4.8, 3.5, 4.0], [11.2, 8.0, 11.8], clay),
        uniform_box(atlas, [4.6, 5.2, 5.8], [11.4, 8.3, 10.2], saddle_painter),
        # Pecho / collar floral + cabeza + hocico
        uniform_box(atlas, [5.2, 5.5, 2.2], [10.8, 9.8, 5.2], clay),
        uniform_box(atlas, [5.8, 5.2, 1.5], [10.2, 7.0, 2.4], cream),
        uniform_box(atlas, [6.2, 6.2, 0.8], [9.8, 8.2, 2.2], gold),
        # Ojos y cuernos curvos blancos/oro
        uniform_box(atlas, [5.0, 8.6, 2.8], [5.4, 9.4, 3.6], dark),
        uniform_box(atlas, [10.6, 8.6, 2.8], [11.0, 9.4, 3.6], dark),
        uniform_box(atlas, [4.0, 9.4, 2.8], [5.4, 11.2, 3.8], cream),
        uniform_box(atlas, [10.6, 9.4, 2.8], [12.0, 11.2, 3.8], cream),
        uniform_box(atlas, [4.2, 11.2, 2.8], [5.0, 12.2, 3.6], gold),
        uniform_box(atlas, [11.0, 11.2, 2.8], [11.8, 12.2, 3.6], gold),
        # Cola arqueada
        uniform_box(atlas, [7.3, 5.0, 11.8], [8.7, 8.5, 13.0], clay_red),
    ]
    save_furniture_asset("torito_pucara", els, atlas)


# ==================== 5. EKEKO DE LA ABUNDANCIA ====================

def build_ekeko_abundancia() -> None:
    atlas = Atlas64(303)
    skin = atlas.solid("#E0A97D", 6)
    poncho = atlas.andean_runner()
    chullo = atlas.solid("#DC2626", 8)
    gold = atlas.solid("#FACC15", 6)
    sack = atlas.solid("#A16207", 8)
    blue_pack = atlas.solid("#2563EB", 8)
    dark = atlas.solid("#1E293B", 4)

    els = [
        # Base y zapatos
        uniform_box(atlas, [4.5, 0.0, 4.5], [11.5, 0.8, 11.5], dark),
        uniform_box(atlas, [5.2, 0.8, 6.2], [7.2, 2.6, 8.8], dark),
        uniform_box(atlas, [8.8, 0.8, 6.2], [10.8, 2.6, 8.8], dark),
        # Cuerpo regordete con poncho andino + brazos extendidos
        uniform_box(atlas, [4.5, 2.6, 5.0], [11.5, 8.8, 10.5], poncho),
        uniform_box(atlas, [2.5, 5.5, 6.5], [4.5, 7.6, 8.8], poncho),
        uniform_box(atlas, [11.5, 5.5, 6.5], [13.5, 7.6, 8.8], poncho),
        # Cabeza sonriente + chullo rojo con orejeras y punta
        uniform_box(atlas, [5.5, 8.8, 5.6], [10.5, 12.8, 10.2], skin),
        uniform_box(atlas, [5.3, 11.8, 5.4], [10.7, 14.2, 10.4], chullo),
        uniform_box(atlas, [7.0, 14.2, 6.8], [9.0, 15.5, 8.8], gold),
        # Cargamento de abundancia en espalda y manos (sacos, oro, casita)
        uniform_box(atlas, [4.8, 3.6, 10.5], [8.2, 8.2, 13.2], sack),
        uniform_box(atlas, [8.2, 4.0, 10.5], [11.2, 8.0, 13.0], blue_pack),
        uniform_box(atlas, [6.2, 8.2, 10.6], [9.8, 10.8, 13.0], gold),
        uniform_box(atlas, [2.2, 7.6, 6.6], [4.2, 9.2, 8.6], gold),
        uniform_box(atlas, [11.8, 7.6, 6.6], [13.8, 9.2, 8.6], sack),
    ]
    save_furniture_asset("ekeko_abundancia", els, atlas)


# ==================== 6. TUMI CEREMONIAL DE ORO (MURO) ====================

def build_tumi_dorado() -> None:
    atlas = Atlas64(304)
    gold = atlas.solid("#FACC15", 8)
    gold_dark = atlas.solid("#CA8A04", 6)
    turq = atlas.solid("#14B8A6", 6)
    ruby = atlas.solid("#EF4444", 6)
    plaque = atlas.wood_grain("#5C3317", "#3B1E0B", "#784421", vertical=False, border=True)

    els = [
        # Placa trasera para montaje en muro
        uniform_box(atlas, [3.0, 1.0, 14.8], [13.0, 15.0, 16.0], plaque),
        # Hoja semicircular inferior del Tumi
        uniform_box(atlas, [3.5, 2.0, 13.6], [12.5, 4.5, 14.8], gold),
        uniform_box(atlas, [4.8, 4.5, 13.6], [11.2, 6.0, 14.8], gold_dark),
        # Mango central grabado con incrustaciones turquesa
        uniform_box(atlas, [6.6, 6.0, 13.4], [9.4, 10.2, 14.8], gold),
        uniform_box(atlas, [7.2, 7.0, 13.1], [8.8, 9.2, 13.5], turq),
        # Cabeza de Naylamp + tocado semicircular dorado con rubíes
        uniform_box(atlas, [5.6, 10.2, 13.2], [10.4, 12.6, 14.8], gold),
        uniform_box(atlas, [6.6, 11.0, 12.9], [7.4, 11.8, 13.3], ruby),
        uniform_box(atlas, [8.6, 11.0, 12.9], [9.4, 11.8, 13.3], ruby),
        uniform_box(atlas, [3.2, 12.6, 13.3], [12.8, 14.5, 14.8], gold_dark),
        uniform_box(atlas, [4.4, 13.1, 13.0], [5.8, 14.0, 13.4], turq),
        uniform_box(atlas, [10.2, 13.1, 13.0], [11.6, 14.0, 13.4], turq),
        uniform_box(atlas, [7.2, 13.2, 13.0], [8.8, 14.2, 13.4], ruby),
    ]
    display = dict(DEFAULT_DISPLAY)
    display["gui"] = {"rotation": [12, 160, 0], "translation": [0, 0, 0], "scale": [0.65, 0.65, 0.65]}
    save_furniture_asset("tumi_dorado", els, atlas, display=display)


# ==================== 7. CAJÓN PERUANO ====================

def build_cajon_peruano() -> None:
    atlas = Atlas64(305)
    cedar = atlas.wood_grain("#9A5B2C", "#6B3B18", "#B8733D", vertical=True, border=True)
    tapa = atlas.wood_grain("#C2854E", "#8A5429", "#D99E66", vertical=True, border=True)
    hole = atlas.solid("#1C1917", 2)
    rubber = atlas.solid("#292524", 3)

    els = [
        # Topes de goma inferiores
        uniform_box(atlas, [3.2, 0.0, 3.2], [4.6, 0.6, 4.6], rubber),
        uniform_box(atlas, [11.4, 0.0, 3.2], [12.8, 0.6, 4.6], rubber),
        uniform_box(atlas, [3.2, 0.0, 11.4], [4.6, 0.6, 12.8], rubber),
        uniform_box(atlas, [11.4, 0.0, 11.4], [12.8, 0.6, 12.8], rubber),
        # Cuerpo principal del cajón (cedro)
        uniform_box(atlas, [3.0, 0.6, 3.2], [13.0, 12.5, 13.0], cedar),
        # Tapa delantera resonante más clara
        uniform_box(atlas, [3.2, 0.8, 2.8], [12.8, 12.3, 3.3], tapa),
        # Boca trasera circular estilizada
        uniform_box(atlas, [6.0, 4.5, 12.9], [10.0, 8.5, 13.2], hole),
    ]
    save_furniture_asset("cajon_peruano", els, atlas)


# ==================== 8. PARRILLA DE ANTICUCHOS ====================

def build_parrilla_anticuchos() -> None:
    atlas = Atlas64(306)
    iron = atlas.solid("#334155", 6)
    grate = atlas.solid("#94A3B8", 5)
    ember = atlas.wood_grain("#EA580C", "#991B1B", "#FACC15", vertical=False)
    meat = atlas.solid("#7F1D1D", 10)
    potato = atlas.solid("#FDE047", 6)
    wood_handle = atlas.solid("#92400E", 6)

    els = [
        # 4 patas de fierro + bandeja de carbón
        uniform_box(atlas, [1.5, 0.0, 2.5], [3.0, 9.0, 4.0], iron),
        uniform_box(atlas, [13.0, 0.0, 2.5], [14.5, 9.0, 4.0], iron),
        uniform_box(atlas, [1.5, 0.0, 12.0], [3.0, 9.0, 13.5], iron),
        uniform_box(atlas, [13.0, 0.0, 12.0], [14.5, 9.0, 13.5], iron),
        # Repisa inferior
        uniform_box(atlas, [2.5, 3.0, 3.5], [13.5, 3.8, 12.5], iron),
        # Caja de brasa + carbones encendidos
        uniform_box(atlas, [1.0, 9.0, 2.0], [15.0, 12.2, 14.0], iron),
        uniform_box(atlas, [1.8, 11.4, 2.8], [14.2, 12.5, 13.2], ember),
        # Parrilla metálica
        uniform_box(atlas, [1.2, 12.6, 2.5], [14.8, 13.1, 13.5], grate),
    ]
    # 3 brochetas de anticucho encima (corazón + papa dorada)
    for x in (4.0, 7.8, 11.5):
        els.append(uniform_box(atlas, [x, 13.2, 1.5], [x + 0.6, 13.7, 13.5], wood_handle))
        els.append(uniform_box(atlas, [x - 0.5, 13.1, 3.5], [x + 1.1, 14.3, 5.5], meat))
        els.append(uniform_box(atlas, [x - 0.4, 13.1, 6.2], [x + 1.0, 14.2, 8.0], meat))
        els.append(uniform_box(atlas, [x - 0.5, 13.1, 8.8], [x + 1.1, 14.3, 10.6], meat))
        els.append(uniform_box(atlas, [x - 0.4, 13.1, 11.0], [x + 1.0, 14.2, 12.4], potato))

    save_furniture_asset("parrilla_anticuchos", els, atlas)


# ==================== 9. VASIJA / HUACO NAZCA ====================

def build_vasija_nazca() -> None:
    atlas = Atlas64(307)
    terracotta = atlas.solid("#B45309", 8)
    cream_band = atlas.andean_runner()
    dark_rim = atlas.solid("#292524", 4)

    els = [
        # Base y cuerpo globular escalonado
        uniform_box(atlas, [5.0, 0.0, 5.0], [11.0, 1.5, 11.0], dark_rim),
        uniform_box(atlas, [3.8, 1.5, 3.8], [12.2, 4.0, 12.2], terracotta),
        uniform_box(atlas, [3.0, 4.0, 3.0], [13.0, 8.5, 13.0], cream_band),
        uniform_box(atlas, [4.2, 8.5, 4.2], [11.8, 10.5, 11.8], terracotta),
        # Doble pico Nazca + asa puente
        uniform_box(atlas, [4.6, 10.5, 7.1], [6.4, 13.8, 8.9], terracotta),
        uniform_box(atlas, [9.6, 10.5, 7.1], [11.4, 13.8, 8.9], terracotta),
        uniform_box(atlas, [5.0, 13.0, 7.4], [11.0, 14.2, 8.6], dark_rim),
    ]
    save_furniture_asset("vasija_nazca", els, atlas)


# ==================== 10. BARRIL DE CHICHA DE JORA ====================

def build_barril_chicha() -> None:
    atlas = Atlas64(308)
    staves = atlas.wood_grain("#854D0E", "#522D06", "#A16207", vertical=True, border=True)
    hoop = atlas.solid("#334155", 5)
    brass = atlas.solid("#FACC15", 6)
    chicha_top = atlas.solid("#D97706", 8)

    els = [
        # Cuerpo del barril en duelas de roble/algarrobo
        uniform_box(atlas, [2.0, 0.0, 2.0], [14.0, 15.0, 14.0], staves, top_painter=chicha_top),
        # Aros metálicos (inferior y superior)
        uniform_box(atlas, [1.6, 2.0, 1.6], [14.4, 3.8, 14.4], hoop),
        uniform_box(atlas, [1.6, 11.2, 1.6], [14.4, 13.0, 14.4], hoop),
        # Borde superior abierto ligeramente
        uniform_box(atlas, [2.0, 15.0, 2.0], [14.0, 15.6, 3.2], staves),
        uniform_box(atlas, [2.0, 15.0, 12.8], [14.0, 15.6, 14.0], staves),
        uniform_box(atlas, [2.0, 15.0, 3.2], [3.2, 15.6, 12.8], staves),
        uniform_box(atlas, [12.8, 15.0, 3.2], [14.0, 15.6, 12.8], staves),
        # Caño/grifo de bronce frontal
        uniform_box(atlas, [7.2, 3.6, 0.0], [8.8, 5.0, 2.0], brass),
        uniform_box(atlas, [7.4, 2.6, 0.0], [8.6, 3.6, 1.2], brass),
    ]
    save_furniture_asset("barril_chicha", els, atlas)


# ==================== 11. FAROL COLONIAL DE PIE (2 BLOQUES) ====================

def build_poste_colonial() -> None:
    atlas = Atlas64(309)
    iron = atlas.solid("#1E293B", 5)
    bronze = atlas.solid("#CA8A04", 6)
    warm_glass = atlas.solid("#FEF08A", 8)

    els = [
        # Pedestal de fierro forjado (0..6)
        uniform_box(atlas, [4.0, 0.0, 4.0], [12.0, 2.5, 12.0], iron),
        uniform_box(atlas, [5.5, 2.5, 5.5], [10.5, 5.5, 10.5], iron),
        # Poste central vertical (5.5..24.0)
        uniform_box(atlas, [6.8, 5.5, 6.8], [9.2, 23.5, 9.2], iron),
        uniform_box(atlas, [6.0, 14.0, 6.0], [10.0, 15.2, 10.0], bronze),
        # Base y jaula de la luminaria colonial (23.5..31.5)
        uniform_box(atlas, [4.5, 23.5, 4.5], [11.5, 24.8, 11.5], bronze),
        uniform_box(atlas, [5.0, 24.8, 5.0], [11.0, 29.8, 11.0], warm_glass),
        uniform_box(atlas, [4.6, 24.8, 4.6], [5.4, 29.8, 5.4], iron),
        uniform_box(atlas, [10.6, 24.8, 4.6], [11.4, 29.8, 5.4], iron),
        uniform_box(atlas, [4.6, 24.8, 10.6], [5.4, 29.8, 11.4], iron),
        uniform_box(atlas, [10.6, 24.8, 10.6], [11.4, 29.8, 11.4], iron),
        # Capitel colonial
        uniform_box(atlas, [4.0, 29.8, 4.0], [12.0, 31.0, 12.0], iron),
        uniform_box(atlas, [6.5, 31.0, 6.5], [9.5, 32.0, 9.5], bronze),
    ]
    display = dict(DEFAULT_DISPLAY)
    display["gui"] = {"rotation": [24, 145, 0], "translation": [0, -3.5, 0], "scale": [0.42, 0.42, 0.42]}
    save_furniture_asset("poste_colonial", els, atlas, display=display)


# ==================== 12. TAPETE TEXTIL AGUAYO ====================

def build_alfombra_aguayo() -> None:
    atlas = Atlas64(310)
    weave = atlas.aguayo_weave()
    tassel = atlas.solid("#FACC15", 6)

    uv_top = atlas.alloc_uv(24, 24, weave)
    uv_edge = atlas.alloc_uv(24, 1, weave)
    els = [
        make_box([-4.0, 0.0, -4.0], [20.0, 0.45, 20.0], {
            "north": uv_edge, "south": uv_edge, "east": uv_edge, "west": uv_edge,
            "up": uv_top, "down": uv_top,
        }),
        # Flecos dorados en las 4 esquinas
        uniform_box(atlas, [-5.0, 0.0, -3.5], [-4.0, 0.3, -2.0], tassel),
        uniform_box(atlas, [-5.0, 0.0, 18.0], [-4.0, 0.3, 19.5], tassel),
        uniform_box(atlas, [20.0, 0.0, -3.5], [21.0, 0.3, -2.0], tassel),
        uniform_box(atlas, [20.0, 0.0, 18.0], [21.0, 0.3, 19.5], tassel),
    ]
    display = dict(DEFAULT_DISPLAY)
    display["gui"] = {"rotation": [38, 135, 0], "translation": [0, 1.0, 0], "scale": [0.45, 0.45, 0.45]}
    save_furniture_asset("alfombra_aguayo", els, atlas, display=display)


def main() -> None:
    build_chicheria_table()
    build_bandera_peru_xl()
    build_silla_algarrobo()
    build_torito_pucara()
    build_ekeko_abundancia()
    build_tumi_dorado()
    build_cajon_peruano()
    build_parrilla_anticuchos()
    build_vasija_nazca()
    build_barril_chicha()
    build_poste_colonial()
    build_alfombra_aguayo()
    print("Generated 12 furniture JSON+PNG pairs (chicheria_table fix + bandera_peru_xl + 10 new).")


if __name__ == "__main__":
    main()
