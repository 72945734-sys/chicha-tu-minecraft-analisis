#!/usr/bin/env python3
"""
Chicha tu Minecraft — Wave 1 World Bosses Sculptor (BetterModel 3.8.0)

Generates master & production .bbmodel files (Blockbench 5.0 `free`, dual 128x128
default + native `_e` emissive textures, 0 #000000, 100% binary alpha) faithful to
the official concept sheets in assets-source/08_JEFES_Y_MOBS/:
  1. El Muki    (el_muki.bbmodel)    — 7 animations incl. lantern_flash
  2. El Tunche  (el_tunche.bbmodel)  — 6 animations
  3. Amaru      (amaru_boss.bbmodel) — 7 animations incl. solar_roar & tail_sweep
"""

import math
from PIL import ImageDraw
from bbmodel_kit import (
    BBModelBuilder,
    hx,
    tile_cloth,
    tile_crystal,
    tile_plate,
    tile_scales,
    tile_wood,
)


# =============================================================================
# 1. EL MUKI, SEÑOR DE LAS VETAS (el_muki.bbmodel)
# =============================================================================
def build_el_muki():
    m = BBModelBuilder("el_muki", "world_boss_el_muki", bg_hex="#1A1718")
    a, ae = m.atlas, m.atlas_e

    # Palette strictly aligned to reference.png (Zero #000000!)
    TUN_O = hx("#1A1718"); TUN_S = hx("#2E303A"); TUN_B = hx("#454856"); TUN_L = hx("#63687A"); TUN_H = hx("#878C9E")
    BRZ_O = hx("#3D2410"); BRZ_S = hx("#7A4D22"); BRZ_B = hx("#B87E40"); BRZ_L = hx("#DDA75E"); BRZ_H = hx("#F3CE8D")
    SKN_O = hx("#2D2530"); SKN_S = hx("#4A3F4F"); SKN_B = hx("#695C6E"); SKN_L = hx("#86788C")
    BRD_O = hx("#4F3214"); BRD_S = hx("#8A5B26"); BRD_B = hx("#C28A42"); BRD_L = hx("#E3B264"); BRD_H = hx("#F7D894")
    WOD_O = hx("#24150D"); WOD_S = hx("#45291A"); WOD_B = hx("#663E28"); WOD_L = hx("#855438")
    OSM_O = hx("#0E232C"); OSM_S = hx("#1A4E5E"); OSM_B = hx("#2E8FA3"); OSM_L = hx("#62D4E0"); OSM_H = hx("#B8FAFF"); OSM_W = hx("#ECFFFF")

    # Main atlas tiles
    a.alloc("tun",      16, 16, tile_plate(TUN_O, TUN_S, TUN_B, TUN_L, TUN_H, rivets=True))
    a.alloc("tun_brz",  16, 16, tile_plate(TUN_O, TUN_S, TUN_B, TUN_L, TUN_H, rivets=True, trim_bot=BRZ_B, trim_top=BRZ_L))
    a.alloc("tun_dk",   16, 16, tile_plate(TUN_O, hx("#22242C"), TUN_S, TUN_B, TUN_L))
    a.alloc("brz",      16, 16, tile_plate(BRZ_O, BRZ_S, BRZ_B, BRZ_L, BRZ_H, rivets=True))
    a.alloc("skin",     16, 16, tile_plate(SKN_O, SKN_S, SKN_B, SKN_L, SKN_L))
    a.alloc("beard",    16, 16, tile_cloth(BRD_O, BRD_S, BRD_B, BRD_L, border_col=BRD_H))
    a.alloc("wood",     16, 16, tile_wood(WOD_O, WOD_S, WOD_B, WOD_L))
    a.alloc("belt",     16, 16, tile_plate(WOD_O, WOD_S, hx("#543322"), WOD_B, BRZ_B))
    a.alloc("osm_base", 16, 16, tile_crystal(OSM_O, OSM_S, OSM_B, OSM_L, OSM_H, OSM_W))

    # Bespoke 16x16 Dwarven Face (fierce brow + glowing eyes painted on emissive overlay!)
    def paint_muki_face(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=SKN_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 2], fill=SKN_S)
        # Thick golden eyebrows
        d.rectangle([x0 + 2, y0 + 3, x0 + 6, y0 + 4], fill=BRD_B)
        d.rectangle([x0 + 9, y0 + 3, x0 + 13, y0 + 4], fill=BRD_B)
        # Eye sockets
        d.rectangle([x0 + 2, y0 + 5, x0 + 6, y0 + 7], fill=TUN_O)
        d.rectangle([x0 + 9, y0 + 5, x0 + 13, y0 + 7], fill=TUN_O)
        # Cyan eyes (also duplicated on emissive overlay cubes so they glow in darkness!)
        d.rectangle([x0 + 3, y0 + 5, x0 + 5, y0 + 6], fill=OSM_H)
        d.rectangle([x0 + 10, y0 + 5, x0 + 12, y0 + 6], fill=OSM_H)
        # Nose bridge
        d.rectangle([x0 + 7, y0 + 5, x0 + 8, y0 + 9], fill=SKN_L)
        d.rectangle([x0 + 6, y0 + 8, x0 + 9, y0 + 9], fill=SKN_S)
        # Upper beard/cheeks framing
        d.rectangle([x0, y0 + 10, x0 + w - 1, y0 + h - 1], fill=BRD_B)
        d.rectangle([x0 + 4, y0 + 11, x0 + 11, y0 + 12], fill=BRD_L)
        d.rectangle([x0 + 5, y0 + 13, x0 + 10, y0 + 14], fill=SKN_S)

    a.alloc("muki_face", 16, 16, paint_muki_face)

    # Bespoke Chest Armor front (dark tungsten + bronze piping framing the Heart of Osmium!)
    def paint_muki_chest(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=TUN_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 1], fill=BRZ_B)
        d.rectangle([x0, y0 + h - 2, x0 + w - 1, y0 + h - 1], fill=BRZ_B)
        d.rectangle([x0, y0, x0 + 1, y0 + h - 1], fill=TUN_O)
        d.rectangle([x0 + w - 2, y0, x0 + w - 1, y0 + h - 1], fill=TUN_O)
        # Recessed bronze ornamental collar & chest lines
        d.rectangle([x0 + 5, y0 + 4, x0 + 18, y0 + 14], fill=TUN_S)
        d.rectangle([x0 + 6, y0 + 5, x0 + 17, y0 + 13], fill=BRZ_S)
        d.rectangle([x0 + 7, y0 + 6, x0 + 16, y0 + 12], fill=TUN_O)
        # Side rivets
        for ry in (4, 8, 12, 16):
            d.point((x0 + 3, y0 + ry), fill=BRZ_L)
            d.point((x0 + w - 4, y0 + ry), fill=BRZ_L)

    a.alloc("muki_chest", 24, 20, paint_muki_chest)

    # Emissive `_e` atlas tiles (BetterModel 3.8.0 compiles to light_emission: 15!)
    ae.alloc("osm_glow",   16, 16, tile_crystal(OSM_B, OSM_B, OSM_L, OSM_H, OSM_W, OSM_W))
    ae.alloc("lamp_glow",  16, 16, tile_crystal(OSM_L, OSM_L, OSM_H, OSM_W, OSM_W, OSM_W))
    ae.alloc("eye_glow",   8,  8,  tile_crystal(OSM_B, OSM_L, OSM_H, OSM_W, OSM_W, OSM_W))
    def paint_heart_e(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=OSM_S)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=OSM_B)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=OSM_L)
        d.rectangle([x0 + 3, y0 + 3, x0 + w - 5, y0 + h - 5], fill=OSM_H)
        d.rectangle([x0 + 4, y0 + 4, x0 + 7, y0 + 7], fill=OSM_W)
    ae.alloc("heart_e", 16, 16, paint_heart_e)

    # ---- BONE HIERARCHY (Front = -Z, Right = +X, Up = +Y) ----
    m.bone("root",       (0, 0, 0))
    m.bone("body",       (0, 12, 0),    "root")
    m.bone("torso",      (0, 12, 0),    "body")
    m.bone("backpack",   (0, 21, 5.5),  "torso")
    m.bone("h_head",     (0, 25, 0),    "torso")
    m.bone("beard_r",    (3.4, 25, -5.8), "h_head")
    m.bone("beard_l",    (-3.4, 25, -5.8), "h_head")
    m.bone("tag_name",   (0, 41, 0),    "torso")
    m.bone("right_arm",  (10.5, 23, 0), "torso")
    m.bone("pickaxe",    (11.5, 11.5, -2.0), "right_arm")
    m.bone("left_arm",   (-10.5, 23, 0), "torso")
    m.bone("right_leg",  (4.6, 12, 0),  "root")
    m.bone("left_leg",   (-4.6, 12, 0), "root")

    # ---- TORSO (Broad stocky dwarven armor + 3D Heart of Osmium + Belt + Tassets) ----
    m.cube("torso", "chest_core", (-8.0, 12.0, -5.2), (8.0, 25.0, 5.2), "tun",
           face_tiles={"north": ("muki_chest", False)})
    # 3D sculpted Bronze Bezel + Protruding Glowing Heart of Osmium on Chest!
    m.cube("torso", "heart_bezel_1", (-3.2, 16.4, -6.1), (3.2, 21.8, -5.0), "brz")
    m.cube("torso", "heart_bezel_2", (-2.2, 15.2, -6.0), (2.2, 16.5, -5.0), "brz")
    m.cube("torso", "heart_lobe_r",  (0.1, 18.0, -6.6), (2.7, 21.3, -5.5), "heart_e", emissive=True)
    m.cube("torso", "heart_lobe_l",  (-2.7, 18.0, -6.6), (-0.1, 21.3, -5.5), "heart_e", emissive=True)
    m.cube("torso", "heart_mid",     (-2.2, 16.8, -6.8), (2.2, 20.4, -5.5), "heart_e", emissive=True)
    m.cube("torso", "heart_tip",     (-1.2, 15.6, -6.6), (1.2, 17.0, -5.6), "heart_e", emissive=True)
    # Heavy leather belt + big steel square buckle + twin hanging mini-picks on hips!
    m.cube("torso", "belt_band",     (-8.5, 11.2, -5.8), (8.5, 14.0, 5.8), "belt")
    m.cube("torso", "belt_buckle",   (-2.3, 10.8, -6.5), (2.3, 14.4, -5.5), "tun")
    m.cube("torso", "belt_pin",      (-0.6, 11.8, -6.7), (0.6, 13.4, -6.3), "brz")
    # Hanging mini-picks on right/left waist (signature reference detail!)
    for sx, nm in ((5.8, "r"), (-5.8, "l")):
        m.cube("torso", f"hip_pick_h_{nm}", (sx - 0.5, 8.8, -6.3), (sx + 0.5, 13.8, -5.6), "wood")
        m.cube("torso", f"hip_pick_t_{nm}", (sx - 2.0, 13.0, -6.5), (sx + 2.0, 14.2, -5.6), "tun")
    # Stepped bronze-trimmed armored tassets / kilt flaps around hips
    m.cube("torso", "tasset_f", (-6.2, 7.6, -5.8), (6.2, 11.4, -4.6), "tun_brz")
    m.cube("torso", "tasset_b", (-6.2, 7.6, 4.6),  (6.2, 11.4, 5.8),  "tun_brz")
    m.cube("torso", "tasset_r", (7.4, 8.0, -4.8),  (8.6, 11.5, 4.8),  "tun_brz")
    m.cube("torso", "tasset_l", (-8.6, 8.0, -4.8), (-7.4, 11.5, 4.8), "tun_brz")

    # ---- BACKPACK CAGE WITH ERUPTING GLOWING OSMIUM CRYSTALS! ----
    m.cube("backpack", "cage_base",   (-6.2, 13.5, 5.2), (6.2, 15.0, 11.8), "wood")
    m.cube("backpack", "cage_back_b", (-6.2, 15.0, 10.8), (6.2, 16.2, 12.0), "brz")
    m.cube("backpack", "cage_back_m", (-6.2, 18.6, 10.8), (6.2, 19.8, 12.0), "brz")
    m.cube("backpack", "cage_back_t", (-6.2, 22.4, 10.8), (6.2, 23.6, 12.0), "brz")
    for px in (-6.0, -2.0, 2.0, 5.0):
        m.cube("backpack", f"cage_bar_{px}", (px, 14.8, 10.8), (px + 1.0, 23.8, 11.9), "wood")
    for sx in (-6.2, 5.2):
        m.cube("backpack", f"cage_side_b_{sx}", (sx, 14.8, 5.4), (sx + 1.0, 16.0, 11.6), "wood")
        m.cube("backpack", f"cage_side_t_{sx}", (sx, 22.4, 5.4), (sx + 1.0, 23.6, 11.6), "wood")
    # 5 Massive Jagged Glowing Osmium Crystal Spires inside & erupting above the backpack!
    m.cube("backpack", "crys_main",   (-2.4, 15.0, 6.2), (2.4, 30.8, 10.4), "osm_glow", emissive=True, rot=(-16, 0, 4), origin=(0, 16, 8))
    m.cube("backpack", "crys_r1",     (1.5, 15.0, 6.0),  (5.2, 28.2, 9.8),  "osm_glow", emissive=True, rot=(-20, 8, -14), origin=(3, 16, 8))
    m.cube("backpack", "crys_l1",     (-5.2, 15.0, 6.0), (-1.5, 27.5, 9.8), "osm_glow", emissive=True, rot=(-14, -10, 16), origin=(-3, 16, 8))
    m.cube("backpack", "crys_back_r", (0.8, 15.0, 7.6),  (4.4, 24.5, 11.0), "osm_glow", emissive=True, rot=(-34, 6, -8), origin=(2, 16, 9))
    m.cube("backpack", "crys_back_l", (-4.4, 15.0, 7.6), (-0.8, 24.0, 11.0),"osm_glow", emissive=True, rot=(-30, -8, 10), origin=(-2, 16, 9))

    # ---- HEAD: Fierce Dwarven Face + Horned Bronze Miner Helmet + Glowing Osmium Headlamp + Braided Beard! ----
    m.cube("h_head", "head_skull",  (-5.4, 25.0, -5.2), (5.4, 33.4, 5.2), "skin",
           face_tiles={"north": ("muki_face", False)})
    # Glowing cyan eyes layered right on face surface (0.15 proud so they blaze in dark caves!)
    m.cube("h_head", "eye_r",       (1.2, 29.4, -5.45), (3.4, 30.8, -5.15), "eye_glow", emissive=True)
    m.cube("h_head", "eye_l",       (-3.4, 29.4, -5.45), (-1.2, 30.8, -5.15), "eye_glow", emissive=True)
    # 3D sculpted nose & fierce brow + wide golden mustache/beard!
    m.cube("h_head", "nose_3d",     (-1.0, 27.6, -6.2), (1.0, 29.8, -5.0), "skin")
    m.cube("h_head", "mustache",    (-4.2, 25.4, -6.4), (4.2, 27.8, -4.8), "beard")
    m.cube("h_head", "beard_chin",  (-3.2, 23.2, -6.1), (3.2, 25.8, -4.6), "beard")
    m.cube("h_head", "cheek_r",     (3.6, 25.0, -5.8),  (5.8, 30.2, -2.5), "beard")
    m.cube("h_head", "cheek_l",     (-5.8, 25.0, -5.8), (-3.6, 30.2, -2.5), "beard")
    # Twin Articulated Braided Golden Beard Pigtails flaring cleanly OUTWARD around the Osmium Heart!
    m.cube("beard_r", "braid_r_up",   (2.6, 21.8, -6.7), (5.0, 25.6, -4.7), "beard", rot=(-10, 0, 16), origin=(3.8, 25, -5.8))
    m.cube("beard_r", "braid_r_ring", (2.4, 21.2, -6.9), (5.2, 22.2, -4.5), "brz",   rot=(-10, 0, 16), origin=(3.8, 25, -5.8))
    m.cube("beard_r", "braid_r_tip",  (2.7, 18.8, -6.5), (4.9, 21.4, -4.8), "beard", rot=(-10, 0, 16), origin=(3.8, 25, -5.8))
    m.cube("beard_l", "braid_l_up",   (-5.0, 21.8, -6.7), (-2.6, 25.6, -4.7), "beard", rot=(-10, 0, -16), origin=(-3.8, 25, -5.8))
    m.cube("beard_l", "braid_l_ring", (-5.2, 21.2, -6.9), (-2.4, 22.2, -4.5), "brz",   rot=(-10, 0, -16), origin=(-3.8, 25, -5.8))
    m.cube("beard_l", "braid_l_tip",  (-4.9, 18.8, -6.5), (-2.7, 21.4, -4.8), "beard", rot=(-10, 0, -16), origin=(-3.8, 25, -5.8))
    # Stepped Horned Bronze Miner Helmet + Glowing Osmium Headlamp!
    m.cube("h_head", "helm_brim",   (-6.5, 31.6, -6.6), (6.5, 33.4, 6.2), "brz")
    m.cube("h_head", "helm_dome1",  (-5.8, 33.4, -5.8), (5.8, 36.2, 5.8), "brz")
    m.cube("h_head", "helm_dome2",  (-4.2, 36.2, -4.5), (4.2, 37.8, 4.5), "brz")
    m.cube("h_head", "helm_ridge",  (-1.8, 36.0, -5.4), (1.8, 38.6, 5.2), "brz")
    m.cube("h_head", "lamp_frame",  (-2.6, 33.0, -7.2), (2.6, 37.6, -5.4), "brz")
    m.cube("h_head", "lamp_lens",   (-1.9, 33.7, -7.5), (1.9, 36.9, -6.8), "lamp_glow", emissive=True)
    # Curved Miner Helmet Side Horns sweeping smoothly outward & upward!
    m.cube("h_head", "horn_r1",     (5.4, 33.2, -1.5),  (8.4, 35.3, 1.0),  "beard", rot=(0, 0, 16), origin=(5.6, 34.2, -0.25))
    m.cube("h_head", "horn_r2",     (7.6, 34.5, -1.2),  (9.6, 37.8, 0.7),  "beard", rot=(0, 0, 8),  origin=(8.2, 34.8, -0.25))
    m.cube("h_head", "horn_l1",     (-8.4, 33.2, -1.5), (-5.4, 35.3, 1.0), "beard", rot=(0, 0, -16),origin=(-5.6, 34.2, -0.25))
    m.cube("h_head", "horn_l2",     (-9.6, 34.5, -1.2), (-7.6, 37.8, 0.7), "beard", rot=(0, 0, -8), origin=(-8.2, 34.8, -0.25))

    # ---- ARMS (Massive Stepped Tungsten/Bronze Pauldrons + Gauntlets) ----
    for side, sx, bname in (("r", 1, "right_arm"), ("l", -1, "left_arm")):
        px0, px1 = (7.6, 15.0) if sx > 0 else (-15.0, -7.6)
        tx0, tx1 = (13.1, 15.3) if sx > 0 else (-15.3, -13.1)
        m.cube(bname, f"pauldron_{side}",   (px0, 20.4, -5.6), (px1, 26.2, 5.6), "tun_brz",
               rot=(0, 0, -sx*10), origin=(sx*10.5, 24.5, 0))
        m.cube(bname, f"paul_trim_{side}",  (tx0, 21.8, -5.9), (tx1, 24.0, 5.9), "brz",
               rot=(0, 0, -sx*10), origin=(sx*10.5, 24.5, 0))
        # Muscular stone bicep
        bx0, bx1 = (8.6, 13.4) if sx > 0 else (-13.4, -8.6)
        m.cube(bname, f"bicep_{side}",      (bx0, 16.5, -3.0), (bx1, 21.4, 3.0), "skin")
        # Heavy bronze-banded tungsten forearm bracer + fist
        gx0, gx1 = (8.2, 14.2) if sx > 0 else (-14.2, -8.2)
        m.cube(bname, f"gauntlet_{side}",   (gx0, 11.4, -3.8), (gx1, 17.6, 3.8), "tun_brz")
        m.cube(bname, f"bracer_riv_{side}", (gx0 - 0.2, 13.6, -4.0), (gx1 + 0.2, 14.8, 4.0), "brz")
        fx0, fx1 = (8.6, 13.8) if sx > 0 else (-13.8, -8.6)
        m.cube(bname, f"fist_{side}",       (fx0, 8.6, -3.4), (fx1, 11.6, 3.4), "tun_dk")

    # ---- GIANT RUNIC MUKI WAR PICK-HAMMER (Child of right_arm -> pickaxe) ----
    # Held angled forward (-Z) & slightly down, matching side profile reference!
    m.cube("pickaxe", "haft_main",   (10.3, 9.6, -12.8), (12.7, 12.2, 8.8), "wood")
    m.cube("pickaxe", "haft_butt",   (9.9, 9.2, 8.2),    (13.1, 12.6, 10.6), "brz")
    m.cube("pickaxe", "haft_collar", (9.8, 9.1, -12.6),  (13.2, 12.7, -9.8), "brz")
    # Massive central hammer-pick block with glowing Osmium rune veins!
    m.cube("pickaxe", "head_hub",    (9.0, 7.6, -18.2),  (14.0, 14.4, -12.4), "tun")
    m.cube("pickaxe", "head_rune_r", (13.8, 8.6, -17.0), (14.4, 13.4, -13.6), "osm_glow", emissive=True)
    m.cube("pickaxe", "head_rune_l", (8.6, 8.6, -17.0),  (9.2, 13.4, -13.6),  "osm_glow", emissive=True)
    # Upper curved mining pick blade (pointing up-forward!)
    m.cube("pickaxe", "pick_up1",    (9.8, 14.0, -17.6), (13.2, 20.6, -13.4), "tun", rot=(-14, 0, 0), origin=(11.5, 14.4, -15.5))
    m.cube("pickaxe", "pick_glow",   (10.8, 14.6, -17.9),(12.2, 22.8, -14.8), "osm_glow", emissive=True, rot=(-22, 0, 0), origin=(11.5, 14.4, -15.5))
    m.cube("pickaxe", "pick_tip",    (10.2, 20.0, -17.0),(12.8, 24.4, -13.8), "tun_dk", rot=(-28, 0, 0), origin=(11.5, 20.2, -15.4))
    # Lower heavy bronze-capped war hammer poll!
    m.cube("pickaxe", "ham_neck",    (9.4, 3.6, -17.8),  (13.6, 7.8, -12.8),  "tun_dk")
    m.cube("pickaxe", "ham_poll",    (8.6, 1.4, -18.6),  (14.4, 4.2, -12.0),  "brz")

    # ---- STOCKY LEGS & RIVETED MINER BOOTS ----
    for side, sx, bname in (("r", 1, "right_leg"), ("l", -1, "left_leg")):
        lx0, lx1 = (1.2, 7.8) if sx > 0 else (-7.8, -1.2)
        m.cube(bname, f"thigh_{side}", (lx0 + 0.4, 6.2, -3.8), (lx1 - 0.4, 12.2, 3.8), "tun_dk")
        m.cube(bname, f"cuff_{side}",  (lx0 - 0.2, 4.6, -4.4), (lx1 + 0.2, 7.4, 4.4), "tun")
        m.cube(bname, f"boot_{side}",  (lx0, 0.0, -5.2),       (lx1, 4.8, 4.2), "tun_brz")
        m.cube(bname, f"toe_{side}",   (lx0 + 0.2, 0.0, -6.2), (lx1 - 0.2, 2.8, -4.8), "tun_dk")

    # ---- ALL 7 ANIMATIONS ALIGNED TO BossCombatManager.java ----
    # 1. idle (2.0s loop)
    a_id = m.anim("idle", 2.0, "loop")
    for t, dy, rx, p_rx, b_rx in [(0.0, 0, 0, 0, 0), (1.0, 0.7, 3, -6, 5), (2.0, 0, 0, 0, 0)]:
        a_id.pos("body", t, (0, dy, 0))
        a_id.rot("torso", t, (rx, 0, 0))
        a_id.rot("right_arm", t, (p_rx, 0, -4))
        a_id.rot("left_arm", t, (-p_rx * 0.5, 0, 4))
        a_id.rot("beard_r", t, (b_rx, 0, 0))
        a_id.rot("beard_l", t, (b_rx, 0, 0))

    # 2. walk (1.0s loop)
    a_wk = m.anim("walk", 1.0, "loop")
    for t, leg, arm, bob, yaw in [(0.0, 0, 0, 0, 0), (0.25, 28, -24, 1.0, 5), (0.5, 0, 0, 0, 0), (0.75, -28, 24, 1.0, -5), (1.0, 0, 0, 0, 0)]:
        a_wk.rot("right_leg", t, (leg, 0, 0))
        a_wk.rot("left_leg", t, (-leg, 0, 0))
        a_wk.rot("right_arm", t, (arm, 0, -6))
        a_wk.rot("left_arm", t, (-arm, 0, 6))
        a_wk.pos("body", t, (0, bob, 0))
        a_wk.rot("torso", t, (5, yaw, 0))

    # 3. attack (0.75s once)
    a_at = m.anim("attack", 0.75, "once")
    for t, rarm, tor, pk in [(0.0, (0, 0, 0), (0, 0, 0), (0, 0, 0)), (0.25, (-95, -18, -15), (-12, -22, 0), (-25, 0, 0)), (0.45, (48, 18, 12), (22, 26, 0), (35, 0, 0)), (0.75, (0, 0, 0), (0, 0, 0), (0, 0, 0))]:
        a_at.rot("right_arm", t, rarm)
        a_at.rot("torso", t, tor)
        a_at.rot("pickaxe", t, pk)

    # 4. slam (1.3s once — exact 0.80s impact telegraph!)
    a_sl = m.anim("slam", 1.3, "once")
    for t, by, tor, rarm, larm, pk in [
        (0.0,  0.0, (0, 0, 0),   (0, 0, 0),     (0, 0, 0),    (0, 0, 0)),
        (0.35, 2.2, (-18, 0, 0), (-135, 0, -15),(-110, 0, 15),(-20, 0, 0)),
        (0.68, 3.0, (-24, 0, 0), (-150, 0, -10),(-125, 0, 10),(-30, 0, 0)),
        (0.82, -3.2,(36, 0, 0),  (68, 0, 12),   (50, 0, -12), (45, 0, 0)),
        (1.05, -1.2,(16, 0, 0),  (32, 0, 6),    (24, 0, -6),  (18, 0, 0)),
        (1.30, 0.0, (0, 0, 0),   (0, 0, 0),     (0, 0, 0),    (0, 0, 0)),
    ]:
        a_sl.pos("body", t, (0, by, 0))
        a_sl.rot("torso", t, tor)
        a_sl.rot("right_arm", t, rarm)
        a_sl.rot("left_arm", t, larm)
        a_sl.rot("pickaxe", t, pk)

    # 5. summon (1.4s once)
    a_su = m.anim("summon", 1.4, "once")
    for t, tor, larm, rarm, hd in [
        (0.0,  (0, 0, 0),   (0, 0, 0),      (0, 0, 0),     (0, 0, 0)),
        (0.45, (-16, 0, 0), (-140, 0, 28),  (-40, 0, -20), (-22, 0, 0)),
        (0.95, (-20, 0, 0), (-155, 0, 35),  (-50, 0, -25), (-26, 0, 0)),
        (1.40, (0, 0, 0),   (0, 0, 0),      (0, 0, 0),     (0, 0, 0)),
    ]:
        a_su.rot("torso", t, tor)
        a_su.rot("left_arm", t, larm)
        a_su.rot("right_arm", t, rarm)
        a_su.rot("h_head", t, hd)

    # 6. lantern_flash (1.1s once — exact 0.70s flash telegraph! Previously MISSING!)
    a_lf = m.anim("lantern_flash", 1.1, "once")
    for t, hd, tor, rarm, larm in [
        (0.0,  (0, 0, 0),   (0, 0, 0),  (0, 0, 0),     (0, 0, 0)),
        (0.45, (28, 0, 0),  (16, 0, 0), (-25, 0, -25), (-25, 0, 25)),
        (0.70, (-14, 0, 0), (-12, 0, 0),(-55, 0, -55), (-55, 0, 55)),
        (0.90, (-8, 0, 0),  (-6, 0, 0), (-30, 0, -35), (-30, 0, 35)),
        (1.10, (0, 0, 0),   (0, 0, 0),  (0, 0, 0),     (0, 0, 0)),
    ]:
        a_lf.rot("h_head", t, hd)
        a_lf.rot("torso", t, tor)
        a_lf.rot("right_arm", t, rarm)
        a_lf.rot("left_arm", t, larm)

    # 7. death (1.4s hold)
    a_de = m.anim("death", 1.4, "hold")
    for t, by, brot, rarm, larm in [
        (0.0,  0.0,   (0, 0, 0),  (0, 0, 0),    (0, 0, 0)),
        (0.55, -5.0,  (28, 8, 0), (40, 0, -25), (30, 0, 25)),
        (1.15, -13.5, (86, 12, 0),(85, 0, -45), (75, 0, 40)),
        (1.40, -14.0, (90, 12, 0),(90, 0, -50), (80, 0, 45)),
    ]:
        a_de.pos("body", t, (0, by, 0))
        a_de.rot("body", t, brot)
        a_de.rot("right_arm", t, rarm)
        a_de.rot("left_arm", t, larm)

    return m.export(["idle", "walk", "attack", "slam", "summon", "lantern_flash", "death"])


# =============================================================================
# 2. EL TUNCHE, ESPECTRO DEL SILBIDO (el_tunche.bbmodel)
# =============================================================================
def build_el_tunche():
    m = BBModelBuilder("el_tunche", "world_boss_el_tunche", bg_hex="#0B1D24")
    a, ae = m.atlas, m.atlas_e

    # Palette strictly aligned to reference.png (deep petrol-teal, Inca gold Greek-key, skeletal blue-bone, cyan spiral soul!)
    RB_O = hx("#091C24"); RB_S = hx("#0F313D"); RB_B = hx("#174B5B"); RB_L = hx("#236B7E")
    GLD_O = hx("#523C12"); GLD_B = hx("#BA9436"); GLD_L = hx("#E5C45E")
    BN_O = hx("#283542"); BN_S = hx("#5B7185"); BN_B = hx("#95AEBF"); BN_L = hx("#C6DCEB"); BN_W = hx("#EBF6FF")
    BRZ_O = hx("#3A2410"); BRZ_S = hx("#754C22"); BRZ_B = hx("#AC7438"); BRZ_L = hx("#D6A05A")
    SL_O = hx("#0E2D36"); SL_S = hx("#1A6E7A"); SL_B = hx("#3CE0DA"); SL_L = hx("#9CFBF2"); SL_W = hx("#EEFFFF")

    a.alloc("robe",      16, 16, tile_cloth(RB_O, RB_S, RB_B, RB_L))
    a.alloc("robe_gold", 16, 16, tile_cloth(RB_O, RB_S, RB_B, RB_L, border_col=GLD_B, greek_key=True))
    a.alloc("stole",     16, 24, tile_cloth(RB_O, hx("#1C5766"), hx("#2D7F8F"), hx("#49A6B5"), border_col=GLD_L, greek_key=True))
    a.alloc("bone",      16, 16, tile_plate(BN_O, BN_S, BN_B, BN_L, BN_W))
    a.alloc("claw",      16, 16, tile_plate(BN_O, hx("#6B8CA8"), hx("#A6CEE8"), hx("#D6F0FF"), BN_W))
    a.alloc("cuff",      16, 16, tile_plate(BRZ_O, BRZ_S, BRZ_B, BRZ_L, GLD_L, rivets=True))

    # Bespoke 16x16 Spectral Skull Face
    def paint_tunche_skull(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=BN_B)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + 4], fill=BN_L)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=BN_S)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=BN_S)
        # Hollow dark eye sockets
        d.rectangle([x0 + 2, y0 + 4, x0 + 6, y0 + 8], fill=RB_O)
        d.rectangle([x0 + 9, y0 + 4, x0 + 13, y0 + 8], fill=RB_O)
        # Glowing cyan eye centers
        d.rectangle([x0 + 3, y0 + 5, x0 + 5, y0 + 7], fill=SL_L)
        d.rectangle([x0 + 10, y0 + 5, x0 + 12, y0 + 7], fill=SL_L)
        # Nasal cavity
        d.rectangle([x0 + 7, y0 + 8, x0 + 8, y0 + 10], fill=RB_O)
        # Skeletal grinning teeth
        d.rectangle([x0 + 3, y0 + 12, x0 + 12, y0 + 14], fill=RB_O)
        for tx in (4, 6, 8, 10, 12):
            d.line([(x0 + tx, y0 + 11), (x0 + tx, y0 + 14)], fill=BN_W)

    a.alloc("skull_face", 16, 16, paint_tunche_skull)

    # Bespoke Emissive Spiral Soul Core (16x16 `_e` texture!)
    def paint_spiral_soul(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=SL_S)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=SL_B)
        d.rectangle([x0 + 3, y0 + 3, x0 + w - 4, y0 + h - 4], fill=SL_L)
        # Crisp spiral glyph in blazing white-cyan
        pts = [
            (x0+4,y0+4,x0+11,y0+4), (x0+11,y0+4,x0+11,y0+11),
            (x0+5,y0+11,x0+11,y0+11), (x0+5,y0+6,x0+5,y0+11),
            (x0+5,y0+6,x0+9,y0+6), (x0+9,y0+6,x0+9,y0+9), (x0+7,y0+8,x0+8,y0+9),
        ]
        for ln in pts:
            d.line([(ln[0], ln[1]), (ln[2], ln[3])], fill=SL_W)
    ae.alloc("soul_spiral", 16, 16, paint_spiral_soul)
    ae.alloc("eye_e",       8,  8,  tile_crystal(SL_B, SL_B, SL_L, SL_W, SL_W, SL_W))
    ae.alloc("claw_e",      16, 16, tile_crystal(SL_S, SL_B, SL_L, SL_W, SL_W, SL_W))

    # ---- BONE HIERARCHY (Floating Wraith, Y = 5..49) ----
    m.bone("root",          (0, 0, 0))
    m.bone("body",          (0, 22, 0),   "root")
    m.bone("torso",         (0, 22, 0),   "body")
    m.bone("cloak",         (0, 34, 4.5), "torso")
    m.bone("robe_hem",      (0, 17, 0),   "torso")
    m.bone("h_head",        (0, 35, 0),   "torso")
    m.bone("hood_tail",     (0, 42, 4.5), "h_head")
    m.bone("tag_name",      (0, 51, 0),   "torso")
    m.bone("right_arm",     (9.5, 33, 0), "torso")
    m.bone("right_forearm", (11.5, 22, 0),"right_arm")
    m.bone("left_arm",      (-9.5, 33, 0),"torso")
    m.bone("left_forearm",  (-11.5, 22, 0),"left_arm")

    # ---- TORSO: Skeletal Ribcage + Glowing Spiral Soul Core + Embroidered Andean Robes & Stoles! ----
    m.cube("torso", "inner_void",  (-5.5, 17.5, -3.5), (5.5, 34.5, 3.8), "robe")
    m.cube("torso", "spine_col",   (-1.2, 18.0, 0.2),  (1.2, 35.0, 2.4), "bone")
    # Sculpted 4 pairs of exposed pale ribs framing the glowing spiral soul!
    for ry in (22.5, 25.2, 27.9, 30.6):
        m.cube("torso", f"rib_r_{ry}", (2.4, ry, -4.4),  (5.2, ry + 1.3, -1.8), "bone")
        m.cube("torso", f"rib_l_{ry}", (-5.2, ry, -4.4), (-2.4, ry + 1.3, -1.8), "bone")
    # Glowing Spiral Soul Core suspended inside ribcage (`_e` emissive!)
    m.cube("torso", "soul_core",   (-2.6, 23.6, -4.7), (2.6, 30.2, -1.6), "soul_spiral", emissive=True)
    # Ornate High Mantle Shoulder Cape with Inca Gold Greek-Key Trim!
    m.cube("torso", "mantle_top",  (-9.6, 31.2, -5.0), (9.6, 35.2, 5.2), "robe_gold")
    m.cube("torso", "collar_back", (-6.2, 34.8, 2.2),  (6.2, 37.8, 5.6), "robe_gold")
    # Twin long hanging Andean embroidered stoles + silver diamond collar clasps!
    for side, sx in (("r", 1), ("l", -1)):
        x0, x1 = (3.4, 6.2) if sx > 0 else (-6.2, -3.4)
        m.cube("torso", f"stole_{side}",  (x0, 12.0, -5.4), (x1, 35.0, -4.4), "stole")
        m.cube("torso", f"clasp_{side}",  (sx*2.6 - 1.2, 31.4, -6.0), (sx*2.6 + 1.2, 33.8, -5.0), "bone",
               rot=(0, 0, 45), origin=(sx*2.6, 32.6, -5.5))
    # Waist golden Greek-key sash
    m.cube("torso", "sash_band",   (-6.4, 19.6, -4.8), (6.4, 22.0, 4.6), "robe_gold")

    # ---- BILLOWING CLOAK & FLOATING TATTERED HEM (Seamless sweeping drape!) ----
    m.cube("cloak", "cloak_upper", (-8.8, 17.5, 4.0), (8.8, 34.6, 5.4), "robe", rot=(-10, 0, 0), origin=(0, 34.5, 4.6))
    m.cube("cloak", "cloak_lower", (-7.6, 5.5, 6.6),  (7.6, 19.2, 7.9), "robe", rot=(-15, 0, 0), origin=(0, 18.2, 7.2))
    m.cube("cloak", "cloak_tail",  (-3.2, 1.5, 9.6),  (3.2, 8.2, 10.7), "robe", rot=(-18, 0, 0), origin=(0, 7.0, 10.1))
    # Jagged floating tattered robe strips hanging below waist
    strips = [
        ("hem_c",  (-2.8, 5.5, -4.2), (2.8, 19.8, 4.0)),
        ("hem_r1", (2.6,  8.5, -4.0), (6.0, 19.8, 3.8)),
        ("hem_l1", (-6.0, 9.8, -4.0), (-2.6, 19.8, 3.8)),
        ("hem_r2", (5.5, 11.5, -2.5), (7.6, 19.8, 3.5)),
        ("hem_l2", (-7.6,12.0, -2.5), (-5.5, 19.8, 3.5)),
    ]
    for nm, p0, p1 in strips:
        m.cube("robe_hem", nm, p0, p1, "robe")

    # ---- HEAD: Skeletal Skull + Blazing Eyes + Deep Curved Pointed Andean Hood! ----
    m.cube("h_head", "skull",      (-3.8, 36.2, -4.4), (3.8, 43.2, 2.8), "bone",
           face_tiles={"north": ("skull_face", False)})
    m.cube("h_head", "skull_jaw",  (-2.6, 35.0, -4.2), (2.6, 36.6, 0.8), "bone")
    m.cube("h_head", "eye_r",      (0.8, 39.4, -4.65), (2.6, 40.9, -4.3), "eye_e", emissive=True)
    m.cube("h_head", "eye_l",      (-2.6, 39.4, -4.65), (-0.8, 40.9, -4.3), "eye_e", emissive=True)
    # Sculpted deep overhanging pointed hood with golden Inca brow trim!
    m.cube("h_head", "hood_top",   (-5.4, 43.4, -5.8), (5.4, 46.2, 5.4), "robe_gold")
    m.cube("h_head", "hood_crest", (-3.8, 46.0, -4.2), (3.8, 47.6, 5.2), "robe")
    m.cube("h_head", "hood_r",     (4.2, 34.6, -5.8),  (5.8, 44.2, 5.2), "robe_gold")
    m.cube("h_head", "hood_l",     (-5.8, 34.6, -5.8), (-4.2, 44.2, 5.2), "robe_gold")
    m.cube("h_head", "hood_back",  (-5.4, 34.6, 3.4),  (5.4, 45.2, 5.6), "robe")
    # Smoothly chained drooping curved spectral hood tail behind skull (100% overlapping joints!)
    m.cube("hood_tail", "htail_1", (-3.6, 40.4, 4.4),  (3.6, 45.4, 10.6), "robe", rot=(-18, 0, 0), origin=(0, 43.2, 5.0))
    m.cube("hood_tail", "htail_2", (-2.3, 37.8, 8.8),  (2.3, 42.2, 14.0), "robe", rot=(-42, 0, 0), origin=(0, 40.6, 9.6))
    m.cube("hood_tail", "htail_3", (-1.1, 34.6, 11.4), (1.1, 38.6, 15.6), "robe", rot=(-64, 0, 0), origin=(0, 37.6, 12.2))

    # ---- SKELETAL ARMS + TATTERED SLEEVES + RUNIC BRONZE CUFFS + SCYTHE CLAWS! ----
    for side, sx, up_b, lo_b in (("r", 1, "right_arm", "right_forearm"), ("l", -1, "left_arm", "left_forearm")):
        cx0, cx1 = (7.5, 14.0) if sx > 0 else (-14.0, -7.5)
        sx0, sx1 = (8.4, 13.2) if sx > 0 else (-13.2, -8.4)
        # Layered wide peaked shoulder sleeve
        m.cube(up_b, f"sh_cap_{side}",    (cx0, 30.0, -4.4), (cx1, 34.8, 4.4), "robe_gold",
               rot=(0, 0, -sx*16), origin=(sx*9.5, 33, 0))
        m.cube(up_b, f"sleeve_{side}",    (sx0, 22.8, -3.2), (sx1, 31.0, 3.2), "robe",
               rot=(0, 0, -sx*10), origin=(sx*9.5, 33, 0))
        # Twin exposed thin skeletal forearm bones!
        fx = sx * 11.4
        m.cube(lo_b, f"radius_{side}",    (fx - 1.1, 15.6, -1.2), (fx - 0.1, 23.4, 0.2), "bone", rot=(0, 0, -sx*10), origin=(fx, 22, 0))
        m.cube(lo_b, f"ulna_{side}",      (fx + 0.3, 15.6, 0.0),  (fx + 1.2, 23.4, 1.3), "bone", rot=(0, 0, -sx*10), origin=(fx, 22, 0))
        # Engraved runic bronze wrist cuff
        m.cube(lo_b, f"cuff_{side}",      (fx - 1.8, 13.8, -2.0), (fx + 1.8, 16.4, 2.0), "cuff")
        # Skeletal palm + 3 continuous razor-sharp curved ice-pale scythe claws (0 gap between base & glowing tip!)
        m.cube(lo_b, f"palm_{side}",      (fx - 1.6, 10.6, -1.8), (fx + 1.6, 14.0, 1.8), "bone")
        for ci, cz, ang in ((0, -1.6, 16), (1, 0.0, 4), (2, 1.6, -8)):
            m.cube(lo_b, f"claw_{side}_{ci}",  (fx - 0.58, 4.4, cz - 0.52), (fx + 0.58, 11.2, cz + 0.52), "claw",
                   rot=(ang, 0, sx*8), origin=(fx, 10.8, cz))
            # Glowing tapered tip shares the EXACT same pivot (fx, 10.8, cz) and rotation so it NEVER detaches!
            m.cube(lo_b, f"claw_t_{side}_{ci}",(fx - 0.36, 1.2, cz - 0.36), (fx + 0.36, 5.2, cz + 0.36), "claw_e", emissive=True,
                   rot=(ang, 0, sx*8), origin=(fx, 10.8, cz))

    # ---- ALL 6 ANIMATIONS ALIGNED TO BossCombatManager.java ----
    # 1. idle (2.4s loop — eerie floating levitation)
    a_id = m.anim("idle", 2.4, "loop")
    for t, dy, clk, arm in [(0.0, 0, 0, 0), (1.2, 2.6, 10, -10), (2.4, 0, 0, 0)]:
        a_id.pos("body", t, (0, dy, 0))
        a_id.rot("cloak", t, (clk, 0, 0))
        a_id.rot("hood_tail", t, (clk * 0.7, 0, 0))
        a_id.rot("robe_hem", t, (clk * 0.6, 0, 0))
        a_id.rot("right_arm", t, (arm, 0, -8))
        a_id.rot("left_arm", t, (arm, 0, 8))

    # 2. walk (1.2s loop — predatory forward glide)
    a_wk = m.anim("walk", 1.2, "loop")
    for t, dy, rx, arm, clk in [(0.0, 0.5, 16, 22, 18), (0.6, 2.4, 22, 32, 28), (1.2, 0.5, 16, 22, 18)]:
        a_wk.pos("body", t, (0, dy, 0))
        a_wk.rot("torso", t, (rx, 0, 0))
        a_wk.rot("right_arm", t, (arm, 0, -12))
        a_wk.rot("left_arm", t, (arm, 0, 12))
        a_wk.rot("cloak", t, (clk, 0, 0))
        a_wk.rot("robe_hem", t, (clk * 0.8, 0, 0))

    # 3. whistle (1.1s once — exact 0.9s telegraph!)
    a_wh = m.anim("whistle", 1.1, "once")
    for t, by, hd, tor, rarm, larm in [
        (0.0,  0.0, (0, 0, 0),   (0, 0, 0),   (0, 0, 0),     (0, 0, 0)),
        (0.35, 3.8, (-28, 0, 0), (-14, 0, 0), (-45, 0, -48), (-45, 0, 48)),
        (0.85, 4.5, (-34, 0, 0), (-18, 0, 0), (-55, 0, -58), (-55, 0, 58)),
        (1.10, 0.0, (0, 0, 0),   (0, 0, 0),   (0, 0, 0),     (0, 0, 0)),
    ]:
        a_wh.pos("body", t, (0, by, 0))
        a_wh.rot("h_head", t, hd)
        a_wh.rot("torso", t, tor)
        a_wh.rot("right_arm", t, rarm)
        a_wh.rot("left_arm", t, larm)

    # 4. dash (0.85s once — lunging double-claw blitz!)
    a_da = m.anim("dash", 0.85, "once")
    for t, tor, rarm, larm, rf, lf in [
        (0.0,  (0, 0, 0),  (0, 0, 0),     (0, 0, 0),    (0, 0, 0),  (0, 0, 0)),
        (0.25, (38, 0, 0), (-85, 25, -20),(-85, -25, 20),(-30, 0, 0),(-30, 0, 0)),
        (0.55, (28, 0, 0), (45, -35, 25), (45, 35, -25),(20, 0, 0), (20, 0, 0)),
        (0.85, (0, 0, 0),  (0, 0, 0),     (0, 0, 0),    (0, 0, 0),  (0, 0, 0)),
    ]:
        a_da.rot("torso", t, tor)
        a_da.rot("right_arm", t, rarm)
        a_da.rot("left_arm", t, larm)
        a_da.rot("right_forearm", t, rf)
        a_da.rot("left_forearm", t, lf)

    # 5. scythe_arc (1.1s once — wide frost-mist twin claw cleave!)
    a_sc = m.anim("scythe_arc", 1.1, "once")
    for t, ty, rarm, larm in [
        (0.0,  0,   (0, 0, 0),      (0, 0, 0)),
        (0.32, -45, (-90, 0, -50),  (-55, 0, 30)),
        (0.65, 55,  (-45, 45, 35),  (-95, -35, -35)),
        (1.10, 0,   (0, 0, 0),      (0, 0, 0)),
    ]:
        a_sc.rot("torso", t, (12 if abs(ty) > 0 else 0, ty, 0))
        a_sc.rot("right_arm", t, rarm)
        a_sc.rot("left_arm", t, larm)

    # 6. death (1.5s hold)
    a_de = m.anim("death", 1.5, "hold")
    for t, by, ry, rx, sc in [
        (0.0,  0.0,   0,   0,  (1.0, 1.0, 1.0)),
        (0.55, 5.0,   120, -15,(1.05, 1.05, 1.05)),
        (1.20, -14.0, 290, 70, (0.7, 0.7, 0.7)),
        (1.50, -18.0, 360, 90, (0.4, 0.4, 0.4)),
    ]:
        a_de.pos("body", t, (0, by, 0))
        a_de.rot("body", t, (rx, ry, 0))
        a_de.scale("body", t, sc)

    return m.export(["idle", "walk", "whistle", "dash", "scythe_arc", "death"])


# =============================================================================
# 3. AMARU, SERPIENTE DE LOS DOS MUNDOS (amaru_boss.bbmodel)
# =============================================================================
def build_amaru_boss():
    m = BBModelBuilder("amaru_boss", "world_boss_amaru", bg_hex="#241638")
    a, ae = m.atlas, m.atlas_e

    # Palette strictly aligned to reference.png (Amethyst scales, Inca gold belly/wings/halo, Iridium gems, Solar glow!)
    AM_O = hx("#241638"); AM_S = hx("#472E70"); AM_B = hx("#6E4EA3"); AM_L = hx("#9C7ED1"); AM_H = hx("#D6C6F7")
    GL_O = hx("#66410B"); GL_S = hx("#B37817"); GL_B = hx("#E8B028"); GL_L = hx("#F7D454"); GL_H = hx("#FFF4BD")
    IV_B = hx("#FFFDF0"); IV_S = hx("#E6DFC5")
    IR_S = hx("#583E7D"); IR_B = hx("#9A83C4"); IR_L = hx("#DCD5F2"); IR_W = hx("#FFFDF0")
    SL_B = hx("#FFCC33"); SL_L = hx("#FFEE8C"); SL_W = hx("#FFFDF0")

    a.alloc("scales",  16, 16, tile_scales(AM_O, AM_S, AM_B, AM_L, AM_H))
    a.alloc("sc_dk",   16, 16, tile_scales(AM_O, hx("#331E54"), AM_S, AM_B, AM_L))
    a.alloc("belly",   16, 16, tile_plate(GL_O, GL_S, GL_B, GL_L, GL_H))
    a.alloc("gold",    16, 16, tile_plate(GL_O, GL_S, GL_B, GL_L, GL_H, rivets=True))
    a.alloc("feather", 16, 16, tile_cloth(AM_O, AM_S, AM_B, AM_L, border_col=GL_L))
    a.alloc("f_tip",   16, 16, tile_plate(GL_S, IV_S, IV_B, IV_B, IV_B))
    a.alloc("teeth",   8,  8,  tile_plate(AM_S, IV_S, IV_B, IV_B, IV_B))

    # Emissive `_e` tiles: rich warm solar gold crown/eyes/sunburst + vibrant purple Iridium halo gems!
    ae.alloc("solar_e", 16, 16, tile_crystal(GL_B, hx("#F2B824"), hx("#FFE05C"), hx("#FFF4A8"), hx("#FFFBE0"), SL_W))
    ae.alloc("eye_e",   8,  8,  tile_crystal(GL_B, hx("#FFB81C"), hx("#FFE066"), hx("#FFF7BA"), SL_W, SL_W))
    ae.alloc("irid_e",  16, 16, tile_crystal(hx("#4A2678"), hx("#7C4DFF"), hx("#B388FF"), hx("#E5D4FF"), IR_W, IR_W))

    # ---- BONE HIERARCHY (Monumental Hovering Winged Solar Serpent-Dragon!) ----
    m.bone("root",       (0, 0, 0))
    m.bone("body",       (0, 26, 0),   "root")
    m.bone("torso",      (0, 26, 0),   "body")
    m.bone("neck",       (0, 34, -2),  "torso")
    m.bone("h_head",     (0, 42, -6),  "neck")
    m.bone("jaw",        (0, 40.5, -8),"h_head")
    m.bone("solar_halo", (0, 46, -2.5),"h_head")
    m.bone("tag_name",   (0, 62, -4),  "torso")
    m.bone("wing_r_in",  (5.0, 31, 2), "torso")
    m.bone("wing_r_out", (18.5, 37, 4),"wing_r_in")
    m.bone("wing_l_in",  (-5.0, 31, 2),"torso")
    m.bone("wing_l_out", (-18.5, 37, 4),"wing_l_in")
    m.bone("tail_1",     (0, 20, 2),   "torso")
    m.bone("tail_2",     (0, 11, 10),  "tail_1")
    m.bone("tail_3",     (0, 12, 22),  "tail_2")
    m.bone("tail_fan",   (0, 12.5, 33),"tail_3")

    # ---- TORSO & SERPENTINE ARCHED NECK (Gold Belly Plates + Amethyst Scales + Dorsal Spines) ----
    m.cube("torso", "chest_body",  (-4.6, 20.5, -4.2), (4.6, 34.5, 5.2), "scales")
    m.cube("torso", "chest_belly", (-4.0, 20.5, -5.0), (4.0, 34.5, -3.4), "belly")
    m.cube("torso", "chest_ridge", (-1.5, 22.0, 4.6),  (1.5, 33.5, 7.0), "sc_dk")
    # Arched Neck
    m.cube("neck", "neck_main",    (-3.8, 33.0, -7.2), (3.8, 43.0, 1.2), "scales", rot=(16, 0, 0), origin=(0, 34, -2))
    m.cube("neck", "neck_belly",   (-3.2, 33.0, -7.8), (3.2, 42.5, -6.2), "belly", rot=(16, 0, 0), origin=(0, 34, -2))
    for ny in (35.0, 38.2, 41.0):
        m.cube("neck", f"nspine_{ny}", (-1.2, ny, 0.2), (1.2, ny + 2.2, 2.8), "sc_dk")

    # ---- DRAGON HEAD + ARTICULATED JAW + ICONIC 11-RAY RADIANT SOLAR DISK HALO CROWN! ----
    m.cube("h_head", "cranium",    (-4.4, 41.2, -11.4), (4.4, 47.2, -3.2), "scales")
    m.cube("h_head", "snout_up",   (-3.4, 41.6, -17.4), (3.4, 45.4, -10.8), "scales")
    m.cube("h_head", "forehead_g", (-1.8, 46.2, -11.8), (1.8, 48.0, -7.2), "solar_e", emissive=True)
    # Glowing Solar-Gold Dragon Eyes!
    m.cube("h_head", "eye_r",      (3.8, 43.2, -11.2),  (4.8, 45.6, -8.2), "eye_e", emissive=True)
    m.cube("h_head", "eye_l",      (-4.8, 43.2, -11.2), (-3.8, 45.6, -8.2), "eye_e", emissive=True)
    # Twin Swept Dragon Ear-Horns + Upper Fangs
    m.cube("h_head", "horn_r",     (2.6, 46.2, -6.2),   (4.6, 51.0, -2.8), "sc_dk", rot=(-28, 0, -18), origin=(3.6, 46.8, -5.0))
    m.cube("h_head", "horn_l",     (-4.6, 46.2, -6.2),  (-2.6, 51.0, -2.8), "sc_dk", rot=(-28, 0, 18), origin=(-3.6, 46.8, -5.0))
    m.cube("h_head", "fang_r",     (2.0, 40.6, -16.8),  (3.0, 41.8, -15.4), "teeth")
    m.cube("h_head", "fang_l",     (-3.0, 40.6, -16.8), (-2.0, 41.8, -15.4), "teeth")
    # Articulated Lower Jaw!
    m.cube("jaw", "jaw_main",      (-3.0, 39.4, -16.8), (3.0, 41.6, -8.6), "scales")
    m.cube("jaw", "jaw_chin",      (-2.6, 38.8, -16.2), (2.6, 39.8, -9.2), "belly")

    # Iconic Radiant Inca Sun-Disk Halo behind head (central glowing sun + 9 long golden fan rays with purple Iridium gems!)
    m.cube("solar_halo", "halo_sun", (-4.2, 43.8, -3.6), (4.2, 51.6, -1.4), "solar_e", emissive=True)
    m.cube("solar_halo", "halo_rim", (-5.6, 42.6, -3.2), (5.6, 52.8, -1.8), "gold")
    for idx, ang in enumerate((-108, -81, -54, -27, 0, 27, 54, 81, 108)):
        r_len = 11.2 if ang == 0 else (9.6 if abs(ang) <= 54 else 8.2)
        m.cube("solar_halo", f"ray_{idx}", (-1.35, 47.6, -3.3), (1.35, 47.6 + r_len, -1.7), "gold",
               rot=(0, 0, ang), origin=(0, 47.6, -2.5))
        if abs(ang) <= 81:
            m.cube("solar_halo", f"ray_gem_{idx}", (-0.75, 51.0, -3.65), (0.75, 51.0 + r_len * 0.45, -1.35), "irid_e", emissive=True,
                   rot=(0, 0, ang), origin=(0, 47.6, -2.5))

    # ---- SWEEPING ARTICULATED FEATHERED ANDEAN WINGS (Flush leading edge, ZERO wingtip gap!) ----
    for side, sx, w_in, w_out in (("r", 1, "wing_r_in", "wing_r_out"), ("l", -1, "wing_l_in", "wing_l_out")):
        # Inner golden leading wing-arm
        x0, x1 = (4.2, 20.5) if sx > 0 else (-20.5, -4.2)
        m.cube(w_in, f"arm_in_{side}", (x0, 31.2, 0.8), (x1, 34.4, 4.2), "gold",
               rot=(0, 0, sx*22), origin=(sx*5.0, 32.0, 2.5))
        # 4 stepped secondary purple-gold feathers tucked flush into inner arm!
        for fi in range(4):
            fx = sx * (7.5 + fi * 3.1)
            flen = 11.0 + fi * 1.4
            fy = 32.6 + fi * 1.35
            m.cube(w_in, f"f_in_{side}_{fi}", (fx - 1.45, fy - flen, 1.5), (fx + 1.45, fy + 1.0, 3.4), "feather",
                   rot=(8, 0, sx*(14 - fi*4)), origin=(fx, fy, 2.4))
            m.cube(w_in, f"fg_in_{side}_{fi}", (fx - 1.15, fy - flen - 2.0, 1.7), (fx + 1.15, fy - flen + 0.4, 3.2), "gold",
                   rot=(8, 0, sx*(14 - fi*4)), origin=(fx, fy, 2.4))
        # Outer wing leading golden bone extending dramatically outward & upward!
        ox0, ox1 = (17.5, 36.5) if sx > 0 else (-36.5, -17.5)
        m.cube(w_out, f"arm_out_{side}", (ox0, 37.4, 2.2), (ox1, 40.4, 5.2), "gold",
               rot=(0, 0, sx*20), origin=(sx*18.5, 38.0, 3.7))
        # 5 long primary feathered pinions anchored directly along the sloped +20 deg leading bone!
        for fi in range(5):
            dx = 1.8 + fi * 3.55
            fx = sx * (18.5 + dx)
            # Exact Y along the +20 deg leading arm!
            fy = 38.8 + dx * math.tan(math.radians(20.0))
            flen = 15.5 - fi * 1.0
            fang = sx * (-12 - fi * 10)
            m.cube(w_out, f"f_out_{side}_{fi}", (fx - 1.5, fy - flen, 2.8), (fx + 1.5, fy + 0.6, 4.6), "feather",
                   rot=(10, 0, fang), origin=(fx, fy, 3.7))
            tip_t = "f_tip" if fi >= 3 else "gold"
            m.cube(w_out, f"ft_out_{side}_{fi}", (fx - 1.2, fy - flen - 2.8, 3.0), (fx + 1.2, fy - flen + 0.4, 4.4), tip_t,
                   rot=(10, 0, fang), origin=(fx, fy, 3.7))

    # ---- SERPENTINE S-CURVE BODY & RADIANT GOLDEN SUNBURST TAIL FAN (Smooth S-flow!) ----
    m.cube("tail_1", "t1_body",  (-4.2, 11.8, 0.0),  (4.2, 22.0, 10.8), "scales", rot=(-28, 0, 0), origin=(0, 20, 2))
    m.cube("tail_1", "t1_belly", (-3.6, 10.8, -0.4), (3.6, 21.5, 2.2),  "belly",  rot=(-28, 0, 0), origin=(0, 20, 2))
    m.cube("tail_1", "t1_sp",    (-1.2, 14.5, 9.4),  (1.2, 20.5, 12.0), "sc_dk",  rot=(-28, 0, 0), origin=(0, 20, 2))
    # Segment 2: smooth flowing arch back
    m.cube("tail_2", "t2_body",  (-3.6, 9.6, 9.2),   (3.6, 16.6, 22.8), "scales", rot=(8, 0, 0), origin=(0, 12, 10))
    m.cube("tail_2", "t2_belly", (-3.0, 8.6, 9.5),   (3.0, 10.6, 22.5), "belly",  rot=(8, 0, 0), origin=(0, 12, 10))
    for tz in (12.0, 16.0, 20.0):
        m.cube("tail_2", f"t2_sp_{tz}", (-1.0, 16.2, tz), (1.0, 18.4, tz + 2.2), "sc_dk")
    # Segment 3: tapering serpentine rear coil
    m.cube("tail_3", "t3_body",  (-2.8, 10.4, 21.6), (2.8, 15.8, 33.6), "scales", rot=(-4, 0, 0), origin=(0, 12.5, 22))
    m.cube("tail_3", "t3_belly", (-2.2, 9.6, 21.8),  (2.2, 11.2, 33.4), "belly",  rot=(-4, 0, 0), origin=(0, 12.5, 22))
    m.cube("tail_3", "t3_sp",    (-0.9, 15.4, 25.0), (0.9, 17.4, 30.5), "sc_dk")
    # Radiant 5-plume Golden Sunburst Tail Fan (`_e` glowing!)
    m.cube("tail_fan", "fan_core",  (-2.2, 10.6, 32.8), (2.2, 14.4, 37.5), "gold")
    m.cube("tail_fan", "fan_main",  (-1.4, 11.2, 36.8), (1.4, 13.8, 44.2), "solar_e", emissive=True)
    for fi, ay, ax in ((0, 0, 32), (1, 0, -32), (2, 28, 0), (3, -28, 0)):
        m.cube("tail_fan", f"fan_ray_{fi}", (-1.0, 11.5, 35.0), (1.0, 13.5, 41.8), "solar_e", emissive=True,
               rot=(ax, ay, 0), origin=(0, 12.5, 34.5))

    # ---- ALL 7 ANIMATIONS ALIGNED TO BossCombatManager.java ----
    # 1. idle (2.2s loop — majestic hovering wingbeats + serpentine tail wave!)
    a_id = m.anim("idle", 2.2, "loop")
    for t, by, wi, wo, t1, t2, t3 in [
        (0.0,  0.0,  18,  10,  4,  -6,  8),
        (0.55, 2.8, -22, -16, -6,   8, -10),
        (1.10, 0.5,  18,  10,  4,  -6,  8),
        (1.65, 2.8, -22, -16, -6,   8, -10),
        (2.20, 0.0,  18,  10,  4,  -6,  8),
    ]:
        a_id.pos("body", t, (0, by, 0))
        a_id.rot("wing_r_in", t, (0, wi, -wi * 0.7))
        a_id.rot("wing_r_out", t, (0, wo, -wo * 0.6))
        a_id.rot("wing_l_in", t, (0, -wi, wi * 0.7))
        a_id.rot("wing_l_out", t, (0, -wo, wo * 0.6))
        a_id.rot("tail_1", t, (t1, t1 * 1.4, 0))
        a_id.rot("tail_2", t, (t2, t2 * 1.6, 0))
        a_id.rot("tail_3", t, (t3, t3 * 1.8, 0))

    # 2. walk (1.4s loop — powerful forward aerial glide)
    a_wk = m.anim("walk", 1.4, "loop")
    for t, by, wi, wo, ty in [(0.0, 0, 26, 14, 10), (0.7, 3.2, -28, -20, -10), (1.4, 0, 26, 14, 10)]:
        a_wk.pos("body", t, (0, by, 0))
        a_wk.rot("torso", t, (14, 0, 0))
        a_wk.rot("wing_r_in", t, (0, wi, -wi * 0.8))
        a_wk.rot("wing_r_out", t, (0, wo, -wo * 0.7))
        a_wk.rot("wing_l_in", t, (0, -wi, wi * 0.8))
        a_wk.rot("wing_l_out", t, (0, -wo, wo * 0.7))
        a_wk.rot("tail_1", t, (0, ty, 0))
        a_wk.rot("tail_2", t, (0, -ty * 1.3, 0))
        a_wk.rot("tail_3", t, (0, ty * 1.5, 0))

    # 3. attack (0.85s once — lunging dragon bite!)
    a_at = m.anim("attack", 0.85, "once")
    for t, nk, hd, jw in [(0.0, 0, 0, 0), (0.28, -22, -12, 34), (0.50, 28, 12, 5), (0.85, 0, 0, 0)]:
        a_at.rot("neck", t, (nk, 0, 0))
        a_at.rot("h_head", t, (hd, 0, 0))
        a_at.rot("jaw", t, (jw, 0, 0))

    # 4. storm_call (1.5s once — synced to 1.2s telegraph!)
    a_st = m.anim("storm_call", 1.5, "once")
    for t, by, tor, nk, jw, wi, hr in [
        (0.0,  0.0,  0,   0,   0,   0,   0),
        (0.45, 6.0, -20, -24,  32, -32,  90),
        (1.15, 7.5, -26, -30,  42, -38,  270),
        (1.50, 0.0,  0,   0,   0,   0,   360),
    ]:
        a_st.pos("body", t, (0, by, 0))
        a_st.rot("torso", t, (tor, 0, 0))
        a_st.rot("neck", t, (nk, 0, 0))
        a_st.rot("jaw", t, (jw, 0, 0))
        a_st.rot("wing_r_in", t, (0, wi, -wi * 0.7))
        a_st.rot("wing_l_in", t, (0, -wi, wi * 0.7))
        a_st.rot("solar_halo", t, (0, 0, hr))

    # 5. solar_roar (1.3s once — synced to 1.0s telegraph! Previously MISSING!)
    a_sr = m.anim("solar_roar", 1.3, "once")
    for t, nk, hd, jw, wi, hs in [
        (0.0,  0,   0,   0,   0,  (1.0, 1.0, 1.0)),
        (0.55,-26, -16,  14, -24, (1.18, 1.18, 1.18)),
        (0.95, 22,  10,  46,  28, (1.30, 1.30, 1.30)),
        (1.30, 0,   0,   0,   0,  (1.0, 1.0, 1.0)),
    ]:
        a_sr.rot("neck", t, (nk, 0, 0))
        a_sr.rot("h_head", t, (hd, 0, 0))
        a_sr.rot("jaw", t, (jw, 0, 0))
        a_sr.rot("wing_r_in", t, (0, wi, -wi * 0.5))
        a_sr.rot("wing_l_in", t, (0, -wi, wi * 0.5))
        a_sr.scale("solar_halo", t, hs)

    # 6. tail_sweep (0.95s once — synced to 0.65s telegraph! Previously MISSING!)
    a_ts = m.anim("tail_sweep", 0.95, "once")
    for t, by, t1, t2, t3, tf in [
        (0.0,   0,   0,   0,   0,   0),
        (0.32, -45, -35, -35, -30, -20),
        (0.65,  85,  45,  50,  45,  30),
        (0.95,  0,   0,   0,   0,   0),
    ]:
        a_ts.rot("torso", t, (0, by, 0))
        a_ts.rot("tail_1", t, (0, t1, 0))
        a_ts.rot("tail_2", t, (0, t2, 0))
        a_ts.rot("tail_3", t, (0, t3, 0))
        a_ts.rot("tail_fan", t, (0, tf, 0))

    # 7. death (1.7s hold)
    a_de = m.anim("death", 1.7, "hold")
    for t, by, brot, wi, jw in [
        (0.0,  0.0,  (0, 0, 0),   0,  0),
        (0.55, 4.0,  (-20, 0, 0),-20, 38),
        (1.35,-16.0, (48, 0, 82), 45, 20),
        (1.70,-18.0, (55, 0, 88), 52, 12),
    ]:
        a_de.pos("body", t, (0, by, 0))
        a_de.rot("body", t, brot)
        a_de.rot("wing_r_in", t, (0, wi, -wi))
        a_de.rot("wing_l_in", t, (0, -wi, wi))
        a_de.rot("jaw", t, (jw, 0, 0))

    return m.export(["idle", "walk", "attack", "storm_call", "solar_roar", "tail_sweep", "death"])


if __name__ == "__main__":
    build_el_muki()
    build_el_tunche()
    build_amaru_boss()
    print("WAVE 1 (ALL 3 WORLD BOSSES) BUILT & DEPLOYED TO MASTER + BETTERMODEL!")
