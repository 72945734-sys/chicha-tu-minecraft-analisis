#!/usr/bin/env python3
"""
Chicha tu Minecraft — Mounts Sculptor v2 (BetterModel 3.8.0 / Blockbench 5.0)

Upgrades both purchasable mounts with rich Vanilla+ silhouettes, crisp 128x128
pixel-art atlases (ZERO #000000, binary alpha {0,255}), articulated limbs/wings,
proper 'mount' rider seat bones, and smooth catmullrom animations:
  1. montura_llama  — Llama de Guerra (idle, walk, jump)
  2. montura_condor — Cóndor Andino   (idle, walk, flap, glide) — symmetric bi-articulated wings!
"""

from PIL import ImageDraw
from bbmodel_kit import (
    BBModelBuilder,
    hx,
    tile_cloth,
    tile_plate,
    tile_wood,
)


def _hash2(x: int, y: int, seed: int = 0) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def tile_wool(c_out, c_shd, c_bas, c_lit, c_spc):
    """Soft clustered Vanilla+ wool tufts with gentle contrast and no hard seam lines."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        seed = (c_bas[0] * 7 + c_bas[1] * 13 + c_bas[2] * 5) & 0xFF
        # 2x2 fluffy tuft clusters (no digital static!)
        for ty in range(0, h, 2):
            for tx in range(0, w, 2):
                hv = _hash2(tx // 2, ty // 2, seed)
                if hv < 48:
                    col = c_shd
                elif hv > 205:
                    col = c_spc if ty < h // 2 else c_lit
                elif hv > 148:
                    col = c_lit
                else:
                    continue
                for dy in range(min(2, h - ty)):
                    for dx in range(min(2, w - tx)):
                        d.point((x0 + tx + dx, y0 + ty + dy), fill=col)
    return fn


def tile_feather(c_out, c_shd, c_bas, c_lit, c_spc, tip=None):
    """Soft scalloped Vanilla+ plumage (no diagonal hatching, no central pole, no box border)."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        seed = (c_bas[0] * 19 + c_bas[1] * 3 + c_bas[2] * 13) & 0xFF
        row_h = 4
        for y in range(h):
            band = y // row_h
            ry = y % row_h
            offset = 2 if (band % 2) else 0
            for x in range(w):
                bx = (x + offset) % 4
                hv = _hash2(x, y, seed)
                if ry == row_h - 1 and bx in (1, 2):
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif ry == row_h - 2 and bx in (0, 3) and hv < 140:
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif ry == 0 and bx in (1, 2) and hv > 135:
                    d.point((x0 + x, y0 + y), fill=c_lit)
                elif ry == 1 and bx == 1 and hv > 225:
                    d.point((x0 + x, y0 + y), fill=c_spc)
        if tip is not None and h >= 6:
            d.rectangle([x0 + 1, y0 + h - 4, x0 + w - 2, y0 + h - 2], fill=tip)
    return fn


def tile_aguayo(bg, red, gold, teal, indigo, cream, out):
    """Crisp woven Andean aguayo blanket pattern with geometric diamonds."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        # Top and bottom stripes
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=out)
        d.line([(x0, y0 + 1), (x0 + w - 1, y0 + 1)], fill=gold)
        d.line([(x0, y0 + 2), (x0 + w - 1, y0 + 2)], fill=teal)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=out)
        d.line([(x0, y0 + h - 2), (x0 + w - 1, y0 + h - 2)], fill=gold)
        d.line([(x0, y0 + h - 3), (x0 + w - 1, y0 + h - 3)], fill=indigo)
        # Repeating diamond band across center
        cy = y0 + h // 2
        for cx_off in range(4, w, 8):
            cx = x0 + cx_off
            for dy in range(-3, 4):
                span = 3 - abs(dy)
                if 3 <= (cy + dy - y0) <= h - 4:
                    for dx in range(-span, span + 1):
                        px, py = cx + dx, cy + dy
                        if x0 <= px < x0 + w:
                            if abs(dx) == span:
                                col = cream
                            elif abs(dx) <= 1 and abs(dy) <= 1:
                                col = gold
                            else:
                                col = red if (cx_off // 8) % 2 == 0 else teal
                            d.point((px, py), fill=col)
    return fn


def paint_eye_tile(bg, eye_dark, iris, spec, out):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=out)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=iris)
        d.rectangle([x0 + 3, y0 + 2, x0 + w - 3, y0 + h - 3], fill=eye_dark)
        d.point((x0 + 2, y0 + 2), fill=spec)
    return fn


# =============================================================================
# 1. LLAMA DE GUERRA (montura_llama.bbmodel)
# =============================================================================
def build_llama():
    m = BBModelBuilder("montura_llama", "montura_llama", bg_hex="#241C16")
    a = m.atlas

    # Palette (ZERO #000000!)
    W_O = hx("#4A392E"); W_S = hx("#A68E74"); W_B = hx("#D8C7AF"); W_L = hx("#ECE1D0"); W_H = hx("#F7F1E6")
    C_O = hx("#3E2718"); C_S = hx("#7D5132"); C_B = hx("#A8724B"); C_L = hx("#C9956C"); C_H = hx("#DFB691")
    L_O = hx("#2B1B12"); L_S = hx("#4E3120"); L_B = hx("#724830"); L_L = hx("#946243"); L_H = hx("#B5825E")
    G_O = hx("#4A300E"); G_S = hx("#8F6018"); G_B = hx("#D49C2A"); G_L = hx("#F2C85B"); G_H = hx("#FFF0A8")
    H_O = hx("#1F1C1E"); H_S = hx("#2E2A2D"); H_B = hx("#423C40"); H_L = hx("#5A5257")
    RED = hx("#B8323B"); RED_L = hx("#E0545C"); RED_S = hx("#7D1E26")
    TEAL = hx("#227C82"); IND = hx("#2B3568")

    # Atlas allocations (compact 128x128)
    a.alloc("wool",      16, 16, tile_wool(W_O, W_S, W_B, W_L, W_H))
    a.alloc("wool_car",  16, 16, tile_wool(C_O, C_S, C_B, C_L, C_H))
    a.alloc("leather",   16, 16, tile_plate(L_O, L_S, L_B, L_L, L_H, rivets=True))
    a.alloc("leather_dk",16, 16, tile_wood(L_O, L_S, L_B, L_L))
    a.alloc("gold",      12, 12, tile_plate(G_O, G_S, G_B, G_L, G_H))
    a.alloc("hoof",      12, 12, tile_plate(H_O, H_S, H_B, H_L, H_L))
    a.alloc("tassel_r",  10, 10, tile_cloth(RED_S, RED_S, RED, RED_L, border_col=G_L))
    a.alloc("tassel_t",  10, 10, tile_cloth(hx("#14494D"), hx("#14494D"), TEAL, hx("#43B3B8"), border_col=G_L))
    a.alloc("aguayo",    24, 16, tile_aguayo(RED, RED_L, G_L, TEAL, IND, W_H, RED_S))
    a.alloc("eye",        8,  8, paint_eye_tile(W_B, hx("#211A1E"), hx("#523629"), W_H, H_O))

    def paint_snout(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=C_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 2], fill=C_L)
        d.rectangle([x0 + 2, y0 + 3, x0 + w - 3, y0 + 5], fill=H_B)
        d.rectangle([x0 + 2, y0 + 4, x0 + 3, y0 + 5], fill=H_O)
        d.rectangle([x0 + w - 4, y0 + 4, x0 + w - 3, y0 + 5], fill=H_O)
        d.line([(x0 + 3, y0 + 7), (x0 + w - 4, y0 + 7)], fill=H_O)
        d.rectangle([x0 + 5, y0 + 6, x0 + 6, y0 + 8], fill=H_S)
    a.alloc("snout", 12, 12, paint_snout)

    # Bone hierarchy
    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 17, 0), parent="root")
    m.bone("mount", (0, 22.8, 0.5), parent="body")  # BetterModel rider seat
    m.bone("tail", (0, 20.5, 9.0), parent="body")
    m.bone("neck", (0, 21.0, -7.5), parent="body")
    m.bone("head", (0, 32.0, -9.2), parent="neck")
    m.bone("ear_l", (2.6, 36.2, -9.5), parent="head")
    m.bone("ear_r", (-2.6, 36.2, -9.5), parent="head")
    m.bone("leg_fl", (3.6, 13.0, -6.2), parent="body")
    m.bone("leg_fr", (-3.6, 13.0, -6.2), parent="body")
    m.bone("leg_bl", (3.6, 13.0, 6.0), parent="body")
    m.bone("leg_br", (-3.6, 13.0, 6.0), parent="body")

    # Torso (layered woolly mass)
    m.cube("body", "torso_core", (-5.5, 13.0, -8.8), (5.5, 22.0, 8.8), "wool")
    m.cube("body", "chest_ruff", (-5.8, 12.6, -9.6), (5.8, 21.4, -5.5), "wool_car")
    m.cube("body", "haunch_wool", (-5.8, 13.2, 5.2), (5.8, 22.2, 9.4), "wool")
    m.cube("body", "belly_wool", (-4.8, 11.8, -6.8), (4.8, 13.4, 7.0), "wool_car")
    m.cube("body", "back_ridge", (-4.2, 21.4, -7.2), (4.2, 22.8, 7.2), "wool")

    # Woven Andean Aguayo blanket + side drapes + hanging tassels
    m.cube("body", "aguayo_top", (-6.2, 21.0, -5.8), (6.2, 22.9, 5.8), "aguayo")
    m.cube("body", "aguayo_side_l", (5.5, 14.5, -5.6), (6.6, 22.4, 5.6), "aguayo")
    m.cube("body", "aguayo_side_r", (-6.6, 14.5, -5.6), (-5.5, 22.4, 5.6), "aguayo")
    m.cube("body", "aguayo_trim_f", (-6.4, 15.0, -5.9), (6.4, 16.0, -5.2), "gold")
    m.cube("body", "aguayo_trim_b", (-6.4, 15.0, 5.2), (6.4, 16.0, 5.9), "gold")
    # Hanging corner tassels
    for nm, x0, z0, tl in (
        ("tassel_fl", 6.1, -5.2, "tassel_r"), ("tassel_fr", -7.0, -5.2, "tassel_r"),
        ("tassel_bl", 6.1, 4.3, "tassel_t"),  ("tassel_br", -7.0, 4.3, "tassel_t"),
    ):
        m.cube("body", nm, (x0, 12.6, z0), (x0 + 0.9, 14.8, z0 + 0.9), tl)

    # Leather war saddle + pommel + cantle + stirrups
    m.cube("body", "saddle_base", (-4.6, 22.4, -3.5), (4.6, 23.6, 3.8), "leather")
    m.cube("body", "saddle_pommel", (-3.2, 23.3, -4.1), (3.2, 25.0, -2.6), "leather_dk")
    m.cube("body", "saddle_pommel_g", (-1.8, 24.4, -4.3), (1.8, 25.4, -2.9), "gold")
    m.cube("body", "saddle_cantle", (-3.6, 23.3, 2.8), (3.6, 25.4, 4.3), "leather_dk")
    m.cube("body", "strap_l", (6.5, 13.8, -1.0), (7.1, 22.2, 0.2), "leather_dk")
    m.cube("body", "strap_r", (-7.1, 13.8, -1.0), (-6.5, 22.2, 0.2), "leather_dk")
    m.cube("body", "stirrup_l", (6.3, 12.4, -1.3), (7.3, 14.0, 0.5), "gold")
    m.cube("body", "stirrup_r", (-7.3, 12.4, -1.3), (-6.3, 14.0, 0.5), "gold")

    # Twin saddlebags with brass buckles
    m.cube("body", "pack_l", (6.3, 15.8, 1.4), (8.6, 20.6, 6.2), "leather")
    m.cube("body", "pack_l_buckle", (8.4, 17.6, 3.1), (8.9, 19.0, 4.5), "gold")
    m.cube("body", "pack_r", (-8.6, 15.8, 1.4), (-6.3, 20.6, 6.2), "leather")
    m.cube("body", "pack_r_buckle", (-8.9, 17.6, 3.1), (-8.4, 19.0, 4.5), "gold")

    # Fluffy tail
    m.cube("tail", "tail_base", (-1.8, 19.6, 8.6), (1.8, 22.2, 11.2), "wool", rot=(-18, 0, 0), origin=(0, 20.5, 9.0))
    m.cube("tail", "tail_tip", (-1.4, 17.8, 10.2), (1.4, 21.0, 12.8), "wool_car", rot=(-32, 0, 0), origin=(0, 20.5, 9.0))

    # Articulated neck + chest collar + golden bell
    m.cube("neck", "neck_base", (-3.4, 19.8, -10.8), (3.4, 26.8, -5.2), "wool", rot=(10, 0, 0), origin=(0, 21.0, -7.5))
    m.cube("neck", "neck_upper", (-2.9, 25.8, -11.4), (2.9, 33.4, -6.2), "wool_car", rot=(6, 0, 0), origin=(0, 21.0, -7.5))
    m.cube("neck", "neck_mane", (-1.8, 22.2, -6.5), (1.8, 32.8, -4.8), "wool", rot=(8, 0, 0), origin=(0, 21.0, -7.5))
    m.cube("neck", "collar_band", (-3.7, 22.6, -11.3), (3.7, 24.4, -5.6), "aguayo", rot=(10, 0, 0), origin=(0, 21.0, -7.5))
    m.cube("neck", "collar_bell", (-1.1, 20.4, -12.0), (1.1, 22.6, -10.2), "gold")
    m.cube("neck", "rein_l", (3.0, 23.0, -10.2), (3.6, 31.8, -9.2), "leather_dk", rot=(14, 0, 0), origin=(3.3, 28.0, -9.5))
    m.cube("neck", "rein_r", (-3.6, 23.0, -10.2), (-3.0, 31.8, -9.2), "leather_dk", rot=(14, 0, 0), origin=(-3.3, 28.0, -9.5))

    # Sculpted head + snout + forehead plume + eyes + bridle
    m.cube("head", "cranium", (-3.3, 31.8, -12.8), (3.3, 37.0, -6.8), "wool")
    m.cube("head", "forehead_tuft", (-2.4, 36.4, -12.4), (2.4, 38.2, -8.2), "wool_car")
    m.cube("head", "plume_base", (-1.2, 37.2, -13.1), (1.2, 39.2, -11.2), "gold")
    m.cube("head", "plume_tassel", (-0.9, 34.8, -13.9), (0.9, 38.0, -12.4), "tassel_r", rot=(15, 0, 0), origin=(0, 37.5, -13.0))
    m.cube("head", "bridle_band", (-3.5, 32.8, -13.1), (3.5, 33.9, -6.9), "leather_dk")
    m.cube("head", "snout", (-2.1, 31.2, -16.4), (2.1, 34.6, -12.4), "wool_car", face_tiles={"north": ("snout", False)})
    m.cube("head", "jaw", (-1.7, 30.5, -15.6), (1.7, 31.5, -12.4), "wool")
    m.cube("head", "eye_l", (2.8, 33.8, -12.4), (3.5, 35.3, -10.6), "eye")
    m.cube("head", "eye_r", (-3.5, 33.8, -12.4), (-2.8, 35.3, -10.6), "eye")

    # Banana-shaped llama ears
    m.cube("ear_l", "ear_l_base", (2.0, 36.2, -10.2), (3.5, 40.2, -8.6), "wool", rot=(-10, 0, 12), origin=(2.6, 36.2, -9.5))
    m.cube("ear_l", "ear_l_tip", (2.6, 39.4, -10.6), (3.7, 42.2, -9.2), "wool_car", rot=(12, 0, 4), origin=(2.8, 39.6, -9.6))
    m.cube("ear_r", "ear_r_base", (-3.5, 36.2, -10.2), (-2.0, 40.2, -8.6), "wool", rot=(-10, 0, -12), origin=(-2.6, 36.2, -9.5))
    m.cube("ear_r", "ear_r_tip", (-3.7, 39.4, -10.6), (-2.6, 42.2, -9.2), "wool_car", rot=(12, 0, -4), origin=(-2.8, 39.6, -9.6))

    # 4 Articulated legs with hooves & warrior ankle wraps
    for lname, cx, cz, thigh_w in (
        ("leg_fl", 3.6, -6.2, 1.9),
        ("leg_fr", -3.6, -6.2, 1.9),
        ("leg_bl", 3.6, 6.0, 2.2),
        ("leg_br", -3.6, 6.0, 2.2),
    ):
        m.cube(lname, f"{lname}_thigh", (cx - thigh_w, 8.2, cz - 2.0), (cx + thigh_w, 13.8, cz + 2.0), "wool")
        m.cube(lname, f"{lname}_cannon", (cx - 1.4, 2.4, cz - 1.4), (cx + 1.4, 8.8, cz + 1.4), "wool_car")
        m.cube(lname, f"{lname}_wrap", (cx - 1.65, 2.6, cz - 1.65), (cx + 1.65, 4.4, cz + 1.65), "tassel_r" if cz < 0 else "tassel_t")
        m.cube(lname, f"{lname}_hoof", (cx - 1.55, 0.0, cz - 1.75), (cx + 1.55, 2.5, cz + 1.55), "hoof")

    # Smooth animations
    idle = m.anim("idle", 2.4, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.2, (0, 0.35, 0))
    idle.pos("body", 2.4, (0, 0, 0))
    idle.rot("neck", 0.0, (0, 0, 0))
    idle.rot("neck", 1.2, (3, 0, 0))
    idle.rot("neck", 2.4, (0, 0, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 0.6, (2, 5, 0))
    idle.rot("head", 1.8, (-1, -5, 0))
    idle.rot("head", 2.4, (0, 0, 0))
    idle.rot("ear_l", 0.0, (0, 0, 0))
    idle.rot("ear_l", 0.9, (0, 0, 8))
    idle.rot("ear_l", 1.1, (0, 0, -4))
    idle.rot("ear_l", 2.4, (0, 0, 0))
    idle.rot("ear_r", 0.0, (0, 0, 0))
    idle.rot("ear_r", 1.5, (0, 0, -8))
    idle.rot("ear_r", 1.7, (0, 0, 4))
    idle.rot("ear_r", 2.4, (0, 0, 0))
    idle.rot("tail", 0.0, (0, 0, 0))
    idle.rot("tail", 0.8, (0, 12, 0))
    idle.rot("tail", 1.6, (0, -12, 0))
    idle.rot("tail", 2.4, (0, 0, 0))

    walk = m.anim("walk", 0.72, "loop")
    # Diagonal trot: FL + BR vs FR + BL
    for t, a1, a2, by, ny, tz in (
        (0.00,  28, -28, 0.0,  3,  10),
        (0.18,   0,   0, 0.9, -2,   0),
        (0.36, -28,  28, 0.0,  3, -10),
        (0.54,   0,   0, 0.9, -2,   0),
        (0.72,  28, -28, 0.0,  3,  10),
    ):
        walk.rot("leg_fl", t, (a1, 0, 0))
        walk.rot("leg_br", t, (a1, 0, 0))
        walk.rot("leg_fr", t, (a2, 0, 0))
        walk.rot("leg_bl", t, (a2, 0, 0))
        walk.pos("body", t, (0, by, 0))
        walk.rot("neck", t, (ny, 0, 0))
        walk.rot("head", t, (-ny * 0.7, 0, 0))
        walk.rot("tail", t, (8, tz, 0))

    jump = m.anim("jump", 0.65, "hold")
    jump.rot("body", 0.0, (0, 0, 0))
    jump.rot("body", 0.25, (-12, 0, 0))
    jump.rot("body", 0.65, (-6, 0, 0))
    jump.pos("body", 0.0, (0, 0, 0))
    jump.pos("body", 0.3, (0, 2.0, 0))
    jump.pos("body", 0.65, (0, 1.2, 0))
    jump.rot("leg_fl", 0.0, (0, 0, 0))
    jump.rot("leg_fl", 0.25, (-42, 0, 0))
    jump.rot("leg_fl", 0.65, (-34, 0, 0))
    jump.rot("leg_fr", 0.0, (0, 0, 0))
    jump.rot("leg_fr", 0.25, (-42, 0, 0))
    jump.rot("leg_fr", 0.65, (-34, 0, 0))
    jump.rot("leg_bl", 0.0, (0, 0, 0))
    jump.rot("leg_bl", 0.25, (38, 0, 0))
    jump.rot("leg_bl", 0.65, (30, 0, 0))
    jump.rot("leg_br", 0.0, (0, 0, 0))
    jump.rot("leg_br", 0.25, (38, 0, 0))
    jump.rot("leg_br", 0.65, (30, 0, 0))
    jump.rot("neck", 0.0, (0, 0, 0))
    jump.rot("neck", 0.3, (16, 0, 0))
    jump.rot("neck", 0.65, (10, 0, 0))
    jump.rot("tail", 0.0, (0, 0, 0))
    jump.rot("tail", 0.3, (-22, 0, 0))
    jump.rot("tail", 0.65, (-16, 0, 0))

    return m.export(["idle", "walk", "jump"])


# =============================================================================
# 2. CÓNDOR ANDINO (montura_condor.bbmodel)
# =============================================================================
def build_condor():
    m = BBModelBuilder("montura_condor", "montura_condor", bg_hex="#1E2026")
    a = m.atlas

    # Palette (ZERO #000000!)
    BLK_O = hx("#1C1E24"); BLK_S = hx("#262932"); BLK_B = hx("#323642"); BLK_L = hx("#444958"); BLK_H = hx("#5B6275")
    WHT_O = hx("#7A808E"); WHT_S = hx("#AEB4C2"); WHT_B = hx("#D8DCE6"); WHT_L = hx("#ECF0F7"); WHT_H = hx("#F7F9FC")
    RUF_O = hx("#8A8D96"); RUF_S = hx("#C2C4CC"); RUF_B = hx("#E4E5EA"); RUF_L = hx("#F2F2F5"); RUF_H = hx("#FAF9F7")
    SKN_O = hx("#4A3336"); SKN_S = hx("#735054"); SKN_B = hx("#9B7074"); SKN_L = hx("#BD9296")
    CMB_O = hx("#42252A"); CMB_S = hx("#6E3E46"); CMB_B = hx("#995A64"); CMB_L = hx("#BD7D86")
    BEK_O = hx("#2B2520"); BEK_S = hx("#594D42"); BEK_B = hx("#8C7C6B"); BEK_L = hx("#C7B69E"); BEK_H = hx("#EDE0CB")
    L_O = hx("#2B1B12"); L_S = hx("#4E3120"); L_B = hx("#724830"); L_L = hx("#946243"); L_H = hx("#B5825E")
    G_O = hx("#4A300E"); G_S = hx("#8F6018"); G_B = hx("#D49C2A"); G_L = hx("#F2C85B"); G_H = hx("#FFF0A8")
    RED = hx("#9C2F35"); RED_L = hx("#C9464E"); RED_S = hx("#691C22")
    TAL_O = hx("#24242A"); TAL_S = hx("#484752"); TAL_B = hx("#6B6978"); TAL_L = hx("#8A8796")

    a.alloc("plumage",   16, 16, tile_feather(BLK_O, BLK_S, BLK_B, BLK_L, BLK_H))
    a.alloc("plum_dark", 16, 16, tile_feather(hx("#17191E"), BLK_O, BLK_S, BLK_B, BLK_L))
    a.alloc("wing_wht",  16, 16, tile_feather(WHT_O, WHT_S, WHT_B, WHT_L, WHT_H))
    a.alloc("ruff",      16, 16, tile_wool(RUF_O, RUF_S, RUF_B, RUF_L, RUF_H))
    a.alloc("skin",      12, 12, tile_plate(SKN_O, SKN_S, SKN_B, SKN_L, SKN_L))
    a.alloc("comb",      10, 10, tile_plate(CMB_O, CMB_S, CMB_B, CMB_L, CMB_L))
    a.alloc("beak",      12, 12, tile_plate(BEK_O, BEK_S, BEK_B, BEK_L, BEK_H))
    a.alloc("leather",   14, 14, tile_plate(L_O, L_S, L_B, L_L, L_H, rivets=True))
    a.alloc("cloth_red", 12, 12, tile_cloth(RED_S, RED_S, RED, RED_L, border_col=G_L))
    a.alloc("gold",      10, 10, tile_plate(G_O, G_S, G_B, G_L, G_H))
    a.alloc("talon",     10, 10, tile_plate(TAL_O, TAL_S, TAL_B, TAL_L, TAL_L))
    a.alloc("eye",        8,  8, paint_eye_tile(SKN_B, hx("#231D18"), hx("#F2B830"), WHT_H, BLK_O))

    # Bone hierarchy (symmetric bi-articulated wings!)
    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 18, 0), parent="root")
    m.bone("mount", (0, 22.8, 0.5), parent="body")  # BetterModel rider seat
    m.bone("neck", (0, 20.2, -8.2), parent="body")
    m.bone("head", (0, 22.8, -13.0), parent="neck")
    m.bone("tail", (0, 17.5, 9.2), parent="body")
    m.bone("leg_l", (3.2, 14.8, 1.5), parent="body")
    m.bone("leg_r", (-3.2, 14.8, 1.5), parent="body")
    m.bone("wing_l_inner", (4.8, 19.8, -2.5), parent="body")
    m.bone("wing_l_outer", (17.5, 20.2, -1.8), parent="wing_l_inner")
    m.bone("wing_r_inner", (-4.8, 19.8, -2.5), parent="body")
    m.bone("wing_r_outer", (-17.5, 20.2, -1.8), parent="wing_r_inner")

    # Torso (aerodynamic broad chest + sleek back)
    m.cube("body", "torso_core", (-5.2, 14.0, -8.6), (5.2, 21.8, 8.8), "plumage")
    m.cube("body", "chest_keel", (-4.5, 13.0, -9.2), (4.5, 18.6, 4.5), "plum_dark")
    m.cube("body", "back_plate", (-4.2, 21.0, -6.8), (4.2, 22.6, 6.8), "plum_dark")
    m.cube("body", "shoulder_l", (4.4, 17.2, -7.2), (6.0, 21.4, -0.5), "plumage")
    m.cube("body", "shoulder_r", (-6.0, 17.2, -7.2), (-4.4, 21.4, -0.5), "plumage")

    # Andean leather riding harness & saddle
    m.cube("body", "harness_blanket", (-5.4, 21.0, -4.4), (5.4, 22.8, 4.6), "cloth_red")
    m.cube("body", "harness_side_l", (5.0, 17.4, -4.0), (5.7, 22.2, 4.0), "cloth_red")
    m.cube("body", "harness_side_r", (-5.7, 17.4, -4.0), (-5.0, 22.2, 4.0), "cloth_red")
    m.cube("body", "saddle_seat", (-4.0, 22.5, -3.0), (4.0, 23.4, 3.2), "leather")
    m.cube("body", "saddle_pommel", (-2.8, 23.2, -3.8), (2.8, 24.7, -2.2), "gold")
    m.cube("body", "saddle_cantle", (-3.2, 23.2, 2.4), (3.2, 24.9, 3.8), "leather")
    m.cube("body", "chest_strap", (-4.6, 15.0, -9.6), (4.6, 16.5, -8.3), "gold")

    # Iconic fluffy white neck ruff (collar ring)
    m.cube("neck", "ruff_top", (-5.2, 20.6, -10.8), (5.2, 24.2, -5.8), "ruff")
    m.cube("neck", "ruff_bot", (-4.8, 16.2, -11.2), (4.8, 20.8, -6.2), "ruff")
    m.cube("neck", "ruff_l", (4.0, 17.2, -10.6), (6.4, 23.2, -6.4), "ruff", rot=(0, 0, -12), origin=(4.8, 20.2, -8.5))
    m.cube("neck", "ruff_r", (-6.4, 17.2, -10.6), (-4.0, 23.2, -6.4), "ruff", rot=(0, 0, 12), origin=(-4.8, 20.2, -8.5))
    m.cube("neck", "ruff_back", (-4.4, 21.8, -7.8), (4.4, 24.8, -4.8), "ruff", rot=(-20, 0, 0), origin=(0, 22.8, -6.5))
    m.cube("neck", "neck_skin", (-2.6, 19.6, -14.2), (2.6, 23.6, -9.4), "skin", rot=(10, 0, 0), origin=(0, 20.6, -10.0))

    # Head with Andean crest (caruncle), wattle, amber eyes, and hooked beak
    m.cube("head", "cranium", (-2.9, 21.2, -17.6), (2.9, 25.4, -12.4), "skin")
    m.cube("head", "crest_main", (-1.1, 24.8, -17.4), (1.1, 27.6, -13.6), "comb")
    m.cube("head", "crest_front", (-0.8, 24.2, -18.8), (0.8, 26.8, -16.8), "comb", rot=(16, 0, 0), origin=(0, 25.2, -17.2))
    m.cube("head", "wattle", (-1.2, 19.8, -16.2), (1.2, 21.6, -13.6), "comb")
    m.cube("head", "eye_l", (2.4, 22.8, -16.6), (3.1, 24.2, -15.0), "eye")
    m.cube("head", "eye_r", (-3.1, 22.8, -16.6), (-2.4, 24.2, -15.0), "eye")
    # Hooked curved beak
    m.cube("head", "beak_base", (-1.6, 21.4, -20.2), (1.6, 23.8, -17.2), "beak")
    m.cube("head", "beak_bridge", (-1.2, 21.8, -22.2), (1.2, 23.4, -19.8), "beak", rot=(12, 0, 0), origin=(0, 22.8, -20.0))
    m.cube("head", "beak_hook", (-0.8, 19.8, -23.0), (0.8, 22.6, -21.2), "beak", rot=(24, 0, 0), origin=(0, 22.2, -21.8))
    m.cube("head", "beak_lower", (-1.1, 20.6, -19.8), (1.1, 21.6, -17.2), "plum_dark")

    # Fanned tail (5 blades)
    tail_defs = [
        ("tail_c",  (-2.0, 16.8, 8.6),  (2.0, 18.2, 18.8),  (0, 0, 0)),
        ("tail_l1", (1.2, 16.9, 8.6),   (4.6, 18.1, 17.8),  (0, 14, 0)),
        ("tail_r1", (-4.6, 16.9, 8.6),  (-1.2, 18.1, 17.8), (0, -14, 0)),
        ("tail_l2", (3.2, 17.0, 8.8),   (6.2, 18.0, 16.4),  (0, 26, 0)),
        ("tail_r2", (-6.2, 17.0, 8.8),  (-3.2, 18.0, 16.4), (0, -26, 0)),
    ]
    for nm, p0, p1, rot in tail_defs:
        m.cube("tail", nm, p0, p1, "plum_dark", rot=rot, origin=(0, 17.5, 9.2))

    # Tucked legs & talons
    for side, sx in (("l", 1), ("r", -1)):
        bn = f"leg_{side}"
        cx = sx * 3.2
        m.cube(bn, f"{bn}_thigh", (cx - 1.6, 11.4, -0.4), (cx + 1.6, 15.6, 3.2), "plumage")
        m.cube(bn, f"{bn}_shin", (cx - 1.0, 8.2, 0.2), (cx + 1.0, 12.0, 2.2), "talon")
        m.cube(bn, f"{bn}_claw_c", (cx - 0.6, 7.6, -2.0), (cx + 0.6, 9.0, 1.4), "talon", rot=(14, 0, 0), origin=(cx, 8.5, 0.8))
        ox0, ox1 = sorted((cx + sx * 0.4, cx + sx * 1.4))
        m.cube(bn, f"{bn}_claw_o", (ox0, 7.6, -1.6), (ox1, 8.8, 1.2), "talon", rot=(14, sx * -20, 0), origin=(cx, 8.5, 0.8))

    # Symmetric bi-articulated wings (inner dark + iconic WHITE secondary panel + splayed primary finger tips!)
    for side, sx in (("l", 1), ("r", -1)):
        in_b = f"wing_{side}_inner"
        out_b = f"wing_{side}_outer"
        def xr(a0, a1):
            return (min(sx * a0, sx * a1), max(sx * a0, sx * a1))

        # Inner wing
        ix0, ix1 = xr(4.8, 18.0)
        m.cube(in_b, f"w{side}_lead_in", (ix0, 19.2, -5.8), (ix1, 21.4, -2.0), "plum_dark")
        m.cube(in_b, f"w{side}_covert_in", (ix0, 19.6, -2.2), (ix1, 21.0, 3.8), "plumage")
        # Iconic Condor white dorsal/secondary band!
        m.cube(in_b, f"w{side}_white_in", (ix0, 19.8, 1.2), (ix1, 21.25, 7.2), "wing_wht")
        m.cube(in_b, f"w{side}_trail_in", (ix0, 19.3, 6.2), (ix1, 20.5, 10.6), "plum_dark")

        # Outer wing
        ox0, ox1 = xr(17.2, 29.8)
        m.cube(out_b, f"w{side}_lead_out", (ox0, 19.6, -5.2), (ox1, 21.3, -1.6), "plum_dark")
        m.cube(out_b, f"w{side}_covert_out", (ox0, 19.9, -1.8), (ox1, 21.0, 3.2), "plumage")
        wx0, wx1 = xr(17.2, 26.8)
        m.cube(out_b, f"w{side}_white_out", (wx0, 20.05, 0.8), (wx1, 21.15, 6.2), "wing_wht")

        # 5 Splayed primary wingtip "finger" feathers
        for fi, (x_end, z0, z1, y_rot) in enumerate((
            (37.6, -4.6, -2.2, -14),
            (39.4, -2.2,  0.2,  -6),
            (39.6,  0.2,  2.6,   2),
            (37.8,  2.4,  4.8,  10),
            (34.6,  4.4,  6.8,  18),
        )):
            px0, px1 = xr(28.2, x_end)
            m.cube(
                out_b, f"w{side}_prim_{fi}",
                (px0, 20.0, z0), (px1, 20.9, z1),
                "plum_dark",
                rot=(0, sx * y_rot, 0),
                origin=(sx * 28.4, 20.4, (z0 + z1) * 0.5),
            )

    # ---- Symmetric Animations (fixes old wing_r bug!) ----
    idle = m.anim("idle", 2.0, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.0, (0, 0.45, 0))
    idle.pos("body", 2.0, (0, 0, 0))
    idle.rot("wing_l_inner", 0.0, (0, -24, -48))
    idle.rot("wing_l_inner", 1.0, (0, -24, -52))
    idle.rot("wing_l_inner", 2.0, (0, -24, -48))
    idle.rot("wing_r_inner", 0.0, (0,  24,  48))
    idle.rot("wing_r_inner", 1.0, (0,  24,  52))
    idle.rot("wing_r_inner", 2.0, (0,  24,  48))
    idle.rot("wing_l_outer", 0.0, (0, -32, -26))
    idle.rot("wing_l_outer", 2.0, (0, -32, -26))
    idle.rot("wing_r_outer", 0.0, (0,  32,  26))
    idle.rot("wing_r_outer", 2.0, (0,  32,  26))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 0.6, (-3, 14, 0))
    idle.rot("head", 1.4, (2, -12, 0))
    idle.rot("head", 2.0, (0, 0, 0))
    idle.rot("tail", 0.0, (-8, 0, 0))
    idle.rot("tail", 1.0, (-12, 0, 0))
    idle.rot("tail", 2.0, (-8, 0, 0))

    walk = m.anim("walk", 0.8, "loop")
    walk.pos("body", 0.0, (0, 0, 0))
    walk.pos("body", 0.2, (0, 0.6, 0))
    walk.pos("body", 0.4, (0, 0, 0))
    walk.pos("body", 0.6, (0, 0.6, 0))
    walk.pos("body", 0.8, (0, 0, 0))
    walk.rot("body", 0.0, (0, 0, 4))
    walk.rot("body", 0.4, (0, 0, -4))
    walk.rot("body", 0.8, (0, 0, 4))
    walk.rot("leg_l", 0.0, (24, 0, 0))
    walk.rot("leg_l", 0.4, (-24, 0, 0))
    walk.rot("leg_l", 0.8, (24, 0, 0))
    walk.rot("leg_r", 0.0, (-24, 0, 0))
    walk.rot("leg_r", 0.4, (24, 0, 0))
    walk.rot("leg_r", 0.8, (-24, 0, 0))
    walk.rot("wing_l_inner", 0.0, (0, -22, -40))
    walk.rot("wing_l_inner", 0.4, (0, -22, -44))
    walk.rot("wing_l_inner", 0.8, (0, -22, -40))
    walk.rot("wing_r_inner", 0.0, (0,  22,  40))
    walk.rot("wing_r_inner", 0.4, (0,  22,  44))
    walk.rot("wing_r_inner", 0.8, (0,  22,  40))
    walk.rot("wing_l_outer", 0.0, (0, -28, -22))
    walk.rot("wing_l_outer", 0.8, (0, -28, -22))
    walk.rot("wing_r_outer", 0.0, (0,  28,  22))
    walk.rot("wing_r_outer", 0.8, (0,  28,  22))

    # Full symmetric power wingbeat with wrist lag!
    flap = m.anim("flap", 0.72, "loop")
    for t, wi, wo, by, pitch, tail_x in (
        (0.00,  34,  18, -0.8,  5, -10),
        (0.18,   4, -22,  0.4,  0,   0),
        (0.36, -34, -28,  1.8, -6,  10),
        (0.54,  -6,  24,  0.4,  0,   0),
        (0.72,  34,  18, -0.8,  5, -10),
    ):
        flap.rot("wing_l_inner", t, (0, 0,  wi))
        flap.rot("wing_r_inner", t, (0, 0, -wi))
        flap.rot("wing_l_outer", t, (0, 0,  wo))
        flap.rot("wing_r_outer", t, (0, 0, -wo))
        flap.pos("body", t, (0, by, 0))
        flap.rot("body", t, (pitch, 0, 0))
        flap.rot("tail", t, (tail_x, 0, 0))
        flap.rot("neck", t, (-pitch * 0.7, 0, 0))
    flap.rot("leg_l", 0.0, (32, 0, 0))
    flap.rot("leg_l", 0.72, (32, 0, 0))
    flap.rot("leg_r", 0.0, (32, 0, 0))
    flap.rot("leg_r", 0.72, (32, 0, 0))

    # Majestic Andean thermal glide!
    glide = m.anim("glide", 2.4, "loop")
    glide.rot("wing_l_inner", 0.0, (0, 0,  8))
    glide.rot("wing_l_inner", 1.2, (0, 0, 12))
    glide.rot("wing_l_inner", 2.4, (0, 0,  8))
    glide.rot("wing_r_inner", 0.0, (0, 0, -8))
    glide.rot("wing_r_inner", 1.2, (0, 0, -12))
    glide.rot("wing_r_inner", 2.4, (0, 0, -8))
    glide.rot("wing_l_outer", 0.0, (0, 0, 10))
    glide.rot("wing_l_outer", 1.2, (0, 0, 16))
    glide.rot("wing_l_outer", 2.4, (0, 0, 10))
    glide.rot("wing_r_outer", 0.0, (0, 0, -10))
    glide.rot("wing_r_outer", 1.2, (0, 0, -16))
    glide.rot("wing_r_outer", 2.4, (0, 0, -10))
    glide.rot("body", 0.0, (0, 0, 0))
    glide.rot("body", 0.6, (2, 0, 3))
    glide.rot("body", 1.8, (-1, 0, -3))
    glide.rot("body", 2.4, (0, 0, 0))
    glide.rot("tail", 0.0, (4, 0, 0))
    glide.rot("tail", 1.2, (-3, 0, 0))
    glide.rot("tail", 2.4, (4, 0, 0))
    glide.rot("leg_l", 0.0, (38, 0, 0))
    glide.rot("leg_l", 2.4, (38, 0, 0))
    glide.rot("leg_r", 0.0, (38, 0, 0))
    glide.rot("leg_r", 2.4, (38, 0, 0))

    return m.export(["idle", "walk", "flap", "glide"])


if __name__ == "__main__":
    build_llama()
    build_condor()
