#!/usr/bin/env python3
"""
Chicha tu Minecraft — Generador Procedural 128x64 de Alas para Pecheras con Elitras.

Layout UV exacto (escala 2x del modelo vanilla ElytraModel 64x32, cubo 10x20x2 en u=22,v=0):
  - Cara Superior:            x: [48..68), y: [0..4)   (enmascarada a mask[0][u])
  - Cara Inferior:            x: [68..88), y: [0..4)   (100% transparente — anti-huecos)
  - Canto Exterior (WEST):    x: [44..48), y: [4..44)  (enmascarado a mask[v][0])
  - Cara Frontal (Visible):   x: [48..68), y: [4..44)  (20x40, u=19 es borde exterior/hombro)
  - Canto Interior (EAST):    x: [68..72), y: [4..44)  (enmascarado a mask[v][19])
  - Cara Trasera (Interior):  x: [72..92), y: [4..44)  (espejada H, oscurecida ~15%)

Genera las 5 variantes reales registradas en armors.yml:
  1. netherite_winged     — Alas de Dragón de Obsidiana
  2. cobalt_winged        — Alas de Velo Arcano
  3. tungsten_winged      — Alas Acorazadas de Forja
  4. iridium_winged       — Alas de Arcángel Imperial
  5. iridium_dark_winged  — Alas del Vacío Astral

También genera preview_elytra_wings.png en assets-source/ (fuera del resource pack)
con pares izquierdo+derecho y valida estrictamente las reglas UV con assert.
"""

from __future__ import annotations

import math
import random
import shutil
from collections import deque
from pathlib import Path
from typing import Callable, Dict, List, Optional, Set, Tuple
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
RP_WINGS = ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/entity/equipment/wings"
SRC_DIR = ROOT / "assets-source/06_ARMADURAS_CLASES/winged_and_shulkers"

W, H = 20, 40
CANVAS_W, CANVAS_H = 128, 64

RGB = Tuple[int, int, int]
RGBA = Tuple[int, int, int, int]
GridRGB = List[List[Optional[RGB]]]
GridBool = List[List[bool]]


def hx(s: str) -> RGB:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    if r == 0 and g == 0 and b == 0:
        return (10, 10, 12)
    return (r, g, b)


def clamp_rgb(c: RGB) -> RGB:
    r = max(0, min(255, int(round(c[0]))))
    g = max(0, min(255, int(round(c[1]))))
    b = max(0, min(255, int(round(c[2]))))
    if r == 0 and g == 0 and b == 0:
        return (10, 10, 12)
    return (r, g, b)


def lerp_rgb(a: RGB, b: RGB, t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    return clamp_rgb((
        a[0] + (b[0] - a[0]) * t,
        a[1] + (b[1] - a[1]) * t,
        a[2] + (b[2] - a[2]) * t,
    ))


def ramp_sample(ramp: List[RGB], t: float) -> RGB:
    t = max(0.0, min(1.0, t))
    if len(ramp) == 1:
        return ramp[0]
    scaled = t * (len(ramp) - 1)
    idx = min(len(ramp) - 2, int(scaled))
    frac = scaled - idx
    return lerp_rgb(ramp[idx], ramp[idx + 1], frac)


def darken(c: RGB, factor: float) -> RGB:
    return clamp_rgb((c[0] * factor, c[1] * factor, c[2] * factor))


def add_jitter(c: RGB, rng: random.Random, amount: int = 6) -> RGB:
    d = rng.randint(-amount, amount)
    return clamp_rgb((c[0] + d, c[1] + d, c[2] + d))


def new_mask() -> GridBool:
    return [[False for _ in range(W)] for _ in range(H)]


def new_rgb() -> GridRGB:
    return [[None for _ in range(W)] for _ in range(H)]


def is_border_px(mask: GridBool, u: int, v: int) -> bool:
    if not mask[v][u]:
        return False
    for du, dv in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        nu, nv = u + du, v + dv
        if not (0 <= nu < W and 0 <= nv < H) or not mask[nv][nu]:
            return True
    return False


def dist_to_outside(mask: GridBool, u: int, v: int) -> int:
    if not mask[v][u]:
        return 0
    best = 99
    for dv in range(-3, 4):
        for du in range(-3, 4):
            nu, nv = u + du, v + dv
            if not (0 <= nu < W and 0 <= nv < H) or not mask[nv][nu]:
                d = abs(du) + abs(dv)
                if d < best:
                    best = d
    return best


def verify_connected_no_holes(mask: GridBool, label: str) -> None:
    opaque: Set[Tuple[int, int]] = set()
    for v in range(H):
        for u in range(W):
            if mask[v][u]:
                opaque.add((u, v))
    assert opaque, f"{label}: empty wing mask"

    # Verificar 1 sola componente 4-conexa opaca
    start = next(iter(opaque))
    visited = {start}
    q = deque([start])
    while q:
        cu, cv = q.popleft()
        for du, dv in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            nb = (cu + du, cv + dv)
            if nb in opaque and nb not in visited:
                visited.add(nb)
                q.append(nb)
    assert len(visited) == len(opaque), (
        f"{label}: disconnected wing mask ({len(visited)}/{len(opaque)})"
    )

    # Verificar cero agujeros internos cerrados (flood fill transparente desde bordes)
    ext_empty: Set[Tuple[int, int]] = set()
    eq = deque()
    for u in range(W):
        for v in (0, H - 1):
            if not mask[v][u] and (u, v) not in ext_empty:
                ext_empty.add((u, v))
                eq.append((u, v))
    for v in range(H):
        for u in (0, W - 1):
            if not mask[v][u] and (u, v) not in ext_empty:
                ext_empty.add((u, v))
                eq.append((u, v))
    while eq:
        cu, cv = eq.popleft()
        for du, dv in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            nu, nv = cu + du, cv + dv
            if 0 <= nu < W and 0 <= nv < H and not mask[nv][nu] and (nu, nv) not in ext_empty:
                ext_empty.add((nu, nv))
                eq.append((nu, nv))

    holes = [
        (u, v)
        for v in range(H)
        for u in range(W)
        if not mask[v][u] and (u, v) not in ext_empty
    ]
    assert not holes, f"{label}: closed transparent holes found in mask: {holes[:10]}"


def paint_glow_pixels(
    grid: GridRGB,
    mask: GridBool,
    core_pts: Set[Tuple[int, int]],
    core_col: RGB,
    halo_col: RGB,
    halo_mix: float = 0.45,
) -> None:
    """Aplica halo suave de 1px alrededor de trazos emissive y luego pinta el núcleo nítido."""
    halo_candidates: Set[Tuple[int, int]] = set()
    for u, v in core_pts:
        for du, dv in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            nu, nv = u + du, v + dv
            if 0 <= nu < W and 0 <= nv < H and mask[nv][nu] and (nu, nv) not in core_pts:
                halo_candidates.add((nu, nv))
    for u, v in halo_candidates:
        if grid[v][u] is not None:
            grid[v][u] = lerp_rgb(grid[v][u], halo_col, halo_mix)
    for u, v in core_pts:
        if 0 <= u < W and 0 <= v < H and mask[v][u]:
            grid[v][u] = clamp_rgb(core_col)


def draw_polyline(mask: GridBool, pts: List[Tuple[float, float]], thick: bool = False) -> Set[Tuple[int, int]]:
    out: Set[Tuple[int, int]] = set()
    for i in range(len(pts) - 1):
        x0, y0 = pts[i]
        x1, y1 = pts[i + 1]
        steps = max(1, int(max(abs(x1 - x0), abs(y1 - y0)) * 2.5))
        for s in range(steps + 1):
            t = s / steps
            u = int(round(x0 + (x1 - x0) * t))
            v = int(round(y0 + (y1 - y0) * t))
            if 0 <= u < W and 0 <= v < H and mask[v][u]:
                out.add((u, v))
                if thick and u + 1 < W and mask[v][u + 1]:
                    out.add((u + 1, v))
    return out


def apply_selective_outline(
    grid: GridRGB,
    mask: GridBool,
    outline_dark: RGB,
    outline_mid: RGB,
    bright_keep: Optional[Set[Tuple[int, int]]] = None,
) -> None:
    """Contorno selectivo de 1px más oscuro en perímetro exterior (más claro en bordes iluminados)."""
    bright_keep = bright_keep or set()
    for v in range(H):
        for u in range(W):
            if not is_border_px(mask, u, v):
                continue
            if (u, v) in bright_keep:
                continue
            # Borde superior y borde de ataque (u=19) reciben selective outline más suave
            if v <= 2 or u >= W - 2:
                grid[v][u] = lerp_rgb(grid[v][u] or outline_mid, outline_dark, 0.50)
            else:
                grid[v][u] = lerp_rgb(grid[v][u] or outline_dark, outline_dark, 0.72)


def assemble_wings_128x64(
    mask: GridBool,
    front: GridRGB,
    emissive_pts: Set[Tuple[int, int]],
    top_ramp: List[RGB],
    edge_outer_col: RGB,
    edge_inner_col: RGB,
    label: str,
) -> Image.Image:
    verify_connected_no_holes(mask, label)
    img = Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))
    px = img.load()

    # 1. Cara Frontal (48..68, 4..44) y Cara Trasera espejada (72..92, 4..44)
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            rgb = front[v][u]
            assert rgb is not None, f"{label}: missing RGB at ({u},{v})"
            rgb = clamp_rgb(rgb)
            px[48 + u, 4 + v] = (rgb[0], rgb[1], rgb[2], 255)

            # Trasera espejada horizontalmente con oscurecimiento ~15% (acentos ~8%)
            factor = 0.92 if (u, v) in emissive_pts else 0.85
            back_rgb = darken(rgb, factor)
            px[72 + (W - 1 - u), 4 + v] = (back_rgb[0], back_rgb[1], back_rgb[2], 255)

    # 2. Cara Superior (48..68, 0..4) — estrictamente enmascarada a mask[0][u]
    for u in range(W):
        if mask[0][u]:
            for dy in range(4):
                t = 0.25 if dy in (0, 3) else 0.80
                tc = ramp_sample(top_ramp, t * (0.65 + 0.35 * (u / (W - 1))))
                px[48 + u, dy] = (tc[0], tc[1], tc[2], 255)

    # 3. Cara Inferior (68..88, 0..4) — 100% transparente (anti-huecos / cero caja flotante)

    # 4. Canto Exterior / Borde de Salida WEST (44..48, 4..44) — enmascarado a mask[v][0]
    for v in range(H):
        if mask[v][0]:
            for dx in range(4):
                f = 0.82 if dx in (0, 3) else 1.0
                c = darken(edge_outer_col, f)
                px[44 + dx, 4 + v] = (c[0], c[1], c[2], 255)

    # 5. Canto Interior / Espina EAST (68..72, 4..44) — enmascarado a mask[v][19]
    for v in range(H):
        if mask[v][W - 1]:
            for dx in range(4):
                f = 0.82 if dx in (0, 3) else 1.0
                c = darken(edge_inner_col, f)
                px[68 + dx, 4 + v] = (c[0], c[1], c[2], 255)

    audit_wings_uv(img, mask, label)
    return img


def audit_wings_uv(img: Image.Image, mask: GridBool, label: str) -> None:
    assert img.size == (CANVAS_W, CANVAS_H), f"{label}: invalid size {img.size}"
    px = img.load()

    def is_valid_region(x: int, y: int) -> bool:
        if 48 <= x < 68 and 0 <= y < 4:
            return True  # top
        if 44 <= x < 48 and 4 <= y < 44:
            return True  # west edge
        if 48 <= x < 68 and 4 <= y < 44:
            return True  # front
        if 68 <= x < 72 and 4 <= y < 44:
            return True  # east edge
        if 72 <= x < 92 and 4 <= y < 44:
            return True  # back
        return False

    for y in range(CANVAS_H):
        for x in range(CANVAS_W):
            r, g, b, a = px[x, y]
            assert a in (0, 255), f"{label}: non-binary alpha {a} at ({x},{y})"
            assert not (a == 255 and r == 0 and g == 0 and b == 0), (
                f"{label}: pure #000000 at ({x},{y})"
            )
            if 68 <= x < 88 and 0 <= y < 4:
                assert a == 0, f"{label}: bottom face pixel must be transparent at ({x},{y})"
            if a == 255:
                assert is_valid_region(x, y), f"{label}: orphan opaque pixel outside UV at ({x},{y})"

    # Comprobar sincronización exacta de máscara en todas las caras
    for u in range(W):
        top_opaque = any(px[48 + u, dy][3] == 255 for dy in range(4))
        assert top_opaque == mask[0][u], f"{label}: top mismatch at u={u}"
        for dy in range(4):
            assert (px[48 + u, dy][3] == 255) == mask[0][u], f"{label}: top row mismatch ({u},{dy})"

    for v in range(H):
        for dx in range(4):
            assert (px[44 + dx, 4 + v][3] == 255) == mask[v][0], f"{label}: west edge mismatch ({dx},{v})"
            assert (px[68 + dx, 4 + v][3] == 255) == mask[v][W - 1], f"{label}: east edge mismatch ({dx},{v})"
        for u in range(W):
            assert (px[48 + u, 4 + v][3] == 255) == mask[v][u], f"{label}: front mismatch ({u},{v})"
            assert (px[72 + (W - 1 - u), 4 + v][3] == 255) == mask[v][u], f"{label}: back mirror mismatch ({u},{v})"


# ==============================================================================
# 1. NETHERITE — "Alas de Dragón de Obsidiana"
# ==============================================================================
def build_netherite_dragon() -> Tuple[Image.Image, GridBool]:
    rng = random.Random(101)
    mask = new_mask()
    grid = new_rgb()

    # Silueta dracónica/murciélago: cresta superior arqueada, 3 puntas inferiores afiladas con arcos cóncavos
    for u in range(W):
        t = u / (W - 1)  # 0=salida interior, 1=borde ataque/hombro
        top_y = int(round(3.6 * ((1.0 - t) ** 1.9)))
        if t < 0.08:
            top_y = max(top_y, 5)
        # Borde inferior con 3 puntas afiladas (en u=2, u=10, u=19) y arcos cóncavos limpios
        if u <= 2:
            bot_y = 26 + u * 2.6
        elif u <= 6:
            s = (u - 2) / 4.0
            bot_y = 31.2 - 7.2 * math.sin(s * math.pi * 0.5)
        elif u <= 10:
            s = (u - 6) / 4.0
            bot_y = 24.0 + 11.2 * (s ** 1.15)
        elif u <= 14:
            s = (u - 10) / 4.0
            bot_y = 35.2 - 6.8 * math.sin(s * math.pi * 0.5)
        else:
            s = (u - 14) / 5.0
            bot_y = 28.4 + 10.6 * (s ** 1.08)
        for v in range(max(0, top_y), min(H, int(round(bot_y)) + 1)):
            mask[v][u] = True

    frame_ramp = [hx("#1F1B1D"), hx("#2C2629"), hx("#443B3E"), hx("#5E5357")]
    gold_ramp = [hx("#6F5120"), hx("#926C2C"), hx("#D4A94E"), hx("#E9C97E")]
    mem_top = hx("#181316")
    mem_mid = hx("#2E2025")
    mem_tip = hx("#472729")
    ember_dark = hx("#9A3412")
    ember_hot = hx("#EA580C")

    # Membrana degradada obsidiana ahumada + micro-ruido orgánico
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            vt = v / (H - 1)
            ut = u / (W - 1)
            base = lerp_rgb(mem_top, mem_mid, min(1.0, vt * 1.45)) if vt < 0.6 else lerp_rgb(mem_mid, mem_tip, (vt - 0.6) / 0.4)
            # Sombreado radial sutil cerca del hombro y leve luz en crestas
            base = lerp_rgb(base, hx("#543033"), max(0.0, 0.25 * (1.0 - abs(ut - 0.5) * 1.8) * vt))
            if u in (3, 4, 11, 12) and v > 12:
                base = darken(base, 0.88)
            grid[v][u] = add_jitter(base, rng, 5)

    # Nervaduras finas de brasa oscura irradiando desde el hombro (19, 1) hacia las puntas
    ember_pts: Set[Tuple[int, int]] = set()
    vein_paths = [
        [(18, 2), (14, 7), (9, 13), (5, 20), (2, 29)],
        [(18, 3), (15, 11), (12, 21), (10, 34)],
        [(17, 5), (17, 16), (16, 26), (18, 37)],
        [(13, 8), (8, 12), (2, 16)],
        [(14, 16), (11, 20), (6, 23)],
    ]
    for path in vein_paths:
        ember_pts |= draw_polyline(mask, path, thick=False)

    # Nervios óseos de Netherite acompañando las venas principales
    for path in vein_paths[:3]:
        bone = draw_polyline(mask, [(x + 0.8, y - 0.4) for x, y in path], thick=False)
        for u, v in bone:
            grid[v][u] = ramp_sample(frame_ramp, 0.42 + 0.25 * (1.0 - v / H))

    paint_glow_pixels(grid, mask, ember_pts, ember_hot, ember_dark, halo_mix=0.58)
    # Enfriar ligeramente los tramos medios de las venas para aspecto brasa oscura (no neón plano)
    for u, v in ember_pts:
        if (u + v) % 3 == 0:
            grid[v][u] = ember_dark

    # Armazón Netherite carbón en cresta superior y borde de ataque (u=16..19)
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            d_top = 0
            while v - d_top >= 0 and mask[v - d_top][u]:
                d_top += 1
            if u >= 17 or d_top <= 3:
                depth = 1.0 - min(1.0, (W - 1 - u) / 3.5) if u >= 17 else 1.0 - (d_top - 1) / 3.0
                shade_t = 0.22 + 0.70 * depth * (1.0 - 0.35 * (v / H))
                grid[v][u] = add_jitter(ramp_sample(frame_ramp, shade_t), rng, 4)

    # Broche/bisagra superior discreto en oro antiguo
    clasp = [(16, 1), (17, 1), (18, 1), (16, 2), (17, 2), (18, 2), (17, 3), (18, 3)]
    for u, v in clasp:
        if mask[v][u]:
            t = 0.85 if (u, v) in ((17, 1), (18, 1)) else (0.55 if v == 2 else 0.25)
            grid[v][u] = ramp_sample(gold_ramp, t)

    apply_selective_outline(grid, mask, hx("#141012"), hx("#2C2629"), bright_keep=ember_pts)
    return (
        assemble_wings_128x64(
            mask,
            grid,
            ember_pts,
            [hx("#1F1B1D"), hx("#443B3E"), hx("#5E5357")],
            hx("#2A2226"),
            hx("#3A3235"),
            "netherite_winged",
        ),
        mask,
    )


# ==============================================================================
# 2. COBALTO — "Alas de Velo Arcano"
# ==============================================================================
def build_cobalt_arcane() -> Tuple[Image.Image, GridBool]:
    rng = random.Random(202)
    mask = new_mask()
    grid = new_rgb()

    # Silueta estilizada con 5 plumas de energía afiladas barridas hacia abajo-afuera
    for u in range(W):
        t = u / (W - 1)
        top_y = int(round(3.0 * ((1.0 - t) ** 1.65)))
        # Escalón diagonal de 5 plumas largas y afiladas
        feather_idx = u // 4  # 0..4
        local = (u % 4) / 3.0
        base_len = 16.0 + feather_idx * 4.9
        tip_drop = 5.0 * (local ** 1.3)
        if feather_idx == 4:
            tip_drop = 6.2 * (local ** 1.1)
        bot_y = min(H - 1, int(round(base_len + tip_drop)))
        for v in range(top_y, bot_y + 1):
            mask[v][u] = True

    frame_ramp = [hx("#172554"), hx("#1E3A8A"), hx("#2563EB"), hx("#60A5FA")]
    gold_ramp = [hx("#78350F"), hx("#B45309"), hx("#EAB308"), hx("#FEF08A")]
    sapphire = hx("#1D4ED8")
    azure = hx("#38BDF8")
    sky_hi = hx("#BAE6FD")

    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            ut = u / (W - 1)
            vt = v / (H - 1)
            # Degradado etéreo zafiro arriba/hombro -> celeste luminoso hacia las puntas
            grad = min(1.0, 0.25 * (1.0 - ut) + 0.85 * vt)
            if grad < 0.55:
                col = lerp_rgb(sapphire, azure, grad / 0.55)
            else:
                col = lerp_rgb(azure, sky_hi, (grad - 0.55) / 0.45)
            # Separación sutil entre las 5 plumas barridas
            if u % 4 == 0 and v > 9:
                col = darken(col, 0.78)
            elif u % 4 == 3 and v > 12:
                col = lerp_rgb(col, sky_hi, 0.28)
            grid[v][u] = add_jitter(col, rng, 5)

    # Líneas rúnicas finas de 1px y glifo vertical elegante en tercio interno (u=6..9)
    rune_pts: Set[Tuple[int, int]] = set()
    rune_pts |= draw_polyline(mask, [(7, 7), (7, 21)])
    for px_u, px_v in ((6, 10), (8, 10), (5, 13), (9, 13), (6, 16), (8, 16), (6, 19), (8, 19)):
        if 0 <= px_u < W and 0 <= px_v < H and mask[px_v][px_u]:
            rune_pts.add((px_u, px_v))
    # Arcos rúnicos secundarios
    rune_pts |= draw_polyline(mask, [(11, 6), (11, 16), (13, 21), (13, 28)])
    rune_pts |= draw_polyline(mask, [(15, 10), (15, 24), (17, 32)])
    rune_pts |= draw_polyline(mask, [(3, 9), (3, 15), (5, 17)])

    paint_glow_pixels(grid, mask, rune_pts, hx("#E0F2FE"), hx("#38BDF8"), halo_mix=0.52)

    # Armazón cobalto metálico + ribete oro brillante en cresta y hombro
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            d_top = 0
            while v - d_top >= 0 and mask[v - d_top][u]:
                d_top += 1
            if u >= 18 or d_top <= 3:
                t = 0.30 + 0.65 * (u / (W - 1)) * (1.0 - 0.35 * (v / H))
                grid[v][u] = ramp_sample(frame_ramp, t)
            if (u == 17 and v <= 18) or (d_top == 4 and u >= 6):
                grid[v][u] = ramp_sample(gold_ramp, 0.72 if (v % 3 != 0) else 0.95)

    # Broche de hombro dorado
    for u, v, gt in (
        (16, 1, 0.85), (17, 1, 1.0), (18, 1, 0.90),
        (16, 2, 0.65), (17, 2, 0.95), (18, 2, 0.70),
        (17, 3, 0.55), (18, 3, 0.45), (18, 4, 0.75),
    ):
        if mask[v][u]:
            grid[v][u] = ramp_sample(gold_ramp, gt)

    apply_selective_outline(grid, mask, hx("#0F1A3F"), hx("#1E3A8A"), bright_keep=rune_pts)
    return (
        assemble_wings_128x64(
            mask,
            grid,
            rune_pts,
            [hx("#1E3A8A"), hx("#EAB308"), hx("#FEF08A")],
            hx("#1D4ED8"),
            hx("#1E3A8A"),
            "cobalt_winged",
        ),
        mask,
    )


# ==============================================================================
# 3. TUNGSTENO — "Alas Acorazadas de Forja"
# ==============================================================================
def build_tungsten_forge() -> Tuple[Image.Image, GridBool]:
    rng = random.Random(303)
    mask = new_mask()
    grid = new_rgb()

    # Silueta angular de halcón mecánico blindado: 4 solapas escalonadas sólidas
    for u in range(W):
        top_y = 0 if u >= 10 else (1 if u >= 5 else (2 if u >= 2 else 3))
        if u <= 3:
            bot_y = 21 + u * 0.4
        elif u <= 8:
            bot_y = 26 + (u - 4) * 0.5
        elif u <= 13:
            bot_y = 32 + (u - 9) * 0.6
        else:
            bot_y = 37 + (u - 14) * 0.4
        for v in range(top_y, min(H, int(round(bot_y)) + 1)):
            mask[v][u] = True

    gunmetal = [hx("#18181B"), hx("#27272A"), hx("#3F3F46"), hx("#52525B")]
    plate_ramp = [hx("#334155"), hx("#475569"), hx("#64748B"), hx("#94A3B8")]
    bronze_ramp = [hx("#5A270B"), hx("#78350F"), hx("#B45309"), hx("#D97706")]
    amber_hot = hx("#FEF08A")
    amber_mid = hx("#F59E0B")
    amber_dk = hx("#D97706")

    # Placas/escamas metálicas traslapadas en ángulo con ranuras finas de ámbar incandescente
    amber_pts: Set[Tuple[int, int]] = set()
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            # Bandas diagonales inclinadas hacia el borde exterior
            diag = v - int(round(u * 0.45))
            plate_idx = diag // 5
            local_d = diag % 5
            # Sombreado escalonado por placa (luz arriba, sombra profunda debajo de la solapa)
            if local_d == 0:
                col = ramp_sample(plate_ramp, 0.88 - 0.12 * (v / H))
            elif local_d == 4:
                col = darken(ramp_sample(plate_ramp, 0.15), 0.72)
            else:
                col = ramp_sample(plate_ramp, 0.35 + 0.35 * (1.0 - local_d / 4.0))
            # Juntas verticales alternadas tipo mampostería blindada
            seam_u = (u + (plate_idx % 2) * 3) % 6
            if seam_u == 0 and v >= 6:
                col = darken(col, 0.76)
            grid[v][u] = add_jitter(col, rng, 4)

            # Ranuras finas de ámbar incandescente entre placas específicas
            if local_d == 4 and plate_idx in (1, 3, 5) and 2 <= u <= 16:
                amber_pts.add((u, v))
            elif seam_u == 0 and v in (12, 13, 18, 19, 24, 25, 30) and 3 <= u <= 15:
                amber_pts.add((u, v))

    paint_glow_pixels(grid, mask, amber_pts, amber_mid, amber_dk, halo_mix=0.42)
    for u, v in amber_pts:
        if (u + v) % 4 == 0:
            grid[v][u] = amber_hot

    # Armazón gunmetal oscuro en cresta superior y borde de ataque
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            d_top = 0
            while v - d_top >= 0 and mask[v - d_top][u]:
                d_top += 1
            if u >= 17 or d_top <= 4:
                t = 0.25 + 0.60 * (u / (W - 1)) * (1.0 - 0.30 * (v / H))
                grid[v][u] = add_jitter(ramp_sample(gunmetal, t), rng, 3)

    # Remaches y biseles de bronce
    for u in (4, 8, 12, 16, 18):
        for v in range(H):
            if mask[v][u]:
                if v in (2, 3):
                    grid[v][u] = ramp_sample(bronze_ramp, 0.75 if v == 2 else 0.45)
                break
    for v in (7, 13, 19, 25, 31, 36):
        if mask[v][18]:
            grid[v][18] = ramp_sample(bronze_ramp, 0.85)
        if mask[v][17]:
            grid[v][17] = ramp_sample(bronze_ramp, 0.45)
    # Placa angular del hombro en bronce
    for u, v, bt in (
        (15, 1, 0.6), (16, 1, 0.9), (17, 1, 1.0), (18, 1, 0.8),
        (15, 2, 0.4), (16, 2, 0.7), (17, 2, 0.85), (18, 2, 0.6),
        (16, 3, 0.5), (17, 3, 0.65),
    ):
        if mask[v][u]:
            grid[v][u] = ramp_sample(bronze_ramp, bt)

    apply_selective_outline(grid, mask, hx("#111114"), hx("#27272A"), bright_keep=amber_pts)
    return (
        assemble_wings_128x64(
            mask,
            grid,
            amber_pts,
            [hx("#27272A"), hx("#B45309"), hx("#D97706")],
            hx("#27272A"),
            hx("#3F3F46"),
            "tungsten_winged",
        ),
        mask,
    )


# ==============================================================================
# 4. IRIDIO–PLATINO — "Alas de Arcángel Imperial"
# ==============================================================================
def build_iridium_archangel() -> Tuple[Image.Image, GridBool]:
    rng = random.Random(404)
    mask = new_mask()
    grid = new_rgb()

    # Silueta angelical en abanico con borde inferior dentado en capas naturales de plumas largas
    for u in range(W):
        t = u / (W - 1)
        top_y = int(round(3.8 * ((1.0 - t) ** 2.0)))
        # Plumas progresivas más largas hacia el exterior con recortes suaves en punta
        f_idx = u // 3
        f_loc = u % 3
        base_bot = 15.0 + t * 23.0
        scallop = 2.6 if f_loc == 1 else (1.0 if f_loc == 2 else 0.0)
        bot_y = min(H - 1, int(round(base_bot + scallop)))
        for v in range(top_y, bot_y + 1):
            mask[v][u] = True

    gold_ramp = [hx("#B45309"), hx("#D97706"), hx("#FBBF24"), hx("#FEF9C3")]
    feather_ramp = [hx("#CBD5E1"), hx("#E2E8F0"), hx("#F8FAFC"), hx("#FFFFFF")]
    cool_root = hx("#94A3B8")
    soft_lav = hx("#C4B5FD")
    amethyst = hx("#7C3AED")

    # 3 capas escalonadas de plumas platino y marfil con matiz frío/levísimo lavanda en nacimientos
    gold_glint: Set[Tuple[int, int]] = set()
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            ut = u / (W - 1)
            # Curva de separación de las 3 capas de plumas
            layer1 = 9.0 + ut * 3.5
            layer2 = 17.5 + ut * 5.5
            f_col = (u + (1 if v >= layer2 else 0)) % 3

            if v < layer1:
                dist = (v / max(1.0, layer1))
                base = ramp_sample(feather_ramp, 0.85 - 0.30 * dist)
            elif v < layer2:
                dist = (v - layer1) / max(1.0, layer2 - layer1)
                root_tint = lerp_rgb(cool_root, soft_lav, 0.32)
                base = lerp_rgb(root_tint, ramp_sample(feather_ramp, 0.90), min(1.0, dist * 1.45))
            else:
                dist = min(1.0, (v - layer2) / 14.0)
                root_tint = lerp_rgb(cool_root, soft_lav, 0.24)
                base = lerp_rgb(root_tint, ramp_sample(feather_ramp, 0.98), min(1.0, dist * 1.25))

            # Sombreado individual de cada pluma (raquis luminoso + sombra lateral fina)
            if f_col == 0 and v >= 6:
                base = lerp_rgb(base, cool_root, 0.38)
            elif f_col == 1 and v >= 6:
                base = lerp_rgb(base, hx("#FFFFFF"), 0.55)
            else:
                base = lerp_rgb(base, hx("#E2E8F0"), 0.30)

            grid[v][u] = add_jitter(base, rng, 3)

    # Armazón de oro sacro ÚNICAMENTE en la cresta superior y articulación compacta del hombro
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            d_top = 0
            while v - d_top >= 0 and mask[v - d_top][u]:
                d_top += 1
            in_shoulder = (u >= 15 and v <= 5) or (u >= 17 and v <= 7)
            in_crest = (d_top <= 3 and u >= 2) or (d_top <= 2)
            if in_shoulder or in_crest:
                t = 0.42 + 0.56 * (1.0 - min(4, d_top - 1) / 4.0) * (0.72 + 0.28 * (u / (W - 1)))
                if (u == 18 and v in (2, 4)) or (d_top == 1 and u % 4 == 0):
                    t = 1.0
                    gold_glint.add((u, v))
                grid[v][u] = ramp_sample(gold_ramp, t)

    # Gema amatista muy discreta en el broche del hombro
    amethyst_pts = {(17, 2)}
    for u, v in amethyst_pts:
        if mask[v][u]:
            grid[v][u] = amethyst

    # Contorno selectivo suave (platino grisáceo, CERO marco morado grueso)
    apply_selective_outline(grid, mask, hx("#94A3B8"), hx("#CBD5E1"), bright_keep=gold_glint)
    # Reafirmar filo oro fino en cresta superior
    for u in range(2, W):
        for v in range(H):
            if mask[v][u]:
                grid[v][u] = ramp_sample(gold_ramp, 0.78 if u < 15 else 0.96)
                break

    return (
        assemble_wings_128x64(
            mask,
            grid,
            gold_glint | amethyst_pts,
            [hx("#D97706"), hx("#FBBF24"), hx("#FEF9C3")],
            hx("#CBD5E1"),
            hx("#D97706"),
            "iridium_winged",
        ),
        mask,
    )


# ==============================================================================
# 5. IRIDIO OSCURO — "Alas del Vacío Astral"
# ==============================================================================
def build_iridium_dark_astral() -> Tuple[Image.Image, GridBool]:
    rng = random.Random(505)
    mask = new_mask()
    grid = new_rgb()

    # Silueta nocturna/astral (polilla cósmica / dragón del End) con cola dividida elegante
    for u in range(W):
        t = u / (W - 1)
        top_y = int(round(3.4 * ((1.0 - t) ** 1.8)))
        # Dos lóbulos principales + escotadura elegante de cola dividida entre u=9..12
        if u <= 4:
            bot_y = 20.0 + u * 2.5
        elif u <= 8:
            bot_y = 30.0 + (u - 4) * 1.1
        elif u <= 12:
            # Escotadura cóncava hacia arriba
            s = (u - 8) / 4.0
            bot_y = 34.4 - 6.8 * math.sin(s * math.pi)
        elif u <= 16:
            s = (u - 12) / 4.0
            bot_y = 34.4 + 4.2 * s
        else:
            bot_y = 38.6 - (u - 16) * 0.45
        for v in range(top_y, min(H, int(round(bot_y)) + 1)):
            mask[v][u] = True

    frame_ramp = [hx("#140F22"), hx("#2E1065"), hx("#4C1D95"), hx("#6D28D9")]
    old_gold = [hx("#713F12"), hx("#A16207"), hx("#EAB308"), hx("#FEF08A")]
    indigo = hx("#1E1B4B")
    royal = hx("#5B21B6")
    violet = hx("#7E22CE")
    magenta = hx("#C026D3")

    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            ut = u / (W - 1)
            vt = v / (H - 1)
            # Degradado profundo índigo cósmico -> púrpura real -> magenta etéreo hacia bordes/puntas
            edge_dist = dist_to_outside(mask, u, v)
            g = min(1.0, vt * 0.90 + (0.28 if edge_dist <= 2 else 0.0))
            if g < 0.40:
                col = lerp_rgb(indigo, royal, g / 0.40)
            elif g < 0.78:
                col = lerp_rgb(royal, violet, (g - 0.40) / 0.38)
            else:
                col = lerp_rgb(violet, magenta, (g - 0.78) / 0.22)
            # Sutil nebulosa diagonal
            neb = math.sin((u * 0.45 + v * 0.25)) * 0.5 + 0.5
            if neb > 0.78:
                col = lerp_rgb(col, magenta, 0.22 * (1.0 - abs(ut - 0.55)))
            grid[v][u] = add_jitter(col, rng, 5)

    # Grietas astrales finas de 1px
    astral_pts: Set[Tuple[int, int]] = set()
    astral_pts |= draw_polyline(mask, [(16, 6), (13, 12), (10, 16), (7, 24), (6, 30)])
    astral_pts |= draw_polyline(mask, [(14, 15), (15, 22), (14, 29), (16, 36)])
    astral_pts |= draw_polyline(mask, [(10, 16), (5, 18), (2, 22)])
    paint_glow_pixels(grid, mask, astral_pts, hx("#E879F9"), hx("#7E22CE"), halo_mix=0.50)

    # Polvo estelar: píxeles aislados nítidos #F3E8FF y #FEF08A (cero bloques amarillos)
    stars: Set[Tuple[int, int]] = set()
    star_coords = [
        (3, 10, True), (5, 14, False), (8, 8, False), (11, 11, True),
        (13, 19, False), (9, 21, False), (4, 24, True), (12, 26, False),
        (15, 13, True), (17, 23, False), (15, 31, True), (7, 29, False),
        (10, 14, False), (6, 12, False),
    ]
    for su, sv, is_gold in star_coords:
        if 0 <= su < W and 0 <= sv < H and mask[sv][su]:
            grid[sv][su] = hx("#FEF08A") if is_gold else hx("#F3E8FF")
            stars.add((su, sv))

    # Armazón obsidiana violeta + filo delgado (1px) de oro envejecido
    for v in range(H):
        for u in range(W):
            if not mask[v][u]:
                continue
            d_top = 0
            while v - d_top >= 0 and mask[v - d_top][u]:
                d_top += 1
            if u >= 18 or d_top <= 3:
                t = 0.25 + 0.65 * (u / (W - 1)) * (1.0 - 0.30 * (v / H))
                grid[v][u] = ramp_sample(frame_ramp, t)
            if (d_top == 1 and u >= 3) or (u == 18 and v <= 14):
                grid[v][u] = ramp_sample(old_gold, 0.72 if (u + v) % 3 else 0.96)

    # Micro-broche superior en oro envejecido
    for u, v, gt in ((16, 1, 0.65), (17, 1, 0.92), (17, 2, 0.75), (18, 2, 0.45)):
        if mask[v][u]:
            grid[v][u] = ramp_sample(old_gold, gt)

    apply_selective_outline(grid, mask, hx("#140F22"), hx("#2E1065"), bright_keep=astral_pts | stars)
    return (
        assemble_wings_128x64(
            mask,
            grid,
            astral_pts | stars,
            [hx("#2E1065"), hx("#A16207"), hx("#EAB308")],
            hx("#2E1065"),
            hx("#4C1D95"),
            "iridium_dark_winged",
        ),
        mask,
    )


def save_dual(img: Image.Image, name: str) -> None:
    RP_WINGS.mkdir(parents=True, exist_ok=True)
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    rp_path = RP_WINGS / f"{name}.png"
    src_path = SRC_DIR / f"{name}.png"
    img.save(rp_path, format="PNG")
    shutil.copy2(rp_path, src_path)


def build_contact_sheet(entries: List[Tuple[str, str, Image.Image]]) -> Path:
    scale = 6
    wing_w = W * scale
    wing_h = H * scale
    pair_gap = 14
    card_w = wing_w * 2 + pair_gap + 44
    card_h = wing_h + 62
    cols = 3
    rows = (len(entries) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * card_w + 24, rows * card_h + 24), (26, 29, 36, 255))
    d = ImageDraw.Draw(sheet)

    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 13)
        font_sm = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 11)
    except OSError:
        font = ImageFont.load_default()
        font_sm = font

    for idx, (name, title, img) in enumerate(entries):
        col = idx % cols
        row = idx // cols
        cx = 12 + col * card_w
        cy = 12 + row * card_h
        d.rectangle([cx + 4, cy + 4, cx + card_w - 4, cy + card_h - 4], fill=(35, 39, 49, 255), outline=(66, 74, 92, 255))

        # Recortar cara frontal (48..68, 4..44) en orientación real de espalda:
        # ala izquierda espejada (hombro u=19 a la izquierda), ala derecha normal (hombro u=19 a la derecha)
        front = img.crop((48, 4, 68, 44))
        left_wing = front.transpose(Image.Transpose.FLIP_LEFT_RIGHT).resize((wing_w, wing_h), Image.Resampling.NEAREST)
        right_wing = front.resize((wing_w, wing_h), Image.Resampling.NEAREST)

        wx = cx + 22
        wy = cy + 42
        sheet.alpha_composite(left_wing, (wx, wy))
        sheet.alpha_composite(right_wing, (wx + wing_w + pair_gap, wy))

        d.text((cx + 14, cy + 10), title, fill=(241, 245, 249, 255), font=font)
        d.text((cx + 14, cy + 27), f"{name}.png (128x64 · 2x)", fill=(148, 163, 184, 255), font=font_sm)

    out_path = SRC_DIR / "preview_elytra_wings.png"
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    sheet.save(out_path, format="PNG")
    return out_path


def main() -> None:
    specs: List[Tuple[str, str, Callable[[], Tuple[Image.Image, GridBool]]]] = [
        ("netherite_winged", "Netherite — Dragón Obsidiana", build_netherite_dragon),
        ("cobalt_winged", "Cobalto — Velo Arcano", build_cobalt_arcane),
        ("tungsten_winged", "Tungsteno — Acorazadas de Forja", build_tungsten_forge),
        ("iridium_winged", "Iridio — Arcángel Imperial", build_iridium_archangel),
        ("iridium_dark_winged", "Iridio Oscuro — Vacío Astral", build_iridium_dark_astral),
    ]
    previews: List[Tuple[str, str, Image.Image]] = []
    for name, title, fn in specs:
        img, mask = fn()
        save_dual(img, name)
        previews.append((name, title, img))
        opaque_cnt = sum(1 for row in mask for cell in row if cell)
        print(f"OK {name}.png (128x64): {opaque_cnt}/800 opaque front px, UV asserts PASSED")

    preview_path = build_contact_sheet(previews)
    print(f"Preview contact sheet -> {preview_path.relative_to(ROOT)}")


if __name__ == "__main__":
    main()
