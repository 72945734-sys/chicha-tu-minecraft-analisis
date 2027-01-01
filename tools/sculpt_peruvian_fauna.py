#!/usr/bin/env python3
"""
Chicha tu Minecraft — Peruvian Fauna Sculptor (BetterModel 3.8.0 / Blockbench 5.0)

Generates 7 authentic Vanilla+ Peruvian wildlife .bbmodel assets (format `free`,
128x128 RGBA atlases, ZERO pure #000000, binary alpha {0,255}), dual-saved to
assets-source/08_JEFES_Y_MOBS/<folder>/ and server-local/plugins/BetterModel/models/:
  1. puma_andino        — Puma Andino (windswept_hills, taiga, grove)
  2. gallito_rocas      — Gallito de las Rocas (jungle, bamboo_jungle, lush_caves)
  3. otorongo           — Otorongo / Jaguar (jungle, sparse_jungle)
  4. delfin_rosado      — Delfín Rosado / Bufeo (river, mangrove_swamp)
  5. anaconda           — Anaconda gigante (mangrove_swamp, swamp, jungle)
  6. pinguino_humboldt  — Pingüino de Humboldt (stony_shore, beach)
  7. lobo_marino        — Lobo Marino (stony_shore, beach, ocean)
"""

from PIL import ImageDraw
from bbmodel_kit import BBModelBuilder, hx, tile_plate, tile_scales


def _hash2(x: int, y: int, seed: int = 0) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def _clamp_rgb(r: int, g: int, b: int):
    return (max(20, min(250, r)), max(20, min(250, g)), max(20, min(250, b)), 255)


def tile_fur(c_out, c_shd, c_bas, c_lit, c_spc):
    """Soft organic Vanilla+ fur with deterministic 1x2 vertical tufts (no diagonal stripes or seam lines)."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        seed = (c_bas[0] * 13 + c_bas[1] * 7 + c_bas[2] * 3) & 0xFF
        # Gentle vertical shading gradient + organic 1x2 directional tufts
        for x in range(w):
            for y in range(0, h, 2):
                hv = _hash2(x, y // 2, seed)
                if y <= 2 and hv < 96:
                    col = c_lit
                elif y >= h - 3 and hv < 110:
                    col = c_shd
                elif hv < 36:
                    col = c_shd
                elif hv > 224:
                    col = c_lit
                elif hv > 246 and y < h // 2:
                    col = c_spc
                else:
                    continue
                d.point((x0 + x, y0 + y), fill=col)
                if y + 1 < h and hv < 200:
                    d.point((x0 + x, y0 + y + 1), fill=col)
    return fn


def tile_skin_organic(c_shd, c_bas, c_lit, c_hi):
    """Smooth organic skin/leather texture without harsh box outlines."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        seed = (c_bas[0] * 5 + c_bas[1] * 11 + c_bas[2] * 17) & 0xFF
        # Soft top highlight & subtle bottom belly shade
        for x in range(w):
            for y in range(h):
                hv = _hash2(x // 2, y // 2, seed)
                if y == 0 and hv > 60:
                    d.point((x0 + x, y0 + y), fill=c_lit)
                elif y == h - 1 and hv > 80:
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif y < h // 3 and hv > 208:
                    d.point((x0 + x, y0 + y), fill=c_hi)
                elif y < h // 2 and hv > 170:
                    d.point((x0 + x, y0 + y), fill=c_lit)
                elif y >= h // 2 and hv < 55:
                    d.point((x0 + x, y0 + y), fill=c_shd)
    return fn


def tile_belly_scutes(c_shd, c_bas, c_lit):
    """Clean transverse ventral scute bands for snakes/reptiles (no box outline)."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        for y in range(h):
            mod = y % 3
            if mod == 0:
                d.line([(x0, y0 + y), (x0 + w - 1, y0 + y)], fill=c_lit)
            elif mod == 2:
                d.line([(x0, y0 + y), (x0 + w - 1, y0 + y)], fill=c_shd)
    return fn


def tile_rosettes(c_out, c_shd, c_bas, c_lit, c_spot, c_core):
    """Authentic Amazonian jaguar rosette coat with soft organic fur variation (no harsh seam lines)."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        # Soft organic fur mottling underneath
        for x in range(w):
            for y in range(0, h, 2):
                hv = _hash2(x, y // 2, 77)
                if hv < 40:
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif hv > 218:
                    d.point((x0 + x, y0 + y), fill=c_lit)
        for cx, cy in ((3, 3), (11, 4), (6, 10), (13, 12)):
            if cx + 2 < w and cy + 2 < h:
                d.rectangle([x0 + cx - 2, y0 + cy - 2, x0 + cx + 2, y0 + cy + 2], fill=c_spot)
                d.rectangle([x0 + cx - 1, y0 + cy - 1, x0 + cx + 1, y0 + cy + 1], fill=c_core)
                # Round off all 4 outer corners
                for dx, dy in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
                    d.point((x0 + cx + dx, y0 + cy + dy), fill=c_bas)
        for rx, ry in ((8, 2), (2, 11), (10, 8)):
            if rx + 1 < w and ry + 1 < h:
                d.point((x0 + rx, y0 + ry), fill=c_shd)
                d.point((x0 + rx + 1, y0 + ry), fill=c_shd)
    return fn


def tile_anaconda_scales(c_out, c_shd, c_bas, c_lit, c_blotch, c_side_dot):
    """Smooth Amazonian anaconda skin with rounded dorsal ovals & side eyespots (no hard seam bars)."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        for y in range(h):
            off = (y % 2) * 2
            for x in range(w):
                hv = _hash2(x, y, 42)
                if (x + off) % 4 == 0 and y % 2 == 0 and hv < 170:
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif (x + off) % 4 == 2 and y % 2 == 1 and hv > 185:
                    d.point((x0 + x, y0 + y), fill=c_lit)
        # Signature dark oval dorsal blotches
        for cx, cy in ((4, 4), (11, 9)):
            d.rectangle([x0 + cx - 2, y0 + cy - 2, x0 + cx + 2, y0 + cy + 2], fill=c_blotch)
            for dx, dy in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
                d.point((x0 + cx + dx, y0 + cy + dy), fill=c_bas)
        # Yellowish side eyespots
        d.rectangle([x0 + 1, y0 + 10, x0 + 3, y0 + 12], fill=c_side_dot)
        d.point((x0 + 2, y0 + 11), fill=c_blotch)
    return fn


def tile_feather(c_out, c_shd, c_bas, c_lit, c_spc):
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
    return fn


def paint_eye(bg, rim, iris, pupil, spec):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=rim)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=iris)
        d.rectangle([x0 + 3, y0 + 2, x0 + 4, y0 + h - 3], fill=pupil)
        d.point((x0 + 2, y0 + 2), fill=spec)
    return fn


def paint_muzzle(bg, nose, dark, hi):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=hi)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + 4], fill=nose)
        d.line([(x0 + w // 2, y0 + 4), (x0 + w // 2, y0 + 7)], fill=dark)
        d.line([(x0 + 2, y0 + 7), (x0 + w - 3, y0 + 7)], fill=dark)
    return fn


# =============================================================================
# 1. PUMA ANDINO (puma_andino.bbmodel)
# =============================================================================
def build_puma_andino():
    m = BBModelBuilder("puma_andino", "puma_andino", bg_hex="#473522")
    a = m.atlas

    F_O = hx("#4A3420"); F_S = hx("#8C663F"); F_B = hx("#B88B58"); F_L = hx("#D9B382"); F_H = hx("#EBD2AD")
    CR_S = hx("#C9B294"); CR_B = hx("#E8D8C0"); CR_L = hx("#F5ECE0")
    DK_O = hx("#1E1A1D"); DK_S = hx("#332C30"); DK_B = hx("#4D4247")
    NS_B = hx("#B8706A")

    a.alloc("fur",    16, 16, tile_fur(F_O, F_S, F_B, F_L, F_H))
    a.alloc("fur_dk", 16, 16, tile_fur(DK_O, F_O, F_S, F_B, F_L))
    a.alloc("cream",  14, 14, tile_fur(F_S, CR_S, CR_B, CR_L, CR_L))
    a.alloc("dark",   10, 10, tile_plate(DK_O, DK_S, DK_B, DK_B, F_S))
    a.alloc("muzzle", 10, 10, paint_muzzle(CR_B, NS_B, DK_O, CR_L))
    a.alloc("eye",     8,  8, paint_eye(F_B, DK_O, hx("#E8AE2E"), DK_O, CR_L))

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 11.5, 0), parent="root")
    m.bone("head", (0, 14.0, -9.8), parent="body")
    m.bone("ear_l", (2.6, 16.5, -10.8), parent="head")
    m.bone("ear_r", (-2.6, 16.5, -10.8), parent="head")
    m.bone("tail_a", (0, 13.0, 9.6), parent="body")
    m.bone("tail_b", (0, 11.8, 16.8), parent="tail_a")
    m.bone("leg_fl", (2.7, 9.5, -6.5), parent="body")
    m.bone("leg_fr", (-2.7, 9.5, -6.5), parent="body")
    m.bone("leg_bl", (2.9, 9.8, 6.8), parent="body")
    m.bone("leg_br", (-2.9, 9.8, 6.8), parent="body")

    # Sleek agile feline torso
    m.cube("body", "chest", (-3.8, 8.2, -9.6), (3.8, 14.8, -1.8), "fur")
    m.cube("body", "belly", (-3.2, 7.6, -7.8), (3.2, 9.0, 6.8), "cream")
    m.cube("body", "waist", (-3.3, 8.6, -2.0), (3.3, 14.2, 4.4), "fur")
    m.cube("body", "haunch", (-3.9, 8.5, 4.0), (3.9, 14.9, 9.8), "fur")
    m.cube("body", "spine_ridge", (-1.8, 14.2, -8.0), (1.8, 15.2, 8.6), "fur_dk")
    m.cube("body", "neck", (-2.8, 10.6, -11.4), (2.8, 15.4, -8.2), "fur", rot=(10, 0, 0), origin=(0, 13.0, -9.2))

    # Cougar head + muzzle + ears + amber eyes
    m.cube("head", "cranium", (-3.4, 11.4, -14.8), (3.4, 16.6, -9.6), "fur")
    m.cube("head", "cheek_l", (2.8, 11.6, -14.0), (4.0, 14.2, -10.8), "cream")
    m.cube("head", "cheek_r", (-4.0, 11.6, -14.0), (-2.8, 14.2, -10.8), "cream")
    m.cube("head", "muzzle", (-2.0, 11.4, -17.2), (2.0, 14.2, -14.2), "cream", face_tiles={"north": ("muzzle", False)})
    m.cube("head", "jaw", (-1.7, 10.7, -16.6), (1.7, 11.7, -14.0), "cream")
    m.cube("head", "eye_l", (2.6, 13.9, -14.3), (3.55, 15.2, -12.8), "eye")
    m.cube("head", "eye_r", (-3.55, 13.9, -14.3), (-2.6, 15.2, -12.8), "eye")
    m.cube("ear_l", "ear_l_b", (1.8, 16.2, -11.6), (3.6, 18.6, -10.0), "fur", rot=(0, 0, 10), origin=(2.6, 16.5, -10.8))
    m.cube("ear_l", "ear_l_tip", (2.1, 17.8, -11.5), (3.5, 19.0, -10.2), "dark")
    m.cube("ear_r", "ear_r_b", (-3.6, 16.2, -11.6), (-1.8, 18.6, -10.0), "fur", rot=(0, 0, -10), origin=(-2.6, 16.5, -10.8))
    m.cube("ear_r", "ear_r_tip", (-3.5, 17.8, -11.5), (-2.1, 19.0, -10.2), "dark")

    # Long puma tail with dark tip
    m.cube("tail_a", "tail_1", (-1.3, 11.6, 9.2), (1.3, 14.0, 17.0), "fur", rot=(-12, 0, 0), origin=(0, 13.0, 9.6))
    m.cube("tail_b", "tail_2", (-1.2, 10.6, 16.4), (1.2, 12.8, 22.8), "fur", rot=(8, 0, 0), origin=(0, 11.8, 16.8))
    m.cube("tail_b", "tail_tip", (-1.15, 10.7, 22.0), (1.15, 12.9, 24.8), "dark", rot=(12, 0, 0), origin=(0, 11.8, 16.8))

    # 4 Agile feline legs + paws
    for lname, cx, cz, hw in (
        ("leg_fl", 2.7, -6.5, 1.4), ("leg_fr", -2.7, -6.5, 1.4),
        ("leg_bl", 2.9,  6.8, 1.6), ("leg_br", -2.9,  6.8, 1.6),
    ):
        m.cube(lname, f"{lname}_up", (cx - hw, 5.2, cz - 1.7), (cx + hw, 10.6, cz + 1.7), "fur")
        m.cube(lname, f"{lname}_lo", (cx - 1.15, 1.2, cz - 1.2), (cx + 1.15, 5.8, cz + 1.2), "fur_dk")
        m.cube(lname, f"{lname}_paw", (cx - 1.35, 0.0, cz - 2.0), (cx + 1.35, 1.5, cz + 1.3), "cream")

    idle = m.anim("idle", 2.4, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.2, (0, 0.35, 0))
    idle.pos("body", 2.4, (0, 0, 0))
    idle.rot("tail_a", 0.0, (0, -8, 0))
    idle.rot("tail_a", 1.2, (0, 10, 0))
    idle.rot("tail_a", 2.4, (0, -8, 0))
    idle.rot("tail_b", 0.0, (4, -10, 0))
    idle.rot("tail_b", 1.2, (8, 14, 0))
    idle.rot("tail_b", 2.4, (4, -10, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 1.2, (3, 7, 0))
    idle.rot("head", 2.4, (0, 0, 0))

    walk = m.anim("walk", 0.72, "loop")
    for t, a1, a2, by, ty in (
        (0.00,  28, -28, 0.0, -8),
        (0.18,   0,   0, 0.7,  0),
        (0.36, -28,  28, 0.0,  8),
        (0.54,   0,   0, 0.7,  0),
        (0.72,  28, -28, 0.0, -8),
    ):
        walk.rot("leg_fl", t, (a1, 0, 0))
        walk.rot("leg_br", t, (a1, 0, 0))
        walk.rot("leg_fr", t, (a2, 0, 0))
        walk.rot("leg_bl", t, (a2, 0, 0))
        walk.pos("body", t, (0, by, 0))
        walk.rot("tail_a", t, (0, ty, 0))

    atk = m.anim("attack", 0.55, "once")
    atk.rot("body", 0.0, (0, 0, 0))
    atk.rot("body", 0.18, (-18, 0, 0))
    atk.rot("body", 0.36, (10, 0, 0))
    atk.rot("body", 0.55, (0, 0, 0))
    atk.pos("body", 0.0, (0, 0, 0))
    atk.pos("body", 0.22, (0, 2.2, -2.5))
    atk.pos("body", 0.55, (0, 0, 0))
    atk.rot("leg_fl", 0.0, (0, 0, 0))
    atk.rot("leg_fl", 0.22, (-50, 0, 0))
    atk.rot("leg_fl", 0.55, (0, 0, 0))
    atk.rot("leg_fr", 0.0, (0, 0, 0))
    atk.rot("leg_fr", 0.22, (-50, 0, 0))
    atk.rot("leg_fr", 0.55, (0, 0, 0))

    death = m.anim("death", 0.6, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.6, (0, 0, 90))
    death.pos("body", 0.0, (0, 0, 0))
    death.pos("body", 0.6, (0, -3.5, 0))

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 2. GALLITO DE LAS ROCAS (gallito_rocas.bbmodel)
# =============================================================================
def build_gallito_rocas():
    m = BBModelBuilder("gallito_rocas", "gallito_rocas", bg_hex="#471C14")
    a = m.atlas

    RD_O = hx("#6E1A0E"); RD_S = hx("#B82B16"); RD_B = hx("#E83E1E"); RD_L = hx("#FF6833"); RD_H = hx("#FF9B5C")
    BK_O = hx("#1A1B22"); BK_S = hx("#242630"); BK_B = hx("#303340"); BK_L = hx("#444859")
    GR_B = hx("#A6ADB8"); GR_L = hx("#CFD5DE")
    YL_O = hx("#6E4810"); YL_B = hx("#E0A82B"); YL_L = hx("#F7CE59")

    a.alloc("red",      16, 16, tile_feather(RD_O, RD_S, RD_B, RD_L, RD_H))
    a.alloc("crest",    16, 16, tile_feather(RD_S, RD_B, RD_L, RD_H, hx("#FFB87A")))
    a.alloc("black",    14, 14, tile_feather(BK_O, BK_S, BK_B, BK_L, GR_B))
    a.alloc("wing_gr",  12, 12, tile_feather(BK_L, GR_B, GR_L, hx("#E8ECF2"), hx("#F5F7FA")))
    a.alloc("beak",     10, 10, tile_plate(YL_O, YL_B, YL_L, hx("#FCE38D"), hx("#FFF3BF")))
    a.alloc("eye",       8,  8, paint_eye(RD_B, BK_O, hx("#F7D44A"), BK_O, hx("#FAF8F2")))

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 6.2, 0), parent="root")
    m.bone("head", (0, 9.2, -2.4), parent="body")
    m.bone("wing_l", (2.6, 7.6, -0.4), parent="body")
    m.bone("wing_r", (-2.6, 7.6, -0.4), parent="body")
    m.bone("tail", (0, 5.4, 3.0), parent="body")
    m.bone("leg_l", (1.2, 3.2, 0.2), parent="body")
    m.bone("leg_r", (-1.2, 3.2, 0.2), parent="body")

    # Plump scarlet-orange body
    m.cube("body", "torso", (-2.6, 3.6, -3.2), (2.6, 9.2, 3.0), "red")
    m.cube("body", "chest", (-2.2, 4.2, -3.8), (2.2, 8.8, -2.4), "crest")
    m.cube("body", "back", (-2.1, 4.8, 2.2), (2.1, 8.8, 3.4), "red")

    # Head + iconic fan-shaped semicircular Andean crest arching over the beak!
    m.cube("head", "cranium", (-2.1, 8.6, -4.6), (2.1, 12.2, -0.4), "red")
    m.cube("head", "crest_mid", (-0.8, 11.4, -5.6), (0.8, 14.8, -0.4), "crest")
    m.cube("head", "crest_front", (-0.75, 10.6, -6.6), (0.75, 13.8, -4.6), "crest", rot=(14, 0, 0), origin=(0, 12.0, -5.2))
    m.cube("head", "crest_back", (-0.85, 11.2, -1.2), (0.85, 14.2, 1.0), "crest", rot=(-16, 0, 0), origin=(0, 12.2, -0.8))
    m.cube("head", "crest_l", (0.7, 11.8, -4.8), (1.3, 14.0, -1.0), "red", rot=(0, 0, 14), origin=(0.9, 12.2, -3.0))
    m.cube("head", "crest_r", (-1.3, 11.8, -4.8), (-0.7, 14.0, -1.0), "red", rot=(0, 0, -14), origin=(-0.9, 12.2, -3.0))
    m.cube("head", "beak", (-0.7, 9.4, -6.5), (0.7, 10.8, -4.4), "beak")
    m.cube("head", "eye_l", (1.8, 10.1, -3.9), (2.3, 11.1, -2.9), "eye")
    m.cube("head", "eye_r", (-2.3, 10.1, -3.9), (-1.8, 11.1, -2.9), "eye")

    # Contrasting charcoal-black wings with pale silver-grey secondary edge!
    for side, sx in (("l", 1), ("r", -1)):
        wb = f"wing_{side}"
        x0, x1 = sorted((sx * 2.5, sx * 3.8))
        m.cube(wb, f"w{side}_main", (x0, 4.4, -2.2), (x1, 8.6, 2.8), "black")
        px0, px1 = sorted((sx * 2.6, sx * 3.95))
        m.cube(wb, f"w{side}_band", (px0, 5.2, 1.6), (px1, 8.2, 4.2), "wing_gr")
        fx0, fx1 = sorted((sx * 2.7, sx * 3.7))
        m.cube(wb, f"w{side}_tip", (fx0, 4.2, 3.2), (fx1, 6.8, 5.4), "black")

    # Short black tail with slight orange base
    m.cube("tail", "tail_base", (-2.0, 4.6, 2.8), (2.0, 6.2, 5.2), "red", rot=(-14, 0, 0), origin=(0, 5.4, 3.0))
    m.cube("tail", "tail_fan", (-2.2, 4.4, 4.8), (2.2, 5.8, 8.4), "black", rot=(-18, 0, 0), origin=(0, 5.4, 3.0))

    # Golden legs
    for side, cx in (("l", 1.2), ("r", -1.2)):
        bn = f"leg_{side}"
        m.cube(bn, f"{bn}_s", (cx - 0.45, 0.8, -0.3), (cx + 0.45, 3.8, 0.6), "beak")
        m.cube(bn, f"{bn}_f", (cx - 0.75, 0.0, -1.4), (cx + 0.75, 0.9, 0.8), "beak")

    idle = m.anim("idle", 2.0, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.0, (0, 0.25, 0))
    idle.pos("body", 2.0, (0, 0, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 0.6, (6, 18, 0))
    idle.rot("head", 1.4, (4, -18, 0))
    idle.rot("head", 2.0, (0, 0, 0))

    walk = m.anim("walk", 0.36, "loop")
    walk.rot("wing_l", 0.0, (0, 0,  65))
    walk.rot("wing_l", 0.18, (0, 0, -25))
    walk.rot("wing_l", 0.36, (0, 0,  65))
    walk.rot("wing_r", 0.0, (0, 0, -65))
    walk.rot("wing_r", 0.18, (0, 0,  25))
    walk.rot("wing_r", 0.36, (0, 0, -65))
    walk.pos("body", 0.0, (0, 0, 0))
    walk.pos("body", 0.18, (0, 0.9, 0))
    walk.pos("body", 0.36, (0, 0, 0))

    atk = m.anim("attack", 0.6, "once")
    atk.rot("wing_l", 0.0, (0, 0, 0))
    atk.rot("wing_l", 0.3, (0, 0, 72))
    atk.rot("wing_l", 0.6, (0, 0, 0))
    atk.rot("wing_r", 0.0, (0, 0, 0))
    atk.rot("wing_r", 0.3, (0, 0, -72))
    atk.rot("wing_r", 0.6, (0, 0, 0))
    atk.rot("head", 0.0, (0, 0, 0))
    atk.rot("head", 0.3, (18, 0, 0))
    atk.rot("head", 0.6, (0, 0, 0))

    death = m.anim("death", 0.5, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.5, (0, 0, 90))

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 3. OTORONGO / JAGUAR (otorongo.bbmodel)
# =============================================================================
def build_otorongo():
    m = BBModelBuilder("otorongo", "otorongo", bg_hex="#473014")
    a = m.atlas

    G_O = hx("#4A2E0D"); G_S = hx("#9C6822"); G_B = hx("#D4943A"); G_L = hx("#EBB454"); G_H = hx("#F7D488")
    SP = hx("#231B1A"); CORE = hx("#8F5A1B")
    CR_B = hx("#F0E4CC"); CR_S = hx("#C9B89A"); CR_L = hx("#F8F2E6")
    NS_B = hx("#B86E66")

    a.alloc("coat",   16, 16, tile_rosettes(G_O, G_S, G_B, G_L, SP, CORE))
    a.alloc("coat_h", 16, 16, tile_fur(G_O, G_S, G_B, G_L, G_H))
    a.alloc("belly",  14, 14, tile_fur(G_S, CR_S, CR_B, CR_L, CR_L))
    a.alloc("spot",   10, 10, tile_plate(hx("#191414"), SP, hx("#362B28"), G_S, G_B))
    a.alloc("muzzle", 10, 10, paint_muzzle(CR_B, NS_B, SP, CR_L))
    a.alloc("eye",     8,  8, paint_eye(G_B, SP, hx("#8EC93C"), SP, CR_L))

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 12.2, 0), parent="root")
    m.bone("head", (0, 14.5, -10.8), parent="body")
    m.bone("jaw", (0, 11.4, -12.6), parent="head")
    m.bone("ear_l", (3.2, 17.6, -11.8), parent="head")
    m.bone("ear_r", (-3.2, 17.6, -11.8), parent="head")
    m.bone("tail_a", (0, 13.8, 10.6), parent="body")
    m.bone("tail_b", (0, 12.4, 17.6), parent="tail_a")
    m.bone("leg_fl", (3.4, 10.0, -7.2), parent="body")
    m.bone("leg_fr", (-3.4, 10.0, -7.2), parent="body")
    m.bone("leg_bl", (3.5, 10.4, 7.2), parent="body")
    m.bone("leg_br", (-3.5, 10.4, 7.2), parent="body")

    # Massive muscular Amazonian jaguar body
    m.cube("body", "chest", (-4.8, 8.2, -10.6), (4.8, 16.4, -2.0), "coat")
    m.cube("body", "waist", (-4.2, 8.8, -2.4), (4.2, 15.8, 4.8), "coat")
    m.cube("body", "haunch", (-4.7, 8.6, 4.4), (4.7, 16.2, 10.8), "coat")
    m.cube("body", "belly", (-3.9, 7.6, -8.8), (3.9, 9.2, 8.2), "belly")
    m.cube("body", "shoulders", (-5.1, 13.0, -9.8), (5.1, 17.0, -4.2), "coat")
    m.cube("body", "neck", (-3.6, 11.2, -12.6), (3.6, 16.8, -9.0), "coat", rot=(8, 0, 0), origin=(0, 13.8, -10.2))

    # Broad powerful jaguar skull + hinged jaw
    m.cube("head", "cranium", (-4.1, 11.8, -16.2), (4.1, 17.8, -10.4), "coat")
    m.cube("head", "cheek_l", (3.4, 11.8, -15.4), (4.8, 14.8, -11.4), "coat_h")
    m.cube("head", "cheek_r", (-4.8, 11.8, -15.4), (-3.4, 14.8, -11.4), "coat_h")
    m.cube("head", "muzzle", (-2.5, 12.2, -18.8), (2.5, 15.2, -15.6), "belly", face_tiles={"north": ("muzzle", False)})
    m.cube("jaw", "lower_jaw", (-2.1, 10.6, -18.2), (2.1, 12.2, -12.6), "belly")
    m.cube("jaw", "fang_l", (1.2, 11.6, -17.8), (1.7, 12.8, -17.2), "belly")
    m.cube("jaw", "fang_r", (-1.7, 11.6, -17.8), (-1.2, 12.8, -17.2), "belly")
    m.cube("head", "eye_l", (3.3, 14.8, -15.6), (4.3, 16.2, -14.0), "eye")
    m.cube("head", "eye_r", (-4.3, 14.8, -15.6), (-3.3, 16.2, -14.0), "eye")
    m.cube("ear_l", "ear_l", (2.4, 17.2, -12.8), (4.3, 19.6, -11.0), "spot")
    m.cube("ear_r", "ear_r", (-4.3, 17.2, -12.8), (-2.4, 19.6, -11.0), "spot")

    # Ringed jaguar tail
    m.cube("tail_a", "tail_1", (-1.5, 12.2, 10.2), (1.5, 15.0, 17.8), "coat", rot=(-14, 0, 0), origin=(0, 13.8, 10.6))
    m.cube("tail_b", "tail_2", (-1.4, 11.2, 17.2), (1.4, 13.8, 22.8), "spot", rot=(10, 0, 0), origin=(0, 12.4, 17.6))

    # Stocky muscular legs
    for lname, cx, cz, hw in (
        ("leg_fl", 3.4, -7.2, 1.85), ("leg_fr", -3.4, -7.2, 1.85),
        ("leg_bl", 3.5,  7.2, 2.0),  ("leg_br", -3.5,  7.2, 2.0),
    ):
        m.cube(lname, f"{lname}_up", (cx - hw, 5.4, cz - 2.1), (cx + hw, 11.2, cz + 2.1), "coat")
        m.cube(lname, f"{lname}_lo", (cx - 1.5, 1.4, cz - 1.6), (cx + 1.5, 6.0, cz + 1.6), "coat_h")
        m.cube(lname, f"{lname}_paw", (cx - 1.8, 0.0, cz - 2.6), (cx + 1.8, 1.7, cz + 1.6), "spot")

    idle = m.anim("idle", 2.4, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.2, (0, -0.35, 0))
    idle.pos("body", 2.4, (0, 0, 0))
    idle.rot("tail_a", 0.0, (0, -12, 0))
    idle.rot("tail_a", 1.2, (0, 12, 0))
    idle.rot("tail_a", 2.4, (0, -12, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 1.2, (4, -6, 0))
    idle.rot("head", 2.4, (0, 0, 0))

    walk = m.anim("walk", 0.8, "loop")
    for t, a1, a2, by in ((0.0, 26, -26, 0.0), (0.2, 0, 0, 0.6), (0.4, -26, 26, 0.0), (0.6, 0, 0, 0.6), (0.8, 26, -26, 0.0)):
        walk.rot("leg_fl", t, (a1, 0, 0))
        walk.rot("leg_br", t, (a1, 0, 0))
        walk.rot("leg_fr", t, (a2, 0, 0))
        walk.rot("leg_bl", t, (a2, 0, 0))
        walk.pos("body", t, (0, by, 0))

    atk = m.anim("attack", 0.56, "once")
    atk.rot("body", 0.0, (0, 0, 0))
    atk.rot("body", 0.16, (-16, 0, 0))
    atk.rot("body", 0.34, (12, 0, 0))
    atk.rot("body", 0.56, (0, 0, 0))
    atk.rot("jaw", 0.0, (0, 0, 0))
    atk.rot("jaw", 0.2, (-28, 0, 0))
    atk.rot("jaw", 0.56, (0, 0, 0))
    atk.pos("body", 0.0, (0, 0, 0))
    atk.pos("body", 0.22, (0, 2.0, -3.0))
    atk.pos("body", 0.56, (0, 0, 0))

    death = m.anim("death", 0.65, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.65, (0, 0, 90))
    death.pos("body", 0.0, (0, 0, 0))
    death.pos("body", 0.65, (0, -4.0, 0))

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 4. DELFÍN ROSADO / BUFEO (delfin_rosado.bbmodel)
# =============================================================================
def build_delfin_rosado():
    m = BBModelBuilder("delfin_rosado", "delfin_rosado", bg_hex="#7D4959")
    a = m.atlas

    PK_O = hx("#8C4E62"); PK_S = hx("#C97991"); PK_B = hx("#E89BAE"); PK_L = hx("#F5BAC8"); PK_H = hx("#FCE0E7")
    PL_B = hx("#F7D4DD"); PL_L = hx("#FCEDF1")
    DK_O = hx("#2B2028")

    a.alloc("pink",    16, 16, tile_skin_organic(PK_S, PK_B, PK_L, PK_H))
    a.alloc("pink_dk", 16, 16, tile_skin_organic(hx("#AE6278"), PK_S, PK_B, PK_L))
    a.alloc("belly",   14, 14, tile_skin_organic(PK_L, PL_B, PL_L, hx("#FFF5F7")))
    a.alloc("eye",      8,  8, paint_eye(PK_B, DK_O, hx("#3B2830"), DK_O, PL_L))

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 6.0, 0), parent="root")
    m.bone("head", (0, 6.2, -9.0), parent="body")
    m.bone("fin_l", (4.4, 4.6, -3.5), parent="body")
    m.bone("fin_r", (-4.4, 4.6, -3.5), parent="body")
    m.bone("tail_mid", (0, 6.0, 9.0), parent="body")
    m.bone("tail_fluke", (0, 6.0, 17.6), parent="tail_mid")

    # Plump flexible river dolphin torso + low dorsal ridge (NO tall ocean fin!)
    m.cube("body", "torso", (-4.6, 2.2, -8.8), (4.6, 9.8, 9.2), "pink",
           face_tiles={"up": ("pink_dk", False), "down": ("belly", False)})
    m.cube("body", "dorsal_ridge", (-1.1, 9.4, -2.5), (1.1, 11.2, 6.5), "pink_dk", rot=(-6, 0, 0), origin=(0, 9.6, 2.0))
    m.cube("body", "belly_pad", (-3.8, 1.5, -7.2), (3.8, 2.8, 7.6), "belly")

    # Iconic pronounced rounded melon forehead + LONG slender rostrum snout!
    m.cube("head", "melon", (-4.0, 2.8, -14.2), (4.0, 10.6, -8.4), "pink")
    m.cube("head", "rostrum_base", (-1.6, 3.6, -18.8), (1.6, 6.0, -13.6), "pink_dk")
    m.cube("head", "rostrum_tip", (-1.1, 3.8, -23.0), (1.1, 5.4, -18.4), "pink")
    m.cube("head", "eye_l", (3.6, 5.8, -13.4), (4.25, 6.9, -12.2), "eye")
    m.cube("head", "eye_r", (-4.25, 5.8, -13.4), (-3.6, 6.9, -12.2), "eye")

    # Broad Amazon river dolphin paddle pectoral flippers
    for side, sx in (("l", 1), ("r", -1)):
        fb = f"fin_{side}"
        x0, x1 = sorted((sx * 4.2, sx * 10.4))
        m.cube(fb, f"{fb}_a", (x0, 3.8, -5.0), (x1, 5.0, 1.6), "pink_dk", rot=(0, sx * -18, sx * -14), origin=(sx * 4.4, 4.6, -3.5))

    # Articulated tail peduncle + broad fluke
    m.cube("tail_mid", "peduncle", (-3.0, 3.4, 8.6), (3.0, 8.6, 17.8), "pink",
           face_tiles={"up": ("pink_dk", False), "down": ("belly", False)})
    m.cube("tail_mid", "tail_ridge", (-0.8, 8.2, 8.8), (0.8, 9.6, 15.6), "pink_dk")
    m.cube("tail_fluke", "fluke_l", (0.2, 5.3, 17.2), (8.2, 6.5, 22.8), "pink_dk", rot=(0, -18, 0), origin=(0, 6.0, 17.6))
    m.cube("tail_fluke", "fluke_r", (-8.2, 5.3, 17.2), (-0.2, 6.5, 22.8), "pink_dk", rot=(0, 18, 0), origin=(0, 6.0, 17.6))

    idle = m.anim("idle", 2.0, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.0, (0, 0.8, 0))
    idle.pos("body", 2.0, (0, 0, 0))
    idle.rot("tail_mid", 0.0, (6, 0, 0))
    idle.rot("tail_mid", 1.0, (-6, 0, 0))
    idle.rot("tail_mid", 2.0, (6, 0, 0))
    idle.rot("tail_fluke", 0.0, (8, 0, 0))
    idle.rot("tail_fluke", 1.0, (-8, 0, 0))
    idle.rot("tail_fluke", 2.0, (8, 0, 0))

    walk = m.anim("walk", 0.8, "loop")
    for t, tm, tf, bp in (
        (0.0,  18,  22, -0.5),
        (0.2,   0, -12,  0.6),
        (0.4, -18, -22,  0.8),
        (0.6,   0,  12, -0.2),
        (0.8,  18,  22, -0.5),
    ):
        walk.rot("tail_mid", t, (tm, 0, 0))
        walk.rot("tail_fluke", t, (tf, 0, 0))
        walk.pos("body", t, (0, bp, 0))
        walk.rot("body", t, (-tm * 0.25, 0, 0))

    atk = m.anim("attack", 0.7, "once")
    atk.rot("head", 0.0, (0, 0, 0))
    atk.rot("head", 0.25, (-22, 0, 0))
    atk.rot("head", 0.5, (16, 0, 0))
    atk.rot("head", 0.7, (0, 0, 0))
    atk.rot("fin_l", 0.0, (0, 0, 0))
    atk.rot("fin_l", 0.35, (0, 0, -28))
    atk.rot("fin_l", 0.7, (0, 0, 0))
    atk.rot("fin_r", 0.0, (0, 0, 0))
    atk.rot("fin_r", 0.35, (0, 0, 28))
    atk.rot("fin_r", 0.7, (0, 0, 0))

    death = m.anim("death", 0.6, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.6, (0, 0, 175))

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 5. ANACONDA GIGANTE (anaconda.bbmodel)
# =============================================================================
def build_anaconda():
    m = BBModelBuilder("anaconda", "anaconda", bg_hex="#232E19")
    a = m.atlas

    GR_O = hx("#1E2916"); GR_S = hx("#354724"); GR_B = hx("#4A5E32"); GR_L = hx("#657E42")
    BL_B = hx("#242B1E"); YL_B = hx("#B8A44B"); BLY = hx("#9C9662")
    TNG = hx("#C9343E")

    a.alloc("scales",  16, 16, tile_anaconda_scales(GR_O, GR_S, GR_B, GR_L, BL_B, YL_B))
    a.alloc("head_sc", 14, 14, tile_scales(GR_O, GR_S, GR_B, GR_L, YL_B))
    a.alloc("belly",   12, 12, tile_belly_scutes(hx("#7E7850"), BLY, hx("#C9C28E")))
    a.alloc("tongue",   8,  8, tile_plate(hx("#6E1A20"), hx("#9C242E"), TNG, hx("#F05B65"), hx("#F05B65")))
    a.alloc("eye",      8,  8, paint_eye(GR_B, BL_B, hx("#E0B838"), BL_B, hx("#FAF5D2")))

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 3.0, -8.0), parent="root")
    m.bone("head", (0, 3.4, -14.0), parent="body")
    m.bone("jaw", (0, 2.0, -14.6), parent="head")
    m.bone("seg_1", (0, 3.0, -4.0), parent="body")
    m.bone("seg_2", (0, 3.0,  7.0), parent="seg_1")
    m.bone("seg_3", (0, 2.8, 18.0), parent="seg_2")
    m.bone("seg_4", (0, 2.5, 29.0), parent="seg_3")
    m.bone("seg_5", (0, 2.0, 39.0), parent="seg_4")
    m.bone("tail_tip", (0, 1.5, 48.0), parent="seg_5")

    # Thick menacing collar & sculpted broad viper head
    m.cube("body", "collar", (-3.8, 0.2, -14.0), (3.8, 5.8, -3.5), "scales",
           face_tiles={"down": ("belly", False)})
    m.cube("head", "cranium", (-4.2, 1.2, -21.0), (4.2, 5.8, -13.6), "head_sc")
    m.cube("head", "snout", (-3.0, 1.6, -24.2), (3.0, 4.6, -20.6), "head_sc")
    m.cube("head", "eye_l", (3.6, 3.6, -20.6), (4.5, 5.0, -19.0), "eye")
    m.cube("head", "eye_r", (-4.5, 3.6, -20.6), (-3.6, 5.0, -19.0), "eye")
    m.cube("jaw", "lower_jaw", (-3.2, 0.4, -23.6), (3.2, 1.8, -14.2), "belly")
    m.cube("jaw", "tongue_stem", (-0.35, 1.7, -27.2), (0.35, 2.2, -22.6), "tongue")
    m.cube("jaw", "tongue_l", (0.2, 1.7, -29.0), (0.8, 2.2, -26.8), "tongue", rot=(0, 24, 0), origin=(0, 2.0, -27.0))
    m.cube("jaw", "tongue_r", (-0.8, 1.7, -29.0), (-0.2, 2.2, -26.8), "tongue", rot=(0, -24, 0), origin=(0, 2.0, -27.0))

    # 6 Tapered articulated serpentine body segments (~4.5 blocks total length!)
    m.cube("seg_1", "s1", (-4.0, 0.0, -4.0), (4.0, 6.2,  7.4), "scales", face_tiles={"down": ("belly", False)})
    m.cube("seg_2", "s2", (-4.3, 0.0,  6.8), (4.3, 6.4, 18.4), "scales", face_tiles={"down": ("belly", False)})
    m.cube("seg_3", "s3", (-3.8, 0.0, 17.8), (3.8, 5.8, 29.4), "scales", face_tiles={"down": ("belly", False)})
    m.cube("seg_4", "s4", (-3.1, 0.0, 28.8), (3.1, 5.0, 39.4), "scales", face_tiles={"down": ("belly", False)})
    m.cube("seg_5", "s5", (-2.2, 0.0, 38.8), (2.2, 3.8, 48.4), "scales", face_tiles={"down": ("belly", False)})
    m.cube("tail_tip", "st", (-1.3, 0.0, 47.8), (1.3, 2.6, 56.5), "scales", face_tiles={"down": ("belly", False)})

    # Smooth S-curve animations
    idle = m.anim("idle", 2.4, "loop")
    for t, k in ((0.0, 1.0), (1.2, -1.0), (2.4, 1.0)):
        idle.rot("seg_1", t, (0, 16 * k, 0))
        idle.rot("seg_2", t, (0, -28 * k, 0))
        idle.rot("seg_3", t, (0, 30 * k, 0))
        idle.rot("seg_4", t, (0, -28 * k, 0))
        idle.rot("seg_5", t, (0, 20 * k, 0))
        idle.rot("tail_tip", t, (0, -14 * k, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 1.2, (-4, 8, 0))
    idle.rot("head", 2.4, (0, 0, 0))

    walk = m.anim("walk", 0.9, "loop")
    for t, s1, s2, s3, s4, s5, tt in (
        (0.00,  22, -32,  32, -30,  24, -18),
        (0.225,  0,  22, -32,  32, -24,  18),
        (0.45, -22,  32, -32,  30, -24,  18),
        (0.675,  0, -22,  32, -32,  24, -18),
        (0.90,  22, -32,  32, -30,  24, -18),
    ):
        walk.rot("seg_1", t, (0, s1, 0))
        walk.rot("seg_2", t, (0, s2, 0))
        walk.rot("seg_3", t, (0, s3, 0))
        walk.rot("seg_4", t, (0, s4, 0))
        walk.rot("seg_5", t, (0, s5, 0))
        walk.rot("tail_tip", t, (0, tt, 0))
        walk.rot("head", t, (0, -s1 * 0.5, 0))

    atk = m.anim("attack", 0.55, "once")
    atk.rot("body", 0.0, (0, 0, 0))
    atk.rot("body", 0.16, (-14, 0, 0))
    atk.rot("body", 0.34, (6, 0, 0))
    atk.rot("body", 0.55, (0, 0, 0))
    atk.pos("body", 0.0, (0, 0, 0))
    atk.pos("body", 0.3, (0, 1.4, -4.5))
    atk.pos("body", 0.55, (0, 0, 0))
    atk.rot("jaw", 0.0, (0, 0, 0))
    atk.rot("jaw", 0.24, (-40, 0, 0))
    atk.rot("jaw", 0.55, (0, 0, 0))

    death = m.anim("death", 0.65, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.65, (0, 0, 175))

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 6. PINGÜINO DE HUMBOLDT (pinguino_humboldt.bbmodel)
# =============================================================================
def build_pinguino_humboldt():
    m = BBModelBuilder("pinguino_humboldt", "pinguino_humboldt", bg_hex="#232833")
    a = m.atlas

    BK_O = hx("#181B22"); BK_S = hx("#222630"); BK_B = hx("#2E3340"); BK_L = hx("#43495A")
    WH_O = hx("#A6AEC0"); WH_S = hx("#D1D6E0"); WH_B = hx("#EBEEF5"); WH_L = hx("#F7F9FC")
    PK_B = hx("#D9828C"); FT_B = hx("#403E47")

    a.alloc("black", 14, 14, tile_feather(BK_O, BK_S, BK_B, BK_L, BK_L))
    a.alloc("white", 14, 14, tile_feather(WH_O, WH_S, WH_B, WH_L, WH_L))
    a.alloc("pink",   8,  8, tile_skin_organic(hx("#B86B74"), PK_B, hx("#EDABB3"), hx("#F5C8CE")))
    a.alloc("beak",  10, 10, tile_plate(BK_O, BK_S, hx("#3D3A42"), WH_O, WH_S))
    a.alloc("foot",   8,  8, tile_skin_organic(hx("#2C2A33"), FT_B, hx("#5A5766"), hx("#6E6B7A")))
    a.alloc("eye",    8,  8, paint_eye(WH_B, BK_O, hx("#3B2D26"), BK_O, WH_L))

    # Signature black horseshoe chest band painted cleanly with soft feather shading!
    def paint_chest_band(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=WH_B)
        # Subtle feather texture across white belly
        for x in range(w):
            for y in range(h):
                hv = _hash2(x, y, 19)
                if hv < 34:
                    d.point((x0 + x, y0 + y), fill=WH_S)
                elif hv > 224:
                    d.point((x0 + x, y0 + y), fill=WH_L)
        # Smooth inverted U / horseshoe band across upper chest and down flanks
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + 4], fill=BK_B)
        d.rectangle([x0 + 1, y0 + 3, x0 + 3, y0 + h - 2], fill=BK_B)
        d.rectangle([x0 + w - 4, y0 + 3, x0 + w - 2, y0 + h - 2], fill=BK_B)
        # Subtle darker center of band for depth
        d.line([(x0 + 3, y0 + 3), (x0 + w - 4, y0 + 3)], fill=BK_S)
        d.line([(x0 + 2, y0 + 4), (x0 + 2, y0 + h - 3)], fill=BK_S)
        d.line([(x0 + w - 3, y0 + 4), (x0 + w - 3, y0 + h - 3)], fill=BK_S)
    a.alloc("chest", 16, 16, paint_chest_band)

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 7.2, 0), parent="root")
    m.bone("head", (0, 12.6, -0.4), parent="body")
    m.bone("flipper_l", (3.8, 11.4, 0.0), parent="body")
    m.bone("flipper_r", (-3.8, 11.4, 0.0), parent="body")
    m.bone("foot_l", (1.8, 1.2, 0.0), parent="body")
    m.bone("foot_r", (-1.8, 1.2, 0.0), parent="body")

    # Upright plump coastal penguin torso with horseshoe chest band!
    m.cube("body", "torso", (-3.8, 1.6, -3.2), (3.8, 12.4, 3.2), "black",
           face_tiles={"north": ("chest", False)})
    m.cube("body", "tail", (-2.0, 1.6, 2.8), (2.0, 3.6, 4.8), "black", rot=(18, 0, 0), origin=(0, 2.6, 3.0))

    # Head with white brow band + pink beak-base patch
    m.cube("head", "cranium", (-3.1, 12.2, -3.1), (3.1, 17.4, 3.0), "black")
    m.cube("head", "face_white", (-2.9, 12.2, -3.25), (2.9, 15.8, -2.5), "white")
    m.cube("head", "brow_l", (2.6, 14.0, -3.15), (3.25, 16.0, 0.8), "white")
    m.cube("head", "brow_r", (-3.25, 14.0, -3.15), (-2.6, 16.0, 0.8), "white")
    m.cube("head", "cheek_pink_l", (0.7, 13.0, -3.9), (2.2, 14.4, -2.9), "pink")
    m.cube("head", "cheek_pink_r", (-2.2, 13.0, -3.9), (-0.7, 14.4, -2.9), "pink")
    m.cube("head", "beak", (-1.0, 13.0, -6.2), (1.0, 14.4, -3.2), "beak")
    m.cube("head", "eye_l", (2.2, 14.6, -3.3), (3.25, 15.7, -2.2), "eye")
    m.cube("head", "eye_r", (-3.25, 14.6, -3.3), (-2.2, 15.7, -2.2), "eye")

    # Flat paddle flippers
    for side, sx in (("l", 1), ("r", -1)):
        fb = f"flipper_{side}"
        x0, x1 = sorted((sx * 3.7, sx * 4.9))
        m.cube(fb, f"{fb}_b", (x0, 3.2, -1.6), (x1, 11.6, 1.8), "black", rot=(0, 0, sx * -10), origin=(sx * 3.8, 11.4, 0.0))

    # Webbed feet
    m.cube("foot_l", "fl", (0.6, 0.0, -2.6), (2.9, 1.3, 1.2), "foot")
    m.cube("foot_r", "fr", (-2.9, 0.0, -2.6), (-0.6, 1.3, 1.2), "foot")

    idle = m.anim("idle", 2.0, "loop")
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 0.7, (0, 18, 0))
    idle.rot("head", 1.4, (0, -18, 0))
    idle.rot("head", 2.0, (0, 0, 0))
    idle.rot("flipper_l", 0.0, (0, 0, -6))
    idle.rot("flipper_l", 1.0, (0, 0, -16))
    idle.rot("flipper_l", 2.0, (0, 0, -6))
    idle.rot("flipper_r", 0.0, (0, 0, 6))
    idle.rot("flipper_r", 1.0, (0, 0, 16))
    idle.rot("flipper_r", 2.0, (0, 0, 6))

    # Cute clumsy side-to-side coastal waddle
    walk = m.anim("walk", 0.64, "loop")
    walk.rot("body", 0.0, (0, 0, 10))
    walk.rot("body", 0.32, (0, 0, -10))
    walk.rot("body", 0.64, (0, 0, 10))
    walk.rot("foot_l", 0.0, (-22, 0, 0))
    walk.rot("foot_l", 0.32, (22, 0, 0))
    walk.rot("foot_l", 0.64, (-22, 0, 0))
    walk.rot("foot_r", 0.0, (22, 0, 0))
    walk.rot("foot_r", 0.32, (-22, 0, 0))
    walk.rot("foot_r", 0.64, (22, 0, 0))
    walk.rot("flipper_l", 0.0, (0, 0, -24))
    walk.rot("flipper_r", 0.0, (0, 0, 24))

    # 'attack' doubles as fast torpedo underwater swim animation (belly-down forward dive!)
    atk = m.anim("attack", 0.9, "once")
    atk.rot("body", 0.0, (-78, 0, 0))
    atk.rot("body", 0.9, (-78, 0, 0))
    atk.rot("head", 0.0, (64, 0, 0))
    atk.rot("head", 0.9, (64, 0, 0))
    atk.rot("flipper_l", 0.0, (0, 0, -45))
    atk.rot("flipper_l", 0.22, (0, 0, -105))
    atk.rot("flipper_l", 0.45, (0, 0, -45))
    atk.rot("flipper_l", 0.68, (0, 0, -105))
    atk.rot("flipper_l", 0.9, (0, 0, -45))
    atk.rot("flipper_r", 0.0, (0, 0, 45))
    atk.rot("flipper_r", 0.22, (0, 0, 105))
    atk.rot("flipper_r", 0.45, (0, 0, 45))
    atk.rot("flipper_r", 0.68, (0, 0, 105))
    atk.rot("flipper_r", 0.9, (0, 0, 45))

    death = m.anim("death", 0.55, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.55, (0, 0, 90))

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 7. LOBO MARINO (lobo_marino.bbmodel)
# =============================================================================
def build_lobo_marino():
    m = BBModelBuilder("lobo_marino", "lobo_marino", bg_hex="#2E2018")
    a = m.atlas

    # Clear warm Peruvian sea lion palette (ZERO #000000!)
    BR_O = hx("#4A3426"); BR_S = hx("#6E4E38"); BR_B = hx("#856046"); BR_L = hx("#9B7356"); BR_H = hx("#B0876A")
    MN_S = hx("#8A613E"); MN_B = hx("#A67851"); MN_L = hx("#BF8E64"); MN_H = hx("#D1A47B")
    FL_S = hx("#382A22"); FL_B = hx("#4A382E"); FL_L = hx("#614B3E"); FL_H = hx("#755B4C")
    DK_O = hx("#221C1B"); WH_B = hx("#E0D7CC")

    a.alloc("coat",  16, 16, tile_fur(BR_O, BR_S, BR_B, BR_L, BR_H))
    a.alloc("mane",  16, 16, tile_fur(BR_S, MN_S, MN_B, MN_L, MN_H))
    a.alloc("dark",  12, 12, tile_skin_organic(FL_S, FL_B, FL_L, FL_H))
    a.alloc("muzzle", 10, 10, paint_muzzle(BR_L, DK_O, DK_O, WH_B))
    a.alloc("eye",    8,  8, paint_eye(BR_B, DK_O, hx("#36261E"), DK_O, WH_B))

    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 6.4, 0), parent="root")
    m.bone("neck", (0, 9.2, -6.5), parent="body")
    m.bone("head", (0, 14.0, -9.8), parent="neck")
    m.bone("flipper_l", (5.8, 4.2, -5.2), parent="body")
    m.bone("flipper_r", (-5.8, 4.2, -5.2), parent="body")
    m.bone("rear_body", (0, 4.4, 7.2), parent="body")
    m.bone("tail_l", (2.4, 2.2, 16.2), parent="rear_body")
    m.bone("tail_r", (-2.4, 2.2, 16.2), parent="rear_body")

    # Smooth bulky sea lion torso + thick golden-brown bull mane
    m.cube("body", "chest", (-6.0, 1.0, -8.4), (6.0, 10.6, 3.8), "coat")
    m.cube("body", "mid", (-5.3, 1.0, 3.0), (5.3, 9.4, 8.0), "coat")
    m.cube("body", "mane_chest", (-6.4, 2.4, -9.0), (6.4, 11.4, -2.6), "mane")
    m.cube("body", "mane_back", (-5.6, 8.8, -8.0), (5.6, 12.2, -1.2), "mane")

    # Raised proud forward-arched neck & sea lion head with tiny external ears
    m.cube("neck", "neck_mane", (-4.7, 7.0, -11.4), (4.7, 14.8, -5.2), "mane", rot=(-14, 0, 0), origin=(0, 9.2, -6.5))
    m.cube("head", "cranium", (-3.5, 12.2, -13.6), (3.5, 17.4, -7.8), "coat")
    m.cube("head", "snout", (-2.3, 12.4, -17.5), (2.3, 15.4, -13.2), "coat", face_tiles={"north": ("muzzle", False)})
    m.cube("head", "ear_l", (3.1, 15.2, -10.8), (4.1, 16.6, -9.4), "dark")
    m.cube("head", "ear_r", (-4.1, 15.2, -10.8), (-3.1, 16.6, -9.4), "dark")
    m.cube("head", "eye_l", (2.9, 14.4, -13.0), (3.75, 15.6, -11.6), "eye")
    m.cube("head", "eye_r", (-3.75, 14.4, -13.0), (-2.9, 15.6, -11.6), "eye")

    # Long front paddle flippers
    for side, sx in (("l", 1), ("r", -1)):
        fb = f"flipper_{side}"
        x0, x1 = sorted((sx * 5.6, sx * 12.2))
        m.cube(fb, f"{fb}_arm", (x0, 0.2, -7.2), (x1, 3.0, -2.0), "dark", rot=(0, sx * -18, sx * -10), origin=(sx * 5.8, 2.2, -5.2))
        fx0, fx1 = sorted((sx * 10.6, sx * 14.6))
        m.cube(fb, f"{fb}_tip", (fx0, 0.0, -6.2), (fx1, 1.8, -1.6), "dark", rot=(0, sx * -28, 0), origin=(sx * 11.2, 1.0, -4.0))

    # Articulated rear torso & twin hind flippers
    m.cube("rear_body", "rear", (-4.6, 0.9, 7.0), (4.6, 8.2, 16.8), "coat")
    m.cube("tail_l", "tl", (0.6, 0.4, 16.0), (4.6, 2.6, 23.6), "dark", rot=(0, 16, 0), origin=(2.4, 2.2, 16.2))
    m.cube("tail_r", "tr", (-4.6, 0.4, 16.0), (-0.6, 2.6, 23.6), "dark", rot=(0, -16, 0), origin=(-2.4, 2.2, 16.2))

    idle = m.anim("idle", 2.4, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.2, (0, 0.4, 0))
    idle.pos("body", 2.4, (0, 0, 0))
    idle.rot("neck", 0.0, (0, 0, 0))
    idle.rot("neck", 1.2, (-8, 6, 0))
    idle.rot("neck", 2.4, (0, 0, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 1.2, (-10, -8, 0))
    idle.rot("head", 2.4, (0, 0, 0))

    walk = m.anim("walk", 0.9, "loop")
    for t, fl, rb in ((0.0, 20, 14), (0.45, -20, -14), (0.9, 20, 14)):
        walk.rot("flipper_l", t, (0, fl, 0))
        walk.rot("flipper_r", t, (0, -fl, 0))
        walk.rot("rear_body", t, (0, rb, 0))
        walk.rot("body", t, (0, -rb * 0.35, 0))

    atk = m.anim("attack", 0.56, "once")
    atk.rot("neck", 0.0, (0, 0, 0))
    atk.rot("neck", 0.22, (26, 0, 0))
    atk.rot("neck", 0.56, (0, 0, 0))
    atk.pos("body", 0.0, (0, 0, 0))
    atk.pos("body", 0.22, (0, 0.8, -3.0))
    atk.pos("body", 0.56, (0, 0, 0))

    death = m.anim("death", 0.65, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.65, (0, 0, 90))

    return m.export(["idle", "walk", "attack", "death"])


if __name__ == "__main__":
    build_puma_andino()
    build_gallito_rocas()
    build_otorongo()
    build_delfin_rosado()
    build_anaconda()
    build_pinguino_humboldt()
    build_lobo_marino()
