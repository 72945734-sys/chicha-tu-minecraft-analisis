#!/usr/bin/env python3
"""
Chicha tu Minecraft — Esqueleto Chamo (BetterModel 3.8.0 / Blockbench 5.0)

Upgrades chamo_skeleton from the flat 4-stripe prototype into a crisp Vanilla+
128x128 RGBA model (Generic Model `free`, binary alpha {0,255}, ZERO #000000):
  - Classic shaded Vanilla+ skeleton skull (eye sockets, nasal cavity, pixel teeth)
  - Articulated bone ribcage torso, spine, pelvis, arms & legs
  - Orange/dark baseball cap with forward visor
  - Detailed insulated orange Rappi delivery backpack (lid seam, straps, silver
    reflective band, crisp white smile/moustache emblem)
  - Gunmetal `ctm:fierro` pistol in the right hand
  - Animations: idle, walk, attack, death (exact BetterModel names)
"""

from PIL import ImageDraw
from bbmodel_kit import BBModelBuilder, hx, tile_cloth, tile_plate


def _hash2(x: int, y: int, seed: int = 0) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def paint_bone(c_shd, c_bas, c_lit):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        for x in range(w):
            for y in range(h):
                hv = _hash2(x, y, 13)
                if y == 0 or (x == 0 and hv > 90):
                    d.point((x0 + x, y0 + y), fill=c_lit)
                elif y == h - 1 or (x == w - 1 and hv > 90):
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif hv < 36:
                    d.point((x0 + x, y0 + y), fill=c_shd)
                elif hv > 224:
                    d.point((x0 + x, y0 + y), fill=c_lit)
    return fn


def paint_skull_face(c_shd, c_bas, c_lit, c_cav):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        paint_bone(c_shd, c_bas, c_lit)(d, x0, y0, w, h)
        # Subtle cheek/jaw shadow
        d.rectangle([x0, y0 + h - 4, x0 + 2, y0 + h - 1], fill=c_shd)
        d.rectangle([x0 + w - 3, y0 + h - 4, x0 + w - 1, y0 + h - 1], fill=c_shd)
        # Classic Vanilla+ eye sockets
        d.rectangle([x0 + 2, y0 + 6, x0 + 5, y0 + 9], fill=c_cav)
        d.rectangle([x0 + 10, y0 + 6, x0 + 13, y0 + 9], fill=c_cav)
        # Small nose cavity
        d.rectangle([x0 + 7, y0 + 9, x0 + 8, y0 + 10], fill=c_cav)
        # Wide grimacing jaw & teeth separators
        d.rectangle([x0 + 3, y0 + 12, x0 + 12, y0 + 13], fill=c_cav)
        for tx in (5, 7, 9, 11):
            d.point((x0 + tx, y0 + 12), fill=c_bas)
    return fn


def paint_ribcage(c_shd, c_bas, c_lit, c_cav):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_cav)
        # Center sternum & horizontal ribs
        d.rectangle([x0 + w // 2 - 1, y0 + 1, x0 + w // 2, y0 + h - 4], fill=c_bas)
        for ry in (1, 4, 7, 10):
            d.rectangle([x0 + 1, y0 + ry, x0 + w - 2, y0 + ry + 1], fill=c_bas)
            d.line([(x0 + 1, y0 + ry), (x0 + w - 2, y0 + ry)], fill=c_lit)
        # Pelvis bar
        d.rectangle([x0 + 1, y0 + h - 3, x0 + w - 2, y0 + h - 1], fill=c_shd)
        d.line([(x0 + 2, y0 + h - 3), (x0 + w - 3, y0 + h - 3)], fill=c_bas)
    return fn


def paint_rappi_back(c_out, c_shd, c_bas, c_lit, c_hi, c_ref, c_str):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        # Top insulated flap & dark zipper seam
        d.rectangle([x0, y0, x0 + w - 1, y0 + 3], fill=c_lit)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_hi)
        d.line([(x0, y0 + 4), (x0 + w - 1, y0 + 4)], fill=c_out)
        # Subtle side shading & lower trim
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_shd)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        d.rectangle([x0, y0 + h - 2, x0 + w - 1, y0 + h - 1], fill=c_out)
        # Crisp white moustache/smile delivery emblem in center
        cx, cy = x0 + w // 2, y0 + 8
        d.line([(cx - 4, cy + 1), (cx - 1, cy - 1)], fill=c_ref)
        d.line([(cx + 1, cy - 1), (cx + 4, cy + 1)], fill=c_ref)
        d.point((cx, cy), fill=c_ref)
        d.line([(cx - 3, cy + 1), (cx + 3, cy + 1)], fill=c_ref)
        # Silver reflective safety strip near bottom
        d.rectangle([x0 + 1, y0 + h - 4, x0 + w - 2, y0 + h - 3], fill=c_ref)
        # Side dark nylon reinforcement corners
        d.rectangle([x0 + 1, y0 + 5, x0 + 2, y0 + 6], fill=c_str)
        d.rectangle([x0 + w - 3, y0 + 5, x0 + w - 2, y0 + 6], fill=c_str)
    return fn


def paint_rappi_side(c_out, c_shd, c_bas, c_lit, c_ref, c_str):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 3], fill=c_lit)
        d.line([(x0, y0 + 4), (x0 + w - 1, y0 + 4)], fill=c_out)
        d.rectangle([x0 + w // 2 - 1, y0 + 5, x0 + w // 2, y0 + h - 3], fill=c_str)
        d.rectangle([x0 + 1, y0 + h - 4, x0 + w - 2, y0 + h - 3], fill=c_ref)
        d.rectangle([x0, y0 + h - 2, x0 + w - 1, y0 + h - 1], fill=c_out)
    return fn


def build_chamo_skeleton():
    m = BBModelBuilder("chamo_skeleton", "chamo_skeleton", bg_hex="#211E24")
    a = m.atlas

    # Palette (ZERO pure #000000!)
    BN_S = hx("#9C968A"); BN_B = hx("#CFCAC0"); BN_L = hx("#E8E4DC")
    CV = hx("#232127")
    OR_O = hx("#8F2E14"); OR_S = hx("#C9441A"); OR_B = hx("#F25C1A"); OR_L = hx("#FF8243"); OR_H = hx("#FFB080")
    RF = hx("#E3E7EE")
    ST_O = hx("#1D1F26"); ST_S = hx("#303540"); ST_B = hx("#474E5C"); ST_L = hx("#697285"); ST_H = hx("#98A2B5")
    GR_O = hx("#1C1A1F"); GR_S = hx("#2E2A33"); GR_B = hx("#423D47"); GR_L = hx("#5C5563")
    CP_O = hx("#22252E"); CP_S = hx("#313644"); CP_B = hx("#444B5E"); CP_L = hx("#5F6880")

    a.alloc("bone",       16, 16, paint_bone(BN_S, BN_B, BN_L))
    a.alloc("skull",      16, 16, paint_skull_face(BN_S, BN_B, BN_L, CV))
    a.alloc("ribs",       16, 16, paint_ribcage(BN_S, BN_B, BN_L, CV))
    a.alloc("rappi_back", 16, 16, paint_rappi_back(OR_O, OR_S, OR_B, OR_L, OR_H, RF, GR_S))
    a.alloc("rappi_side", 16, 16, paint_rappi_side(OR_O, OR_S, OR_B, OR_L, RF, GR_S))
    a.alloc("rappi_lid",  16, 16, tile_cloth(OR_O, OR_S, OR_B, OR_L, border_col=OR_H))
    a.alloc("strap",      10, 10, tile_cloth(GR_O, GR_S, GR_B, GR_L))
    a.alloc("cap",        16, 16, tile_cloth(CP_O, CP_S, CP_B, CP_L, border_col=OR_B))
    a.alloc("cap_visor",  12, 12, tile_plate(OR_O, OR_S, OR_B, OR_L, OR_H))
    a.alloc("gun_metal",  12, 12, tile_plate(ST_O, ST_S, ST_B, ST_L, ST_H))
    a.alloc("gun_grip",   10, 10, tile_cloth(GR_O, GR_S, GR_B, GR_L))

    # Standard skeleton bone hierarchy
    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 12, 0), parent="root")
    m.bone("head", (0, 24, 0), parent="body")
    m.bone("arm_r", (-5, 22, 0), parent="body")
    m.bone("arm_l", (5, 22, 0), parent="body")
    m.bone("leg_r", (-2, 12, 0), parent="body")
    m.bone("leg_l", (2, 12, 0), parent="body")

    # Skeleton torso + dark backpack shoulder straps + detailed insulated Rappi bag
    m.cube("body", "torso", (-4.0, 12.0, -2.0), (4.0, 24.0, 2.0), "bone",
           face_tiles={"north": ("ribs", False), "south": ("ribs", False)})
    m.cube("body", "strap_l", (2.1, 14.0, -2.35), (3.5, 24.2, 2.35), "strap")
    m.cube("body", "strap_r", (-3.5, 14.0, -2.35), (-2.1, 24.2, 2.35), "strap")
    m.cube("body", "strap_chest", (-2.2, 18.6, -2.4), (2.2, 19.6, -1.9), "strap")
    # Insulated delivery backpack with lid overhang
    m.cube("body", "rappi_bag", (-5.4, 13.0, 2.2), (5.4, 24.8, 10.2), "rappi_side",
           face_tiles={"south": ("rappi_back", False), "up": ("rappi_lid", False), "down": ("strap", False)})
    m.cube("body", "rappi_lid", (-5.7, 23.0, 2.0), (5.7, 25.4, 10.5), "rappi_lid")

    # Skull + street-style cap (navy crown + orange visor & badge!)
    m.cube("head", "head", (-4.0, 24.0, -4.0), (4.0, 32.0, 4.0), "bone",
           face_tiles={"north": ("skull", False)})
    m.cube("head", "cap_crown", (-4.3, 29.8, -4.3), (4.3, 32.8, 4.3), "cap")
    m.cube("head", "cap_visor", (-4.1, 29.5, -7.2), (4.1, 30.6, -4.0), "cap_visor")
    m.cube("head", "cap_btn", (-0.8, 32.6, -0.8), (0.8, 33.4, 0.8), "cap_visor")

    # Left & Right arms + sculpted gunmetal `ctm:fierro` pistol
    m.cube("arm_l", "arm_l", (4.0, 12.0, -1.0), (6.0, 24.0, 1.0), "bone")
    m.cube("arm_r", "arm_r", (-6.0, 12.0, -1.0), (-4.0, 24.0, 1.0), "bone")
    # Fierro pistol held aiming forward (-Z)
    m.cube("arm_r", "fierro_grip", (-5.55, 11.4, -2.5), (-4.45, 14.2, -0.8), "gun_grip",
           rot=(16, 0, 0), origin=(-5.0, 13.8, -1.6))
    m.cube("arm_r", "fierro_frame", (-5.65, 13.8, -6.2), (-4.35, 15.2, -1.0), "gun_metal")
    m.cube("arm_r", "fierro_slide", (-5.7, 15.1, -6.8), (-4.3, 16.3, -0.9), "gun_metal")
    m.cube("arm_r", "fierro_muzzle", (-5.45, 15.2, -7.6), (-4.55, 16.1, -6.7), "gun_metal")

    # Legs
    m.cube("leg_r", "leg_r", (-3.0, 0.0, -1.0), (-1.0, 12.0, 1.0), "bone")
    m.cube("leg_l", "leg_l", (1.0, 0.0, -1.0), (3.0, 12.0, 1.0), "bone")

    # Exact BetterModel animations: idle, walk, attack, death
    idle = m.anim("idle", 1.8, "loop")
    idle.rot("arm_r", 0.0, (-76, 0, 0))
    idle.rot("arm_r", 0.9, (-73, 0, 0))
    idle.rot("arm_r", 1.8, (-76, 0, 0))
    idle.rot("arm_l", 0.0, (0, 0, -4))
    idle.rot("arm_l", 0.9, (4, 0, -6))
    idle.rot("arm_l", 1.8, (0, 0, -4))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 0.9, (2, 6, 0))
    idle.rot("head", 1.8, (0, 0, 0))

    walk = m.anim("walk", 0.8, "loop")
    for t, lr, ll, al, by in (
        (0.0,  24, -24, -18, 0.0),
        (0.2,   0,   0,   0, 0.5),
        (0.4, -24,  24,  18, 0.0),
        (0.6,   0,   0,   0, 0.5),
        (0.8,  24, -24, -18, 0.0),
    ):
        walk.rot("leg_r", t, (lr, 0, 0))
        walk.rot("leg_l", t, (ll, 0, 0))
        walk.rot("arm_l", t, (al, 0, -4))
        walk.rot("arm_r", t, (-76, 0, 0))
        walk.pos("body", t, (0, by, 0))

    attack = m.anim("attack", 0.42, "once")
    attack.rot("arm_r", 0.0, (-84, 0, 0))
    attack.rot("arm_r", 0.14, (-104, 0, 0))
    attack.rot("arm_r", 0.42, (-84, 0, 0))
    attack.rot("head", 0.0, (0, 0, 0))
    attack.rot("head", 0.14, (-5, 0, 0))
    attack.rot("head", 0.42, (0, 0, 0))

    death = m.anim("death", 0.6, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.6, (0, 0, 90))
    death.pos("body", 0.0, (0, 0, 0))
    death.pos("body", 0.6, (0, -4.0, 0))

    return m.export(["idle", "walk", "attack", "death"])


if __name__ == "__main__":
    build_chamo_skeleton()
