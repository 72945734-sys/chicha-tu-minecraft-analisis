#!/usr/bin/env python3
"""
Chicha tu Minecraft — Gallinazo (Phantom replacement, BetterModel 3.8.0)

Models an authentic Peruvian Black Vulture (Coragyps atratus / Gallinazo cabeza negra):
  - Wrinkled bald dark-grey head & bare neck skin
  - Curved hooked dark beak with pale horn tip & sharp dark eyes
  - Feathered charcoal-slate body (ZERO pure #000000, binary alpha {0,255})
  - Signature silvery-grey primary wingtip feathers on broad bi-articulated wings
  - Short squared fanned tail + tucked pale-grey talons
  - Animations: idle (soaring glide), walk (rapid vulture wing-beats), attack (swoop dive), death
"""

from PIL import ImageDraw
from bbmodel_kit import BBModelBuilder, hx, tile_plate


def _hash2(x: int, y: int, seed: int = 0) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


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


def tile_wrinkled_skin(c_out, c_shd, c_bas, c_lit):
    """Soft wrinkled bald vulture skin without harsh bottom seam line."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        for y in range(1, h - 1, 3):
            for x in range(w):
                hv = _hash2(x, y, 31)
                if hv > 40:
                    d.point((x0 + x, y0 + y), fill=c_shd)
                if y + 1 < h - 1 and hv > 65:
                    d.point((x0 + x, y0 + y + 1), fill=c_lit)
    return fn


def paint_eye_gallinazo(bg, iris, spec, rim):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=rim)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=iris)
        d.point((x0 + 2, y0 + 2), fill=spec)
    return fn


def build_gallinazo():
    m = BBModelBuilder("gallinazo", "gallinazo", bg_hex="#1D1E23")
    a = m.atlas

    # Palette (ZERO #000000!)
    PL_O = hx("#191A20"); PL_S = hx("#23252C"); PL_B = hx("#2E313B"); PL_L = hx("#3E424F"); PL_H = hx("#525869")
    # Signature Coragyps atratus pale silvery-grey wingtip patch!
    WG_O = hx("#5D626E"); WG_S = hx("#878D9C"); WG_B = hx("#B4BAC9"); WG_L = hx("#D2D7E3"); WG_H = hx("#E8ECF5")
    # Wrinkled bare dark-grey bald head & neck
    SK_O = hx("#242429"); SK_S = hx("#36363D"); SK_B = hx("#4A4A54"); SK_L = hx("#63626E")
    # Hooked beak & pale tip
    BK_O = hx("#1F1E22"); BK_S = hx("#38363D"); BK_B = hx("#55535C"); BK_L = hx("#7A7782"); BK_T = hx("#BFB9AE")
    # Dusty pale-grey legs & talons
    TL_O = hx("#303036"); TL_S = hx("#595963"); TL_B = hx("#82828F"); TL_L = hx("#A6A6B5")

    a.alloc("plum",      16, 16, tile_feather(PL_O, PL_S, PL_B, PL_L, PL_H))
    a.alloc("plum_dark", 16, 16, tile_feather(hx("#15161B"), PL_O, PL_S, PL_B, PL_L))
    a.alloc("wing_tip",  16, 16, tile_feather(WG_O, WG_S, WG_B, WG_L, WG_H))
    a.alloc("skin",      12, 12, tile_wrinkled_skin(SK_O, SK_S, SK_B, SK_L))
    a.alloc("beak",      10, 10, tile_plate(BK_O, BK_S, BK_B, BK_L, BK_L))
    a.alloc("beak_tip",  10, 10, tile_plate(BK_S, BK_B, hx("#9C968C"), BK_T, hx("#DBD5C9")))
    a.alloc("talon",     10, 10, tile_plate(TL_O, TL_S, TL_B, TL_L, TL_L))
    a.alloc("eye",        8,  8, paint_eye_gallinazo(SK_B, hx("#2A1B16"), hx("#E6D5B8"), PL_O))

    # Bone hierarchy (symmetric bi-articulated wings, centered around Phantom body height)
    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 6.5, 0), parent="root")
    m.bone("neck", (0, 7.6, -5.8), parent="body")
    m.bone("head", (0, 8.2, -9.2), parent="neck")
    m.bone("tail", (0, 6.4, 6.2), parent="body")
    m.bone("leg_l", (2.1, 4.6, 1.4), parent="body")
    m.bone("leg_r", (-2.1, 4.6, 1.4), parent="body")
    m.bone("wing_l_inner", (3.6, 7.5, -1.6), parent="body")
    m.bone("wing_l_outer", (12.8, 7.8, -1.2), parent="wing_l_inner")
    m.bone("wing_r_inner", (-3.6, 7.5, -1.6), parent="body")
    m.bone("wing_r_outer", (-12.8, 7.8, -1.2), parent="wing_r_inner")

    # Compact, broad-shouldered vulture torso
    m.cube("body", "torso_core", (-3.8, 4.0, -5.8), (3.8, 9.2, 6.0), "plum")
    m.cube("body", "breast_keel", (-3.1, 3.2, -6.2), (3.1, 6.8, 2.8), "plum_dark")
    m.cube("body", "back_ridge", (-3.0, 8.4, -4.6), (3.0, 9.6, 4.6), "plum_dark")
    m.cube("body", "shoulder_l", (3.1, 5.8, -5.2), (4.5, 9.0, -0.2), "plum")
    m.cube("body", "shoulder_r", (-4.5, 5.8, -5.2), (-3.1, 9.0, -0.2), "plum")
    # Feathered collar ring framing bare wrinkled neck
    m.cube("body", "ruff_collar", (-3.5, 5.2, -7.2), (3.5, 9.3, -4.8), "plum_dark")

    # Bare wrinkled dark-grey neck & bald vulture head
    m.cube("neck", "neck_skin", (-2.0, 6.2, -9.8), (2.0, 9.0, -6.0), "skin", rot=(6, 0, 0), origin=(0, 7.6, -6.2))
    m.cube("neck", "neck_fold", (-2.2, 5.9, -8.2), (2.2, 8.5, -6.4), "skin")

    m.cube("head", "cranium", (-2.1, 6.8, -12.6), (2.1, 9.9, -8.8), "skin")
    m.cube("head", "brow_l", (1.6, 8.4, -12.2), (2.3, 9.3, -9.6), "plum_dark")
    m.cube("head", "brow_r", (-2.3, 8.4, -12.2), (-1.6, 9.3, -9.6), "plum_dark")
    m.cube("head", "eye_l", (1.8, 7.7, -11.9), (2.35, 8.7, -10.7), "eye")
    m.cube("head", "eye_r", (-2.35, 7.7, -11.9), (-1.8, 8.7, -10.7), "eye")
    # Narrow hooked scavenging beak with pale tip
    m.cube("head", "beak_base", (-1.1, 7.0, -14.8), (1.1, 8.6, -12.4), "beak")
    m.cube("head", "beak_mid", (-0.8, 7.2, -16.4), (0.8, 8.4, -14.5), "beak", rot=(10, 0, 0), origin=(0, 7.9, -14.6))
    m.cube("head", "beak_hook", (-0.55, 5.9, -16.9), (0.55, 7.9, -15.6), "beak_tip", rot=(24, 0, 0), origin=(0, 7.6, -16.0))
    m.cube("head", "beak_low", (-0.75, 6.5, -14.5), (0.75, 7.2, -12.4), "beak")

    # Short, squared gallinazo tail fan (very distinct from long condor tail!)
    for nm, p0, p1, rot in (
        ("tail_c",  (-1.8, 5.8, 5.6),  (1.8, 7.0, 11.4), (0, 0, 0)),
        ("tail_l",  (1.2, 5.9, 5.6),   (3.8, 6.9, 10.6), (0, 12, 0)),
        ("tail_r",  (-3.8, 5.9, 5.6),  (-1.2, 6.9, 10.6), (0, -12, 0)),
    ):
        m.cube("tail", nm, p0, p1, "plum_dark", rot=rot, origin=(0, 6.4, 6.2))

    # Pale-grey tucked legs & talons
    for side, sx in (("l", 1), ("r", -1)):
        bn = f"leg_{side}"
        cx = sx * 2.1
        m.cube(bn, f"{bn}_thigh", (cx - 1.1, 2.6, 0.2), (cx + 1.1, 5.2, 2.8), "plum_dark")
        m.cube(bn, f"{bn}_shin", (cx - 0.65, 1.0, 0.8), (cx + 0.65, 3.0, 2.2), "talon", rot=(26, 0, 0), origin=(cx, 2.8, 1.5))
        m.cube(bn, f"{bn}_claw", (cx - 0.75, 0.5, -0.4), (cx + 0.75, 1.4, 1.4), "talon", rot=(18, 0, 0), origin=(cx, 1.2, 1.0))

    # Broad bi-articulated wings with signature silvery-grey primary tips!
    for side, sx in (("l", 1), ("r", -1)):
        in_b = f"wing_{side}_inner"
        out_b = f"wing_{side}_outer"
        def xr(a0, a1):
            return (min(sx * a0, sx * a1), max(sx * a0, sx * a1))

        ix0, ix1 = xr(3.6, 13.2)
        m.cube(in_b, f"w{side}_lead_in", (ix0, 7.0, -4.6), (ix1, 8.7, -1.6), "plum_dark")
        m.cube(in_b, f"w{side}_cov_in", (ix0, 7.3, -1.8), (ix1, 8.4, 3.2), "plum")
        m.cube(in_b, f"w{side}_trail_in", (ix0, 7.1, 2.8), (ix1, 8.1, 7.4), "plum_dark")

        # Outer wing with pale silvery-grey primary feathers (Coragyps atratus hallmark!)
        ox0, ox1 = xr(12.6, 21.8)
        m.cube(out_b, f"w{side}_lead_out", (ox0, 7.2, -4.0), (ox1, 8.6, -1.2), "plum_dark")
        m.cube(out_b, f"w{side}_cov_out", (ox0, 7.4, -1.4), (ox1, 8.3, 2.8), "plum")
        px0, px1 = xr(14.5, 22.8)
        m.cube(out_b, f"w{side}_silver_patch", (px0, 7.35, 0.2), (px1, 8.25, 5.4), "wing_tip")

        # 4 Splayed silvery-tipped primary fingers
        for fi, (x_end, z0, z1, y_rot) in enumerate((
            (27.2, -3.4, -1.4, -12),
            (28.6, -1.2,  0.8,  -4),
            (28.2,  1.0,  3.0,   6),
            (25.6,  3.0,  5.0,  16),
        )):
            fx0, fx1 = xr(21.0, x_end)
            m.cube(
                out_b, f"w{side}_prim_{fi}",
                (fx0, 7.3, z0), (fx1, 8.1, z1),
                "wing_tip",
                rot=(0, sx * y_rot, 0),
                origin=(sx * 21.2, 7.7, (z0 + z1) * 0.5),
            )

    # Animations: idle (soaring glide), walk (rapid vulture wing-beats), attack (swoop), death
    idle = m.anim("idle", 2.0, "loop")
    idle.rot("wing_l_inner", 0.0, (0, 0,  10))
    idle.rot("wing_l_inner", 1.0, (0, 0,  15))
    idle.rot("wing_l_inner", 2.0, (0, 0,  10))
    idle.rot("wing_r_inner", 0.0, (0, 0, -10))
    idle.rot("wing_r_inner", 1.0, (0, 0, -15))
    idle.rot("wing_r_inner", 2.0, (0, 0, -10))
    idle.rot("wing_l_outer", 0.0, (0, 0,  12))
    idle.rot("wing_l_outer", 1.0, (0, 0,  18))
    idle.rot("wing_l_outer", 2.0, (0, 0,  12))
    idle.rot("wing_r_outer", 0.0, (0, 0, -12))
    idle.rot("wing_r_outer", 1.0, (0, 0, -18))
    idle.rot("wing_r_outer", 2.0, (0, 0, -12))
    idle.rot("body", 0.0, (0, 0, 0))
    idle.rot("body", 0.5, (2, 0, 4))
    idle.rot("body", 1.5, (-2, 0, -4))
    idle.rot("body", 2.0, (0, 0, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 1.0, (4, 8, 0))
    idle.rot("head", 2.0, (0, 0, 0))

    # Gallinazos fly with quick, choppy wingbeats alternating with glides
    walk = m.anim("walk", 0.56, "loop")
    for t, wi, wo, by, pitch in (
        (0.00,  36,  20, -0.6,  5),
        (0.14,   4, -22,  0.5,  0),
        (0.28, -36, -26,  1.4, -5),
        (0.42,  -4,  22,  0.4,  0),
        (0.56,  36,  20, -0.6,  5),
    ):
        walk.rot("wing_l_inner", t, (0, 0,  wi))
        walk.rot("wing_r_inner", t, (0, 0, -wi))
        walk.rot("wing_l_outer", t, (0, 0,  wo))
        walk.rot("wing_r_outer", t, (0, 0, -wo))
        walk.pos("body", t, (0, by, 0))
        walk.rot("body", t, (pitch, 0, 0))
        walk.rot("tail", t, (-pitch * 1.2, 0, 0))

    attack = m.anim("attack", 0.6, "once")
    attack.rot("body", 0.0, (0, 0, 0))
    attack.rot("body", 0.25, (-26, 0, 0))
    attack.rot("body", 0.6, (0, 0, 0))
    attack.rot("wing_l_inner", 0.0, (0, 0, 10))
    attack.rot("wing_l_inner", 0.25, (0, -24, 34))
    attack.rot("wing_l_inner", 0.6, (0, 0, 10))
    attack.rot("wing_r_inner", 0.0, (0, 0, -10))
    attack.rot("wing_r_inner", 0.25, (0, 24, -34))
    attack.rot("wing_r_inner", 0.6, (0, 0, -10))
    attack.rot("leg_l", 0.0, (0, 0, 0))
    attack.rot("leg_l", 0.25, (-45, 0, 0))
    attack.rot("leg_l", 0.6, (0, 0, 0))
    attack.rot("leg_r", 0.0, (0, 0, 0))
    attack.rot("leg_r", 0.25, (-45, 0, 0))
    attack.rot("leg_r", 0.6, (0, 0, 0))

    death = m.anim("death", 0.6, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.6, (0, 0, 165))
    death.rot("wing_l_inner", 0.0, (0, 0, 0))
    death.rot("wing_l_inner", 0.6, (0, 0, -45))
    death.rot("wing_r_inner", 0.0, (0, 0, 0))
    death.rot("wing_r_inner", 0.6, (0, 0, 45))

    return m.export(["idle", "walk", "attack", "death"])


if __name__ == "__main__":
    build_gallinazo()
