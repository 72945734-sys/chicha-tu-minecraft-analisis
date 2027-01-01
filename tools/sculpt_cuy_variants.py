#!/usr/bin/env python3
"""
Chicha tu Minecraft — Realistic Multi-Pattern Cuy Variants (BetterModel 3.8.0)

Generates 6 authentic Peruvian guinea pig (cuy) variants sharing one plump,
articulated 22-cube rig with 4 animated paws, droopy petal ears, chubby cheeks,
and smooth animations (idle, walk, eat, death). All atlases are 128x128 RGBA with
ZERO pure #000000 and 100% binary alpha {0, 255}:
  1. cuy           (Clásico alazán/marrón con blanco)
  2. cuy_tricolor  (Parches blanco, caramelo y chocolate)
  3. cuy_blanco    (Blanco andino con orejas/nariz rosadas)
  4. cuy_negro     (Carbón azabache #25242B con brillo y patitas claras)
  5. cuy_crema     (Dorado arena/miel con vientre crema)
  6. cuy_manchado  (Pinto blanco con manchas marrón oscuro)
"""

from PIL import ImageDraw
from bbmodel_kit import BBModelBuilder, hx


def _hash2(x: int, y: int, seed: int = 0) -> int:
    n = (x * 374761393 + y * 668265263 + seed * 1442695041) & 0xFFFFFFFF
    n = ((n ^ (n >> 13)) * 1274126177) & 0xFFFFFFFF
    return (n ^ (n >> 16)) & 0xFF


def _shade_rgb(col, delta: int):
    return (
        max(20, min(250, col[0] + delta)),
        max(20, min(250, col[1] + delta)),
        max(20, min(250, col[2] + delta)),
        255,
    )


def paint_fur_base(base, shd, lit, spc, out, patches=None, stripe=None):
    """Crisp Vanilla+ fur tile with rounded organic patches and self-relative 1x2 fur shading (no confetti bleed)."""
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        # Build local color buffer so shading stays relative to EACH pixel's own coat patch!
        buf = [[base for _ in range(w)] for _ in range(h)]
        if patches:
            for (rx0, ry0, rx1, ry1, col) in patches:
                pw, ph = rx1 - rx0 + 1, ry1 - ry0 + 1
                skip_corners = pw >= 4 and ph >= 4
                for py in range(max(0, ry0), min(h, ry1 + 1)):
                    for px in range(max(0, rx0), min(w, rx1 + 1)):
                        if skip_corners and (px in (rx0, rx1)) and (py in (ry0, ry1)):
                            continue
                        buf[py][px] = col
        if stripe is not None:
            scol, sx0, sx1 = stripe
            for py in range(h):
                for px in range(max(0, sx0), min(w, sx1 + 1)):
                    buf[py][px] = scol
        # Soft per-pixel deterministic vertical 1x2 fur tufts relative to local color
        seed = (base[0] * 11 + base[1] * 17 + base[2] * 7) & 0xFF
        for x in range(w):
            for y in range(0, h, 2):
                hv = _hash2(x, y // 2, seed)
                if y <= 1 and hv < 90:
                    delta = 10
                elif y >= h - 2 and hv < 96:
                    delta = -10
                elif hv < 44:
                    delta = -12
                elif hv > 214:
                    delta = 10
                elif hv > 242 and y < h // 2:
                    delta = 15
                else:
                    delta = 0
                c0 = _shade_rgb(buf[y][x], delta)
                d.point((x0 + x, y0 + y), fill=c0)
                if y + 1 < h:
                    c1 = _shade_rgb(buf[y + 1][x], delta if hv < 200 else 0)
                    d.point((x0 + x, y0 + y + 1), fill=c1)
    return fn


def paint_eye_cuy(bg, eye_col, glint_col, rim_col):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=rim_col)
        d.rectangle([x0 + 2, y0 + 2, x0 + w - 3, y0 + h - 3], fill=eye_col)
        d.point((x0 + 2, y0 + 2), fill=glint_col)
    return fn


def paint_snout_cuy(bg, nose_col, mouth_col, lit_col):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=bg)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=lit_col)
        d.rectangle([x0 + 3, y0 + 3, x0 + w - 4, y0 + 5], fill=nose_col)
        d.point((x0 + 3, y0 + 5), fill=mouth_col)
        d.point((x0 + w - 4, y0 + 5), fill=mouth_col)
        d.line([(x0 + w // 2, y0 + 5), (x0 + w // 2, y0 + 8)], fill=mouth_col)
        d.line([(x0 + 3, y0 + 8), (x0 + w - 4, y0 + 8)], fill=mouth_col)
    return fn


def paint_ear_cuy(outer_col, inner_col, rim_col):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=outer_col)
        d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=inner_col)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=rim_col)
    return fn


def build_variant(spec: dict):
    vid = spec["id"]
    m = BBModelBuilder(vid, "cuy", bg_hex=spec["bg"])
    a = m.atlas

    # All colors pass hx() (ZERO #000000!)
    base = hx(spec["base"])
    shd = hx(spec["shd"])
    lit = hx(spec["lit"])
    spc = hx(spec["spc"])
    out = hx(spec["out"])
    belly = hx(spec["belly"])
    belly_s = hx(spec["belly_s"])
    ear_out = hx(spec["ear_out"])
    ear_in = hx(spec["ear_in"])
    nose = hx(spec["nose"])
    paw = hx(spec["paw"])
    paw_s = hx(spec["paw_s"])
    eye_bg = hx(spec["head_base"])

    head_patches = [(*p[:4], hx(p[4])) for p in spec.get("head_patches", [])]
    side_patches = [(*p[:4], hx(p[4])) for p in spec.get("side_patches", [])]
    back_patches = [(*p[:4], hx(p[4])) for p in spec.get("back_patches", [])]
    crest_col = hx(spec["crest"])
    stripe = (hx(spec["stripe"][0]), spec["stripe"][1], spec["stripe"][2]) if spec.get("stripe") else None

    a.alloc("fur_side", 16, 16, paint_fur_base(base, shd, lit, spc, out, patches=side_patches))
    a.alloc("fur_back", 16, 16, paint_fur_base(base, shd, lit, spc, out, patches=back_patches, stripe=stripe))
    a.alloc("fur_head", 16, 16, paint_fur_base(eye_bg, shd, lit, spc, out, patches=head_patches, stripe=stripe))
    a.alloc("fur_rump", 16, 16, paint_fur_base(hx(spec["rump"]), shd, lit, spc, out, patches=side_patches[:1]))
    a.alloc("fur_crest", 10, 10, paint_fur_base(crest_col, shd, lit, spc, out))
    a.alloc("belly",    12, 12, paint_fur_base(belly, belly_s, hx("#F7F3EC"), hx("#FAF8F4"), belly_s))
    a.alloc("ear",      10, 10, paint_ear_cuy(ear_out, ear_in, out))
    a.alloc("nose",      8,  8, paint_fur_base(nose, ear_in, hx("#F5C4C4"), hx("#FADBD8"), out))
    a.alloc("snout",    12, 12, paint_snout_cuy(hx(spec["snout_bg"]), nose, hx("#3A2424"), lit))
    a.alloc("paw",       8,  8, paint_fur_base(paw, paw_s, lit, spc, out))
    a.alloc("eye",       8,  8, paint_eye_cuy(eye_bg, hx("#1E1C22"), hx("#F5F6FA"), hx("#2E2A33")))

    # Shared plump guinea pig rig (22 clean cubes)
    m.bone("root", (0, 0, 0))
    m.bone("body", (0, 3.6, 0), parent="root")
    m.bone("head", (0, 4.2, -4.6), parent="body")
    m.bone("ear_l", (2.6, 5.8, -5.6), parent="head")
    m.bone("ear_r", (-2.6, 5.8, -5.6), parent="head")
    m.bone("leg_fl", (2.1, 1.8, -3.4), parent="body")
    m.bone("leg_fr", (-2.1, 1.8, -3.4), parent="body")
    m.bone("leg_bl", (2.2, 1.8, 3.2), parent="body")
    m.bone("leg_br", (-2.2, 1.8, 3.2), parent="body")

    # Plump rounded torso
    m.cube("body", "torso_core", (-3.4, 1.2, -4.6), (3.4, 6.2, 4.8), "fur_side",
           face_tiles={"up": ("fur_back", False), "down": ("belly", False)})
    m.cube("body", "rump", (-3.6, 1.1, 2.2), (3.6, 6.0, 5.4), "fur_rump",
           face_tiles={"up": ("fur_back", False), "down": ("belly", False)})
    m.cube("body", "shoulder", (-3.2, 1.3, -5.0), (3.2, 6.0, -2.0), "fur_side",
           face_tiles={"up": ("fur_back", False), "down": ("belly", False)})
    m.cube("body", "back_crest", (-2.0, 5.8, -2.8), (2.0, 6.65, 2.8), "fur_crest")
    m.cube("body", "tail_stub", (-1.0, 2.0, 5.0), (1.0, 3.4, 5.8), "fur_rump")

    # Expressive head + chubby cheeks + snout + glossy eyes + droopy petal ears
    m.cube("head", "cranium", (-2.8, 2.0, -8.8), (2.8, 6.6, -4.2), "fur_head")
    m.cube("head", "cheek_l", (2.2, 2.0, -7.8), (3.3, 4.4, -4.8), "belly")
    m.cube("head", "cheek_r", (-3.3, 2.0, -7.8), (-2.2, 4.4, -4.8), "belly")
    m.cube("head", "snout", (-1.7, 2.2, -10.2), (1.7, 4.7, -8.4), "belly",
           face_tiles={"north": ("snout", False)})
    m.cube("head", "nose_tip", (-0.8, 3.3, -10.6), (0.8, 4.3, -9.9), "nose")
    m.cube("head", "eye_l", (2.3, 4.3, -8.0), (3.0, 5.6, -6.7), "eye")
    m.cube("head", "eye_r", (-3.0, 4.3, -8.0), (-2.3, 5.6, -6.7), "eye")

    m.cube("ear_l", "ear_l_blade", (2.5, 5.2, -6.8), (3.9, 6.8, -4.8), "ear", rot=(10, 0, 22), origin=(2.6, 5.8, -5.6))
    m.cube("ear_r", "ear_r_blade", (-3.9, 5.2, -6.8), (-2.5, 6.8, -4.8), "ear", rot=(10, 0, -22), origin=(-2.6, 5.8, -5.6))

    # 4 Articulated paws
    m.cube("leg_fl", "paw_fl", (1.3, 0.0, -4.4), (2.9, 2.0, -2.5), "paw")
    m.cube("leg_fl", "toes_fl", (1.45, 0.0, -4.9), (2.75, 0.9, -4.2), "nose")
    m.cube("leg_fr", "paw_fr", (-2.9, 0.0, -4.4), (-1.3, 2.0, -2.5), "paw")
    m.cube("leg_fr", "toes_fr", (-2.75, 0.0, -4.9), (-1.45, 0.9, -4.2), "nose")
    m.cube("leg_bl", "paw_bl", (1.3, 0.0, 2.0), (3.1, 2.2, 4.4), "paw")
    m.cube("leg_bl", "toes_bl", (1.45, 0.0, 1.4), (2.95, 0.9, 2.2), "nose")
    m.cube("leg_br", "paw_br", (-3.1, 0.0, 2.0), (-1.3, 2.2, 4.4), "paw")
    m.cube("leg_br", "toes_br", (-2.95, 0.0, 1.4), (-1.45, 0.9, 2.2), "nose")

    # Animations (idle, walk, eat, death)
    idle = m.anim("idle", 2.0, "loop")
    idle.pos("body", 0.0, (0, 0, 0))
    idle.pos("body", 1.0, (0, 0.2, 0))
    idle.pos("body", 2.0, (0, 0, 0))
    idle.rot("head", 0.0, (0, 0, 0))
    idle.rot("head", 0.5, (5, 4, 0))
    idle.rot("head", 1.0, (0, -4, 0))
    idle.rot("head", 1.5, (4, 0, 0))
    idle.rot("head", 2.0, (0, 0, 0))
    idle.rot("ear_l", 0.0, (0, 0, 0))
    idle.rot("ear_l", 0.8, (0, 0, 10))
    idle.rot("ear_l", 1.0, (0, 0, 0))
    idle.rot("ear_l", 2.0, (0, 0, 0))
    idle.rot("ear_r", 0.0, (0, 0, 0))
    idle.rot("ear_r", 1.4, (0, 0, -10))
    idle.rot("ear_r", 1.6, (0, 0, 0))
    idle.rot("ear_r", 2.0, (0, 0, 0))

    walk = m.anim("walk", 0.48, "loop")
    for t, a1, a2, by, rz in (
        (0.00,  26, -26, 0.0,  2.5),
        (0.12,   0,   0, 0.35, 0.0),
        (0.24, -26,  26, 0.0, -2.5),
        (0.36,   0,   0, 0.35, 0.0),
        (0.48,  26, -26, 0.0,  2.5),
    ):
        walk.rot("leg_fl", t, (a1, 0, 0))
        walk.rot("leg_br", t, (a1, 0, 0))
        walk.rot("leg_fr", t, (a2, 0, 0))
        walk.rot("leg_bl", t, (a2, 0, 0))
        walk.pos("body", t, (0, by, 0))
        walk.rot("body", t, (0, 0, rz))

    eat = m.anim("eat", 0.8, "loop")
    eat.rot("head", 0.0, (16, 0, 0))
    eat.rot("head", 0.2, (28, 3, 0))
    eat.rot("head", 0.4, (20, -3, 0))
    eat.rot("head", 0.6, (28, 2, 0))
    eat.rot("head", 0.8, (16, 0, 0))
    eat.pos("body", 0.0, (0, -0.2, 0))
    eat.pos("body", 0.4, (0, -0.4, 0))
    eat.pos("body", 0.8, (0, -0.2, 0))

    death = m.anim("death", 0.55, "hold")
    death.rot("body", 0.0, (0, 0, 0))
    death.rot("body", 0.55, (0, 0, 90))
    death.pos("body", 0.0, (0, 0, 0))
    death.pos("body", 0.55, (0, -1.5, 0))

    return m.export(["idle", "walk", "eat", "death"])


VARIANTS = [
    {
        "id": "cuy",  # Clásico alazán con blanco (retrocompatible)
        "bg": "#3A271B",
        "base": "#A8693E", "shd": "#784727", "lit": "#C9895B", "spc": "#DFAA7E", "out": "#4A2A16",
        "head_base": "#A8693E", "rump": "#8E5530", "crest": "#EDE4D5",
        "belly": "#ECE2D2", "belly_s": "#C9B9A2",
        "ear_out": "#7A482A", "ear_in": "#C98C88", "nose": "#D99A96", "snout_bg": "#ECE2D2",
        "paw": "#E4D7C5", "paw_s": "#B8A58E",
        "stripe": ("#EFE6D8", 6, 9),
        "side_patches": [(0, 4, 6, 12, "#EFE6D8")],
        "back_patches": [(1, 1, 5, 7, "#6E3F22")],
        "head_patches": [(0, 0, 5, 6, "#6E3F22")],
    },
    {
        "id": "cuy_tricolor",  # Parches blanco, caramelo y chocolate
        "bg": "#2B221D",
        "base": "#EFEAE0", "shd": "#CFC4B4", "lit": "#F7F3EC", "spc": "#FAF8F5", "out": "#4B3B31",
        "head_base": "#EFEAE0", "rump": "#C97D38", "crest": "#4A3124",
        "belly": "#F2EDE4", "belly_s": "#CFC4B4",
        "ear_out": "#4A3124", "ear_in": "#C48D88", "nose": "#D99A96", "snout_bg": "#EFEAE0",
        "paw": "#E6DDD0", "paw_s": "#B8A896",
        "side_patches": [(0, 0, 7, 10, "#C97D38"), (8, 4, 15, 14, "#4A3124")],
        "back_patches": [(0, 0, 8, 8, "#4A3124"), (7, 7, 15, 15, "#C97D38")],
        "head_patches": [(0, 0, 7, 10, "#4A3124"), (10, 0, 15, 8, "#C97D38")],
    },
    {
        "id": "cuy_blanco",  # Blanco andino con orejas y nariz rosadas
        "bg": "#C9C0B5",
        "base": "#F0ECE4", "shd": "#D4CBC0", "lit": "#F7F5F0", "spc": "#FCFAF7", "out": "#8F8376",
        "head_base": "#F2EFE8", "rump": "#ECE7DE", "crest": "#F7F4ED",
        "belly": "#E6DFD4", "belly_s": "#C9C0B4",
        "ear_out": "#E6C7C4", "ear_in": "#E0A6A6", "nose": "#E8A2A2", "snout_bg": "#F2EFE8",
        "paw": "#EAD3CE", "paw_s": "#CCAEAA",
    },
    {
        "id": "cuy_negro",  # Carbón azabache (ZERO #000000!)
        "bg": "#1F1E24",
        "base": "#2A2930", "shd": "#1E1D23", "lit": "#3E3C47", "spc": "#565363", "out": "#19181D",
        "head_base": "#2A2930", "rump": "#24232A", "crest": "#3A3842",
        "belly": "#36343E", "belly_s": "#24232A",
        "ear_out": "#2A2830", "ear_in": "#5C474C", "nose": "#6B545A", "snout_bg": "#36343E",
        "paw": "#8C827A", "paw_s": "#5E5650",
    },
    {
        "id": "cuy_crema",  # Dorado arena/miel con panza crema
        "bg": "#785C3A",
        "base": "#DEC08A", "shd": "#B5925E", "lit": "#EED6A8", "spc": "#F7E8C8", "out": "#6B5130",
        "head_base": "#DEC08A", "rump": "#D1B077", "crest": "#F2E2BF",
        "belly": "#F5ECD8", "belly_s": "#D4C29E",
        "ear_out": "#B89362", "ear_in": "#D6A199", "nose": "#DFA09A", "snout_bg": "#F0E4CC",
        "paw": "#F0E4CC", "paw_s": "#C4B08A",
        "side_patches": [(2, 3, 10, 11, "#EED6A8")],
    },
    {
        "id": "cuy_manchado",  # Pinto blanco con manchas marrón oscuro
        "bg": "#4F463F",
        "base": "#EDE9E2", "shd": "#CAC2B6", "lit": "#F6F3EE", "spc": "#FAF9F6", "out": "#594A40",
        "head_base": "#EDE9E2", "rump": "#EDE9E2", "crest": "#543B2E",
        "belly": "#F2EEE8", "belly_s": "#CFC6B8",
        "ear_out": "#543B2E", "ear_in": "#C9928E", "nose": "#D99D99", "snout_bg": "#EDE9E2",
        "paw": "#5C4234", "paw_s": "#3E2B22",
        "side_patches": [(1, 1, 5, 6, "#4D3528"), (8, 5, 14, 12, "#5E4132"), (2, 10, 6, 14, "#4D3528")],
        "back_patches": [(2, 2, 7, 7, "#4D3528"), (9, 6, 14, 13, "#5E4132")],
        "head_patches": [(1, 1, 6, 8, "#4D3528"), (10, 6, 15, 12, "#5E4132")],
    },
]


if __name__ == "__main__":
    for spec in VARIANTS:
        build_variant(spec)
