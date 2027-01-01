#!/usr/bin/env python3
"""
Chicha tu Minecraft — Generador de Modelos 3D y Texturas para Shulkers Reforzadas (T1–T3).

Genera:
  - 3 atlas pixel-art Vanilla+ 64x64 (alfa binario, cero #000000):
      resourcepack/assets/ctm/textures/block/shulkers/expanded_shulker_t{1,2,3}.png
      assets-source/06_ARMADURAS_CLASES/winged_and_shulkers/expanded_shulker_t{1,2,3}_block.png
  - 3 modelos 3D de bloque (silueta Shulker vanilla + refuerzos metálicos progresivos):
      resourcepack/assets/ctm/models/block/shulkers/expanded_shulker_t{1,2,3}.json
  - 3 modelos de ítem (render 3D en inventario y mano):
      resourcepack/assets/ctm/models/item/shulkers/expanded_shulker_t{1,2,3}.json
"""

from __future__ import annotations

import json
import shutil
from pathlib import Path
from typing import Dict, List, Optional, Tuple
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
RP_ASSETS = ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm"
TEX_DIR = RP_ASSETS / "textures/block/shulkers"
MOD_BLOCK_DIR = RP_ASSETS / "models/block/shulkers"
MOD_ITEM_DIR = RP_ASSETS / "models/item/shulkers"
SRC_DIR = ROOT / "assets-source/06_ARMADURAS_CLASES/winged_and_shulkers"


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    if r == 0 and g == 0 and b == 0:
        r, g, b = 10, 10, 12
    return (r, g, b, 255)


def audit_image(img: Image.Image, label: str) -> None:
    px = img.load()
    w, h = img.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            assert a in (0, 255), f"Non-binary alpha {a} in {label} at ({x},{y})"
            assert not (a == 255 and r == 0 and g == 0 and b == 0), (
                f"Pure #000000 found in {label} at ({x},{y})"
            )


def save_atlas_dual(img: Image.Image, name: str) -> None:
    audit_image(img, name)
    TEX_DIR.mkdir(parents=True, exist_ok=True)
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    rp_path = TEX_DIR / f"{name}.png"
    src_path = SRC_DIR / f"{name}_block.png"
    img.save(rp_path, format="PNG")
    shutil.copy2(rp_path, src_path)


class ShulkerAtlas:
    """Atlas 64x64 organizado en una grilla 4x4 de tiles 16x16."""

    def __init__(self) -> None:
        self.img = Image.new("RGBA", (64, 64), hx("#1D2636"))
        self.tiles: Dict[str, Tuple[int, int]] = {}

    def uv(self, tile_name: str, x0: float = 0, y0: float = 0, x1: float = 16, y1: float = 16) -> List[float]:
        tx, ty = self.tiles[tile_name]
        # Mapeo a espacio UV 0..16 con ligero inset anti-bleeding
        u0 = tx * 4.0 + (x0 / 16.0) * 4.0 + 0.04
        v0 = ty * 4.0 + (y0 / 16.0) * 4.0 + 0.04
        u1 = tx * 4.0 + (x1 / 16.0) * 4.0 - 0.04
        v1 = ty * 4.0 + (y1 / 16.0) * 4.0 - 0.04
        return [round(u0, 3), round(v0, 3), round(u1, 3), round(v1, 3)]

    def _draw_tile(self, name: str, tx: int, ty: int, fn) -> None:
        tile = Image.new("RGBA", (16, 16), hx("#1D2636"))
        d = ImageDraw.Draw(tile)
        fn(tile, d)
        self.img.paste(tile, (tx * 16, ty * 16))
        self.tiles[name] = (tx, ty)

    def build_tiles(self, pal: Dict[str, str]) -> None:
        sh_hi = hx(pal["shell_hi"])
        sh_mid = hx(pal["shell_mid"])
        sh_dk = hx(pal["shell_dark"])
        sh_out = hx(pal["shell_outline"])

        mt_hi = hx(pal["metal_hi"])
        mt_mid = hx(pal["metal_mid"])
        mt_shd = hx(pal["metal_shadow"])
        mt_dk = hx(pal["metal_dark"])

        tr_hi = hx(pal["trim_hi"])
        tr_mid = hx(pal["trim_mid"])
        tr_dk = hx(pal["trim_dark"])

        gm_hi = hx(pal["gem_hi"])
        gm_mid = hx(pal["gem_mid"])
        gm_dk = hx(pal["gem_dark"])

        # (0,0) shell_side — silueta Shulker clásica con biseles y estría sutil
        def shell_side(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=sh_mid)
            d.rectangle([0, 0, 15, 0], fill=sh_out)
            d.rectangle([0, 15, 15, 15], fill=sh_out)
            d.rectangle([0, 0, 0, 15], fill=sh_out)
            d.rectangle([15, 0, 15, 15], fill=sh_out)
            # Bisel superior/izquierdo claro y sombra inferior/derecha
            d.line([(1, 1), (14, 1)], fill=sh_hi)
            d.line([(1, 1), (1, 14)], fill=sh_hi)
            d.line([(1, 14), (14, 14)], fill=sh_dk)
            d.line([(14, 1), (14, 14)], fill=sh_dk)
            # Panel central tipo caparazón shulker
            d.rectangle([3, 3, 12, 12], outline=sh_dk)
            d.rectangle([4, 4, 11, 11], fill=sh_mid)
            d.line([(4, 4), (11, 4)], fill=sh_hi)
            d.line([(4, 11), (11, 11)], fill=sh_dk)
            # Estrías verticales clásicas
            for x in (6, 9):
                d.line([(x, 4), (x, 11)], fill=sh_dk)
                d.line([(x + 1, 4), (x + 1, 11)], fill=sh_hi)
            # Textura sutil de micro-puntos
            for x, y in ((2, 5), (13, 10), (5, 2), (10, 13)):
                im.putpixel((x, y), sh_dk)
            for x, y in ((3, 2), (12, 2), (2, 12)):
                im.putpixel((x, y), sh_hi)

        # (1,0) shell_top — espiral/cuadrados concéntricos icónicos de Shulker Box
        def shell_top(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=sh_mid)
            d.rectangle([0, 0, 15, 15], outline=sh_out)
            d.rectangle([1, 1, 14, 14], outline=sh_hi)
            d.rectangle([2, 2, 13, 13], fill=sh_mid, outline=sh_dk)
            d.rectangle([3, 3, 12, 12], outline=sh_hi)
            d.rectangle([5, 5, 10, 10], fill=sh_dk)
            d.rectangle([6, 6, 9, 9], fill=sh_mid)
            d.rectangle([7, 7, 8, 8], fill=sh_hi)
            # Remaches sutiles en esquinas del caparazón
            for cx, cy in ((2, 2), (13, 2), (2, 13), (13, 13)):
                im.putpixel((cx, cy), mt_shd)

        # (2,0) shell_bottom — fondo reforzado oscuro
        def shell_bottom(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=sh_dk)
            d.rectangle([0, 0, 15, 15], outline=sh_out)
            d.rectangle([2, 2, 13, 13], fill=sh_mid, outline=sh_out)
            d.rectangle([4, 4, 11, 11], fill=sh_dk, outline=sh_out)
            d.rectangle([6, 6, 9, 9], fill=mt_dk)
            d.line([(0, 7), (15, 7)], fill=sh_out)
            d.line([(7, 0), (7, 15)], fill=sh_out)

        # (3,0) seam — ranura profunda de la división entre tapa y base
        def seam(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=mt_dk)
            d.rectangle([0, 5, 15, 10], fill=sh_out)
            for x in range(0, 16, 4):
                d.rectangle([x, 6, x + 1, 9], fill=tr_dk)
            d.line([(0, 0), (15, 0)], fill=mt_shd)
            d.line([(0, 15), (15, 15)], fill=mt_shd)

        # (0,1) metal — placa metálica principal cepillada del tier
        def metal(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=mt_mid)
            d.rectangle([0, 0, 15, 15], outline=mt_dk)
            d.line([(1, 1), (14, 1)], fill=mt_hi)
            d.line([(1, 1), (1, 14)], fill=mt_hi)
            d.line([(1, 14), (14, 14)], fill=mt_shd)
            d.line([(14, 1), (14, 14)], fill=mt_shd)
            # Cepillado diagonal suave Vanilla+
            for i in range(2, 13, 3):
                d.line([(i, 2), (min(13, i + 2), 4)], fill=mt_hi)
                d.line([(max(2, 14 - i), 11), (13 - i // 2, 13)], fill=mt_shd)
            # Micro-brillos especulares
            im.putpixel((3, 3), mt_hi)
            im.putpixel((12, 12), mt_shd)

        # (1,1) metal_dark — soporte / armazón oscuro forjado
        def metal_dark(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=mt_shd)
            d.rectangle([0, 0, 15, 15], outline=mt_dk)
            d.line([(1, 1), (14, 1)], fill=mt_mid)
            d.line([(1, 1), (1, 14)], fill=mt_mid)
            for y in range(3, 14, 4):
                d.line([(2, y), (13, y)], fill=mt_dk)

        # (2,1) metal_rivet — placa con remaches en las 4 esquinas
        def metal_rivet(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            metal(im, d)
            for rx, ry in ((2, 2), (12, 2), (2, 12), (12, 12)):
                d.rectangle([rx, ry, rx + 1, ry + 1], fill=mt_dk)
                im.putpixel((rx, ry), mt_hi)
                im.putpixel((rx + 1, ry), tr_mid)
                im.putpixel((rx, ry + 1), mt_shd)

        # (3,1) trim — banda/filigrana metálica secundaria (cian/oro)
        def trim(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=tr_mid)
            d.rectangle([0, 0, 15, 15], outline=tr_dk)
            d.line([(1, 1), (14, 1)], fill=tr_hi)
            d.line([(1, 1), (1, 14)], fill=tr_hi)
            d.line([(1, 14), (14, 14)], fill=tr_dk)
            d.line([(14, 1), (14, 14)], fill=tr_dk)
            for x in range(3, 13, 4):
                d.rectangle([x, 6, x + 1, 9], fill=tr_hi)

        # (0,2) gem — núcleo/gema del broche
        def gem(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            d.rectangle([0, 0, 15, 15], fill=gm_dk)
            d.rectangle([1, 1, 14, 14], fill=gm_mid)
            d.rectangle([3, 3, 12, 12], fill=gm_hi)
            d.rectangle([5, 5, 8, 8], fill=hx("#F8FAFC"))
            d.line([(1, 14), (14, 14)], fill=gm_dk)
            d.line([(14, 1), (14, 14)], fill=gm_dk)

        # (1,2) metal_top — medallón superior grabado
        def metal_top(im: Image.Image, d: ImageDraw.ImageDraw) -> None:
            metal(im, d)
            d.rectangle([3, 3, 12, 12], outline=tr_dk)
            d.rectangle([4, 4, 11, 11], fill=tr_mid)
            d.rectangle([5, 5, 10, 10], fill=mt_mid)
            d.rectangle([6, 6, 9, 9], fill=tr_hi)
            d.rectangle([7, 7, 8, 8], fill=gm_mid)

        self._draw_tile("shell_side", 0, 0, shell_side)
        self._draw_tile("shell_top", 1, 0, shell_top)
        self._draw_tile("shell_bottom", 2, 0, shell_bottom)
        self._draw_tile("seam", 3, 0, seam)
        self._draw_tile("metal", 0, 1, metal)
        self._draw_tile("metal_dark", 1, 1, metal_dark)
        self._draw_tile("metal_rivet", 2, 1, metal_rivet)
        self._draw_tile("trim", 3, 1, trim)
        self._draw_tile("gem", 0, 2, gem)
        self._draw_tile("metal_top", 1, 2, metal_top)


def box(
    frm: List[float],
    to: List[float],
    uv_all: List[float],
    uv_overrides: Optional[Dict[str, List[float]]] = None,
    emit: int = 0,
    shade: bool = True,
) -> Dict:
    faces = {}
    for fn in ("north", "south", "east", "west", "up", "down"):
        uv = uv_overrides.get(fn, uv_all) if uv_overrides else uv_all
        faces[fn] = {"uv": uv, "texture": "#tex"}
    el: Dict = {"from": frm, "to": to, "faces": faces}
    if emit > 0:
        el["light_emission"] = emit
    if not shade:
        el["shade"] = False
    return el


def add_corner_brackets(els: List[Dict], uv_metal: List[float], uv_rivet: List[float], thickness: float, span: float) -> None:
    """Agrega 8 esquineros metálicos envolviendo las esquinas del cubo [0..16]."""
    for sx in (0, 1):
        for sy in (0, 1):
            for sz in (0, 1):
                x0 = 0.0 if sx == 0 else 16.0 - span
                x1 = span if sx == 0 else 16.0
                y0 = 0.0 if sy == 0 else 16.0 - span
                y1 = span if sy == 0 else 16.0
                z0 = 0.0 if sz == 0 else 16.0 - span
                z1 = span if sz == 0 else 16.0
                els.append(box([x0, y0, z0], [x1, y1, z1], uv_rivet))
                # Pequeño refuerzo de borde interior extra para volumen 3D
                if thickness > 0:
                    bx0 = 0.25 if sx == 0 else 15.75 - (span + thickness)
                    bx1 = (span + thickness) if sx == 0 else 15.75
                    by0 = 0.25 if sy == 0 else 15.75 - (span * 0.65)
                    by1 = (span * 0.65) if sy == 0 else 15.75
                    bz0 = 0.25 if sz == 0 else 15.75 - (span + thickness)
                    bz1 = (span + thickness) if sz == 0 else 15.75
                    els.append(box([bx0, by0, bz0], [bx1, by1, bz1], uv_metal))


def add_four_side_clasps(
    els: List[Dict],
    uv_frame: List[float],
    uv_trim: List[float],
    uv_gem: List[float],
    half_w: float,
    emit: int = 0,
    double_clasp: bool = False,
) -> None:
    """Coloca broches metálicos cruzando la división entre tapa y cuerpo en las 4 caras."""
    offsets = (-3.6, 3.6) if double_clasp else (0.0,)
    for off in offsets:
        cx = 8.0 + off
        # Norte (z=0..1.0) y Sur (z=15.0..16.0)
        for z0, z1, gz0, gz1 in ((0.15, 0.95, 0.0, 0.35), (15.05, 15.85, 15.65, 16.0)):
            els.append(box([cx - half_w, 6.2, z0], [cx + half_w, 11.2, z1], uv_frame))
            els.append(box([cx - (half_w - 0.5), 7.1, gz0], [cx + (half_w - 0.5), 10.3, gz1], uv_trim))
            els.append(box([cx - 0.65, 7.9, gz0], [cx + 0.65, 9.5, gz1], uv_gem, emit=emit, shade=(emit == 0)))
        # Oeste (x=0..1.0) y Este (x=15.0..16.0)
        for x0, x1, gx0, gx1 in ((0.15, 0.95, 0.0, 0.35), (15.05, 15.85, 15.65, 16.0)):
            els.append(box([x0, 6.2, cx - half_w], [x1, 11.2, cx + half_w], uv_frame))
            els.append(box([gx0, 7.1, cx - (half_w - 0.5)], [gx1, 10.3, cx + (half_w - 0.5)], uv_trim))
            els.append(box([gx0, 7.9, cx - 0.65], [gx1, 9.5, cx + 0.65], uv_gem, emit=emit, shade=(emit == 0)))


def base_shulker_elements(a: ShulkerAtlas) -> List[Dict]:
    """Silueta Shulker Box vanilla: base inferior, cuerpo, hendidura de tapa y tapa saliente."""
    us = a.uv("shell_side")
    ut = a.uv("shell_top")
    ub = a.uv("shell_bottom")
    useam = a.uv("seam")
    umd = a.uv("metal_dark")
    return [
        # Suela inferior reforzada
        box([0.5, 0.0, 0.5], [15.5, 0.5, 15.5], umd, uv_overrides={"down": ub}),
        # Cuerpo inferior clásico
        box([0.75, 0.5, 0.75], [15.25, 8.2, 15.25], us, uv_overrides={"up": useam, "down": ub}),
        # Hendidura oscura característica de la tapa Shulker
        box([1.15, 8.2, 1.15], [14.85, 9.0, 14.85], useam),
        # Tapa superior ligeramente saliente (silueta Shulker clásica)
        box([0.5, 9.0, 0.5], [15.5, 15.5, 15.5], us, uv_overrides={"up": ut, "down": useam}),
    ]


def build_t1_elements(a: ShulkerAtlas) -> List[Dict]:
    """T1 Titanio: esquineros forjados, tiras verticales, 4 cierres con núcleo cian y cruz superior."""
    els = base_shulker_elements(a)
    um = a.uv("metal")
    ur = a.uv("metal_rivet")
    utr = a.uv("trim")
    ug = a.uv("gem")

    # 8 esquineros de titanio
    add_corner_brackets(els, um, ur, thickness=0.5, span=2.4)

    # Tiras verticales de refuerzo en las 4 aristas (conectan esquina inferior y superior)
    for x0, x1 in ((0.45, 1.75), (14.25, 15.55)):
        for z0, z1 in ((0.45, 1.75), (14.25, 15.55)):
            els.append(box([x0, 2.4, z0], [x1, 13.6, z1], um))

    # 4 cierres/broches cruzando la división con gema cian
    add_four_side_clasps(els, um, utr, ug, half_w=1.8, emit=0, double_clasp=False)

    # Cruz metálica superior con remaches y placa central
    els.append(box([6.6, 15.5, 2.2], [9.4, 15.85, 13.8], um))
    els.append(box([2.2, 15.5, 6.6], [13.8, 15.85, 9.4], um))
    els.append(box([6.0, 15.5, 6.0], [10.0, 16.0, 10.0], ur))
    els.append(box([7.1, 15.65, 7.1], [8.9, 16.0, 8.9], ug))
    return els


def build_t2_elements(a: ShulkerAtlas) -> List[Dict]:
    """T2 Tungsteno: pilares acorazados, cinturón ecuatorial pesado, dobles cierres dorados y placa octogonal."""
    els = base_shulker_elements(a)
    um = a.uv("metal")
    umd = a.uv("metal_dark")
    ur = a.uv("metal_rivet")
    utr = a.uv("trim")
    ug = a.uv("gem")

    # 8 esquineros reforzados
    add_corner_brackets(els, um, ur, thickness=0.75, span=2.8)

    # Pilares esquineros acorazados de altura completa + bandas doradas
    for x0, x1 in ((0.2, 2.1), (13.9, 15.8)):
        for z0, z1 in ((0.2, 2.1), (13.9, 15.8)):
            els.append(box([x0, 2.8, z0], [x1, 13.2, z1], umd))
            els.append(box([x0, 7.7, z0], [x1, 9.5, z1], utr))

    # Cinturón ecuatorial pesado en el borde inferior de la tapa + riel inferior
    els.append(box([0.25, 9.0, 0.25], [15.75, 10.1, 0.75], um))
    els.append(box([0.25, 9.0, 15.25], [15.75, 10.1, 15.75], um))
    els.append(box([0.25, 9.0, 0.75], [0.75, 10.1, 15.25], um))
    els.append(box([15.25, 9.0, 0.75], [15.75, 10.1, 15.25], um))

    els.append(box([0.35, 0.5, 0.35], [15.65, 1.5, 0.85], umd))
    els.append(box([0.35, 0.5, 15.15], [15.65, 1.5, 15.65], umd))
    els.append(box([0.35, 0.5, 0.85], [0.85, 1.5, 15.15], umd))
    els.append(box([15.15, 0.5, 0.85], [15.65, 1.5, 15.15], umd))

    # Dobles cierres de bóveda con marco dorado
    add_four_side_clasps(els, umd, utr, ug, half_w=1.45, emit=4, double_clasp=True)

    # Placa octogonal elevada en la tapa superior + asas laterales de bóveda
    els.append(box([4.2, 15.5, 2.8], [11.8, 15.85, 13.2], um))
    els.append(box([2.8, 15.5, 4.2], [13.2, 15.85, 11.8], um))
    els.append(box([5.5, 15.65, 5.5], [10.5, 16.0, 10.5], utr))
    els.append(box([6.7, 15.75, 6.7], [9.3, 16.0, 9.3], ur))
    els.append(box([7.3, 15.8, 7.3], [8.7, 16.0, 8.7], ug, emit=4))
    return els


def build_t3_elements(a: ShulkerAtlas) -> List[Dict]:
    """T3 Iridio: bastiones escalonados en iridio+oro imperial, nervaduras, broche reliquia y medallón coronado."""
    els = base_shulker_elements(a)
    um = a.uv("metal")
    umd = a.uv("metal_dark")
    ur = a.uv("metal_rivet")
    utr = a.uv("trim")
    ug = a.uv("gem")
    utop = a.uv("metal_top")

    # 8 bastiones esquineros escalonados en iridio nacarado y oro imperial
    add_corner_brackets(els, utr, ur, thickness=0.9, span=2.9)
    for x0, x1 in ((0.0, 2.25), (13.75, 16.0)):
        for z0, z1 in ((0.0, 2.25), (13.75, 16.0)):
            els.append(box([x0, 2.9, z0], [x1, 13.1, z1], um))
            els.append(box([x0, 5.6, z0], [x1, 6.4, z1], utr))
            els.append(box([x0, 10.4, z0], [x1, 11.2, z1], utr))

    # Marco real superior e inferior (coronas)
    for y0, y1 in ((0.45, 1.35), (8.9, 9.9), (14.65, 15.55)):
        els.append(box([0.2, y0, 0.2], [15.8, y1, 0.75], utr if y0 > 14 else um))
        els.append(box([0.2, y0, 15.25], [15.8, y1, 15.8], utr if y0 > 14 else um))
        els.append(box([0.2, y0, 0.75], [0.75, y1, 15.25], utr if y0 > 14 else um))
        els.append(box([15.25, y0, 0.75], [15.8, y1, 15.25], utr if y0 > 14 else um))

    # Nervaduras metálicas verticales en las 4 caras
    for off in (4.0, 12.0):
        # Norte / Sur
        els.append(box([off - 0.65, 1.35, 0.4], [off + 0.65, 8.2, 0.85], um))
        els.append(box([off - 0.65, 9.9, 0.25], [off + 0.65, 14.65, 0.65], um))
        els.append(box([off - 0.65, 1.35, 15.15], [off + 0.65, 8.2, 15.6], um))
        els.append(box([off - 0.65, 9.9, 15.35], [off + 0.65, 14.65, 15.75], um))
        # Oeste / Este
        els.append(box([0.4, 1.35, off - 0.65], [0.85, 8.2, off + 0.65], um))
        els.append(box([0.25, 9.9, off - 0.65], [0.65, 14.65, off + 0.65], um))
        els.append(box([15.15, 1.35, off - 0.65], [15.6, 8.2, off + 0.65], um))
        els.append(box([15.35, 9.9, off - 0.65], [15.75, 14.65, off + 0.65], um))

    # Broche reliquia con gema luminosa (light_emission: 10) en los 4 lados
    add_four_side_clasps(els, umd, utr, ug, half_w=2.1, emit=10, double_clasp=False)

    # Medallón coronado superior con cristal reliquia luminoso (light_emission: 12)
    els.append(box([2.2, 15.5, 6.4], [13.8, 15.85, 9.6], um))
    els.append(box([6.4, 15.5, 2.2], [9.6, 15.85, 13.8], um))
    els.append(box([4.2, 15.5, 4.2], [11.8, 15.85, 11.8], utr))
    els.append(box([5.4, 15.7, 5.4], [10.6, 16.0, 10.6], utop))
    els.append(box([6.8, 15.75, 6.8], [9.2, 16.0, 9.2], ug, emit=12, shade=False))
    return els


def standard_shulker_display() -> Dict:
    """Transformaciones idénticas a un bloque cúbico vanilla en inventario/mano."""
    return {
        "gui": {
            "rotation": [30, 225, 0],
            "translation": [0, 0, 0],
            "scale": [0.625, 0.625, 0.625],
        },
        "ground": {
            "rotation": [0, 0, 0],
            "translation": [0, 3, 0],
            "scale": [0.25, 0.25, 0.25],
        },
        "fixed": {
            "rotation": [0, 0, 0],
            "translation": [0, 0, 0],
            "scale": [0.5, 0.5, 0.5],
        },
        "thirdperson_righthand": {
            "rotation": [75, 45, 0],
            "translation": [0, 2.5, 0],
            "scale": [0.375, 0.375, 0.375],
        },
        "thirdperson_lefthand": {
            "rotation": [75, 45, 0],
            "translation": [0, 2.5, 0],
            "scale": [0.375, 0.375, 0.375],
        },
        "firstperson_righthand": {
            "rotation": [0, 45, 0],
            "translation": [0, 0, 0],
            "scale": [0.4, 0.4, 0.4],
        },
        "firstperson_lefthand": {
            "rotation": [0, 225, 0],
            "translation": [0, 0, 0],
            "scale": [0.4, 0.4, 0.4],
        },
        "head": {
            "rotation": [0, 180, 0],
            "translation": [0, 13, 0],
            "scale": [1.0, 1.0, 1.0],
        },
    }


def validate_model(elements: List[Dict], label: str) -> None:
    for idx, el in enumerate(elements):
        for axis in range(3):
            lo, hi = el["from"][axis], el["to"][axis]
            assert 0.0 <= lo <= 16.0 and 0.0 <= hi <= 16.0, (
                f"{label} elem {idx} axis {axis} out of [0,16]: {lo}..{hi}"
            )
            assert lo < hi, f"{label} elem {idx} axis {axis} invalid span: {lo}..{hi}"
        for fn, fdata in el["faces"].items():
            uv = fdata["uv"]
            assert len(uv) == 4 and all(0.0 <= v <= 16.0 for v in uv), (
                f"{label} elem {idx} face {fn} UV out of [0,16]: {uv}"
            )


def write_tier_assets(name: str, palette: Dict[str, str], builder_fn) -> None:
    atlas = ShulkerAtlas()
    atlas.build_tiles(palette)
    save_atlas_dual(atlas.img, name)

    elements = builder_fn(atlas)
    validate_model(elements, name)

    tex_ref = f"ctm:block/shulkers/{name}"
    block_model = {
        "ambientocclusion": False,
        "textures": {"tex": tex_ref, "particle": tex_ref},
        "elements": elements,
        "display": standard_shulker_display(),
    }
    item_model = {"parent": f"ctm:block/shulkers/{name}"}

    MOD_BLOCK_DIR.mkdir(parents=True, exist_ok=True)
    MOD_ITEM_DIR.mkdir(parents=True, exist_ok=True)
    block_path = MOD_BLOCK_DIR / f"{name}.json"
    item_path = MOD_ITEM_DIR / f"{name}.json"
    block_path.write_text(json.dumps(block_model, indent=2) + "\n", encoding="utf-8")
    item_path.write_text(json.dumps(item_model, indent=2) + "\n", encoding="utf-8")
    print(f"OK {name}: {len(elements)} elements -> {block_path.relative_to(ROOT)}")


def main() -> None:
    # T1: Titanio (paleta real de titanium_block.png)
    write_tier_assets(
        "expanded_shulker_t1",
        {
            "shell_hi": "#8D629B",
            "shell_mid": "#714981",
            "shell_dark": "#523261",
            "shell_outline": "#371F43",
            "metal_hi": "#F0F8FF",
            "metal_mid": "#BBD1E3",
            "metal_shadow": "#7F97B0",
            "metal_dark": "#1D2636",
            "trim_hi": "#BAE6FD",
            "trim_mid": "#465870",
            "trim_dark": "#1D2636",
            "gem_hi": "#BAE6FD",
            "gem_mid": "#38BDF8",
            "gem_dark": "#0C4A6E",
        },
        build_t1_elements,
    )

    # T2: Tungsteno (paleta real de tungsten_block.png + ribete oro ámbar)
    write_tier_assets(
        "expanded_shulker_t2",
        {
            "shell_hi": "#6D4B82",
            "shell_mid": "#513564",
            "shell_dark": "#382248",
            "shell_outline": "#241430",
            "metal_hi": "#857C76",
            "metal_mid": "#595E6B",
            "metal_shadow": "#353842",
            "metal_dark": "#1A1718",
            "trim_hi": "#F3CE8D",
            "trim_mid": "#BA8247",
            "trim_dark": "#6E471F",
            "gem_hi": "#FEF08A",
            "gem_mid": "#FACC15",
            "gem_dark": "#78350F",
        },
        build_t2_elements,
    )

    # T3: Iridio (paleta real de iridium_block.png + filigrana oro imperial + núcleo reliquia)
    write_tier_assets(
        "expanded_shulker_t3",
        {
            "shell_hi": "#583E7D",
            "shell_mid": "#3D265C",
            "shell_dark": "#2A1C3E",
            "shell_outline": "#1D122C",
            "metal_hi": "#FFFDF0",
            "metal_mid": "#DCD5F2",
            "metal_shadow": "#9A83C4",
            "metal_dark": "#2A1C3E",
            "trim_hi": "#FEF08A",
            "trim_mid": "#F2C94C",
            "trim_dark": "#CA8A04",
            "gem_hi": "#F5D0FE",
            "gem_mid": "#E879F9",
            "gem_dark": "#581C87",
        },
        build_t3_elements,
    )


if __name__ == "__main__":
    main()
