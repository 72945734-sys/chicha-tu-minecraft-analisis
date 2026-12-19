#!/usr/bin/env python3
"""
Chicha tu Minecraft — Wave 3 La Rinconada Mobs Sculptor (BetterModel 3.8.0)

Generates master & production .bbmodel files (Blockbench 5.0 `free`, dual 128x128
default + native `_e` emissive textures, 0 #000000, 100% binary alpha) faithful to
the official concept sheets in assets-source/08_JEFES_Y_MOBS/mobs_la_rinconada/:
  1. Gólem de Escarcha  (golem_escarcha.bbmodel)   — idle, walk, attack, death
  2. Espectro de Altura (espectro_altura.bbmodel)  — idle, walk, attack, death
  3. Minero Congelado   (minero_congelado.bbmodel) — idle, walk, attack, death
"""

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
# 1. GÓLEM DE ESCARCHA (golem_escarcha.bbmodel)
# =============================================================================
def build_golem_escarcha():
    m = BBModelBuilder("golem_escarcha", "mobs_la_rinconada", bg_hex="#1B191C")
    a, ae = m.atlas, m.atlas_e

    # Palette from reference_golem_escarcha.png (Zero #000000!)
    BSL_O = hx("#1B191C"); BSL_S = hx("#292529"); BSL_B = hx("#383236"); BSL_L = hx("#4B4449"); BSL_H = hx("#61585E")
    VEN_S = hx("#6E4B26"); VEN_B = hx("#A6753D"); VEN_L = hx("#D6A05C")
    SNW_O = hx("#7E9BB8"); SNW_S = hx("#ABC5DE"); SNW_B = hx("#D2E5F5"); SNW_L = hx("#EBF6FF"); SNW_H = hx("#F7FCFF")
    ICE_O = hx("#1E6796"); ICE_S = hx("#3896CF"); ICE_B = hx("#69C7FA"); ICE_L = hx("#A6E5FF"); ICE_H = hx("#DCF7FF"); ICE_W = hx("#F2FDFF")

    def paint_basalt_veins(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(BSL_O, BSL_S, BSL_B, BSL_L, BSL_H)(d, x0, y0, w, h)
        # Signature golden-copper mineral cracks veining across basalt stone!
        d.line([(x0 + 2, y0 + h // 2), (x0 + w // 2, y0 + h // 2), (x0 + w - 3, y0 + h // 2 - 2)], fill=VEN_B)
        d.line([(x0 + w // 2, y0 + 2), (x0 + w // 2, y0 + h - 3)], fill=VEN_S)
        d.point((x0 + w // 2, y0 + h // 2), fill=VEN_L)
        d.point((x0 + 4, y0 + h // 2), fill=VEN_L)

    def paint_golem_chest(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(BSL_O, BSL_S, BSL_B, BSL_L, BSL_H)(d, x0, y0, w, h)
        cx, cy = x0 + w // 2, y0 + h // 2
        # Radiating golden-copper fissure veins emerging from the central glacial core!
        d.line([(x0 + 1, cy + 1), (cx - 4, cy + 1)], fill=VEN_B)
        d.line([(cx + 4, cy + 1), (x0 + w - 2, cy + 1)], fill=VEN_B)
        d.line([(cx, y0 + 1), (cx, cy - 4)], fill=VEN_S)
        d.line([(cx + 3, cy + 4), (cx + 6, y0 + h - 2)], fill=VEN_B)
        d.line([(cx - 4, cy - 3), (x0 + 3, y0 + 3)], fill=VEN_S)
        d.rectangle([cx - 4, cy - 4, cx + 4, cy + 4], fill=BSL_O)

    def paint_golem_face(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(BSL_O, BSL_S, BSL_B, BSL_L, BSL_H)(d, x0, y0, w, h)
        # Thick snow brow overhanging forehead
        d.rectangle([x0, y0, x0 + w - 1, y0 + 3], fill=SNW_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 1], fill=SNW_L)
        d.line([(x0, y0 + 4), (x0 + w - 1, y0 + 4)], fill=BSL_O)
        # Dark recessed visor slit + central nose bridge
        d.rectangle([x0 + 1, y0 + 5, x0 + w - 2, y0 + 8], fill=BSL_O)
        d.rectangle([x0 + 2, y0 + 6, x0 + 5, y0 + 7], fill=ICE_L)
        d.rectangle([x0 + w - 6, y0 + 6, x0 + w - 3, y0 + 7], fill=ICE_L)
        d.rectangle([x0 + w // 2 - 1, y0 + 5, x0 + w // 2, y0 + h - 2], fill=BSL_B)

    def paint_snow(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=SNW_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 3], fill=SNW_L)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=SNW_H)
        # Jagged icy-snow bottom drip edge
        for dx in range(w):
            drop = 2 + (dx * 3) % 3
            d.line([(x0 + dx, y0 + h - drop), (x0 + dx, y0 + h - 1)], fill=SNW_S)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=SNW_O)

    def paint_ice_fist(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_crystal(ICE_O, ICE_S, ICE_B, ICE_L, ICE_H, ICE_W)(d, x0, y0, w, h)
        # Crystalline frosty vertical facet bands
        for dx in (3, 7, 11):
            if dx < w - 1:
                d.line([(x0 + dx, y0 + 2), (x0 + dx, y0 + h - 3)], fill=ICE_H)

    a.alloc("basalt",      16, 16, paint_basalt_veins)
    a.alloc("basalt_dk",   16, 16, tile_plate(BSL_O, hx("#211E22"), BSL_S, BSL_B, BSL_L))
    a.alloc("golem_chest", 24, 18, paint_golem_chest)
    a.alloc("golem_face",  16, 14, paint_golem_face)
    a.alloc("snow",        16, 16, paint_snow)
    a.alloc("ice_fist",    16, 16, paint_ice_fist)

    # Emissive `_e` atlas tiles (Starburst Glacial Core, Glowing Ice Crystal Spires, Cyan Eyes!)
    ae.alloc("ice_crys",   16, 16, tile_crystal(ICE_S, ICE_B, ICE_B, ICE_L, ICE_H, ICE_W))
    ae.alloc("ice_core",   16, 16, tile_crystal(ICE_B, ICE_B, ICE_L, ICE_H, ICE_W, ICE_W))
    ae.alloc("ice_eye",    8,  8,  tile_crystal(ICE_B, ICE_L, ICE_H, ICE_W, ICE_W, ICE_W))

    # ---- BONE HIERARCHY (Front = -Z, Right = +X, Up = +Y) ----
    m.bone("root",      (0, 0, 0))
    m.bone("body",      (0, 13, 0),      "root")
    m.bone("torso",     (0, 13, 0),      "body")
    m.bone("h_head",    (0, 29.0, -1.0), "torso")
    m.bone("tag_name",  (0, 42.5, 0),    "torso")
    m.bone("right_arm", (11.0, 27.0, 0), "torso")
    m.bone("left_arm",  (-11.0, 27.0, 0),"torso")
    m.bone("right_leg", (4.5, 11.0, 0),  "root")
    m.bone("left_leg",  (-4.5, 11.0, 0), "root")

    # ---- MASSIVE BROAD BASALT TORSO + 8-POINT STARBURST ICE CORE + BACK ICE SPIRES! ----
    m.cube("torso", "chest_main",    (-9.2, 13.5, -5.6), (9.2, 28.8, 5.6),  "basalt",
           face_tiles={"north": ("golem_chest", False)})
    m.cube("torso", "pelvis",        (-6.2, 10.4, -4.4), (6.2, 13.8, 4.4),  "basalt")
    # Thick Snow Mantle along top of shoulders & upper back!
    m.cube("torso", "back_snow",     (-8.6, 27.6, -2.0), (8.6, 29.8, 6.0),  "snow")
    # 8-Pointed Starburst Glowing Glacial Ice Core (`_e`) dead-center on chest!
    m.cube("torso", "core_sq",       (-2.6, 19.0, -6.3), (2.6, 24.2, -5.2), "ice_core", emissive=True)
    m.cube("torso", "core_dia",      (-2.6, 19.0, -6.4), (2.6, 24.2, -5.3), "ice_core", emissive=True,
           rot=(0, 0, 45), origin=(0, 21.6, -5.85))
    # 3 Jagged Glowing Blue Ice Crystal Spires erupting from the BACK (exact match to BACK/SIDE views!)
    m.cube("torso", "back_sp_main",  (-1.8, 22.8, 4.8),  (1.8, 32.8, 8.2),  "ice_crys", emissive=True,
           rot=(-32, 0, 0), origin=(0, 24.0, 5.6))
    m.cube("torso", "back_sp_side",  (-5.4, 21.4, 4.6),  (-2.6, 29.4, 7.6), "ice_crys", emissive=True,
           rot=(-42, -10, 18), origin=(-4.0, 22.4, 5.6))
    m.cube("torso", "back_sp_low",   (-1.2, 17.8, 4.8),  (1.2, 23.0, 7.4),  "ice_crys", emissive=True,
           rot=(-52, 0, 0), origin=(0, 18.8, 5.6))

    # ---- HEAD: TUCKED BASALT HELM + THICK SNOW CAP + GLOWING CYAN VISOR EYES ----
    m.cube("h_head", "head_stone",   (-4.2, 28.8, -4.6), (4.2, 35.6, 3.8),  "basalt_dk",
           face_tiles={"north": ("golem_face", False)})
    m.cube("h_head", "head_snow",    (-4.5, 33.8, -4.9), (4.5, 36.4, 4.1),  "snow")
    m.cube("h_head", "eye_r",        (1.0, 31.6, -4.85), (3.1, 32.8, -4.55), "ice_eye", emissive=True)
    m.cube("h_head", "eye_l",        (-3.1, 31.6, -4.85),(-1.0, 32.8, -4.55),"ice_eye", emissive=True)

    # ---- HULKING ARMS (Snow-Capped Pauldrons + Shoulder/Forearm Ice Spires + MASSIVE ICE FISTS!) ----
    for sx, bone, nm in ((1, "right_arm", "r"), (-1, "left_arm", "l")):
        # Broad Pauldron Base + Thick Draped Snow Cap
        px0, px1 = _xpair(sx * 8.6, sx * 16.4)
        m.cube(bone, f"pauld_stone_{nm}", (px0, 22.0, -5.6), (px1, 29.2, 5.6), "basalt",
               rot=(0, 0, sx * -12), origin=(sx * 11.0, 27.0, 0))
        sx0, sx1 = _xpair(sx * 8.4, sx * 16.8)
        m.cube(bone, f"pauld_snow_{nm}",  (sx0, 25.4, -6.0), (sx1, 30.6, 6.0), "snow",
               rot=(0, 0, sx * -12), origin=(sx * 11.0, 27.0, 0))
        # 2 Tall Glowing Blue Ice Crystal Spires erupting from each snow pauldron (`_e`)!
        cx1 = sx * 13.8
        m.cube(bone, f"sh_ice1_{nm}", (cx1 - 1.7, 28.6, -1.7), (cx1 + 1.7, 36.6, 1.7), "ice_crys", emissive=True,
               rot=(0, 0, sx * -26), origin=(cx1, 29.2, 0))
        cx2 = sx * 11.4
        m.cube(bone, f"sh_ice2_{nm}", (cx2 - 1.3, 28.8, 0.4),  (cx2 + 1.3, 34.4, 3.0), "ice_crys", emissive=True,
               rot=(-16, 0, sx * -18), origin=(cx2, 29.4, 1.6))
        # Heavy Upper Arm
        ux0, ux1 = _xpair(sx * 9.8, sx * 15.0)
        m.cube(bone, f"bicep_{nm}",       (ux0, 17.6, -3.4), (ux1, 23.0, 3.4), "basalt",
               rot=(0, 0, sx * -10), origin=(sx * 11.0, 27.0, 0))
        # Heavy Forearm + Snow Cuff + Outer Forearm Ice Spikes (`_e`)!
        fx0, fx1 = _xpair(sx * 10.4, sx * 16.8)
        m.cube(bone, f"forearm_{nm}",     (fx0, 11.2, -4.2), (fx1, 18.6, 4.2), "basalt",
               rot=(14, 0, sx * -12), origin=(sx * 11.0, 27.0, 0))
        fx2, fx3 = _xpair(sx * 10.2, sx * 17.1)
        m.cube(bone, f"fore_snow_{nm}",   (fx2, 16.4, -4.5), (fx3, 19.0, 4.5), "snow",
               rot=(14, 0, sx * -12), origin=(sx * 11.0, 27.0, 0))
        # 2 Outer Forearm Ice Crystal Spikes jutting cleanly OUTWARD (`_e`)!
        icx = sx * 16.2
        m.cube(bone, f"arm_ice1_{nm}", (icx - 1.1, 13.8, -1.1), (icx + 1.1, 18.8, 1.1), "ice_crys", emissive=True,
               rot=(14, 0, sx * 48), origin=(icx, 14.8, 0))
        m.cube(bone, f"arm_ice2_{nm}", (icx - 0.9, 11.4, 0.2),  (icx + 0.9, 15.8, 2.0), "ice_crys", emissive=True,
               rot=(14, 0, sx * 64), origin=(icx, 12.4, 1.1))
        # MASSIVE SOLID CRYSTALLINE GLACIAL ICE FIST!
        gx0, gx1 = _xpair(sx * 10.8, sx * 18.2)
        m.cube(bone, f"ice_fist_{nm}",    (gx0, 4.6, -5.0),  (gx1, 12.0, 4.2), "ice_fist",
               rot=(16, 0, sx * -12), origin=(sx * 11.0, 27.0, 0))
        # Glowing frosty ice knuckle highlight (`_e`)
        kx0, kx1 = _xpair(sx * 11.6, sx * 17.6)
        m.cube(bone, f"fist_core_{nm}",   (kx0, 5.4, -5.3),  (kx1, 10.6, -4.4), "ice_core", emissive=True,
               rot=(16, 0, sx * -12), origin=(sx * 11.0, 27.0, 0))

    # ---- STUBBY POWERFUL SNOW-CUFFED STONE LEGS ----
    for sx, bone, nm in ((1, "right_leg", "r"), (-1, "left_leg", "l")):
        lx0, lx1 = _xpair(sx * 2.0, sx * 7.0)
        m.cube(bone, f"thigh_{nm}",       (lx0, 5.2, -3.2),  (lx1, 11.0, 3.2), "basalt")
        cx0, cx1 = _xpair(sx * 1.7, sx * 7.4)
        m.cube(bone, f"boot_snow_{nm}",   (cx0, 3.8, -3.6),  (cx1, 5.8, 3.6),  "snow")
        m.cube(bone, f"boot_{nm}",        (cx0, 0.0, -4.8),  (cx1, 4.2, 3.6),  "basalt")

    # ---- ANIMATIONS (idle, walk, attack, death) ----
    an = m.anim("idle", 2.4, "loop")
    for t, y in ((0.0, 0.0), (1.2, -0.7), (2.4, 0.0)):
        an.pos("body", t, (0, y, 0))
    for t, rz in ((0.0, 0), (1.2, -4), (2.4, 0)):
        an.rot("right_arm", t, (4, 0, rz))
        an.rot("left_arm", t, (4, 0, -rz))

    an = m.anim("walk", 1.3, "loop")
    for t, y, rz in ((0.0, 0.0, -4), (0.325, 1.0, 0), (0.65, 0.0, 4), (0.975, 1.0, 0), (1.3, 0.0, -4)):
        an.pos("body", t, (0, y, 0))
        an.rot("torso", t, (5, 0, rz))
    for t, rl, ll in ((0.0, -22, 22), (0.325, 0, 0), (0.65, 22, -22), (0.975, 0, 0), (1.3, -22, 22)):
        an.rot("right_leg", t, (rl, 0, 0))
        an.rot("left_leg", t, (ll, 0, 0))
        an.rot("right_arm", t, (ll * 0.85, 0, 0))
        an.rot("left_arm", t, (rl * 0.85, 0, 0))

    # 3. attack (1.1s once — Dual Glacial Fist Seismic Ground Smash!)
    an = m.anim("attack", 1.1, "once")
    for t, ax, tx in ((0.0, 0, 0), (0.38, -118, -16), (0.60, 52, 24), (0.82, 42, 18), (1.1, 0, 0)):
        an.rot("right_arm", t, (ax, 0, -8 if ax < 0 else 4))
        an.rot("left_arm", t, (ax, 0, 8 if ax < 0 else -4))
        an.rot("torso", t, (tx, 0, 0))

    # 4. death (1.4s hold)
    an = m.anim("death", 1.4, "hold")
    for t, py, rx in ((0.0, 0, 0), (0.5, -4, 24), (1.0, -10.5, 76), (1.4, -13.0, 88)):
        an.pos("root", t, (0, py, 0), "linear")
        an.rot("root", t, (rx, 0, 0), "linear")

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 2. ESPECTRO DE ALTURA (espectro_altura.bbmodel)
# =============================================================================
def build_espectro_altura():
    m = BBModelBuilder("espectro_altura", "mobs_la_rinconada", bg_hex="#161E2B")
    a, ae = m.atlas, m.atlas_e

    # Palette from reference_espectro_altura.png (Zero #000000!)
    PNC_O = hx("#697D96"); PNC_S = hx("#92A9C2"); PNC_B = hx("#BCCEE0"); PNC_L = hx("#D9E7F5"); PNC_H = hx("#EFF7FF")
    SLT_O = hx("#121924"); SLT_S = hx("#1D2738"); SLT_B = hx("#303F57"); SLT_L = hx("#4A5E7A")
    SKL_O = hx("#4C6987"); SKL_S = hx("#7CA0C2"); SKL_B = hx("#ACCBE6"); SKL_L = hx("#D6EBFA")
    ICE_O = hx("#226C9E"); ICE_S = hx("#4AA5DE"); ICE_B = hx("#82D6FF"); ICE_L = hx("#C2EEFF"); ICE_W = hx("#F0FCFF")

    def paint_poncho_smooth(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=PNC_B)
        d.rectangle([x0, y0, x0 + w - 1, y0 + 2], fill=PNC_L)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=PNC_H)
        # Soft frost drape shading (no harsh stripes!)
        for dx in (3, 11):
            if dx < w - 1:
                d.line([(x0 + dx, y0 + 2), (x0 + dx, y0 + h - 2)], fill=PNC_S)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=PNC_O)

    def paint_poncho_trim(d: ImageDraw.ImageDraw, x0, y0, w, h):
        paint_poncho_smooth(d, x0, y0, w, h)
        # Crisp Andean Greek-key (chacana fret) dark-slate border along bottom hem!
        d.rectangle([x0, y0 + h - 5, x0 + w - 1, y0 + h - 1], fill=SLT_B)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=SLT_O)
        for gx in range(x0 + 1, x0 + w - 3, 4):
            d.rectangle([gx, y0 + h - 4, gx + 2, y0 + h - 2], fill=PNC_B)
            d.point((gx + 1, y0 + h - 3), fill=SLT_B)

    # Bespoke Pale Ghost Skull recessed inside Dark Hood Cowl!
    def paint_ghost_skull(d: ImageDraw.ImageDraw, x0, y0, w, h):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=SLT_O)
        # Pale bony skull shape inside dark cowl void
        d.rectangle([x0 + 3, y0 + 2, x0 + w - 4, y0 + 10], fill=SKL_B)
        d.rectangle([x0 + 4, y0 + 2, x0 + w - 5, y0 + 4], fill=SKL_L)
        # Hollow dark eye sockets (emissive eyes layer right over!)
        d.rectangle([x0 + 3, y0 + 5, x0 + 6, y0 + 7], fill=SLT_O)
        d.rectangle([x0 + w - 7, y0 + 5, x0 + w - 4, y0 + 7], fill=SLT_O)
        # Cheekbones + eerie open jaw notch (exact match to reference!)
        d.rectangle([x0 + 4, y0 + 10, x0 + 6, y0 + 12], fill=SKL_S)
        d.rectangle([x0 + w - 7, y0 + 10, x0 + w - 5, y0 + 12], fill=SKL_S)
        d.rectangle([x0 + 7, y0 + 9, x0 + w - 8, y0 + 13], fill=SLT_O)

    a.alloc("poncho",      16, 16, paint_poncho_smooth)
    a.alloc("poncho_trim", 16, 16, paint_poncho_trim)
    a.alloc("dark_tatter", 16, 16, tile_cloth(SLT_O, SLT_S, SLT_B, SLT_L))
    a.alloc("bone_frost",  16, 16, tile_plate(SKL_O, SKL_S, SKL_B, SKL_L, PNC_H))
    a.alloc("ghost_skull", 16, 16, paint_ghost_skull)

    # Emissive `_e` atlas tiles (Ice-Blue Spectral Eyes + 4 Floating Orbiting Ice Shards!)
    ae.alloc("ghost_eye",  8,  8,  tile_crystal(ICE_S, ICE_B, ICE_L, ICE_W, ICE_W, ICE_W))
    ae.alloc("ice_shard",  16, 16, tile_crystal(ICE_O, ICE_S, ICE_B, ICE_L, ICE_W, ICE_W))

    # ---- BONE HIERARCHY (Floating Zero-Leg Mountain Wraith + Orbiting Ice Shards!) ----
    m.bone("root",         (0, 0, 0))
    m.bone("body",         (0, 18, 0),      "root")
    m.bone("torso",        (0, 18, 0),      "body")
    m.bone("tatters_f",    (0, 18, -2.6),   "torso")
    m.bone("tatters_b",    (0, 21, 3.0),    "torso")
    m.bone("h_head",       (0, 29.0, 0),    "torso")
    m.bone("tag_name",     (0, 43.0, 0),    "torso")
    m.bone("right_arm",    (6.4, 26.0, 0),  "torso")
    m.bone("left_arm",     (-6.4, 26.0, 0), "torso")
    m.bone("shards_r",     (11.0, 31.0, 0), "body")
    m.bone("shards_l",     (-11.0, 31.0, 0),"body")

    # ---- HOODED COWL + RECESSED FROST SKULL + GLOWING ICE EYES (`h_head`) ----
    # Inner dark cowl void + recessed skull face
    m.cube("h_head", "skull_core",   (-3.6, 29.2, -3.8), (3.6, 37.0, 3.4),  "dark_tatter",
           face_tiles={"north": ("ghost_skull", False)})
    # Glowing spectral ice-blue eyes (`_e`) recessed cleanly inside cowl
    m.cube("h_head", "eye_r",        (0.8, 33.0, -4.05), (2.5, 34.2, -3.75), "ghost_eye", emissive=True)
    m.cube("h_head", "eye_l",        (-2.5, 33.0, -4.05),(-0.8, 34.2, -3.75),"ghost_eye", emissive=True)
    # Sculpted overhanging icy-white hood (top, left, right, back, little back hood fold!)
    m.cube("h_head", "hood_top",     (-4.6, 36.8, -4.8), (4.6, 38.6, 4.4),  "poncho")
    m.cube("h_head", "hood_back",    (-4.6, 28.8, 3.0),  (4.6, 37.2, 4.6),  "poncho")
    m.cube("h_head", "hood_r",       (3.4, 28.8, -4.6),  (4.8, 37.2, 4.2),  "poncho", rot=(0, 0, -5), origin=(4.2, 37.0, 0))
    m.cube("h_head", "hood_l",       (-4.8, 28.8, -4.6), (-3.4, 37.2, 4.2), "poncho", rot=(0, 0, 5),  origin=(-4.2, 37.0, 0))
    m.cube("h_head", "hood_tail",    (-1.4, 34.8, 4.2),  (1.4, 36.8, 6.2),  "poncho", rot=(-24, 0, 0), origin=(0, 36.0, 4.4))

    # ---- ANDEAN PONCHO TORSO + GREEK-KEY CUFF TRIM + FLOATING TATTERED STRIPS (ZERO LEGS!) ----
    m.cube("torso", "poncho_core",   (-5.8, 17.8, -3.2), (5.8, 29.0, 3.2),  "poncho_trim")
    # Flared Poncho Shoulder Drapes flaring cleanly OUTWARD (+Z for right arm, -Z for left arm!)
    for sx, nm in ((1, "r"), (-1, "l")):
        x0, x1 = _xpair(sx * 4.4, sx * 9.0)
        m.cube("torso", f"poncho_sh_{nm}", (x0, 21.0, -3.5), (x1, 28.8, 3.5), "poncho_trim",
               rot=(0, 0, sx * 24), origin=(sx * 5.6, 28.6, 0))
    # Front V-hem pointed poncho apron
    m.cube("torso", "poncho_v_mid",  (-3.2, 14.8, -3.5), (3.2, 18.6, -2.4), "poncho_trim")
    m.cube("torso", "poncho_v_tip",  (-1.6, 13.0, -3.6), (1.6, 15.2, -2.6), "dark_tatter")

    # Floating Staggered Pale-White Lower Tattered Strips (`tatters_f`, ZERO legs!)
    front_strips = [
        ("str_l2", (-5.4, 7.2, -2.6), (-3.4, 18.2, -1.6), "poncho"),
        ("str_l1", (-3.2, 5.2, -3.2), (-1.2, 17.4, -2.2), "poncho"),
        ("str_m",  (-1.1, 3.4, -2.8), (1.1, 15.8, -1.8),  "poncho"),
        ("str_r1", (1.2, 5.8, -3.2),  (3.2, 17.4, -2.2),  "poncho"),
        ("str_r2", (3.4, 7.8, -2.6),  (5.4, 18.2, -1.6),  "poncho"),
    ]
    for nm, p0, p1, tl in front_strips:
        m.cube("tatters_f", nm, p0, p1, tl)

    # Trailing Dark-Slate Shadow Cloak Strips (`tatters_b`, swept cleanly BACKWARD with negative X rot!)
    m.cube("tatters_b", "shd_back_u",  (-6.2, 13.0, 2.5), (6.2, 22.8, 3.7), "dark_tatter", rot=(-12, 0, 0), origin=(0, 21, 3.0))
    m.cube("tatters_b", "shd_back_r",  (1.6, 5.8, 2.6),   (5.6, 14.2, 3.7), "dark_tatter", rot=(-16, 0, 0), origin=(0, 21, 3.0))
    m.cube("tatters_b", "shd_back_m",  (-2.0, 4.0, 2.7),  (2.0, 14.0, 3.8), "dark_tatter", rot=(-18, 0, 0), origin=(0, 21, 3.0))
    m.cube("tatters_b", "shd_back_l",  (-5.6, 6.2, 2.6),  (-1.6, 14.2, 3.7),"dark_tatter", rot=(-16, 0, 0), origin=(0, 21, 3.0))

    # ---- THIN PALE BONY ARMS + ELONGATED SPLAYED ICICLE FINGERS (100% CONNECTED AT SAME PIVOT!) ----
    for sx, bone, nm in ((1, "right_arm", "r"), (-1, "left_arm", "l")):
        arm_orig = (sx * 6.8, 26.0, 0.0)
        arm_rot = (-4.0, 0.0, sx * 22.0)
        # Long slender ghostly frost-bone arm flaring cleanly OUTWARD from beneath poncho sleeve!
        ax0, ax1 = _xpair(sx * 5.8, sx * 7.8)
        m.cube(bone, f"arm_bone_{nm}",  (ax0, 12.2, -1.0), (ax1, 25.4, 1.0), "bone_frost",
               rot=arm_rot, origin=arm_orig)
        # Palm & 3 Long Splayed Icicle Claws sharing EXACT arm_orig & arm_rot -> 0 floating gap!
        hx0, hx1 = _xpair(sx * 5.5, sx * 8.1)
        m.cube(bone, f"palm_{nm}",      (hx0, 10.6, -1.3), (hx1, 13.0, 1.3), "bone_frost",
               rot=arm_rot, origin=arm_orig)
        for fi, fz in enumerate((-1.0, 0.0, 1.0)):
            fx0, fx1 = _xpair(sx * 6.3, sx * 7.3)
            m.cube(bone, f"claw_{nm}_{fi}", (fx0, 6.8, fz - 0.42), (fx1, 11.2, fz + 0.42), "bone_frost",
                   rot=(arm_rot[0] + fz * 8, 0.0, arm_rot[2]), origin=arm_orig)

    # ---- 4 FLOATING CRYSTALLINE ICE SHARDS (`shards_r`, `shards_l`, `_e` EMISSIVE!) ----
    for sx, bone, nm in ((1, "shards_r", "r"), (-1, "shards_l", "l")):
        # Upper larger faceted ice crystal shard
        c1x = sx * 10.6
        m.cube(bone, f"shard_big_{nm}",   (c1x - 1.2, 30.8, -1.2), (c1x + 1.2, 35.4, 1.2), "ice_shard", emissive=True,
               rot=(-10, 18 * sx, sx * -26), origin=(c1x, 33.0, 0))
        # Lower smaller floating ice shard chunk
        c2x = sx * 11.4
        m.cube(bone, f"shard_small_{nm}", (c2x - 0.9, 27.6, -0.9), (c2x + 0.9, 29.8, 0.9), "ice_shard", emissive=True,
               rot=(14, -12 * sx, sx * -32), origin=(c2x, 28.7, 0))

    # ---- ANIMATIONS (idle, walk, attack, death) ----
    # 1. idle (2.8s loop — eerie floating bob + counter-bobbing orbiting ice shards!)
    an = m.anim("idle", 2.8, "loop")
    for t, y in ((0.0, 0.0), (1.4, 2.2), (2.8, 0.0)):
        an.pos("body", t, (0, y, 0))
    for t, ry, ly in ((0.0, 0.0, 1.0), (1.4, 1.4, -0.8), (2.8, 0.0, 1.0)):
        an.pos("shards_r", t, (0, ry, 0))
        an.pos("shards_l", t, (0, ly, 0))
    for t, rx in ((0.0, 4), (1.4, 12), (2.8, 4)):
        an.rot("tatters_f", t, (rx, 0, 0))
        an.rot("tatters_b", t, (rx + 6, 0, 0))
    for t, az in ((0.0, 0), (1.4, -6), (2.8, 0)):
        an.rot("right_arm", t, (0, 0, az))
        an.rot("left_arm", t, (0, 0, -az))

    # 2. walk (1.4s loop — haunting forward glide!)
    an = m.anim("walk", 1.4, "loop")
    for t, y in ((0.0, 0.8), (0.7, 2.4), (1.4, 0.8)):
        an.pos("body", t, (0, y, 0))
    an.rot("torso", 0.0, (14, 0, 0))
    an.rot("torso", 1.4, (14, 0, 0))
    for t, tb in ((0.0, 22), (0.7, 30), (1.4, 22)):
        an.rot("tatters_b", t, (tb, 0, 0))
        an.rot("tatters_f", t, (tb * 0.6, 0, 0))
    an.rot("right_arm", 0.0, (-34, 0, -8))
    an.rot("right_arm", 1.4, (-34, 0, -8))
    an.rot("left_arm", 0.0, (-34, 0, 8))
    an.rot("left_arm", 1.4, (-34, 0, 8))

    # 3. attack (1.0s once — Frost-Wraith Shriek & Ice-Shard Surge!)
    an = m.anim("attack", 1.0, "once")
    for t, hd, ar, sz in (
        (0.0,  (0, 0, 0),   (0, 0, 0),     0.0),
        (0.32, (-22, 0, 0), (-78, 0, -24), -2.0),
        (0.56, (14, 0, 0),  (-58, 0, 12),  -7.5),
        (0.78, (6, 0, 0),   (-36, 0, 6),   -4.0),
        (1.0,  (0, 0, 0),   (0, 0, 0),     0.0),
    ):
        an.rot("h_head", t, hd)
        an.rot("right_arm", t, ar)
        an.rot("left_arm", t, (ar[0], 0, -ar[2]))
        an.pos("shards_r", t, (0, 1.0 if sz < 0 else 0, sz))
        an.pos("shards_l", t, (0, 1.0 if sz < 0 else 0, sz))

    # 4. death (1.3s hold)
    an = m.anim("death", 1.3, "hold")
    for t, py, rx in ((0.0, 0, 0), (0.5, 2.0, -16), (1.3, -15.5, 82)):
        an.pos("body", t, (0, py, 0), "linear")
        an.rot("torso", t, (rx, 0, 0), "linear")

    return m.export(["idle", "walk", "attack", "death"])


# =============================================================================
# 3. MINERO CONGELADO (minero_congelado.bbmodel)
# =============================================================================
def build_minero_congelado():
    m = BBModelBuilder("minero_congelado", "mobs_la_rinconada", bg_hex="#18212C")
    a, ae = m.atlas, m.atlas_e

    # Palette from reference_minero_congelado.png (Zero #000000!)
    BON_O = hx("#2B4963"); BON_S = hx("#4B7699"); BON_B = hx("#79A7C9"); BON_L = hx("#A6CEE8"); BON_H = hx("#D6EEFC")
    VST_O = hx("#161F29"); VST_S = hx("#233040"); VST_B = hx("#334459"); VST_L = hx("#485D75")
    LTH_O = hx("#2B1A10"); LTH_S = hx("#4D2F1C"); LTH_B = hx("#75492B"); LTH_L = hx("#996640")
    HAT_O = hx("#5C4210"); HAT_S = hx("#946E1D"); HAT_B = hx("#C99E30"); HAT_L = hx("#EBC552"); HAT_H = hx("#FCE27E")
    RST_O = hx("#3B2115"); RST_S = hx("#613722"); RST_B = hx("#874E31"); IRN_B = hx("#697A8C")
    CYN_S = hx("#1EB4E8"); CYN_B = hx("#5EE2FF"); CYN_L = hx("#B8F6FF"); CYN_W = hx("#EDFFFF")
    LMP_S = hx("#E8A417"); LMP_B = hx("#FFD53D"); LMP_L = hx("#FFF39E"); LMP_W = hx("#FFFFE8")

    # Bespoke Frost-Blue Skeleton Skull Face!
    def paint_miner_skull(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(BON_O, BON_S, BON_B, BON_L, BON_H)(d, x0, y0, w, h)
        # Deep hollow eye sockets
        d.rectangle([x0 + 2, y0 + 4, x0 + 6, y0 + 7], fill=VST_O)
        d.rectangle([x0 + 9, y0 + 4, x0 + 13, y0 + 7], fill=VST_O)
        # Bright cyan eyes (backed by emissive overlay!)
        d.rectangle([x0 + 3, y0 + 5, x0 + 5, y0 + 6], fill=CYN_B)
        d.rectangle([x0 + 10, y0 + 5, x0 + 12, y0 + 6], fill=CYN_B)
        # Skeletal nasal cavity
        d.rectangle([x0 + 7, y0 + 8, x0 + 8, y0 + 10], fill=VST_O)
        # Grinning skeleton teeth row
        d.rectangle([x0 + 3, y0 + 11, x0 + 12, y0 + 13], fill=VST_O)
        for tx in (4, 6, 8, 10):
            d.line([(x0 + tx, y0 + 11), (x0 + tx, y0 + 13)], fill=BON_L)

    # Bespoke Open Tattered Miner Vest + Exposed Frost Ribcage + Crossed Brown Leather X-Straps!
    def paint_miner_vest(d: ImageDraw.ImageDraw, x0, y0, w, h):
        # Dark hollow chest interior behind ribs
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=VST_O)
        # Pale frost-blue spine & horizontal ribs in center!
        cx = x0 + w // 2
        d.rectangle([cx - 1, y0 + 1, cx, y0 + h - 2], fill=BON_B)
        for ry in (3, 6, 9, 12):
            d.rectangle([cx - 4, y0 + ry, cx + 3, y0 + ry + 1], fill=BON_L)
        # Tattered dark navy vest panels on left & right sides + weathered pockets!
        d.rectangle([x0, y0, x0 + 4, y0 + h - 2], fill=VST_B)
        d.rectangle([x0 + w - 5, y0, x0 + w - 1, y0 + h - 2], fill=VST_B)
        d.rectangle([x0 + 1, y0 + 5, x0 + 3, y0 + 10], fill=HAT_S)
        d.rectangle([x0 + w - 4, y0 + 5, x0 + w - 2, y0 + 10], fill=HAT_S)
        # Iconic Crossed Brown Leather Harness X-Straps!
        for t in range(h):
            lx = x0 + 2 + int(t * (w - 5) / max(1, h - 1))
            rx = x0 + w - 3 - int(t * (w - 5) / max(1, h - 1))
            d.rectangle([lx - 1, y0 + t, lx, y0 + t], fill=LTH_B)
            d.rectangle([rx, y0 + t, rx + 1, y0 + t], fill=LTH_B)

    def paint_rusted_pick(d: ImageDraw.ImageDraw, x0, y0, w, h):
        tile_plate(RST_O, RST_S, IRN_B, BON_B, BON_H)(d, x0, y0, w, h)
        # Rust patches + bright icy-frost blade edge!
        d.rectangle([x0 + 2, y0 + 2, x0 + 6, y0 + 6], fill=RST_B)
        d.rectangle([x0, y0 + h - 4, x0 + w - 1, y0 + h - 1], fill=BON_H)

    a.alloc("bone",        16, 16, tile_plate(BON_O, BON_S, BON_B, BON_L, BON_H))
    a.alloc("vest",        16, 16, tile_cloth(VST_O, VST_S, VST_B, VST_L))
    a.alloc("leather",     16, 16, tile_plate(LTH_O, LTH_S, LTH_B, LTH_L, LTH_L))
    a.alloc("hardhat",     16, 16, tile_plate(HAT_O, HAT_S, HAT_B, HAT_L, HAT_H))
    a.alloc("frost",       16, 16, tile_plate(BON_S, BON_B, BON_L, BON_H, CYN_W))
    a.alloc("pick_handle", 16, 16, tile_wood(RST_O, LTH_S, LTH_B, RST_B))
    a.alloc("pick_blade",  16, 16, paint_rusted_pick)
    a.alloc("miner_skull", 16, 16, paint_miner_skull)
    a.alloc("miner_vest",  16, 16, paint_miner_vest)

    # Emissive `_e` atlas tiles (Bright Cyan Skeleton Eyes + Glowing Yellow Hard-Hat Headlamp!)
    ae.alloc("cyan_eye",   8,  8,  tile_crystal(CYN_S, CYN_B, CYN_L, CYN_W, CYN_W, CYN_W))
    ae.alloc("headlamp",   8,  8,  tile_crystal(LMP_S, LMP_B, LMP_L, LMP_W, LMP_W, LMP_W))

    # ---- BONE HIERARCHY (Forward-Hunched Undead Skeleton Miner!) ----
    m.bone("root",      (0, 0, 0))
    m.bone("body",      (0, 12.5, 0),      "root")
    m.bone("torso",     (0, 12.5, 0),      "body", rotation=(-10.0, 0.0, 0.0))
    m.bone("h_head",    (0, 24.5, -0.6),   "torso", rotation=(8.0, 0.0, 0.0))
    m.bone("tag_name",  (0, 38.5, 0),      "torso")
    m.bone("right_arm", (5.8, 22.8, 0),    "torso")
    m.bone("pickaxe",   (6.0, 12.0, -2.5), "right_arm")
    m.bone("left_arm",  (-5.8, 22.8, 0),   "torso")
    m.bone("right_leg", (2.4, 12.5, 0),    "root")
    m.bone("left_leg",  (-2.4, 12.5, 0),   "root")

    # ---- TORSO (Exposed Ribcage + Tattered Miner Vest + Leather Harness + Belt) ----
    m.cube("torso", "rib_chest",    (-4.4, 13.0, -2.4), (4.4, 24.2, 2.4),  "vest",
           face_tiles={"north": ("miner_vest", False)})
    # 3D Raised Leather Harness Shoulder Straps + Waist Belt + Buckle
    m.cube("torso", "strap_r",      (2.0, 19.5, -2.65), (3.4, 24.5, 2.65), "leather")
    m.cube("torso", "strap_l",      (-3.4, 19.5, -2.65),(-2.0, 24.5, 2.65),"leather")
    m.cube("torso", "belt",         (-4.7, 12.0, -2.7), (4.7, 13.6, 2.7),  "leather")
    m.cube("torso", "belt_buckle",  (-1.0, 11.8, -2.95),(1.0, 13.8, -2.4), "bone")
    m.cube("torso", "pelvis_pants", (-4.5, 10.6, -2.5), (4.5, 12.2, 2.5),  "vest")

    # ---- HEAD: FROST SKULL + JAW + WEATHERED YELLOW MINER HARD-HAT + GLOWING HEADLAMP! ----
    m.cube("h_head", "skull_upper", (-4.0, 26.2, -4.2), (4.0, 32.0, 3.8),  "bone",
           face_tiles={"north": ("miner_skull", False)})
    # Separate skeletal lower jaw (creates authentic undead side-profile silhouette!)
    m.cube("h_head", "skull_jaw",   (-3.2, 24.4, -4.0), (3.2, 26.4, 1.0),  "bone")
    m.cube("h_head", "neck_spine",  (-1.3, 23.6, -0.4), (1.3, 26.6, 2.0),  "bone")
    # Glowing Cyan Eyes (`_e`)
    m.cube("h_head", "eye_r",       (1.0, 28.4, -4.45), (2.7, 29.6, -4.15), "cyan_eye", emissive=True)
    m.cube("h_head", "eye_l",       (-2.7, 28.4, -4.45),(-1.0, 29.6, -4.15),"cyan_eye", emissive=True)
    # Iconic Weathered Golden-Yellow Miner Hard-Hat + Central Crest + Glowing Headlamp (`_e`)!
    m.cube("h_head", "hat_brim",    (-5.0, 31.2, -5.4), (5.0, 32.2, 4.8),  "hardhat")
    m.cube("h_head", "hat_dome",    (-4.4, 32.2, -4.6), (4.4, 35.8, 4.2),  "hardhat")
    m.cube("h_head", "hat_crest",   (-1.5, 35.4, -4.8), (1.5, 36.8, 4.4),  "hardhat")
    m.cube("h_head", "lamp_frame",  (-1.4, 32.4, -5.3), (1.4, 35.0, -4.3), "leather")
    m.cube("h_head", "lamp_glow",   (-1.0, 32.8, -5.55),(1.0, 34.6, -5.0), "headlamp", emissive=True)

    # ---- ARMS (Frost-Crusted Shoulders + Tattered Sleeves + Hanging Icicles + Bony Forearms!) ----
    for sx, bone, nm in ((1, "right_arm", "r"), (-1, "left_arm", "l")):
        # Thick snow/frost-covered shoulder + tattered dark short sleeve
        sx0, sx1 = _xpair(sx * 4.4, sx * 7.8)
        m.cube(bone, f"sh_frost_{nm}",  (sx0, 21.2, -2.4), (sx1, 24.4, 2.4), "frost")
        m.cube(bone, f"sleeve_{nm}",    (sx0, 18.2, -2.3), (sx1, 21.4, 2.3), "vest")
        # 2 Crisp Hanging Icicles dripping from elbow/sleeve (exact reference detail!)
        ix1 = sx * 7.4
        m.cube(bone, f"icicle1_{nm}",   (ix1 - 0.4, 15.8, 0.2),  (ix1 + 0.4, 18.8, 1.0),  "frost")
        m.cube(bone, f"icicle2_{nm}",   (ix1 - 0.35, 16.4, -1.2),(ix1 + 0.35, 18.6, -0.5),"frost")
        # Slender Frost-Blue Skeletal Forearm & Hand
        bx0, bx1 = _xpair(sx * 5.0, sx * 7.0)
        m.cube(bone, f"forearm_{nm}",   (bx0, 12.2, -1.1), (bx1, 18.6, 1.1), "bone")
        hx0, hx1 = _xpair(sx * 4.8, sx * 7.2)
        m.cube(bone, f"hand_{nm}",      (hx0, 10.6, -1.5), (hx1, 12.6, 1.3), "bone")

    # ---- RUSTED & FROST-ENCRUSTED MINING PICKAXE (Right Hand `+X`!) ----
    m.cube("pickaxe", "pk_handle",   (5.4, 11.2, -12.6), (6.6, 12.6, 1.8),  "pick_handle")
    m.cube("pickaxe", "pk_socket",   (5.0, 10.6, -13.6), (7.0, 13.2, -11.4),"pick_blade")
    # Upper curved frost-coated pick spike (2 cleanly overlapped segments!)
    m.cube("pickaxe", "pk_up1",      (5.4, 12.8, -13.1), (6.6, 17.0, -11.6), "pick_blade",
           rot=(-14, 0, 0), origin=(6.0, 13.0, -12.4))
    m.cube("pickaxe", "pk_up2",      (5.5, 16.2, -12.2), (6.5, 19.6, -10.8), "frost",
           rot=(-32, 0, 0), origin=(6.0, 16.4, -11.6))
    # Lower curved frost-coated pick spike (2 cleanly overlapped segments!)
    m.cube("pickaxe", "pk_dn1",      (5.4, 6.8, -13.1),  (6.6, 11.0, -11.6), "pick_blade",
           rot=(14, 0, 0), origin=(6.0, 10.8, -12.4))
    m.cube("pickaxe", "pk_dn2",      (5.5, 4.2, -12.2),  (6.5, 7.6, -10.8),  "frost",
           rot=(32, 0, 0), origin=(6.0, 7.4, -11.6))

    # ---- LEGS (Tattered Miner Pants + Exposed Skeletal Shins + Frost-Cuffed Miner Boots!) ----
    for sx, bone, nm in ((1, "right_leg", "r"), (-1, "left_leg", "l")):
        px0, px1 = _xpair(sx * 0.9, sx * 4.1)
        m.cube(bone, f"pants_{nm}",     (px0, 6.8, -1.8),  (px1, 11.4, 1.8), "vest")
        bx0, bx1 = _xpair(sx * 1.5, sx * 3.5)
        m.cube(bone, f"shin_bone_{nm}", (bx0, 3.6, -1.1),  (bx1, 7.2, 1.1),  "bone")
        cx0, cx1 = _xpair(sx * 0.8, sx * 4.3)
        m.cube(bone, f"boot_cuff_{nm}", (cx0, 2.8, -2.0),  (cx1, 4.6, 2.0),  "frost")
        m.cube(bone, f"boot_{nm}",      (cx0, 0.0, -3.6),  (cx1, 3.0, 2.1),  "vest")
        m.cube(bone, f"boot_toe_{nm}",  (cx0 + 0.1, 1.0, -3.7), (cx1 - 0.1, 2.2, -2.2), "frost")

    # ---- ANIMATIONS (idle, walk, attack, death) ----
    # 1. idle (2.2s loop — cold skeletal shiver + headlamp scan!)
    an = m.anim("idle", 2.2, "loop")
    for t, y in ((0.0, 0.0), (1.1, -0.5), (2.2, 0.0)):
        an.pos("body", t, (0, y, 0))
    for t, ry in ((0.0, 0), (0.55, 8), (1.1, 0), (1.65, -8), (2.2, 0)):
        an.rot("h_head", t, (-4, ry, 0))
    for t, rx in ((0.0, 0), (1.1, -8), (2.2, 0)):
        an.rot("right_arm", t, (rx, 0, 0))
        an.rot("left_arm", t, (-rx * 0.6, 0, 0))

    # 2. walk (1.1s loop — stiff hunched undead miner shamble!)
    an = m.anim("walk", 1.1, "loop")
    for t, y, rz in ((0.0, 0.0, -3), (0.275, 0.8, 0), (0.55, 0.0, 3), (0.825, 0.8, 0), (1.1, 0.0, -3)):
        an.pos("body", t, (0, y, 0))
        an.rot("torso", t, (12, 0, rz))
    for t, rl, ll in ((0.0, -24, 24), (0.275, 0, 0), (0.55, 24, -24), (0.825, 0, 0), (1.1, -24, 24)):
        an.rot("right_leg", t, (rl, 0, 0))
        an.rot("left_leg", t, (ll, 0, 0))
        an.rot("right_arm", t, (ll * 0.6 - 10, 0, 0))
        an.rot("left_arm", t, (rl * 0.8, 0, 0))

    # 3. attack (0.9s once — Overhead Frosted Pickaxe Strike!)
    an = m.anim("attack", 0.9, "once")
    for t, ra, pk, tr in (
        (0.0,  (0, 0, 0),     (0, 0, 0),  (10, 0, 0)),
        (0.30, (-104, -10, 8),(-24, 0, 0),(-4, -12, 0)),
        (0.52, (42, 8, -4),   (28, 0, 0), (24, 12, 0)),
        (0.72, (30, 4, -2),   (18, 0, 0), (18, 8, 0)),
        (0.9,  (0, 0, 0),     (0, 0, 0),  (10, 0, 0)),
    ):
        an.rot("right_arm", t, ra)
        an.rot("pickaxe", t, pk)
        an.rot("torso", t, tr)

    # 4. death (1.2s hold)
    an = m.anim("death", 1.2, "hold")
    for t, py, rx in ((0.0, 0, 0), (0.5, -3.5, -24), (1.2, -11.5, -86)):
        an.pos("root", t, (0, py, 0), "linear")
        an.rot("root", t, (rx, 0, 0), "linear")
    an.rot("right_arm", 0.0, (0, 0, 0), "linear")
    an.rot("right_arm", 1.2, (-40, 0, -45), "linear")
    an.rot("left_arm", 0.0, (0, 0, 0), "linear")
    an.rot("left_arm", 1.2, (-35, 0, 45), "linear")

    return m.export(["idle", "walk", "attack", "death"])


if __name__ == "__main__":
    print("=== Building Wave 3 La Rinconada Mobs (BetterModel 3.8.0) ===")
    build_golem_escarcha()
    build_espectro_altura()
    build_minero_congelado()
    print("=== Wave 3 Complete ===")
