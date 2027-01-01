#!/usr/bin/env python3
"""
Chicha tu Minecraft — Wave 2 Mini-Bosses Sculptor (BetterModel 3.8.0)

Generates master & production .bbmodel files (Blockbench 5.0 `free`, dual 128x128
default + native `_e` emissive textures, 0 #000000, 100% binary alpha) faithful to
the official concept sheets in assets-source/08_JEFES_Y_MOBS/:
  1. Chullachaqui        (chullachaqui.bbmodel)  — idle, walk, attack, death
  2. Supay de Azufre     (supay_nether.bbmodel)  — idle, walk, attack, death
  3. Centinela del Vacío (void_sentinel.bbmodel) — idle, walk, attack, death
"""

import math
from PIL import ImageDraw
from bbmodel_kit import (
    BBModelBuilder,
    hx,
    tile_cloth,
    tile_crystal,
    tile_plate,
    tile_wood,
)


def _xpair(a: float, b: float):
    return (min(a, b), max(a, b))


# =============================================================================
# 1. CHULLACHAQUI (chullachaqui.bbmodel)
# =============================================================================
def build_chullachaqui():
    m = BBModelBuilder("chullachaqui", "jefe_chullachaqui", bg_hex="#1A1510")
    a, ae = m.atlas, m.atlas_e

    # Palette from jefe_chullachaqui/reference.png (Zero #000000!)
    BRK_O = hx("#1E140D"); BRK_S = hx("#362417"); BRK_B = hx("#523724"); BRK_L = hx("#6E4B32"); BRK_H = hx("#8A6244")
    MOS_O = hx("#132110"); MOS_S = hx("#223B1B"); MOS_B = hx("#345926"); MOS_L = hx("#4B7A33"); MOS_H = hx("#6CA143")
    ROPE_O = hx("#2B1A0E"); ROPE_S = hx("#59371E"); ROPE_B = hx("#8A5831"); ROPE_L = hx("#B37846")
    WRP_O = hx("#171514"); WRP_S = hx("#262220"); WRP_B = hx("#36312E"); WRP_L = hx("#4A443F")
    JAD_O = hx("#0A3B2D"); JAD_S = hx("#126E52"); JAD_B = hx("#1FB582"); JAD_L = hx("#4CE8AE"); JAD_H = hx("#9EFFD8"); JAD_W = hx("#E4FFF5")

    # Main atlas tiles
    a.alloc("bark",      16, 16, tile_wood(BRK_O, BRK_S, BRK_B, BRK_L))
    a.alloc("bark_dk",   16, 16, tile_wood(BRK_O, hx("#261910"), BRK_S, BRK_B))
    a.alloc("skin_wood", 16, 16, tile_plate(BRK_O, BRK_S, hx("#5E3E29"), BRK_L, BRK_H))
    a.alloc("wrap",      16, 16, tile_plate(WRP_O, WRP_S, WRP_B, WRP_L, WRP_L))
    a.alloc("rope",      16, 16, tile_cloth(ROPE_O, ROPE_S, ROPE_B, ROPE_L))

    def paint_moss(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=MOS_B)
        for dy in range(h):
            for dx in range(w):
                v = (dx * 7 + dy * 13) % 11
                if v in (0, 1):
                    d.point((x0 + dx, y0 + dy), fill=MOS_S)
                elif v in (2, 3):
                    d.point((x0 + dx, y0 + dy), fill=MOS_L)
                elif v == 4 and dy < h - 3:
                    d.point((x0 + dx, y0 + dy), fill=MOS_H)
                elif dy >= h - 3 and (dx + dy) % 2 == 0:
                    d.point((x0 + dx, y0 + dy), fill=BRK_S)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=MOS_L)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=MOS_O)

    def paint_moss_bark(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_wood(BRK_O, BRK_S, BRK_B, BRK_L)(d, x0, y0, w, h)
        for dy in range(h):
            for dx in range(w):
                if (dx * 5 + dy * 9) % 7 < 3:
                    col = MOS_L if (dx + dy) % 2 == 0 else MOS_B
                    d.point((x0 + dx, y0 + dy), fill=col)

    def paint_leaf(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=MOS_L)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=MOS_H)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=MOS_S)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=MOS_O)

    # Bespoke 16x18 Carved Wooden Totem Mask Face!
    def paint_mask_face(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_wood(BRK_O, BRK_S, BRK_B, BRK_L)(d, x0, y0, w, h)
        # Carved dark border
        d.rectangle([x0, y0, x0 + w - 1, y0 + 1], fill=BRK_S)
        # Carved angled furrowed brows
        d.rectangle([x0 + 1, y0 + 4, x0 + 6, y0 + 5], fill=BRK_L)
        d.rectangle([x0 + 9, y0 + 4, x0 + 14, y0 + 5], fill=BRK_L)
        d.rectangle([x0 + 5, y0 + 5, x0 + 6, y0 + 6], fill=BRK_O)
        d.rectangle([x0 + 9, y0 + 5, x0 + 10, y0 + 6], fill=BRK_O)
        # Deep hollow eye sockets
        d.rectangle([x0 + 2, y0 + 6, x0 + 6, y0 + 9], fill=BRK_O)
        d.rectangle([x0 + 9, y0 + 6, x0 + 13, y0 + 9], fill=BRK_O)
        # Jade eyes (also on emissive cubes)
        d.rectangle([x0 + 3, y0 + 7, x0 + 5, y0 + 8], fill=JAD_L)
        d.rectangle([x0 + 10, y0 + 7, x0 + 12, y0 + 8], fill=JAD_L)
        # Carved cheek ridges
        d.line([(x0 + 1, y0 + 10), (x0 + 5, y0 + 10)], fill=BRK_O)
        d.line([(x0 + 10, y0 + 10), (x0 + 14, y0 + 10)], fill=BRK_O)
        # Wide mischievous carved wooden totem grin!
        d.rectangle([x0 + 3, y0 + 12, x0 + 12, y0 + 14], fill=BRK_O)
        d.rectangle([x0 + 4, y0 + 12, x0 + 11, y0 + 13], fill=BRK_S)
        d.point((x0 + 3, y0 + 11), fill=BRK_O)
        d.point((x0 + 12, y0 + 11), fill=BRK_O)
        # Chin carving
        d.rectangle([x0 + 5, y0 + 15, x0 + 10, y0 + 17], fill=BRK_S)

    a.alloc("moss",      16, 16, paint_moss)
    a.alloc("moss_bark", 16, 16, paint_moss_bark)
    a.alloc("leaf",      8,  8,  paint_leaf)
    a.alloc("mask_face", 16, 18, paint_mask_face)

    # Emissive `_e` atlas tiles (Jade eyes, forehead/chin runes, staff emerald!)
    ae.alloc("jade_eye",  8,  8,  tile_crystal(JAD_B, JAD_B, JAD_L, JAD_H, JAD_W, JAD_W))
    ae.alloc("jade_gem",  16, 16, tile_crystal(JAD_S, JAD_B, JAD_L, JAD_H, JAD_W, JAD_W))
    ae.alloc("jade_rune", 8,  8,  tile_crystal(JAD_B, JAD_L, JAD_H, JAD_W, JAD_W, JAD_W))

    # ---- BONE HIERARCHY (Front = -Z, Right = +X [Staff + Humanoid Leg], Left = -X [Root Leg]) ----
    m.bone("root",      (0, 0, 0))
    m.bone("body",      (0, 13, 0),      "root")
    m.bone("torso",     (0, 13, 0),      "body")
    m.bone("cape",      (0, 24.5, 3.4),  "torso")
    m.bone("h_head",    (0, 25.5, 0),    "torso")
    m.bone("tag_name",  (0, 42.5, 0),    "torso")
    m.bone("right_arm", (6.5, 23.5, 0),  "torso")
    m.bone("staff",     (9.2, 16.0, -5.2), "right_arm")
    m.bone("left_arm",  (-6.5, 23.5, 0), "torso")
    m.bone("right_leg", (3.2, 13.0, 0),  "root")
    m.bone("left_leg",  (-3.2, 13.0, 0), "root")

    # ---- TORSO + MOSSY SHOULDER MANTLE + BRAIDED ROPE BELT + LEAFY SKIRT ----
    m.cube("torso", "chest_wood",    (-4.8, 13.0, -3.0), (4.8, 25.2, 3.0), "moss_bark")
    # Draped thick mossy shoulder mantle / poncho (flared over chest & shoulders!)
    m.cube("torso", "mantle_top",    (-6.6, 21.8, -4.0), (6.6, 25.8, 4.0), "moss")
    m.cube("torso", "mantle_chest",  (-5.8, 18.2, -4.2), (5.8, 22.2, 3.8), "moss")
    # Ragged hanging front mantle strips
    for i, (cx, bot_y, t) in enumerate(((-4.2, 16.4, "moss"), (-1.4, 15.8, "moss_bark"), (1.4, 16.2, "moss_bark"), (4.2, 16.6, "moss"))):
        m.cube("torso", f"mantle_fr_{i}", (cx - 1.3, bot_y, -4.35), (cx + 1.3, 19.2, -3.4), t)
    # Shoulder leafy overhang capes
    for sx, nm in ((1, "r"), (-1, "l")):
        x0, x1 = _xpair(sx * 5.2, sx * 8.6)
        m.cube("torso", f"sh_mantle_{nm}", (x0, 19.2, -3.8), (x1, 25.4, 3.8), "moss",
               rot=(0, 0, sx * -14), origin=(sx * 5.8, 25.0, 0))
        x2, x3 = _xpair(sx * 6.0, sx * 8.2)
        m.cube("torso", f"sh_fringe_{nm}", (x2, 17.6, -3.2), (x3, 20.6, 3.2), "moss_bark",
               rot=(0, 0, sx * -18), origin=(sx * 5.8, 25.0, 0))
    # Braided Rope Belt + Hanging Knot on Mob's Left Front (-X, viewer's right!)
    m.cube("torso", "rope_belt",     (-5.3, 14.2, -3.6), (5.3, 16.0, 3.6), "rope")
    m.cube("torso", "rope_knot",     (-3.6, 13.8, -4.1), (-1.4, 16.3, -3.2), "rope")
    m.cube("torso", "rope_tail1",    (-3.2, 10.4, -4.0), (-1.8, 14.0, -3.3), "rope", rot=(0, 0, -5), origin=(-2.5, 14.0, -3.6))
    # Tattered Leafy Loincloth / Jungle Kilt Flaps
    m.cube("torso", "kilt_mid",      (-3.2, 8.6, -3.6),  (3.2, 14.3, -2.7), "moss_bark")
    m.cube("torso", "kilt_r",        (2.4, 9.8, -3.5),   (5.2, 14.3, 2.8),  "moss")
    m.cube("torso", "kilt_l",        (-5.2, 9.6, -3.5),  (-2.4, 14.3, 2.8), "moss")
    m.cube("torso", "kilt_back",     (-4.6, 8.8, 2.7),   (4.6, 14.3, 3.6),  "moss")

    # ---- RAGGED MOSSY BACK CAPE (flared cleanly backward with negative X rotation!) ----
    m.cube("cape", "cape_upper",     (-6.2, 16.0, 3.2),  (6.2, 24.8, 4.5),  "moss", rot=(-12, 0, 0), origin=(0, 24.5, 3.4))
    m.cube("cape", "cape_mid",       (-5.6, 10.2, 3.4),  (5.6, 16.8, 4.6),  "moss", rot=(-15, 0, 0), origin=(0, 24.5, 3.4))
    m.cube("cape", "cape_tatter_r",  (1.4, 6.2, 3.5),    (5.0, 11.2, 4.5),  "moss_bark", rot=(-17, 0, 0), origin=(0, 24.5, 3.4))
    m.cube("cape", "cape_tatter_m",  (-1.8, 5.2, 3.6),   (1.8, 11.0, 4.6),  "moss", rot=(-18, 0, 0), origin=(0, 24.5, 3.4))
    m.cube("cape", "cape_tatter_l",  (-5.0, 6.6, 3.5),   (-1.4, 11.2, 4.5), "moss_bark", rot=(-17, 0, 0), origin=(0, 24.5, 3.4))

    # ---- HEAD: CARVED WOODEN TOTEM MASK + GLOWING JADE EYES/RUNES + LEAFY TWIGS ----
    m.cube("h_head", "head_block",   (-4.8, 25.5, -4.6), (4.8, 35.8, 4.6),  "bark",
           face_tiles={"north": ("mask_face", False)})
    # 3D Mask Rim & Carved Nose/Brows/Cheeks (gives deep sculptural relief in side profile!)
    m.cube("h_head", "mask_nose",    (-0.9, 29.0, -5.8), (0.9, 32.0, -4.4), "bark")
    m.cube("h_head", "mask_brow_r",  (0.6, 32.2, -5.4),  (4.4, 33.4, -4.4), "bark", rot=(0, 0, -10), origin=(2.5, 32.8, -4.8))
    m.cube("h_head", "mask_brow_l",  (-4.4, 32.2, -5.4), (-0.6, 33.4, -4.4),"bark", rot=(0, 0, 10), origin=(-2.5, 32.8, -4.8))
    m.cube("h_head", "mask_chin",    (-3.2, 24.8, -5.2), (3.2, 27.2, -4.2), "bark_dk")
    m.cube("h_head", "mask_cheek_r", (3.6, 26.8, -5.1),  (5.1, 31.8, -3.8), "bark")
    m.cube("h_head", "mask_cheek_l", (-5.1, 26.8, -5.1), (-3.6, 31.8, -3.8),"bark")
    # Glowing Jade Eyes + Forehead & Chin Jade Runes (`_e`)!
    m.cube("h_head", "eye_r",        (1.3, 30.2, -4.9),  (3.2, 31.6, -4.55), "jade_eye", emissive=True)
    m.cube("h_head", "eye_l",        (-3.2, 30.2, -4.9), (-1.3, 31.6, -4.55),"jade_eye", emissive=True)
    m.cube("h_head", "rune_fore_t",  (-0.6, 34.1, -4.95),(0.6, 35.1, -4.55), "jade_rune", emissive=True)
    m.cube("h_head", "rune_fore_b",  (-0.4, 32.9, -4.95),(0.7, 33.8, -4.55), "jade_rune", emissive=True)
    m.cube("h_head", "rune_chin",    (-0.7, 25.3, -5.35),(0.7, 26.6, -5.05), "jade_rune", emissive=True)
    # 6 Sprouting Leafy Crown Twigs (iconic reference silhouette!)
    twigs = [
        ("twig_top_r",  (2.4, 35.2, -1.8), (3.4, 39.8, -0.8), (6, 0, -24),  (2.9, 35.5, -1.3), True),
        ("twig_top_l",  (-3.6, 35.2, -1.2),(-2.6, 39.4, -0.2),(-4, 0, 26),  (-3.1, 35.5, -0.7), True),
        ("twig_ear_r",  (4.4, 33.4, -2.6), (8.2, 34.4, -1.6), (0, 0, 24),   (4.6, 33.9, -2.1), True),
        ("twig_ear_l",  (-8.2, 33.4, -2.4),(-4.4, 34.4, -1.4),(0, 0, -22),  (-4.6, 33.9, -1.9), True),
        ("twig_crown_r",(0.8, 35.2, -3.2), (1.8, 38.6, -2.2), (12, 0, -14), (1.3, 35.5, -2.7), False),
        ("twig_crown_l",(-2.2, 35.2, 1.4), (-1.2, 38.4, 2.4), (-14, 0, 16), (-1.7, 35.5, 1.9), False),
    ]
    for nm, p0, p1, rot, orig, has_leaf in twigs:
        m.cube("h_head", nm, p0, p1, "bark_dk", rot=rot, origin=orig)
        if has_leaf:
            lx0 = (p0[0] + p1[0]) * 0.5 - 0.9
            ly0 = p1[1] - 1.2
            lz0 = (p0[2] + p1[2]) * 0.5 - 0.7
            m.cube("h_head", f"{nm}_leaf", (lx0, ly0, lz0), (lx0 + 1.8, ly0 + 1.4, lz0 + 1.4), "leaf", rot=rot, origin=orig)
    # Moss tufts on top of crown
    m.cube("h_head", "crown_moss_1", (-3.8, 35.6, -2.8), (-1.2, 36.8, 0.2), "moss")
    m.cube("h_head", "crown_moss_2", (0.6, 35.6, 0.4),   (3.4, 36.9, 3.2),  "moss")

    # ---- RIGHT ARM (+X, Extended slightly forward gripping Gnarled Jade Staff!) ----
    m.cube("right_arm", "r_upper_arm", (5.2, 17.5, -2.2), (8.2, 23.8, 1.0),  "skin_wood", rot=(24, 0, -6), origin=(6.5, 23.5, 0))
    m.cube("right_arm", "r_forearm",   (6.4, 14.5, -5.8), (9.4, 18.8, -1.8), "skin_wood", rot=(12, 0, -6), origin=(7.8, 17.5, -2.5))
    m.cube("right_arm", "r_bracer",    (6.2, 15.0, -5.2), (9.6, 17.6, -2.2), "moss",      rot=(12, 0, -6), origin=(7.8, 17.5, -2.5))
    m.cube("right_arm", "r_hand",      (7.4, 14.2, -6.8), (10.6, 17.4, -3.6),"skin_wood")

    # ---- GNARLED WOODEN STAFF + FACETED GLOWING JADE CRYSTAL (`_e`) ----
    # Built as a subtly undulating organic gnarly branch (overlapping smoothly, 0 gaps!)
    m.cube("staff", "st_seg1",      (8.4, 1.4, -6.0),  (9.8, 8.2, -4.6),   "bark",    rot=(4, 0, -5),  origin=(9.1, 4.8, -5.3))
    m.cube("staff", "st_seg2",      (8.5, 7.6, -6.2),  (9.9, 15.2, -4.8),  "bark",    rot=(-5, 0, 4),  origin=(9.2, 11.4, -5.5))
    m.cube("staff", "st_seg3",      (8.4, 14.6, -6.1), (9.9, 22.8, -4.6),  "bark",    rot=(4, 0, -4),  origin=(9.1, 18.7, -5.3))
    m.cube("staff", "st_seg4",      (8.5, 22.0, -6.4), (10.0, 29.8, -4.9), "bark",    rot=(-6, 0, 5),  origin=(9.2, 25.9, -5.6))
    # Forked upper claw twigs cradling the glowing jade crystal!
    m.cube("staff", "st_fork_r",    (9.4, 28.8, -6.2), (10.6, 33.4, -5.0), "bark_dk", rot=(0, 0, -16), origin=(9.6, 29.0, -5.6))
    m.cube("staff", "st_fork_l",    (7.6, 28.8, -6.2), (8.8, 32.8, -5.0),  "bark_dk", rot=(0, 0, 18),  origin=(8.6, 29.0, -5.6))
    m.cube("staff", "st_twig_s",    (9.6, 24.4, -6.2), (11.4, 25.4, -5.2), "bark_dk", rot=(0, 0, 32),  origin=(9.8, 24.8, -5.7))
    m.cube("staff", "st_leaf_s",    (10.8, 25.2, -6.3),(12.2, 26.4, -5.1), "leaf")
    # Glowing Faceted Jade Emerald Top Crystal + Glowing Jade Butt Tip (`_e`)!
    m.cube("staff", "st_gem_core",  (8.1, 29.8, -6.8), (10.3, 33.8, -4.6), "jade_gem", emissive=True)
    m.cube("staff", "st_gem_tip",   (8.5, 33.6, -6.4), (9.9, 35.0, -5.0),  "jade_gem", emissive=True)
    m.cube("staff", "st_butt_gem",  (8.4, 0.2, -6.1),  (9.8, 2.0, -4.7),   "jade_gem", emissive=True)

    # ---- LEFT ARM (-X, Natural Forest Guardian Pose with Mossy Bracer!) ----
    m.cube("left_arm", "l_upper_arm",  (-8.2, 17.5, -1.6), (-5.2, 23.8, 1.6), "skin_wood", rot=(0, 0, 8), origin=(-6.5, 23.5, 0))
    m.cube("left_arm", "l_forearm",    (-9.0, 13.0, -2.0), (-5.8, 18.0, 1.4), "skin_wood", rot=(8, 0, 6), origin=(-7.2, 17.8, 0))
    m.cube("left_arm", "l_bracer",     (-9.2, 13.4, -2.2), (-5.6, 16.4, 1.6), "moss",      rot=(8, 0, 6), origin=(-7.2, 17.8, 0))
    m.cube("left_arm", "l_hand",       (-9.0, 10.6, -2.6), (-6.0, 13.6, 0.8), "skin_wood")

    # ---- RIGHT LEG (+X, Slender Humanoid Wood Leg with Dark Cloth Shin-Wrap & Sandal!) ----
    m.cube("right_leg", "r_thigh",     (1.5, 6.8, -1.8),  (4.9, 13.2, 1.8),  "skin_wood")
    m.cube("right_leg", "r_shin_wrap", (1.3, 1.8, -2.0),  (5.1, 7.2, 2.0),   "wrap")
    m.cube("right_leg", "r_foot_sole", (1.1, 0.0, -4.4),  (5.3, 1.4, 2.2),   "bark_dk")
    m.cube("right_leg", "r_foot_top",  (1.5, 1.2, -3.8),  (4.9, 2.2, 1.6),   "skin_wood")
    m.cube("right_leg", "r_sandal_st", (1.3, 1.3, -3.0),  (5.1, 2.3, -1.8),  "wrap")

    # ---- LEFT LEG (-X, ICONIC ASYMMETRICAL GNARLED MOSSY TREE-ROOT LEG!) ----
    # Thick twisted bark thigh + braided swirling mossy roots + 3 splayed root toes + twig spurs!
    m.cube("left_leg", "l_root_thigh", (-5.2, 7.2, -2.2), (-1.4, 13.2, 2.2), "moss_bark")
    m.cube("left_leg", "l_root_tw1",   (-5.8, 3.2, -2.8), (-1.8, 8.6, 1.8),  "moss_bark", rot=(-8, 12, -10), origin=(-3.6, 6.0, 0))
    m.cube("left_leg", "l_root_tw2",   (-5.0, 1.6, -1.2), (-1.2, 7.6, 2.8),  "bark",      rot=(10, -10, 8),  origin=(-3.2, 4.6, 0.8))
    # Protruding gnarled bark twigs off the knee/calf (exact match to reference!)
    m.cube("left_leg", "l_root_spur1", (-6.8, 7.2, -2.6), (-4.2, 8.8, -0.8), "bark_dk",   rot=(0, 0, 32),   origin=(-4.8, 8.0, -1.7))
    m.cube("left_leg", "l_root_spur2", (-4.8, 5.4, 1.6),  (-2.8, 7.2, 4.4),  "bark_dk",   rot=(26, 0, 0),   origin=(-3.8, 6.2, 2.0))
    m.cube("left_leg", "l_root_spur3", (-2.0, 8.4, -3.4), (-0.4, 10.6, -1.8),"moss_bark", rot=(-22, 0, -18),origin=(-1.2, 9.2, -2.4))
    # 3 Thick Splayed Mossy Root Toes gripping the ground + Heel Root!
    m.cube("left_leg", "l_toe_in",     (-2.4, 0.0, -5.6), (-0.6, 2.6, -0.6), "moss_bark", rot=(0, -14, 0),  origin=(-1.5, 1.2, -1.0))
    m.cube("left_leg", "l_toe_mid",    (-4.4, 0.0, -6.2), (-2.4, 2.8, -0.4), "moss_bark")
    m.cube("left_leg", "l_toe_out",    (-6.4, 0.0, -5.2), (-4.4, 2.6, -0.4), "moss_bark", rot=(0, 18, 0),   origin=(-5.2, 1.2, -0.8))
    m.cube("left_leg", "l_root_heel",  (-5.4, 0.0, 0.2),  (-1.4, 3.0, 3.8),  "moss_bark")
    # Moss patches creeping up the root foot
    m.cube("left_leg", "l_moss_kn",    (-4.6, 9.2, -2.6), (-2.4, 11.4, -1.6),"moss")

    # ---- ANIMATIONS (idle, walk, attack, death) ----
    # 1. idle (2.4s loop)
    an = m.anim("idle", 2.4, "loop")
    for t, y in ((0.0, 0.0), (1.2, -0.6), (2.4, 0.0)):
        an.pos("body", t, (0, y, 0))
    for t, rx, rz in ((0.0, 0, 0), (0.6, 3, 4), (1.2, 0, 0), (1.8, -2, -4), (2.4, 0, 0)):
        an.rot("h_head", t, (rx, 0, rz))
    for t, rx in ((0.0, 4), (1.2, 12), (2.4, 4)):
        an.rot("cape", t, (rx, 0, 0))
    for t, rx in ((0.0, 0), (1.2, -6), (2.4, 0)):
        an.rot("right_arm", t, (rx, 0, 0))
        an.rot("left_arm", t, (-rx, 0, 0))

    # 2. walk (1.2s loop — iconic asymmetrical limp stride!)
    an = m.anim("walk", 1.2, "loop")
    for t, y, rz in ((0.0, 0.0, -3), (0.3, 1.0, 2), (0.6, -0.5, 5), (0.9, 0.8, 0), (1.2, 0.0, -3)):
        an.pos("body", t, (0, y, 0))
        an.rot("torso", t, (4, 0, rz))
    for t, rl, ll in ((0.0, -24, 20), (0.3, 0, 0), (0.6, 26, -18), (0.9, 0, 0), (1.2, -24, 20)):
        an.rot("right_leg", t, (rl, 0, 0))
        an.rot("left_leg", t, (ll, 0, 0))
        an.rot("right_arm", t, (ll * 0.55, 0, 0))
        an.rot("left_arm", t, (rl * 0.7, 0, 0))
    for t, cx in ((0.0, 12), (0.6, 20), (1.2, 12)):
        an.rot("cape", t, (cx, 0, 0))

    # 3. attack (1.0s once — Staff Root-Slam & Jade Hex!)
    an = m.anim("attack", 1.0, "once")
    for t, ra, st, tr, hd in (
        (0.0,  (0, 0, 0),     (0, 0, 0),   (0, 0, 0),    (0, 0, 0)),
        (0.32, (-72, -12, 8), (-18, 0, 0), (-12, -14, 0),(-10, 10, 0)),
        (0.55, (36, 10, -6),  (28, 0, 0),  (16, 16, 0),  (8, -10, 0)),
        (0.75, (28, 8, -4),   (22, 0, 0),  (12, 10, 0),  (4, -6, 0)),
        (1.0,  (0, 0, 0),     (0, 0, 0),   (0, 0, 0),    (0, 0, 0)),
    ):
        an.rot("right_arm", t, ra)
        an.rot("staff", t, st)
        an.rot("torso", t, tr)
        an.rot("h_head", t, hd)
    for t, la, cp in ((0.0, (0, 0, 0), (4, 0, 0)), (0.32, (-28, 0, -18), (22, 0, 0)), (0.55, (18, 0, 10), (30, 0, 0)), (1.0, (0, 0, 0), (4, 0, 0))):
        an.rot("left_arm", t, la)
        an.rot("cape", t, cp)

    # 4. death (1.4s hold)
    an = m.anim("death", 1.4, "hold")
    for t, py, rx, rz in ((0.0, 0, 0, 0), (0.5, -3.5, 22, 14), (1.0, -9.5, 68, 28), (1.4, -11.5, 84, 34)):
        an.pos("root", t, (0, py, 0), "linear")
        an.rot("root", t, (rx, 0, rz), "linear")
    for t, ra, la in ((0.0, (0, 0, 0), (0, 0, 0)), (0.8, (-25, 0, -45), (15, 0, 40)), (1.4, (-15, 0, -65), (25, 0, 58))):
        an.rot("right_arm", t, ra, "linear")
        an.rot("left_arm", t, la, "linear")

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 2. SUPAY DE AZUFRE (supay_nether.bbmodel)
# =============================================================================
def build_supay_nether():
    m = BBModelBuilder("supay_nether", "jefe_supay_azufre", bg_hex="#1E1418")
    a, ae = m.atlas, m.atlas_e

    # Palette from jefe_supay_azufre/reference.png (Zero #000000!)
    DMN_O = hx("#2E080E"); DMN_S = hx("#5C121B"); DMN_B = hx("#8C1D29"); DMN_L = hx("#B32B38")
    TUN_O = hx("#1A1A22"); TUN_S = hx("#2E313D"); TUN_B = hx("#474C5E"); TUN_L = hx("#636A80"); TUN_H = hx("#858DA6")
    CRM_O = hx("#3B090E"); CRM_S = hx("#6E131B"); CRM_B = hx("#9C1E28"); CRM_L = hx("#BD313C")
    GLD_O = hx("#4A2C10"); GLD_S = hx("#875722"); GLD_B = hx("#C28A3E"); GLD_L = hx("#E3B45F"); GLD_H = hx("#FAD689")
    HRN_O = hx("#2B1A0D"); HRN_S = hx("#57361C"); HRN_B = hx("#87582E"); HRN_L = hx("#B57B43")
    TSK_O = hx("#6E5D40"); TSK_B = hx("#D6C79C"); TSK_L = hx("#F2E8C9")
    SUL_O = hx("#A63A05"); SUL_S = hx("#E36A0B"); SUL_B = hx("#FF9A17"); SUL_L = hx("#FFD038"); SUL_H = hx("#FFF39E"); SUL_W = hx("#FFFFE0")

    # Main atlas tiles
    a.alloc("demon",    16, 16, tile_plate(DMN_O, DMN_S, DMN_B, DMN_L, DMN_L))
    a.alloc("demon_dk", 16, 16, tile_plate(DMN_O, hx("#3D0B12"), DMN_S, DMN_B, DMN_B))
    a.alloc("tun",      16, 16, tile_plate(TUN_O, TUN_S, TUN_B, TUN_L, TUN_H, rivets=True))
    a.alloc("tun_dk",   16, 16, tile_plate(TUN_O, hx("#21232C"), TUN_S, TUN_B, TUN_L))
    a.alloc("tun_gld",  16, 16, tile_plate(TUN_O, TUN_S, TUN_B, TUN_L, TUN_H, trim_top=GLD_L, trim_bot=GLD_B))
    a.alloc("gold",     16, 16, tile_plate(GLD_O, GLD_S, GLD_B, GLD_L, GLD_H))
    a.alloc("crimson",  16, 16, tile_cloth(CRM_O, CRM_S, CRM_B, CRM_L, border_col=GLD_B))
    a.alloc("horn",     16, 16, tile_plate(HRN_O, HRN_S, HRN_B, HRN_L, GLD_B, trim_top=HRN_S))
    a.alloc("tusk",     8,  8,  tile_plate(TSK_O, TSK_B, TSK_B, TSK_L, TSK_L))

    # Bespoke Fierce Crimson Supay Demon Face!
    def paint_supay_face(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=DMN_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 2], fill=DMN_S)
        # Heavy angry dark brows sloping inward
        d.rectangle([x0 + 1, y0 + 3, x0 + 6, y0 + 4], fill=DMN_O)
        d.rectangle([x0 + 9, y0 + 3, x0 + 14, y0 + 4], fill=DMN_O)
        d.rectangle([x0 + 5, y0 + 4, x0 + 6, y0 + 5], fill=DMN_O)
        d.rectangle([x0 + 9, y0 + 4, x0 + 10, y0 + 5], fill=DMN_O)
        # Eye sockets + blazing yellow eyes (also backed by emissive cubes)
        d.rectangle([x0 + 2, y0 + 5, x0 + 6, y0 + 8], fill=DMN_O)
        d.rectangle([x0 + 9, y0 + 5, x0 + 13, y0 + 8], fill=DMN_O)
        d.rectangle([x0 + 2, y0 + 5, x0 + 5, y0 + 7], fill=SUL_L)
        d.rectangle([x0 + 10, y0 + 5, x0 + 13, y0 + 7], fill=SUL_L)
        d.point((x0 + 4, y0 + 6), fill=DMN_O)
        d.point((x0 + 11, y0 + 6), fill=DMN_O)
        # Snarling mouth + clenched ivory teeth
        d.rectangle([x0 + 2, y0 + 10, x0 + 13, y0 + 14], fill=DMN_O)
        d.rectangle([x0 + 4, y0 + 11, x0 + 11, y0 + 12], fill=TSK_L)
        d.rectangle([x0 + 4, y0 + 13, x0 + 11, y0 + 13], fill=TSK_B)
        # Chin gold filigree trim
        d.rectangle([x0 + 5, y0 + 15, x0 + 10, y0 + 15], fill=GLD_B)

    # Bespoke Supay Chestplate front with diamond bezel socket & gold filigree
    def paint_supay_chest(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(TUN_O, TUN_S, TUN_B, TUN_L, TUN_H)(d, x0, y0, w, h)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 1], fill=GLD_B)
        d.rectangle([x0 + 3, y0 + 13, x0 + w - 4, y0 + 14], fill=TUN_O)
        d.rectangle([x0 + 3, y0 + 15, x0 + w - 4, y0 + 16], fill=TUN_L)
        # Diamond dark socket in center for the glowing sulfur core
        cx, cy = x0 + w // 2, y0 + 7
        for dy in range(-5, 6):
            hw = 5 - abs(dy)
            d.line([(cx - hw, cy + dy), (cx + hw, cy + dy)], fill=TUN_O)
        # Gold corner bolts
        for gx, gy in ((x0 + 3, y0 + 2), (x0 + w - 4, y0 + 2), (x0 + 4, y0 + 12), (x0 + w - 5, y0 + 12)):
            d.point((gx, gy), fill=GLD_L)

    # Bespoke Pauldron front (tungsten + stepped gold border + crimson lower band!)
    def paint_supay_pauldron(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(TUN_O, TUN_S, TUN_B, TUN_L, TUN_H)(d, x0, y0, w, h)
        # Crimson lower skirt band
        d.rectangle([x0, y0 + h - 5, x0 + w - 1, y0 + h - 1], fill=CRM_B)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=CRM_O)
        # Stepped gold border separating tungsten and crimson
        d.rectangle([x0, y0 + h - 6, x0 + w - 1, y0 + h - 5], fill=GLD_B)
        d.rectangle([x0 + 4, y0 + h - 8, x0 + w - 5, y0 + h - 6], fill=GLD_L)
        d.rectangle([x0, y0, x0 + 1, y0 + h - 6], fill=GLD_B)

    # Bespoke Molten Cracked Fist tile
    def paint_lava_fist(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(TUN_O, TUN_S, TUN_S, TUN_B, TUN_L)(d, x0, y0, w, h)
        d.line([(x0 + 3, y0 + 2), (x0 + 3, y0 + h - 3)], fill=SUL_B)
        d.line([(x0 + 7, y0 + 4), (x0 + 7, y0 + h - 2)], fill=SUL_L)
        d.line([(x0 + 1, y0 + 6), (x0 + w - 2, y0 + 6)], fill=SUL_B)

    a.alloc("supay_face",     16, 16, paint_supay_face)
    a.alloc("supay_chest",    20, 18, paint_supay_chest)
    a.alloc("supay_pauldron", 16, 16, paint_supay_pauldron)
    a.alloc("lava_fist",      12, 12, paint_lava_fist)

    # Emissive `_e` atlas tiles (Sulfur crystal spires, chest diamond core, demon eyes, molten fist cracks!)
    ae.alloc("sulfur_crys", 16, 16, tile_crystal(SUL_S, SUL_S, SUL_B, SUL_L, SUL_H, SUL_W))
    ae.alloc("sulfur_eye",  8,  8,  tile_crystal(SUL_B, SUL_L, SUL_H, SUL_W, SUL_W, SUL_W))
    def paint_sulfur_core_e(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=SUL_O)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=SUL_S)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=SUL_B)
        d.rectangle([x0 + 3, y0 + 3, x0 + w - 4, y0 + h - 4], fill=SUL_L)
        d.rectangle([x0 + 5, y0 + 5, x0 + w - 6, y0 + h - 6], fill=SUL_H)
        d.rectangle([x0 + 6, y0 + 6, x0 + w - 7, y0 + h - 7], fill=SUL_W)
    ae.alloc("sulfur_core", 16, 16, paint_sulfur_core_e)

    # ---- BONE HIERARCHY (Front = -Z, Right = +X, Up = +Y) ----
    m.bone("root",      (0, 0, 0))
    m.bone("body",      (0, 15, 0),      "root")
    m.bone("torso",     (0, 15, 0),      "body")
    m.bone("h_head",    (0, 29.5, 0),    "torso")
    m.bone("tag_name",  (0, 49.0, 0),    "torso")
    m.bone("right_arm", (9.2, 27.5, 0),  "torso")
    m.bone("left_arm",  (-9.2, 27.5, 0), "torso")
    m.bone("right_leg", (3.8, 15.0, 0),  "root")
    m.bone("left_leg",  (-3.8, 15.0, 0), "root")

    # ---- TORSO (Heavy Tungsten + Crimson + Gold Armor + Diamond Sulfur Core + Back Sulfur Crystals!) ----
    m.cube("torso", "chest_plate",   (-6.8, 15.0, -4.6), (6.8, 29.2, 4.6),  "tun",
           face_tiles={"north": ("supay_chest", False)})
    # Stepped Diamond Molten Sulfur Chest Core (`_e`) protruding from dark bezel!
    m.cube("torso", "core_bezel",    (-3.2, 21.0, -5.4), (3.2, 27.4, -4.4), "tun_dk", rot=(0, 0, 45), origin=(0, 24.2, -4.9))
    m.cube("torso", "core_gem",      (-2.3, 21.9, -6.0), (2.3, 26.5, -4.8), "sulfur_core", emissive=True, rot=(0, 0, 45), origin=(0, 24.2, -5.4))
    # Lower torso glowing sulfur rib vents (`_e`)
    m.cube("torso", "vent_r",        (3.8, 17.6, -4.95), (5.0, 19.8, -4.5), "sulfur_crys", emissive=True)
    m.cube("torso", "vent_l",        (-5.0, 17.6, -4.95),(-3.8, 19.8, -4.5),"sulfur_crys", emissive=True)
    # 3 Jagged Glowing Sulfur Crystal Spires erupting from the BACK (exact side-profile signature!)
    m.cube("torso", "back_crys_t",   (-1.4, 21.8, 4.4),  (1.4, 30.8, 7.2),  "sulfur_crys", emissive=True, rot=(-44, 0, 0),   origin=(0, 22.8, 4.8))
    m.cube("torso", "back_crys_mr",  (1.2, 18.6, 4.6),   (3.6, 26.8, 7.0),  "sulfur_crys", emissive=True, rot=(-62, 10, -14),origin=(2.2, 19.6, 4.8))
    m.cube("torso", "back_crys_ml",  (-3.6, 18.6, 4.6),  (-1.2, 26.8, 7.0), "sulfur_crys", emissive=True, rot=(-62, -10, 14),origin=(-2.2, 19.6, 4.8))
    # Crimson & Gold Belt + Front Ceremonial Loincloth Tabard + Side Tassets
    m.cube("torso", "waist_belt",    (-7.2, 14.0, -5.1), (7.2, 16.4, 5.1),  "crimson")
    m.cube("torso", "waist_trim_t",  (-7.3, 16.0, -5.2), (7.3, 16.7, 5.2),  "gold")
    m.cube("torso", "tabard_front",  (-2.6, 8.2, -5.5),  (2.6, 16.0, -4.3), "crimson")
    m.cube("torso", "tabard_trim",   (-1.8, 9.0, -5.65), (1.8, 15.6, -5.3), "gold")
    m.cube("torso", "tabard_in",     (-1.2, 9.6, -5.75), (1.2, 15.6, -5.45),"crimson")
    m.cube("torso", "tasset_r",      (2.4, 9.2, -5.1),   (7.2, 14.4, 4.8),  "tun_gld")
    m.cube("torso", "tasset_l",      (-7.2, 9.2, -5.1),  (-2.4, 14.4, 4.8), "tun_gld")
    m.cube("torso", "tabard_back",   (-3.6, 9.0, 4.4),   (3.6, 15.4, 5.4),  "crimson")

    # ---- HEAD: FIERCE CRIMSON DEMON + TUSKS + POINTED EARS + GOLD CROWN + CURVED BULL HORNS! ----
    m.cube("h_head", "demon_head",   (-5.0, 29.5, -4.8), (5.0, 38.5, 4.8),  "demon",
           face_tiles={"north": ("supay_face", False)})
    # Glowing yellow-gold eyes (`_e`) + 3D nose + lower jaw & curved ivory tusks!
    m.cube("h_head", "eye_r",        (1.3, 34.4, -5.1),  (3.6, 36.1, -4.75), "sulfur_eye", emissive=True)
    m.cube("h_head", "eye_l",        (-3.6, 34.4, -5.1), (-1.3, 36.1, -4.75),"sulfur_eye", emissive=True)
    m.cube("h_head", "nose_3d",      (-1.2, 32.4, -6.1), (1.2, 34.4, -4.6),  "demon")
    m.cube("h_head", "jaw_3d",       (-4.2, 29.0, -5.6), (4.2, 31.6, -3.6),  "demon_dk")
    m.cube("h_head", "tusk_r",       (2.2, 30.2, -6.2),  (3.8, 33.4, -4.8),  "tusk")
    m.cube("h_head", "tusk_l",       (-3.8, 30.2, -6.2), (-2.2, 33.4, -4.8), "tusk")
    # Pointed Stepped Crimson Demon Ears flaring horizontally!
    for sx, nm in ((1, "r"), (-1, "l")):
        x0, x1 = _xpair(sx * 4.8, sx * 7.2)
        m.cube("h_head", f"ear_base_{nm}", (x0, 33.0, -1.6), (x1, 36.2, 1.4), "demon")
        x2, x3 = _xpair(sx * 6.8, sx * 8.6)
        m.cube("h_head", f"ear_tip_{nm}",  (x2, 34.6, -1.2), (x3, 36.8, 1.0), "demon_dk")
    # Jagged Golden Crown sitting cleanly on the forehead!
    m.cube("h_head", "crown_band",   (-5.4, 37.8, -5.4), (5.4, 39.6, 5.2),  "gold")
    m.cube("h_head", "crown_mid",    (-1.3, 39.4, -5.6), (1.3, 43.2, -3.8), "gold")
    m.cube("h_head", "crown_sp_r1",  (2.0, 39.4, -5.5),  (3.6, 41.8, -4.0), "gold")
    m.cube("h_head", "crown_sp_l1",  (-3.6, 39.4, -5.5), (-2.0, 41.8, -4.0),"gold")
    m.cube("h_head", "crown_sp_r2",  (4.0, 39.4, -4.6),  (5.4, 41.2, -3.2), "gold")
    m.cube("h_head", "crown_sp_l2",  (-5.4, 39.4, -4.6), (-4.0, 41.2, -3.2),"gold")
    # Giant Segmented Curved Bull Horns sweeping outward, upward & backward (deeply overlapped = 0 gaps!)
    for sx, nm in ((1, "r"), (-1, "l")):
        segs = [
            # (cx, cy, cz, sx_w, sy_h, sz_d, rot_x, rot_z)
            (sx * 5.8,  38.2, -0.4, 3.8, 3.6, 3.6, -10, sx * -35),
            (sx * 8.6,  39.6,  0.2, 3.4, 3.5, 3.3, -16, sx * -18),
            (sx * 10.4, 41.8,  1.2, 2.9, 3.4, 2.9, -20, sx * 2),
            (sx * 10.2, 44.4,  2.2, 2.4, 3.2, 2.4, -22, sx * 16),
            (sx * 9.0,  46.6,  3.2, 1.8, 2.8, 1.8, -18, sx * 22),
        ]
        for idx, (cx, cy, cz, w, h, d_sz, rx, rz) in enumerate(segs):
            m.cube(
                "h_head",
                f"horn_{nm}_{idx}",
                (cx - w / 2, cy - h / 2, cz - d_sz / 2),
                (cx + w / 2, cy + h / 2, cz + d_sz / 2),
                "horn",
                rot=(rx, 0, rz),
                origin=(cx, cy, cz),
            )

    # ---- ARMS (Broad Pauldrons + Erupting Sulfur Crystals + Layered Gauntlets + Molten Lava Fists!) ----
    for sx, bone, nm in ((1, "right_arm", "r"), (-1, "left_arm", "l")):
        # Massive Angled Stepped Pauldron
        px0, px1 = _xpair(sx * 6.6, sx * 13.6)
        m.cube(bone, f"pauldron_{nm}", (px0, 23.0, -5.2), (px1, 30.2, 5.2), "supay_pauldron",
               rot=(0, 0, sx * -14), origin=(sx * 9.2, 27.5, 0))
        # 3 Glowing Orange-Yellow Sulfur Crystal Spires erupting from each pauldron (`_e`)!
        cx1 = sx * 9.2
        m.cube(bone, f"sh_crys1_{nm}", (cx1 - 1.2, 28.8, -1.2), (cx1 + 1.2, 33.8, 1.2), "sulfur_crys", emissive=True,
               rot=(0, 0, sx * -14), origin=(cx1, 29.0, 0))
        cx2 = sx * 11.4
        m.cube(bone, f"sh_crys2_{nm}", (cx2 - 1.1, 27.8, -1.6), (cx2 + 1.1, 33.6, 0.8), "sulfur_crys", emissive=True,
               rot=(0, 0, sx * -32), origin=(cx2, 28.2, -0.4))
        cx3 = sx * 12.6
        m.cube(bone, f"sh_crys3_{nm}", (cx3 - 0.9, 25.8, -1.0), (cx3 + 0.9, 30.6, 1.0), "sulfur_crys", emissive=True,
               rot=(0, 0, sx * -58), origin=(cx3, 26.2, 0))
        # Muscular Dark-Armored Upper Arm + Heavy Layered Gauntlet/Vambrace
        ux0, ux1 = _xpair(sx * 7.6, sx * 12.4)
        m.cube(bone, f"bicep_{nm}",    (ux0, 19.2, -2.8), (ux1, 24.4, 2.8), "tun_dk",
               rot=(0, 0, sx * -12), origin=(sx * 9.2, 27.5, 0))
        gx0, gx1 = _xpair(sx * 8.2, sx * 13.8)
        m.cube(bone, f"vambrace_{nm}", (gx0, 13.2, -3.4), (gx1, 20.0, 3.4), "tun_gld",
               rot=(6, 0, sx * -14), origin=(sx * 9.2, 27.5, 0))
        # Bulky Clenched Demon Fist with Glowing Molten Sulfur Knuckle Veins (`_e`)!
        fx0, fx1 = _xpair(sx * 9.4, sx * 14.8)
        m.cube(bone, f"fist_{nm}",     (fx0, 8.6, -3.6),  (fx1, 14.0, 3.2), "lava_fist",
               rot=(10, 0, sx * -14), origin=(sx * 9.2, 27.5, 0))
        # Glowing molten knuckle bands (`_e`) hugging the fist cleanly!
        kx0, kx1 = _xpair(sx * 10.6, sx * 15.0)
        m.cube(bone, f"fist_glow_{nm}",(kx0, 9.6, -3.75), (kx1, 11.4, -2.8), "sulfur_crys", emissive=True,
               rot=(10, 0, sx * -14), origin=(sx * 9.2, 27.5, 0))

    # ---- LEGS (Armored Tungsten Greaves + Knee Plates + Heavy Gold-Strapped Sabatons) ----
    for sx, bone, nm in ((1, "right_leg", "r"), (-1, "left_leg", "l")):
        lx0, lx1 = _xpair(sx * 1.4, sx * 6.4)
        m.cube(bone, f"thigh_{nm}",    (lx0, 8.0, -3.0),  (lx1, 15.2, 3.0), "tun_dk")
        kx0, kx1 = _xpair(sx * 1.1, sx * 6.7)
        m.cube(bone, f"knee_{nm}",     (kx0, 6.2, -3.7),  (kx1, 9.6, 3.3),  "tun_gld")
        m.cube(bone, f"shin_{nm}",     (lx0, 1.8, -3.1),  (lx1, 6.8, 3.1),  "tun")
        bx0, bx1 = _xpair(sx * 1.0, sx * 6.8)
        m.cube(bone, f"boot_{nm}",     (bx0, 0.0, -4.6),  (bx1, 2.4, 3.4),  "tun_gld")

    # ---- ANIMATIONS (idle, walk, attack, death) ----
    an = m.anim("idle", 2.0, "loop")
    for t, y in ((0.0, 0.0), (1.0, -0.7), (2.0, 0.0)):
        an.pos("body", t, (0, y, 0))
    for t, rx in ((0.0, 0), (1.0, 5), (2.0, 0)):
        an.rot("h_head", t, (rx, 0, 0))
    for t, rz in ((0.0, 0), (1.0, -5), (2.0, 0)):
        an.rot("right_arm", t, (4, 0, rz))
        an.rot("left_arm", t, (4, 0, -rz))

    an = m.anim("walk", 1.1, "loop")
    for t, y, rz in ((0.0, 0.0, -4), (0.275, 1.0, 0), (0.55, 0.0, 4), (0.825, 1.0, 0), (1.1, 0.0, -4)):
        an.pos("body", t, (0, y, 0))
        an.rot("torso", t, (5, 0, rz))
    for t, rl, ll in ((0.0, -24, 24), (0.275, 0, 0), (0.55, 24, -24), (0.825, 0, 0), (1.1, -24, 24)):
        an.rot("right_leg", t, (rl, 0, 0))
        an.rot("left_leg", t, (ll, 0, 0))
        an.rot("right_arm", t, (ll * 0.75, 0, 0))
        an.rot("left_arm", t, (rl * 0.75, 0, 0))

    # 3. attack (1.0s once — Double Molten Fist Volcanic Slam!)
    an = m.anim("attack", 1.0, "once")
    for t, arms_x, torso_x, head_x in (
        (0.0,  0,    0,   0),
        (0.32, -112, -16, -14),
        (0.54, 48,   22,  10),
        (0.74, 38,   16,  6),
        (1.0,  0,    0,   0),
    ):
        an.rot("right_arm", t, (arms_x, 0, -10 if arms_x < 0 else 6))
        an.rot("left_arm", t, (arms_x, 0, 10 if arms_x < 0 else -6))
        an.rot("torso", t, (torso_x, 0, 0))
        an.rot("h_head", t, (head_x, 0, 0))

    # 4. death (1.4s hold)
    an = m.anim("death", 1.4, "hold")
    for t, py, rx in ((0.0, 0, 0), (0.5, -4.5, 22), (1.0, -11.5, 76), (1.4, -14.0, 88)):
        an.pos("root", t, (0, py, 0), "linear")
        an.rot("root", t, (rx, 0, 0), "linear")
    for t, a_rx in ((0.0, 0), (0.8, -45), (1.4, -80)):
        an.rot("right_arm", t, (a_rx, 0, -25), "linear")
        an.rot("left_arm", t, (a_rx, 0, 25), "linear")

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 3. CENTINELA DEL VACÍO (void_sentinel.bbmodel)
# =============================================================================
def build_void_sentinel():
    m = BBModelBuilder("void_sentinel", "jefe_centinela_vacio", bg_hex="#181224")
    a, ae = m.atlas, m.atlas_e

    # Palette from jefe_centinela_vacio/reference.png (Zero #000000!)
    STN_O = hx("#2B2B33"); STN_S = hx("#4B4B57"); STN_B = hx("#6E6E7A"); STN_L = hx("#8E8E9B"); STN_H = hx("#B0B0BD")
    OBS_O = hx("#120A1C"); OBS_S = hx("#1E122E"); OBS_B = hx("#2D1D45"); OBS_L = hx("#422D61")
    GLD_O = hx("#4F3B12"); GLD_S = hx("#8C6A22"); GLD_B = hx("#C79B38"); GLD_L = hx("#E8C25D"); GLD_H = hx("#FCE28D")
    END_O = hx("#4B128A"); END_S = hx("#7E22CE"); END_B = hx("#A855F7"); END_L = hx("#D8B4FE"); END_W = hx("#FAF5FF")

    # Main atlas tiles
    a.alloc("stone",     16, 16, tile_plate(STN_O, STN_S, STN_B, STN_L, STN_H))
    a.alloc("stone_dk",  16, 16, tile_plate(STN_O, hx("#3B3B45"), STN_S, STN_B, STN_L))
    a.alloc("stone_gld", 16, 16, tile_plate(STN_O, STN_S, STN_B, STN_L, STN_H, trim_top=GLD_L, trim_bot=GLD_B))
    a.alloc("gold",      16, 16, tile_plate(GLD_O, GLD_S, GLD_B, GLD_L, GLD_H))
    a.alloc("obsidian",  16, 16, tile_plate(OBS_O, OBS_S, OBS_B, OBS_L, OBS_L))

    # Bespoke Weathered Stone Pillar Front with Stepped Gold Corner Trim!
    def paint_pillar_front(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(STN_O, STN_S, STN_B, STN_L, STN_H)(d, x0, y0, w, h)
        # Mid horizontal stone seam
        d.rectangle([x0, y0 + h // 2 - 1, x0 + w - 1, y0 + h // 2], fill=STN_S)
        # Gold top & bottom stepped brackets
        d.rectangle([x0, y0 + 1, x0 + w - 1, y0 + 2], fill=GLD_B)
        d.rectangle([x0, y0 + h - 3, x0 + w - 1, y0 + h - 2], fill=GLD_B)
        # Subtle weathered cracks
        d.point((x0 + 3, y0 + 5), fill=STN_S)
        d.point((x0 + 4, y0 + 6), fill=STN_S)
        d.point((x0 + 6, y0 + 14), fill=STN_S)

    a.alloc("pillar_front", 12, 24, paint_pillar_front)

    # Emissive `_e` atlas tiles:
    # 1. Giant Glowing Purple End Eye with Crisp Dark Vertical Slit Pupil!
    def paint_void_eye(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=END_O)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=END_S)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=END_B)
        d.rectangle([x0 + 3, y0 + 3, x0 + w - 4, y0 + h - 4], fill=END_L)
        d.rectangle([x0 + 5, y0 + 4, x0 + w - 6, y0 + h - 5], fill=END_W)
        # Vertical Ender slit pupil!
        cx = x0 + w // 2
        d.rectangle([cx - 1, y0 + 4, cx, y0 + h - 5], fill=OBS_O)
    ae.alloc("void_eye", 16, 16, paint_void_eye)

    # 2. Glowing Violet Rune Panel (vertical obsidian channel above/below eye!)
    def paint_channel_runes(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=OBS_S)
        # Geometric glowing purple circuit brackets
        d.line([(x0 + 1, y0 + 1), (x0 + 4, y0 + 1), (x0 + 4, y0 + 5)], fill=END_B)
        d.line([(x0 + w - 2, y0 + 1), (x0 + w - 5, y0 + 1), (x0 + w - 5, y0 + 5)], fill=END_B)
        d.line([(x0 + 1, y0 + h - 2), (x0 + 4, y0 + h - 2), (x0 + 4, y0 + h - 6)], fill=END_L)
        d.line([(x0 + w - 2, y0 + h - 2), (x0 + w - 5, y0 + h - 2), (x0 + w - 5, y0 + h - 6)], fill=END_L)
        d.line([(x0 + w // 2, y0 + 2), (x0 + w // 2, y0 + h - 3)], fill=END_S)
    ae.alloc("channel_runes", 12, 16, paint_channel_runes)

    # 3. Four Distinct Glowing Ender Rune Cube Faces for the 12-Cube Orbiting Ring (`_e`)!
    def paint_ring_rune(variant: int):
        def fn(d: ImageDraw.ImageDraw, x0, y0, w, h):
            d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=OBS_O)
            d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=OBS_B)
            # Crisp 1-2px glowing violet runic glyph inside obsidian frame!
            if variant == 0:
                d.line([(x0 + 3, y0 + 2), (x0 + 3, y0 + 9)], fill=END_L)
                d.line([(x0 + 3, y0 + 2), (x0 + 8, y0 + 5), (x0 + 3, y0 + 6)], fill=END_B)
                d.point((x0 + 7, y0 + 8), fill=END_W)
            elif variant == 1:
                d.line([(x0 + 2, y0 + 2), (x0 + 2, y0 + 9)], fill=END_B)
                d.line([(x0 + 9, y0 + 2), (x0 + 9, y0 + 9)], fill=END_B)
                d.line([(x0 + 2, y0 + 9), (x0 + 5, y0 + 5), (x0 + 9, y0 + 9)], fill=END_L)
            elif variant == 2:
                d.line([(x0 + 5, y0 + 2), (x0 + 5, y0 + 9)], fill=END_L)
                d.line([(x0 + 2, y0 + 3), (x0 + 8, y0 + 3)], fill=END_B)
                d.line([(x0 + 2, y0 + 7), (x0 + 8, y0 + 5)], fill=END_W)
            else:
                d.line([(x0 + 3, y0 + 2), (x0 + 8, y0 + 2), (x0 + 8, y0 + 9)], fill=END_L)
                d.line([(x0 + 3, y0 + 5), (x0 + 8, y0 + 5)], fill=END_B)
                d.point((x0 + 3, y0 + 8), fill=END_W)
        return fn

    for v in range(4):
        ae.alloc(f"rune_blk_{v}", 12, 12, paint_ring_rune(v))

    # ---- BONE HIERARCHY (Floating Monolith + Crown + Lower Spike + 26° Tilted Spinning Ring!) ----
    m.bone("root",        (0, 0, 0))
    m.bone("body",        (0, 25, 0),  "root")
    m.bone("torso",       (0, 25, 0),  "body")
    m.bone("h_head",      (0, 25, -4.6), "torso")   # Eye core tracks player subtly!
    m.bone("crown_top",   (0, 38, 0),  "body")
    m.bone("lower_spike", (0, 13.2, 0),"body")
    m.bone("ring_tilt",   (0, 25, 0),  "body", rotation=(-26.0, 0.0, 0.0))
    m.bone("ring_orbit",  (0, 25, 0),  "ring_tilt")
    m.bone("tag_name",    (0, 49, 0),  "body")

    # ---- CENTRAL MONOLITH BODY (Y=16..34, Split Stone Pillars + Obsidian Core + Glowing Eye!) ----
    # Inner Obsidian Core Shaft
    m.cube("torso", "obs_core",      (-5.6, 16.2, -4.2), (5.6, 34.4, 4.4),  "obsidian")
    m.cube("torso", "obs_back_rib",  (-4.2, 17.0, 4.0),  (4.2, 33.4, 5.6),  "stone_dk")
    # Glowing Front Obsidian Rune Channel Panels (above & below the central Void Eye!)
    m.cube("torso", "rune_chan_top", (-2.8, 28.4, -4.45),(2.8, 33.6, -4.0), "channel_runes", emissive=True)
    m.cube("torso", "rune_chan_bot", (-2.8, 16.8, -4.45),(2.8, 21.8, -4.0), "channel_runes", emissive=True)
    # Massive Twin Weathered Stone Side Pillars with Gold Borders!
    for sx, nm in ((1, "r"), (-1, "l")):
        x0, x1 = _xpair(sx * 2.8, sx * 7.6)
        m.cube("torso", f"pillar_{nm}",     (x0, 16.0, -5.0), (x1, 33.8, 4.2), "stone",
               face_tiles={"north": ("pillar_front", False)})
        # Stepped outer gold trim strips along inner channel edge
        gx0, gx1 = _xpair(sx * 2.5, sx * 3.2)
        m.cube("torso", f"gold_edge_{nm}",  (gx0, 16.4, -5.25), (gx1, 33.4, -4.5), "gold")
        # Horizontal gold trim caps top & bottom on side faces
        m.cube("torso", f"gold_top_{nm}",   (x0 - 0.1, 32.6, -5.15), (x1 + 0.1, 33.4, 4.35), "gold")
        m.cube("torso", f"gold_bot_{nm}",   (x0 - 0.1, 16.4, -5.15), (x1 + 0.1, 17.2, 4.35), "gold")

    # ---- GLOWING PURPLE END EYE CORE (`h_head`, tracks targets inside cavity!) ----
    m.cube("h_head", "eye_orb",      (-2.6, 22.4, -5.3), (2.6, 27.6, -3.6), "void_eye", emissive=True)

    # ---- FLOATING STEPPED PYRAMID CROWN (`crown_top`, Y=37..44, hovering cleanly above monolith!) ----
    m.cube("crown_top", "cr_base_gld", (-5.6, 37.0, -4.2), (5.6, 38.0, 4.2),  "gold")
    m.cube("crown_top", "cr_step1",    (-4.8, 38.0, -3.6), (4.8, 40.4, 3.6),  "stone")
    m.cube("crown_top", "cr_gld_chev", (-2.6, 38.0, -3.9), (2.6, 40.2, -3.3), "gold")
    m.cube("crown_top", "cr_step2",    (-3.2, 40.4, -3.4), (3.2, 42.2, -0.6), "stone")
    m.cube("crown_top", "cr_apex",     (-1.6, 42.2, -3.2), (1.6, 44.0, -1.2), "stone")

    # ---- FLOATING INVERTED TAPERED OBELISK SPIKE (`lower_spike`, Y=1.4..13.4, hovering cleanly below!) ----
    m.cube("lower_spike", "sp_cap",    (-5.6, 12.0, -4.6), (5.6, 13.6, 4.6),  "stone")
    m.cube("lower_spike", "sp_gold",   (-4.8, 10.8, -4.0), (4.8, 12.0, 4.0),  "gold")
    # 5 Smoothly Nested Tapered Stone Tiers down to point (Y=1.4)
    tiers = [
        (8.8, 11.0, 4.5, 3.8),
        (6.8, 9.0,  3.6, 3.1),
        (4.8, 7.0,  2.7, 2.4),
        (3.0, 5.0,  1.8, 1.7),
        (1.4, 3.2,  1.0, 1.0),
    ]
    for idx, (y0, y1, hw, hd) in enumerate(tiers):
        m.cube("lower_spike", f"sp_tier_{idx}", (-hw, y0, -hd), (hw, y1, hd), "stone_dk")
    # Front golden V-inlay chevron on top of inverted obelisk (exact match to reference!)
    m.cube("lower_spike", "sp_v_mid",  (-1.0, 8.2, -4.15), (1.0, 11.0, -3.4), "gold")

    # ---- 12-BLOCK TILTED ORBITING RING OF GLOWING ENDER RUNE CUBES (`ring_orbit`) ----
    R = 11.4
    for i in range(12):
        ang = (2.0 * math.pi * i) / 12.0
        deg = math.degrees(ang)
        cx = math.sin(ang) * R
        cz = -math.cos(ang) * R  # i=0 directly in front (-Z)!
        rk = f"rune_blk_{i % 4}"
        # Outward face is north (at i=0 facing -Z), rotated around Y by -deg!
        m.cube(
            "ring_orbit",
            f"orbit_cube_{i:02d}",
            (cx - 1.75, 23.1, cz - 1.35),
            (cx + 1.75, 26.9, cz + 1.35),
            "obsidian",
            face_tiles={
                "north": (rk, True),
                "south": (rk, True),
            },
            rot=(0.0, -deg, 0.0),
            origin=(cx, 25.0, cz),
        )

    # ---- ANIMATIONS (idle, walk, attack, death) ----
    # 1. idle (4.0s loop — smooth floating bob + continuous 360° inclined ring orbit!)
    an = m.anim("idle", 4.0, "loop")
    for t, y in ((0.0, 0.0), (1.0, 1.8), (2.0, 0.0), (3.0, -1.6), (4.0, 0.0)):
        an.pos("body", t, (0, y, 0))
    for t, cy, sy in ((0.0, 0.0, 0.0), (2.0, 1.0, -0.9), (4.0, 0.0, 0.0)):
        an.pos("crown_top", t, (0, cy, 0))
        an.pos("lower_spike", t, (0, sy, 0))
    for t, ry in ((0.0, 0), (1.0, 90), (2.0, 180), (3.0, 270), (4.0, 360)):
        an.rot("ring_orbit", t, (0, ry, 0), "linear")

    # 2. walk (2.0s loop — gliding lean forward + faster ring orbit!)
    an = m.anim("walk", 2.0, "loop")
    for t, y in ((0.0, 0.5), (1.0, 2.0), (2.0, 0.5)):
        an.pos("body", t, (0, y, 0))
    an.rot("torso", 0.0, (9, 0, 0))
    an.rot("torso", 2.0, (9, 0, 0))
    an.rot("lower_spike", 0.0, (14, 0, 0))
    an.rot("lower_spike", 2.0, (14, 0, 0))
    for t, ry in ((0.0, 0), (0.5, 90), (1.0, 180), (1.5, 270), (2.0, 360)):
        an.rot("ring_orbit", t, (0, ry, 0), "linear")

    # 3. attack (1.1s once — Void Beam Charge + High-Speed Ring Whip + Eye Flare!)
    an = m.anim("attack", 1.1, "once")
    for t, cy, sy, es in (
        (0.0,  0.0,  0.0,  1.0),
        (0.35, 3.2, -2.6,  1.35),
        (0.60, 4.0, -3.2,  1.45),
        (0.85, 1.2, -1.0,  1.1),
        (1.1,  0.0,  0.0,  1.0),
    ):
        an.pos("crown_top", t, (0, cy, 0))
        an.pos("lower_spike", t, (0, sy, 0))
        an.scale("h_head", t, (es, es, es))
    for t, ry in ((0.0, 0), (0.35, 180), (0.7, 540), (1.1, 720)):
        an.rot("ring_orbit", t, (0, ry, 0), "linear")
    for t, rx in ((0.0, -26), (0.5, -6), (1.1, -26)):
        an.rot("ring_tilt", t, (rx, 0, 0))

    # 4. death (1.4s hold — power cuts out, pieces plummet & tilt onto ground!)
    an = m.anim("death", 1.4, "hold")
    for t, by, rx in ((0.0, 0, 0), (0.6, -8, 18), (1.4, -17, 68)):
        an.pos("body", t, (0, by, 0), "linear")
        an.rot("torso", t, (rx, 0, 12 * (t / 1.4)), "linear")
    for t, cy, sy in ((0.0, 0, 0), (0.8, -6, -2), (1.4, -12, -2)):
        an.pos("crown_top", t, (0, cy, 0), "linear")
        an.pos("lower_spike", t, (0, sy, 0), "linear")
    an.rot("ring_tilt", 0.0, (-26, 0, 0), "linear")
    an.rot("ring_tilt", 1.4, (0, 0, 0), "linear")

    return m.export(["idle", "walk", "attack", "death"])


if __name__ == "__main__":
    print("=== Building Wave 2 Mini-Bosses (BetterModel 3.8.0) ===")
    build_chullachaqui()
    build_supay_nether()
    build_void_sentinel()
    print("=== Wave 2 Complete ===")
