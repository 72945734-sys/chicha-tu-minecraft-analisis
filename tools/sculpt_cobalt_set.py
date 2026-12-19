#!/usr/bin/env python3
"""Sculpts the redesigned Set Mágico de Cobalto (Maná / T2) for Chicha tu Minecraft.

Faithfully matches the orthographic FRONT/BACK reference sheet, official Cobalt/Osmium/Gold palettes,
and strict CraftEngine 26.3 Core Shader PBR/POM + CustomHeadLayer 3D QA rules:
  1. cosmetics/helm3d_cobalt.json + 64x64 high-contrast helm3d_cobalt.png
     - 31 clean non-overlapping cubes (15..35 budget, zero z-fighting)
     - Sculpted mage hood with 3D front gold-piped rim, stepped gold forehead tiara,
       protruding 3D faceted Osmium gem (high-contrast albedo), and 4-tier draped cloth folds
       + gold nape trim on BACK (no flat rear block!).
  2. humanoid/cobalt.png & humanoid_leggings/cobalt.png (256x256 4x-HD PBR/POM)
     - Official Cobalt (#111642..#E0FAFF), Osmium (#0E232C..#E4FFFC), and high-contrast Gold palettes
     - Zero #000000 pure black, zero pillow shading, 100% binary alpha {0, 255}
     - Fitted electric-azure faceted cobalt pauldrons, matte cobalt sleeves + gold cuffs + exposed hands
     - Ornate gold Andean chest fretwork (recessed R grooves), glowing Osmium chest gem, gold sash
     - Back short gold-trimmed capelet with symmetrical gold + glowing cyan arcane rune seal
     - Straight-mapped split robe panels over dark midnight matte trousers + glowing lower hem runes
     - Gold-toed mage boots with glowing Osmium ankle gems (separated cleanly below robe hem)
     - Strict active-UV-island whitelist mask & emissive area cap (<= 15%)
  3. Crisp 16x16 matching inventory icons (cobalt_helmet/chestplate/leggings/boots.png)
  4. Automatic QA validator + visual diagnostic preview sheet.
"""
import json
import os
from PIL import Image, ImageDraw

CE_RP = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm"
EQ_H = f"{CE_RP}/textures/entity/equipment/humanoid"
EQ_L = f"{CE_RP}/textures/entity/equipment/humanoid_leggings"
ITEM_TEX = f"{CE_RP}/textures/item"
COS_TEX = f"{CE_RP}/textures/item/cosmetics"
COS_MOD = f"{CE_RP}/models/item/cosmetics"
ASSET_OUT = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/assets-source/06_ARMADURAS_CLASES/set_magico_cobalto"
SCRATCH_QA = "/home/elfr8d/.gemini/antigravity/brain/addd7294-f4b6-444f-bad6-3dfd7253db7e/scratch/cobalt_v2_qa.png"

for d in (EQ_H, EQ_L, ITEM_TEX, COS_TEX, COS_MOD, ASSET_OUT, os.path.dirname(SCRATCH_QA)):
    os.makedirs(d, exist_ok=True)

# =============================================================================
# OFFICIAL PALETTES — ZERO #000000 PURE BLACK!
# =============================================================================
# Cobalto (cloth, azure armor plates & arcane runes)
COB_OUT = (17, 22, 66, 255)     # #111642 contour / darkest indigo
COB_SHD = (25, 44, 133, 255)    # #192C85 deep shadow cloth / trousers
COB_BAS = (36, 84, 219, 255)    # #2454DB royal electric cobalt base
COB_LIT = (63, 142, 255, 255)   # #3F8EFF bright azure crystal / mantle
COB_SPC = (140, 224, 255, 255)  # #8CE0FF specular sky-blue / arcane rune glow
COB_ARC = (224, 250, 255, 255)  # #E0FAFF arcane hot white-cyan accent

# Osmio (catalytic arcane gems on tiara, chest, ankles)
OSM_OUT = (14, 35, 44, 255)     # #0E232C gem contour
OSM_SHD = (26, 69, 84, 255)     # #1A4554 deep osmium facet
OSM_BAS = (44, 115, 130, 255)   # #2C7382 base osmium teal
OSM_LIT = (84, 174, 179, 255)   # #54AEB3 bright osmium facet
OSM_SPC = (156, 235, 227, 255)  # #9CEBE3 osmium specular highlight
OSM_CAT = (228, 255, 252, 255)  # #E4FFFC catalytic hot glint

# Oro ornamentado (crisp warm metallic gold, NO soft airbrush)
GLD_OUT = (74, 43, 10, 255)     # #4A2B0A deep ochre-bronze contour
GLD_SHD = (140, 90, 20, 255)    # #8C5A14 warm bronze shadow
GLD_BAS = (201, 146, 36, 255)   # #C99224 royal ornate gold
GLD_LIT = (240, 198, 74, 255)   # #F0C64A bright gold upper facet
GLD_SPC = (255, 240, 166, 255)  # #FFF0A6 crisp gold specular edge

# Exact active Minecraft 26.3 Humanoid UV islands scaled 4x (256x128 top half)
ACTIVE_UV_HUMANOID = [
    (80, 64, 111, 79),    # Torso Top (Torso Bottom omitted -> zero floating blue line at hip/waist!)
    (64, 80, 159, 127),   # Torso Right, Front, Left, Back
    (176, 64, 191, 79),   # Arm Top
    (160, 80, 223, 127),  # Arm Outer, Front, Inner, Back (hands cut out!)
    (32, 64, 47, 79),     # Boot Sole Bottom
    (0, 80, 63, 127),     # Boot Outer, Front, Inner, Back (upper leg cut out!)
]

ACTIVE_UV_LEGGINGS = [
    (64, 80, 159, 127),   # Waist / Hip lower torso
    (16, 64, 31, 79),     # Leg Top
    (0, 80, 63, 127),     # Leg Outer, Front, Inner, Back
]


class ShaderSheet:
    """256x256 CTM 3D Armor PBR/POM Sheet (top=4x-HD Albedo, bottom=R:Height G:Metal B:Emissive)."""

    def __init__(self):
        self.alb = Image.new("RGBA", (256, 128), (0, 0, 0, 0))
        self.dat = Image.new("RGBA", (256, 128), (0, 0, 0, 255))
        self.da = ImageDraw.Draw(self.alb)
        self.dd = ImageDraw.Draw(self.dat)

    def px(self, x: int, y: int, col, h=0.5, m=0.10, e=0.0):
        ix, iy = int(x), int(y)
        if 0 <= ix < 256 and 0 <= iy < 128:
            self.alb.putpixel((ix, iy), col)
            self.dat.putpixel((ix, iy), (int(h * 255), int(m * 255), int(e * 255), 255))

    def rect(self, x0, y0, x1, y1, col, h=0.5, m=0.10, e=0.0):
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        hv, mv, ev = int(h * 255), int(m * 255), int(e * 255)
        self.da.rectangle([ix0, iy0, ix1, iy1], fill=col)
        self.dd.rectangle([ix0, iy0, ix1, iy1], fill=(hv, mv, ev, 255))

    def cutout(self, x0, y0, x1, y1):
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        self.da.rectangle([ix0, iy0, ix1, iy1], fill=(0, 0, 0, 0))
        self.dd.rectangle([ix0, iy0, ix1, iy1], fill=(0, 0, 0, 255))

    def gold_bar(self, x0, y0, x1, y1, h=0.90, m=0.96, outline=True):
        """Crisp high-contrast metallic gold trim/sash (NO airbrush gradient)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        if outline and (ix1 - ix0) >= 3 and (iy1 - iy0) >= 3:
            self.rect(ix0, iy0, ix1, iy1, COB_OUT, h=0.26, m=0.25)
            ix0 += 1
            iy0 += 1
            ix1 -= 1
            iy1 -= 1
        ht = iy1 - iy0 + 1
        self.rect(ix0, iy0, ix1, iy1, GLD_BAS, h=h, m=m)
        if ht >= 2:
            self.rect(ix0, iy0, ix1, iy0, GLD_SPC if ht >= 4 else GLD_LIT, h=min(1.0, h + 0.05), m=m)
            self.rect(ix0, iy1, ix1, iy1, GLD_SHD, h=max(0.35, h - 0.12), m=m)
        if ht >= 4:
            self.rect(ix0, iy0 + 1, ix1, iy0 + 1, GLD_LIT, h=h, m=m)

    def azure_crystal_plate(self, x0, y0, x1, y1, h=0.94, m=0.92, mirror_light=False):
        """Faceted electric cobalt-azure metallic pauldron plate (strictly planar facets)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        self.rect(ix0, iy0, ix1, iy1, COB_OUT, h=0.24, m=0.25)
        ix0 += 1
        iy0 += 1
        ix1 -= 1
        iy1 -= 1
        w = ix1 - ix0 + 1
        ht = iy1 - iy0 + 1
        # Crisp crystalline diagonal/stepped facets
        self.rect(ix0, iy0, ix1, iy1, COB_LIT, h=h, m=m)
        mid_x = ix0 + w // 2
        mid_y = iy0 + ht // 2
        if not mirror_light:
            # Bright specular crystal corner on outer-top-left, deeper cobalt on inner-bottom-right
            self.rect(ix0, iy0, mid_x, mid_y, COB_SPC, h=min(1.0, h + 0.04), m=min(1.0, m + 0.04))
            self.rect(ix0, iy0, ix0 + max(1, w // 3), iy0 + max(1, ht // 3), COB_ARC, h=1.0, m=0.98)
            self.rect(mid_x + 1, mid_y, ix1, iy1, COB_BAS, h=h - 0.08, m=m)
        else:
            self.rect(mid_x, iy0, ix1, mid_y, COB_SPC, h=min(1.0, h + 0.04), m=min(1.0, m + 0.04))
            self.rect(ix1 - max(1, w // 3), iy0, ix1, iy0 + max(1, ht // 3), COB_ARC, h=1.0, m=0.98)
            self.rect(ix0, mid_y, mid_x - 1, iy1, COB_BAS, h=h - 0.08, m=m)
        # Sharp inner bevel lines
        self.rect(ix0, iy0, ix1, iy0, COB_SPC, h=min(1.0, h + 0.05), m=m)
        self.rect(ix0, iy1, ix1, iy1, COB_BAS, h=h - 0.10, m=m)

    def osmium_gem(self, x0, y0, x1, y1, emissive=1.0):
        """Draws a faceted glowing Osmium catalyst gem inside a raised metallic gold bezel."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        # Outer dark contour + raised gold bezel
        self.rect(ix0, iy0, ix1, iy1, COB_OUT, h=0.28, m=0.25, e=0.0)
        self.rect(ix0 + 1, iy0 + 1, ix1 - 1, iy1 - 1, GLD_BAS, h=0.92, m=0.96, e=0.0)
        self.rect(ix0 + 1, iy0 + 1, ix1 - 1, iy0 + 1, GLD_SPC, h=0.96, m=0.98, e=0.0)
        self.rect(ix0 + 1, iy1 - 1, ix1 - 1, iy1 - 1, GLD_SHD, h=0.84, m=0.92, e=0.0)
        # Inner Osmium dark frame
        gx0, gy0, gx1, gy1 = ix0 + 2, iy0 + 2, ix1 - 2, iy1 - 2
        if gx1 < gx0 or gy1 < gy0:
            return
        self.rect(gx0, gy0, gx1, gy1, OSM_OUT, h=0.82, m=0.65, e=0.0)
        if gx1 - gx0 >= 2 and gy1 - gy0 >= 2:
            # Faceted glowing Osmium crystal core
            cx0, cy0, cx1, cy1 = gx0 + 1, gy0 + 1, gx1 - 1, gy1 - 1
            self.rect(cx0, cy0, cx1, cy1, OSM_LIT, h=0.96, m=0.75, e=emissive)
            # Deep bottom-right crystal facet + bright upper-left catalytic highlight!
            self.rect(cx0, cy1, cx1, cy1, OSM_BAS, h=0.90, m=0.72, e=emissive * 0.8)
            self.rect(cx1, cy0, cx1, cy1, OSM_SHD, h=0.88, m=0.70, e=emissive * 0.65)
            self.rect(cx0, cy0, max(cx0, cx1 - 1), max(cy0, cy1 - 1), OSM_SPC, h=0.98, m=0.78, e=emissive)
            self.px(cx0, cy0, OSM_CAT, h=1.0, m=0.80, e=emissive)
            if cx1 - cx0 >= 2:
                self.px(cx0 + 1, cy0, OSM_CAT, h=1.0, m=0.80, e=emissive)
                self.px(cx0, cy0 + 1, OSM_CAT, h=1.0, m=0.80, e=emissive)

    def draw_rune(self, x0: int, y0: int, pat):
        """Draws recessed (low R) glowing cyan arcane rune pixels (binary, crisp, NO halo blur!)."""
        for ry, row in enumerate(pat):
            for rx, ch in enumerate(row):
                if ch == "C":
                    self.px(x0 + rx, y0 + ry, COB_SPC, h=0.22, m=0.35, e=1.0)
                elif ch == "H":
                    self.px(x0 + rx, y0 + ry, COB_ARC, h=0.24, m=0.40, e=1.0)
                elif ch == "G":
                    self.px(x0 + rx, y0 + ry, GLD_LIT, h=0.90, m=0.96, e=0.0)
                elif ch == "g":
                    self.px(x0 + rx, y0 + ry, GLD_BAS, h=0.86, m=0.94, e=0.0)
                elif ch == "o":
                    self.px(x0 + rx, y0 + ry, GLD_OUT, h=0.30, m=0.40, e=0.0)

    def enforce_uv_mask_and_qa(self, active_boxes, label: str):
        def in_active(x, y):
            for bx0, by0, bx1, by1 in active_boxes:
                if bx0 <= x <= bx1 and by0 <= y <= by1:
                    return True
            return False

        erased = 0
        opaque_cnt = 0
        emissive_cnt = 0
        pure_black_cnt = 0
        non_binary_alpha = 0

        for y in range(128):
            for x in range(256):
                r, g, b, a = self.alb.getpixel((x, y))
                if not in_active(x, y):
                    if a != 0:
                        erased += 1
                    self.alb.putpixel((x, y), (0, 0, 0, 0))
                    self.dat.putpixel((x, y), (0, 0, 0, 255))
                    continue
                if a not in (0, 255):
                    non_binary_alpha += 1
                    a = 255 if a >= 128 else 0
                    self.alb.putpixel((x, y), (r, g, b, a))
                if a == 0:
                    self.alb.putpixel((x, y), (0, 0, 0, 0))
                    self.dat.putpixel((x, y), (0, 0, 0, 255))
                else:
                    opaque_cnt += 1
                    if r == 0 and g == 0 and b == 0:
                        pure_black_cnt += 1
                    _, _, db, _ = self.dat.getpixel((x, y))
                    if db > 12:
                        emissive_cnt += 1

        emissive_pct = 100.0 * emissive_cnt / max(1, opaque_cnt)
        assert pure_black_cnt == 0, f"[{label}] Found {pure_black_cnt} pure #000000 pixels!"
        assert non_binary_alpha == 0, f"[{label}] Found {non_binary_alpha} semi-transparent pixels!"
        assert emissive_pct <= 15.0, f"[{label}] Emissive area {emissive_pct:.1f}% exceeds 15% cap!"
        print(
            f"[QA PASS] {label}: opaque={opaque_cnt}px | emissive={emissive_cnt}px ({emissive_pct:.1f}%) "
            f"| erased_outside_uv={erased} | pure_black=0 | binary_alpha=100%"
        )

    def save(self, path: str, active_boxes, label: str):
        self.enforce_uv_mask_and_qa(active_boxes, label)
        out = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
        out.paste(self.alb, (0, 0))
        out.paste(self.dat, (0, 128))
        # Magic signature pixel (0,0) = (19, 77, 131, 255) activates CTM 3D Armor Shader
        out.putpixel((0, 0), (19, 77, 131, 255))
        out.save(path)


def build_cobalt_humanoid():
    s = ShaderSheet()

    # =========================================================================
    # 1. CHESTPLATE TORSO (Top 80..111,64..79 | Bot 112..143,64..79 | Sides/Front/Back y=80..127)
    # =========================================================================
    # Top shoulders / capelet yoke
    s.rect(80, 64, 111, 79, COB_BAS, h=0.60, m=0.10)
    s.gold_bar(80, 64, 111, 67, h=0.88, m=0.95, outline=False)
    s.gold_bar(80, 76, 111, 79, h=0.88, m=0.95, outline=False)
    s.cutout(90, 66, 101, 76)  # Clean neck cutout
    # Cut out Torso Bottom completely so NO blue line floats at hip/waist!
    s.cutout(112, 64, 143, 79)

    # Torso SIDES: Right (64..79) & Left (112..127), y=80..121 (y=122..127 cutout for leggings sash!)
    for sx in (64, 112):
        s.rect(sx, 80, sx + 15, 121, COB_SHD, h=0.48, m=0.08)
        # Upper azure mantle side flap + gold rim
        s.rect(sx, 80, sx + 15, 93, COB_LIT, h=0.66, m=0.12)
        s.gold_bar(sx, 94, sx + 15, 97, h=0.90, m=0.96, outline=True)
        # Tunic cloth fold
        s.rect(sx + 2, 98, sx + 13, 113, COB_BAS, h=0.52, m=0.08)
        # Continuous gold waist sash wrapping around sides!
        s.gold_bar(sx, 114, sx + 15, 121, h=0.92, m=0.96, outline=True)
        s.cutout(sx, 122, sx + 15, 127)

    # TORSO FRONT (x=80..111, y=80..127) — Exact Reference Sheet!
    s.rect(80, 80, 111, 121, COB_SHD, h=0.46, m=0.08)
    s.rect(82, 84, 109, 113, COB_BAS, h=0.52, m=0.08)
    # Recessed cloth shadow creases flanking center chest
    s.rect(89, 88, 90, 113, COB_OUT, h=0.24, m=0.08)
    s.rect(101, 88, 102, 113, COB_OUT, h=0.24, m=0.08)
    s.cutout(80, 122, 111, 127)  # Cleanly reveals split robe panels & dark pants below sash!

    # Upper Azure Mantle / Shoulder Capelet cascading from collar outward (y=80..93)
    for dy in range(13):
        y = 80 + dy
        # Mantle wings span full width at shoulders, stepping cleanly around center bezel
        w_wing = 11 if dy < 7 else (9 if dy < 10 else 6)
        # Left mantle wing (x=80..80+w_wing)
        s.rect(80, y, 80 + w_wing, y, COB_LIT if dy < 8 else COB_BAS, h=0.68, m=0.14)
        # Right mantle wing (x=111-w_wing..111)
        s.rect(111 - w_wing, y, 111, y, COB_LIT if dy < 8 else COB_BAS, h=0.68, m=0.14)
    # Crisp stepped gold trim outlining the lower border of the front mantle!
    s.gold_bar(80, 91, 89, 94, h=0.90, m=0.96, outline=True)
    s.gold_bar(87, 87, 91, 93, h=0.90, m=0.96, outline=True)
    s.gold_bar(102, 91, 111, 94, h=0.90, m=0.96, outline=True)
    s.gold_bar(100, 87, 104, 93, h=0.90, m=0.96, outline=True)
    # Gold collar bridge above Osmium chest gem
    s.gold_bar(91, 80, 100, 85, h=0.88, m=0.96, outline=True)
    s.rect(93, 81, 98, 83, COB_BAS, h=0.55, m=0.10)

    # Ornate Andean Gold Fretwork (grecas doradas) descending both sides of chest (x=83..89 & x=102..108, y=95..113)
    fret_l = [
        "GGGGGG.",
        "g....G.",
        "g.GGGG.",
        "g.g..o.",
        "g.GG.o.",
        "GGGG.o.",
        "o..g.o.",
        "GG.g.o.",
        "g..G.o.",
        "g.GG.o.",
        "g....o.",
        "GGGGGG.",
        "g....g.",
        "GGGGGG.",
    ]
    for ry, row in enumerate(fret_l):
        for rx, ch in enumerate(row):
            # Left chest fret (x=83+rx) & Mirrored Right chest fret (x=108-rx)
            for px_x in (83 + rx, 108 - rx):
                py_y = 96 + ry
                if ch == "G":
                    s.px(px_x, py_y, GLD_LIT, h=0.88, m=0.96, e=0.0)
                elif ch == "g":
                    s.px(px_x, py_y, GLD_BAS, h=0.84, m=0.94, e=0.0)
                elif ch == "o":
                    # Recessed carved channel between fret turns for real POM cavity depth!
                    s.px(px_x, py_y, COB_OUT, h=0.22, m=0.10, e=0.0)

    # CENTRAL FACETED GLOWING OSMIUM HEART GEM IN GOLD SETTING (x=90..101, y=86..99)
    s.osmium_gem(90, 86, 101, 99, emissive=1.0)

    # FRONT GOLD WAIST SASH (y=114..121) + iconic vertical gold sash fold right of center!
    s.gold_bar(80, 114, 111, 121, h=0.92, m=0.96, outline=True)
    # Raised vertical sash overlap knot (x=98..101, exact FRONT reference!)
    s.rect(97, 114, 102, 121, COB_OUT, h=0.28, m=0.25)
    s.rect(98, 114, 101, 121, GLD_LIT, h=0.98, m=0.98)
    s.rect(98, 114, 98, 121, GLD_SPC, h=1.0, m=0.98)
    s.rect(101, 114, 101, 121, GLD_SHD, h=0.88, m=0.94)

    # TORSO BACK (x=128..159, y=80..127) — Exact BACK Capelet & Symmetrical Arcane Seal!
    s.rect(128, 80, 159, 121, COB_SHD, h=0.46, m=0.08)
    s.rect(130, 106, 157, 113, COB_BAS, h=0.50, m=0.08)
    s.cutout(128, 122, 159, 127)  # Reveals rear split robe panels & dark pants cleanly below sash!

    # Short Back Mantle / Capelet (y=80..105, stepped lower at center back!)
    s.rect(128, 80, 159, 102, COB_BAS, h=0.66, m=0.10)
    s.rect(130, 82, 157, 100, COB_SHD, h=0.62, m=0.10)
    s.rect(134, 84, 153, 104, COB_BAS, h=0.66, m=0.10)
    # Upper curved gold shoulder-collar trim
    s.gold_bar(128, 80, 159, 83, h=0.90, m=0.96, outline=True)
    # Stepped lower gold hem of the back capelet (higher on flanks y=99..102, lower center y=102..105!)
    s.gold_bar(128, 99, 136, 102, h=0.90, m=0.96, outline=True)
    s.gold_bar(151, 99, 159, 102, h=0.90, m=0.96, outline=True)
    s.gold_bar(134, 102, 153, 105, h=0.90, m=0.96, outline=True)

    # SYMMETRICAL ARCANE BACK SEAL (Center gold diamond/X rune + cyan diamond core + flanking runes!)
    # 1. Central intertwined gold rune (x=139..148, y=86..100)
    center_seal = [
        "...oGGo...",
        "..oG..Go..",
        ".oG.CH.Go.",
        ".oGCHHCGo.",
        ".oG.CH.Go.",
        "..oG..Go..",
        "...oGGo...",
        "..oGggGo..",
        ".oG.oo.Go.",
        "oG.o..o.Go",
        "oGo....oGo",
    ]
    s.draw_rune(139, 86, center_seal)
    # 2. Flanking upper gold angular runes (left x=132..136, right x=151..155, y=86..90)
    zig_l = [
        "G..G",
        "GG.G",
        "G.GG",
        "G..G",
    ]
    zig_r = [row[::-1] for row in zig_l]
    s.draw_rune(132, 86, zig_l)
    s.draw_rune(152, 86, zig_r)
    # 3. Flanking lower GLOWING CYAN arcane runes (recessed R=0.22, emissive B=1.0!)
    arc_l = [
        ".CCC",
        "C..C",
        "CHCC",
        "C...",
        "C...",
    ]
    arc_r = [
        ".CCC",
        "C...",
        ".CHC",
        "...C",
        "CCC.",
    ]
    s.draw_rune(133, 93, arc_l)
    s.draw_rune(151, 93, arc_r)

    # BACK GOLD WAIST SASH (y=114..121)
    s.gold_bar(128, 114, 159, 121, h=0.92, m=0.96, outline=True)

    # =========================================================================
    # 2. ARMS — FITTED AZURE PAULDRONS + COBALT SLEEVES + GOLD CUFFS + EXPOSED HANDS
    # =========================================================================
    # Shoulder top cap (176..191, 64..79)
    s.azure_crystal_plate(176, 64, 191, 79, h=0.94, m=0.92)
    # Strict binary cutout below gold cuffs (y=118..127) -> EXPOSED SKIN HANDS!
    s.cutout(160, 118, 223, 127)

    # Arm faces: Outer(160..175), Front(176..191), Inner(192..207), Back(208..223)
    for ax in (160, 176, 192, 208):
        # Matte royal cobalt mage sleeve (y=96..112, clearly matte G=0.08!)
        s.rect(ax, 96, ax + 15, 112, COB_SHD, h=0.50, m=0.08)
        s.rect(ax + 1, 98, ax + 14, 108, COB_BAS, h=0.54, m=0.08)
        s.rect(ax + 1, 109, ax + 14, 112, COB_LIT, h=0.56, m=0.10)  # subtle fold before cuff
        # Raised metallic gold wrist cuff (y=113..117)
        s.gold_bar(ax, 113, ax + 15, 117, h=0.92, m=0.96, outline=True)

        # Fitted faceted electric-azure pauldron cap (y=80..95)
        if ax == 176:  # FRONT shoulder: outer left (ci=0) full crystal cap, inner stepped gold collar edge
            s.azure_crystal_plate(ax, 80, ax + 15, 90, h=0.94, m=0.92, mirror_light=False)
            s.gold_bar(ax, 90, ax + 15, 94, h=0.92, m=0.96, outline=True)
            s.rect(ax, 95, ax + 15, 96, COB_LIT, h=0.72, m=0.75)
            s.rect(ax, 97, ax + 15, 97, COB_OUT, h=0.26, m=0.15)
        elif ax == 208:  # BACK shoulder: mirror highlight to outer right
            s.azure_crystal_plate(ax, 80, ax + 15, 90, h=0.94, m=0.92, mirror_light=True)
            s.gold_bar(ax, 90, ax + 15, 94, h=0.92, m=0.96, outline=True)
            s.rect(ax, 95, ax + 15, 96, COB_LIT, h=0.72, m=0.75)
            s.rect(ax, 97, ax + 15, 97, COB_OUT, h=0.26, m=0.15)
        elif ax == 160:  # OUTER shoulder crystal face
            s.azure_crystal_plate(ax, 80, ax + 15, 90, h=0.94, m=0.92, mirror_light=False)
            s.gold_bar(ax, 90, ax + 15, 94, h=0.92, m=0.96, outline=True)
            s.rect(ax, 95, ax + 15, 96, COB_LIT, h=0.72, m=0.75)
            s.rect(ax, 97, ax + 15, 97, COB_OUT, h=0.26, m=0.15)
        else:  # INNER arm face
            s.rect(ax, 80, ax + 15, 90, COB_BAS, h=0.62, m=0.12)
            s.gold_bar(ax, 90, ax + 15, 93, h=0.86, m=0.92, outline=True)

    # =========================================================================
    # 3. GOLD-TOED MAGE BOOTS + GLOWING OSMIUM ANKLE GEMS (u=0..63, y=110..127)
    # =========================================================================
    s.cutout(0, 80, 63, 109)  # Keep upper/mid legs 100% controlled by leggings robe panels!
    s.rect(32, 64, 47, 79, GLD_OUT, h=0.60, m=0.45)  # Boot sole bottom

    for bx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # Upper dark osmium-slate boot cuff collar (y=110..113)
        s.rect(bx, 110, bx + 15, 110, COB_OUT, h=0.26, m=0.18)
        s.rect(bx, 111, bx + 15, 113, OSM_SHD, h=0.64, m=0.22)
        s.rect(bx, 114, bx + 15, 114, COB_OUT, h=0.26, m=0.18)

        if bx == 16:  # FRONT BOOT: Osmium ankle gem in gold bezel + metallic gold toe cap!
            s.rect(bx, 115, bx + 15, 121, COB_BAS, h=0.62, m=0.14)
            s.rect(bx, 115, bx, 126, COB_OUT, h=0.28, m=0.18)
            s.rect(bx + 15, 115, bx + 15, 126, COB_OUT, h=0.28, m=0.18)
            # Raised gold ankle strap behind gem
            s.gold_bar(bx + 1, 116, bx + 14, 119, h=0.84, m=0.94, outline=False)
            # GLOWING OSMIUM ANKLE GEM (x=19..28, y=111..120, emissive=1.0!)
            s.osmium_gem(bx + 3, 111, bx + 12, 120, emissive=1.0)
            # Polished metallic gold toe cap (y=121..126) over deep bronze sole (y=127)
            s.gold_bar(bx, 121, bx + 15, 126, h=0.94, m=0.96, outline=True)
            s.rect(bx + 2, 122, bx + 13, 122, GLD_SPC, h=0.98, m=0.98)
            s.rect(bx, 127, bx + 15, 127, GLD_OUT, h=0.72, m=0.55)
        elif bx == 48:  # BACK BOOT: Clean cobalt leather heel + gold sole rim (exact BACK reference!)
            s.rect(bx, 115, bx + 15, 124, COB_SHD, h=0.60, m=0.14)
            s.rect(bx + 1, 116, bx + 14, 123, COB_BAS, h=0.64, m=0.14)
            s.rect(bx + 1, 116, bx + 14, 116, COB_LIT, h=0.68, m=0.18)
            s.rect(bx, 115, bx, 126, COB_OUT, h=0.28, m=0.18)
            s.rect(bx + 15, 115, bx + 15, 126, COB_OUT, h=0.28, m=0.18)
            s.gold_bar(bx, 124, bx + 15, 127, h=0.88, m=0.92, outline=True)
        else:  # OUTER & INNER BOOT SIDES
            s.rect(bx, 115, bx + 15, 123, COB_SHD, h=0.60, m=0.14)
            s.rect(bx + 1, 116, bx + 14, 122, COB_BAS, h=0.64, m=0.14)
            s.gold_bar(bx, 123, bx + 15, 127, h=0.90, m=0.94, outline=True)

    out_path = f"{EQ_H}/cobalt.png"
    s.save(out_path, ACTIVE_UV_HUMANOID, "humanoid/cobalt.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_cobalt.png")


def build_cobalt_leggings():
    s = ShaderSheet()

    # =========================================================================
    # 1. HIP / WAISTBAND (Torso lower y=120..127 -> flush under gold sash, ZERO floating pixels!)
    # =========================================================================
    for wx, ww in ((64, 16), (80, 32), (112, 16), (128, 32)):
        s.rect(wx, 120, wx + ww - 1, 127, COB_OUT, h=0.08, m=0.0)
        s.rect(wx + 1, 121, wx + ww - 2, 126, COB_SHD, h=0.12, m=0.0)
    # Front & Back outer robe tops emerging from beneath the gold sash (leaving center split open!)
    for rx0, rx1 in ((80, 91), (100, 111), (128, 139), (148, 159)):
        s.rect(rx0, 121, rx1, 127, COB_BAS, h=0.66, m=0.10)
    # Gold inner split trim starting right below the sash
    for gx in (91, 99, 139, 147):
        s.gold_bar(gx, 121, gx + 1, 127, h=0.90, m=0.96, outline=False)

    # =========================================================================
    # 2. STRAIGHT SPLIT ROBE PANELS OVER MATTE MIDNIGHT TROUSERS (y=80..115)
    #    Strictly mapped straight onto vanilla leg cubes (NO flared geometry!)
    #    Cutout y=116..127 so boots stay cleanly separated below!
    # =========================================================================
    s.rect(16, 64, 31, 79, COB_OUT, h=0.34, m=0.08)
    s.cutout(0, 116, 63, 127)

    for lx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # Base layer: matte midnight-blue trousers (#111642 / #192C85, low R recessed under robe!)
        s.rect(lx, 80, lx + 15, 115, COB_OUT, h=0.28, m=0.08)
        s.rect(lx + 1, 82, lx + 14, 114, COB_SHD, h=0.34, m=0.08)
        # Subtle matte trouser knee seam fold
        s.rect(lx + 1, 102, lx + 14, 103, COB_OUT, h=0.22, m=0.08)

        if lx == 16:  # FRONT LEG: outer robe panel (x=16..27) + gold vertical/bottom trim + central split (x=28..31)!
            # Matte royal cobalt robe panel (y=80..108, h=0.66 clearly proud of recessed trousers h=0.30!)
            s.rect(lx, 80, lx + 10, 107, COB_BAS, h=0.66, m=0.10)
            s.rect(lx + 1, 80, lx + 2, 105, COB_LIT, h=0.68, m=0.10)   # crisp vertical robe fold highlight
            s.rect(lx + 7, 80, lx + 8, 105, COB_SHD, h=0.58, m=0.10)   # cloth shadow fold
            # Recessed outline separating robe panel from dark midnight trouser center split!
            s.rect(lx + 12, 80, lx + 12, 109, COB_OUT, h=0.20, m=0.08)
            s.rect(lx, 109, lx + 12, 109, COB_OUT, h=0.20, m=0.08)
            # Raised metallic gold vertical inner trim (x=25..27) & bottom hem (y=106..108)!
            s.gold_bar(lx + 9, 80, lx + 11, 108, h=0.90, m=0.96, outline=False)
            s.gold_bar(lx, 106, lx + 11, 108, h=0.90, m=0.96, outline=False)
            s.rect(lx + 9, 80, lx + 9, 105, GLD_OUT, h=0.30, m=0.35)
            s.rect(lx, 105, lx + 9, 105, GLD_OUT, h=0.30, m=0.35)
            # Small recessed GLOWING CYAN arcane rune near lower front corner of robe!
            front_rune = [
                "CCC",
                "C.H",
                "CC.",
                "C..",
                "C..",
            ]
            s.draw_rune(lx + 3, 98, front_rune)

        elif lx == 48:  # BACK LEG: inner center split (x=48..51) + outer rear robe panel (x=52..63)!
            # Matte royal cobalt rear robe panel (x=52..63, y=80..108)
            s.rect(lx + 5, 80, lx + 15, 107, COB_BAS, h=0.66, m=0.10)
            s.rect(lx + 13, 80, lx + 14, 105, COB_LIT, h=0.68, m=0.10)
            s.rect(lx + 7, 80, lx + 8, 105, COB_SHD, h=0.58, m=0.10)
            # Recessed dark shadow along split & bottom hem
            s.rect(lx + 3, 80, lx + 3, 109, COB_OUT, h=0.20, m=0.08)
            s.rect(lx + 3, 109, lx + 15, 109, COB_OUT, h=0.20, m=0.08)
            # Raised metallic gold vertical inner border (x=52..54) & bottom hem (y=106..108)
            s.gold_bar(lx + 4, 80, lx + 6, 108, h=0.90, m=0.96, outline=False)
            s.gold_bar(lx + 4, 106, lx + 15, 108, h=0.90, m=0.96, outline=False)
            s.rect(lx + 6, 80, lx + 6, 105, GLD_OUT, h=0.30, m=0.35)
            s.rect(lx + 6, 105, lx + 15, 105, GLD_OUT, h=0.30, m=0.35)
            # Twin recessed GLOWING CYAN arcane runes near lower back robe hem (exact BACK reference!)
            back_rune = [
                "CC..C",
                "C.H.C",
                "CC..C",
                "C...C",
                "C...C",
            ]
            s.draw_rune(lx + 8, 98, back_rune)

        elif lx == 0:  # OUTER LEG: full continuous cobalt robe side panel + gold bottom hem!
            s.rect(lx, 80, lx + 15, 107, COB_BAS, h=0.66, m=0.10)
            s.rect(lx + 5, 80, lx + 10, 105, COB_SHD, h=0.58, m=0.10)  # vertical cloth pleat
            s.rect(lx + 7, 80, lx + 8, 105, COB_OUT, h=0.36, m=0.08)  # recessed pleat seam
            s.rect(lx, 105, lx + 15, 105, GLD_OUT, h=0.30, m=0.35)
            s.gold_bar(lx, 106, lx + 15, 108, h=0.90, m=0.96, outline=False)
            s.rect(lx, 109, lx + 15, 109, COB_OUT, h=0.20, m=0.08)

        # else lx == 32 (INNER LEG): stays dark matte midnight trousers!

    out_path = f"{EQ_L}/cobalt.png"
    s.save(out_path, ACTIVE_UV_LEGGINGS, "humanoid_leggings/cobalt.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_leggings_cobalt.png")


def build_cobalt_3d_helmet():
    """Builds helm3d_cobalt.json (31 non-overlapping cubes) + 64x64 high-contrast mage hood + gold tiara + Osmium gem."""
    tex = Image.new("RGBA", (64, 64), COB_OUT)
    d = ImageDraw.Draw(tex)

    def paint_tile(tx: int, ty: int, fn):
        fn(tx * 8, ty * 8)

    def tile_hood_main(x0, y0):
        # Rich royal cobalt cloth with subtle weave highlight (NO boxy stripes!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=COB_BAS)
        d.rectangle([x0, y0, x0 + 7, y0 + 1], fill=COB_LIT)
        d.rectangle([x0, y0 + 6, x0 + 7, y0 + 7], fill=COB_SHD)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=COB_SHD)

    def tile_hood_shadow(x0, y0):
        # Deeper shadow fold of mage hood
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=COB_SHD)
        d.line([(x0, y0), (x0 + 7, y0)], fill=COB_BAS)
        d.rectangle([x0, y0 + 6, x0 + 7, y0 + 7], fill=COB_OUT)

    def tile_hood_fold(x0, y0):
        # Back draped hood horizontal cloth fold (crisp shaded underside + lifted ridge!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=COB_BAS)
        d.line([(x0, y0), (x0 + 7, y0)], fill=COB_OUT)
        d.line([(x0, y0 + 1), (x0 + 7, y0 + 1)], fill=COB_LIT)
        d.rectangle([x0, y0 + 5, x0 + 7, y0 + 6], fill=COB_SHD)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=COB_OUT)

    def tile_hood_liner(x0, y0):
        # Deep indigo interior hood shadow (ZERO pure black!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=COB_OUT)
        d.rectangle([x0 + 1, y0 + 1, x0 + 6, y0 + 6], fill=COB_SHD)

    def tile_gold_tiara(x0, y0):
        # Ornate high-contrast polished metallic gold tiara plate
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_BAS)
        d.line([(x0, y0), (x0 + 7, y0)], fill=GLD_SPC)
        d.rectangle([x0, y0 + 1, x0 + 7, y0 + 2], fill=GLD_LIT)
        d.rectangle([x0, y0 + 5, x0 + 7, y0 + 6], fill=GLD_SHD)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=GLD_OUT)

    def tile_gold_trim(x0, y0):
        # Vertical gold inner hood piping
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_BAS)
        d.line([(x0, y0), (x0, y0 + 7)], fill=GLD_OUT)
        d.rectangle([x0 + 1, y0, x0 + 3, y0 + 7], fill=GLD_SPC)
        d.rectangle([x0 + 4, y0, x0 + 5, y0 + 7], fill=GLD_LIT)
        d.line([(x0 + 6, y0), (x0 + 6, y0 + 7)], fill=GLD_SHD)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=GLD_OUT)

    def tile_gold_bezel(x0, y0):
        # Ornate square gold bezel setting around the Osmium forehead gem
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_OUT)
        d.rectangle([x0 + 1, y0 + 1, x0 + 6, y0 + 6], fill=GLD_BAS)
        d.line([(x0 + 1, y0 + 1), (x0 + 6, y0 + 1)], fill=GLD_SPC)
        d.line([(x0 + 1, y0 + 1), (x0 + 1, y0 + 6)], fill=GLD_LIT)
        d.line([(x0 + 6, y0 + 2), (x0 + 6, y0 + 6)], fill=GLD_SHD)

    def tile_osmium_gem(x0, y0):
        # High-contrast faceted Osmium gem (simulates luminous crystal glow without emissive shader!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=OSM_OUT)
        d.rectangle([x0 + 1, y0 + 1, x0 + 6, y0 + 6], fill=OSM_LIT)
        d.rectangle([x0 + 1, y0 + 1, x0 + 4, y0 + 4], fill=OSM_SPC)
        d.rectangle([x0 + 1, y0 + 1, x0 + 2, y0 + 2], fill=OSM_CAT)
        d.point((x0 + 3, y0 + 1), fill=OSM_CAT)
        d.point((x0 + 1, y0 + 3), fill=OSM_CAT)
        d.line([(x0 + 2, y0 + 6), (x0 + 6, y0 + 6)], fill=OSM_BAS)
        d.line([(x0 + 6, y0 + 2), (x0 + 6, y0 + 6)], fill=OSM_SHD)
        d.point((x0 + 5, y0 + 5), fill=OSM_BAS)

    def tile_gold_collar(x0, y0):
        # Rear neck gold hood collar hem
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_OUT)
        d.rectangle([x0, y0 + 1, x0 + 7, y0 + 2], fill=GLD_SPC)
        d.rectangle([x0, y0 + 3, x0 + 7, y0 + 5], fill=GLD_LIT)
        d.line([(x0, y0 + 6), (x0 + 7, y0 + 6)], fill=GLD_SHD)

    paint_tile(0, 0, tile_hood_main)    # 0: royal cobalt hood cloth
    paint_tile(1, 0, tile_hood_shadow)  # 1: deeper cobalt shadow fold
    paint_tile(2, 0, tile_hood_fold)    # 2: back draped hood fold
    paint_tile(3, 0, tile_hood_liner)   # 3: dark indigo interior liner
    paint_tile(4, 0, tile_gold_tiara)   # 4: gold tiara crown plates
    paint_tile(5, 0, tile_gold_trim)    # 5: vertical gold hood piping
    paint_tile(6, 0, tile_gold_bezel)   # 6: gold gem housing bezel
    paint_tile(7, 0, tile_osmium_gem)   # 7: high-contrast faceted Osmium gem
    paint_tile(0, 1, tile_gold_collar)  # 8: rear gold hood collar trim

    # QA check helmet texture: ZERO #000000 & 100% binary alpha
    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x, y))
            assert a in (0, 255), "Non-binary alpha in helm3d_cobalt.png"
            assert not (r == 0 and g == 0 and b == 0), "Pure #000000 in helm3d_cobalt.png"

    tex.save(f"{COS_TEX}/helm3d_cobalt.png")
    tex.save(f"{ASSET_OUT}/helm3d_cobalt.png")

    def uv_tile(idx: int):
        tx, ty = idx % 8, idx // 8
        return [round(tx * 2.0 + 0.06, 3), round(ty * 2.0 + 0.06, 3), round(tx * 2.0 + 1.94, 3), round(ty * 2.0 + 1.94, 3)]

    def cube(name, frm, to, tile_default, face_tiles=None, shade=True):
        ft = face_tiles or {}
        faces = {f: {"uv": uv_tile(ft.get(f, tile_default)), "texture": "#0"} for f in ("north", "south", "east", "west", "up", "down")}
        return {"name": name, "from": frm, "to": to, "shade": shade, "faces": faces}

    # -------------------------------------------------------------------------
    # 31 Clean Non-Overlapping Cubes (Z=0 FRONT north, Z=16 BACK south, 0 z-fighting!)
    # -------------------------------------------------------------------------
    els = [
        # ---- 1. SCULPTED MAGE HOOD CROWN (stepped dome, NOT flat box!) ----
        cube("hood_crown_mid", [1.0, 13.0, 1.0], [15.0, 15.0, 14.6], 0, {"down": 3}),
        cube("hood_crown_top", [2.6, 15.0, 2.0], [13.4, 15.9, 13.6], 0, {"down": 1}),

        # ---- 2. SIDE HOOD WALLS (framing head cleanly outside player hair layer) ----
        cube("hood_side_L", [0.8, 1.8, 1.6], [2.0, 13.0, 14.4], 1, {"east": 3, "up": 0}),
        cube("hood_side_R", [14.0, 1.8, 1.6], [15.2, 13.0, 14.4], 1, {"west": 3, "up": 0}),

        # ---- 3. 3D FRONT HOOD RIM + VERTICAL GOLD INNER PIPING (LOWERED TO COVER 100% OF FOREHEAD!) ----
        # Outer royal cobalt 3D brow lowered cleanly to y=8.9 (0% forehead showing, frames eyes Y=3..4!)
        cube("hood_front_brow",  [0.8, 8.9, 0.7],  [15.2, 13.0, 1.6], 0, {"south": 3, "down": 3}),
        cube("hood_front_L",     [0.8, 1.8, 0.7],  [1.9, 8.9, 1.6],   1, {"south": 3, "west": 0}),
        cube("hood_front_R",     [14.1, 1.8, 0.7], [15.2, 8.9, 1.6],  1, {"south": 3, "east": 0}),
        # Crisp gold inner edge piping framing cheeks cleanly (flush up to lowered brow!)
        cube("hood_gold_rim_L",  [1.9, 1.8, 0.8],  [2.55, 8.9, 1.6],  5, {"south": 3}),
        cube("hood_gold_rim_R",  [13.45, 1.8, 0.8],[14.1, 8.9, 1.6],  5, {"south": 3}),

        # ---- 4. ELEVATED STEPPED GOLD TIARA + 3D FACETED OSMIUM GEM (ALIGNED ON FOREHEAD ABOVE EYES!) ----
        cube("tiara_bezel",      [6.1, 9.2, 0.25], [9.9, 12.9, 0.7],  6),
        cube("tiara_bezel_cap",  [6.6, 12.9, 0.35],[9.4, 13.5, 0.7],  4),
        # Protruding 3D FACETED OSMIUM GEM in center of tiara (shade=False for vivid crystal contrast!)
        cube("tiara_osmium_gem", [6.8, 9.9, -0.05],[9.2, 12.2, 0.25], 7, shade=False),
        # Flanking stepped gold tiara wings sweeping cleanly across forehead!
        cube("tiara_wing_L_in",  [3.6, 9.9, 0.3],  [6.1, 12.1, 0.7],  4),
        cube("tiara_wing_R_in",  [9.9, 9.9, 0.3],  [12.4, 12.1, 0.7], 4),
        cube("tiara_crest_L",    [4.2, 12.1, 0.38],[5.4, 12.8, 0.7],  4),
        cube("tiara_crest_R",    [10.6, 12.1, 0.38],[11.8, 12.8, 0.7],4),
        cube("tiara_wing_L_out", [2.1, 9.9, 0.35], [3.6, 11.5, 0.7],  4),
        cube("tiara_wing_R_out", [12.4, 9.9, 0.35],[13.9, 11.5, 0.7], 4),
        # Gold temple drops framing upper eye corners cleanly!
        cube("tiara_drop_L",     [1.9, 8.4, 0.4],  [3.0, 9.9, 0.7],   4),
        cube("tiara_drop_R",     [13.0, 8.4, 0.4], [14.1, 9.9, 0.7],  4),

        # ---- 5. SCULPTED BACK HOOD — 4 STEPPED DRAPED CLOTH FOLDS + GOLD COLLAR TRIM ----
        # Tier 1: upper crown rear drape with recessed crease
        cube("back_fold_top",    [2.0, 11.2, 14.4], [14.0, 13.0, 15.1], 2, {"north": 3}),
        # Tier 2: upper-mid wider stepped cloth drape
        cube("back_fold_upper",  [1.4, 8.6, 14.4],  [14.6, 11.2, 15.45], 2, {"north": 3, "up": 0}),
        # Tier 3: widest sculpted mid-lower hood pleat (gives unmistakable mage hood silhouette in BACK & SIDE!)
        cube("back_fold_mid",    [1.0, 5.4, 14.4],  [15.0, 8.6, 15.8],  2, {"north": 3, "up": 0, "down": 1}),
        # Subtle stepped fold ridge accents on back mid drape
        cube("back_pleat_L",     [1.8, 6.2, 15.8],  [5.4, 8.0, 16.05],  1),
        cube("back_pleat_R",     [10.6, 6.2, 15.8], [14.2, 8.0, 16.05], 1),
        # Tier 4: tapered lower gathered hood nape (cleanly behind hood_side_L/R z=14.4!)
        cube("back_fold_lower",  [1.8, 2.6, 14.4],  [14.2, 5.4, 15.25], 1, {"north": 3}),
        # Clean horizontal GOLD REAR HOOD COLLAR HEM flush with hood bottom (y=1.8..2.6!)
        cube("back_gold_collar", [2.0, 1.8, 14.1],  [14.0, 2.6, 15.05], 8, {"north": 3}),
    ]

    # QA: verify cube count (15..35) and ZERO overlaps / z-fighting!
    assert 15 <= len(els) <= 35, f"Cobalt helmet cube count {len(els)} outside 15..35!"
    for i in range(len(els)):
        a0, a1 = els[i]["from"], els[i]["to"]
        for k in range(3):
            assert a1[k] > a0[k], f"Degenerate cube {els[i]['name']}"
        for j in range(i + 1, len(els)):
            b0, b1 = els[j]["from"], els[j]["to"]
            ox = min(a1[0], b1[0]) - max(a0[0], b0[0])
            oy = min(a1[1], b1[1]) - max(a0[1], b0[1])
            oz = min(a1[2], b1[2]) - max(a0[2], b0[2])
            assert not (ox > 0.01 and oy > 0.01 and oz > 0.01), (
                f"Cube overlap between {els[i]['name']} and {els[j]['name']}: ({ox:.2f},{oy:.2f},{oz:.2f})"
            )

    model = {
        "credit": "Chicha tu Minecraft — Set Mágico de Cobalto (3D Mage Hood & Gold Tiara)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/cosmetics/helm3d_cobalt",
            "particle": "ctm:item/cosmetics/helm3d_cobalt",
        },
        "elements": els,
        "display": {
            # translation=[0, 0.1, 0] + lowered front brow cleanly covers forehead & frames eyes Y=3..4!
            "head": {"rotation": [0, 0, 0], "translation": [0, 0.1, 0], "scale": [1.14, 1.14, 1.14]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [24, 35, 0], "translation": [0, -1.2, 0], "scale": [0.64, 0.64, 0.64]},
        },
    }
    with open(f"{COS_MOD}/helm3d_cobalt.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    with open(f"{ASSET_OUT}/helm3d_cobalt.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(f"[QA PASS] helm3d_cobalt.json: {len(els)} cubes (15..35), 0 overlaps, 64x64 atlas")
    return els, tex


def build_cobalt_icons():
    """Crisp 16x16 matching inventory icons (official Cobalt/Osmium/Gold palettes, ZERO #000000)."""
    pal = {
        ".": (0, 0, 0, 0),
        "0": COB_OUT,
        "d": COB_SHD,
        "b": COB_BAS,
        "l": COB_LIT,
        "s": COB_SPC,
        "a": COB_ARC,
        "o": GLD_OUT,
        "k": GLD_SHD,
        "g": GLD_BAS,
        "y": GLD_LIT,
        "w": GLD_SPC,
        "m": OSM_BAS,
        "t": OSM_LIT,
        "c": OSM_SPC,
        "e": OSM_CAT,
    }

    def save_grid(name: str, rows):
        im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        for y, row in enumerate(rows):
            for x, ch in enumerate(row):
                col = pal[ch]
                assert col[3] in (0, 255)
                assert not (col[3] == 255 and col[0] == 0 and col[1] == 0 and col[2] == 0)
                im.putpixel((x, y), col)
        im.save(f"{ITEM_TEX}/{name}.png")
        im.save(f"{ASSET_OUT}/{name}.png")

    # Mage Hood + Gold Tiara + Osmium Gem Icon
    save_grid("cobalt_helmet", [
        ".....000000.....",
        "...00bbbbbb00...",
        "..0dbllbbllbd0..",
        "..0b00ywwy00b0..",
        "..0byy0ec0yyb0..",
        "..0bg00ct00gb0..",
        "..0by00yy00yb0..",
        "..0dy0....0yd0..",
        "..0by0....0yb0..",
        "..0by0....0yb0..",
        "..0dy0....0yd0..",
        "..0dk0....0kd0..",
        "...00......00...",
        "................",
        "................",
        "................",
    ])

    # Cobalt Mage Tunic + Azure Pauldrons + Osmium Heart Gem + Gold Sash Icon
    save_grid("cobalt_chestplate", [
        "................",
        ".0000......0000.",
        "0asll00yy00llsa0",
        "0sllgy0bb0yglls0",
        "0gyy0b0ec0b0yyg0",
        "00bb0y0ct0y0bb00",
        ".0bb0g0yy0g0bb0.",
        ".0gy0bgbbgb0yg0.",
        ".0000b0bb0b0000.",
        "....0bybbyb0....",
        "....0b0bb0b0....",
        "....0wyyyyg0....",
        "....0ggwwgk0....",
        "....00000000....",
        "................",
        "................",
    ])

    # Split Cobalt Robe Panels + Gold Trim + Glowing Runes over Dark Pants Icon
    save_grid("cobalt_leggings", [
        "................",
        "...0000000000...",
        "...0wyyyyyyg0...",
        "...0bgyddygb0...",
        "...0bgyddygb0...",
        "..0bbgyddygbb0..",
        "..0bbgy00ygbb0..",
        "..0dbgy00ygbd0..",
        "..0bbgy00ygbb0..",
        "..0bsgy00ygsb0..",
        "..0bsgy00ygsb0..",
        "..0wyg0..0gyw0..",
        "..0000....0000..",
        "................",
        "................",
        "................",
    ])

    # Cobalt Boots + Osmium Ankle Gems + Gold Toe Caps Icon
    save_grid("cobalt_boots", [
        "................",
        "................",
        "................",
        "..0000....0000..",
        "..0mm0....0mm0..",
        "..0by0....0yb0..",
        "..0ec0....0ce0..",
        "..0ct0....0tc0..",
        "..0by0....0yb0..",
        ".00bb0....0bb00.",
        "0wyyg0....0gyyw0",
        "0ggkk0....0kkgg0",
        "000000....000000",
        "................",
        "................",
        "................",
    ])
    print("[QA PASS] 4 crisp 16x16 cobalt icons generated (0 pure black, 100% binary alpha)")


def render_visual_qa_sheet(helm_els, helm_tex):
    hum = Image.open(f"{EQ_H}/cobalt.png")
    leg = Image.open(f"{EQ_L}/cobalt.png")
    alb_h = hum.crop((0, 0, 256, 128))
    dat_h = hum.crop((0, 128, 256, 256))
    alb_l = leg.crop((0, 0, 256, 128))
    dat_l = leg.crop((0, 128, 256, 256))

    qa = Image.new("RGBA", (1200, 720), (242, 245, 250, 255))
    dq = ImageDraw.Draw(qa)

    def render_helm_ortho(view: str, size=180):
        img = Image.new("RGBA", (size, size), (235, 240, 248, 255))
        dr = ImageDraw.Draw(img)
        scale = size / 18.0
        ox = 1.0

        def depth_key(el):
            f, t = el["from"], el["to"]
            cx, cz = (f[0] + t[0]) * 0.5, (f[2] + t[2]) * 0.5
            if view == "front":
                return -cz
            if view == "back":
                return cz
            return cx - cz

        def draw_face_placeholder():
            # EXACT Minecraft head projection for translation=0.1, scale=1.14:
            # Green forehead hair (y_head=5..8 -> y_m=9.3..13.5) covered by lowered hood brow!
            # Blue player EYES (y_head=3..4 -> y_m=6.5..7.9) cleanly framed!
            def ym_to_py(ym):
                return (17.0 - ym) * scale

            def xm_to_px(xm):
                return (xm + ox) * scale

            dr.rectangle([xm_to_px(2.4), ym_to_py(9.3), xm_to_px(13.6), ym_to_py(2.3)], fill=(76, 78, 86, 255))
            dr.rectangle([xm_to_px(2.4), ym_to_py(13.5), xm_to_px(13.6), ym_to_py(9.3)], fill=(45, 165, 55, 255))
            dr.rectangle([xm_to_px(3.8), ym_to_py(7.9), xm_to_px(6.6), ym_to_py(6.5)], fill=(235, 240, 250, 255))
            dr.rectangle([xm_to_px(5.2), ym_to_py(7.9), xm_to_px(6.6), ym_to_py(6.5)], fill=(60, 110, 225, 255))
            dr.rectangle([xm_to_px(9.4), ym_to_py(7.9), xm_to_px(12.2), ym_to_py(6.5)], fill=(235, 240, 250, 255))
            dr.rectangle([xm_to_px(9.4), ym_to_py(7.9), xm_to_px(10.8), ym_to_py(6.5)], fill=(60, 110, 225, 255))

        face_drawn = False
        for el in sorted(helm_els, key=depth_key):
            f, t = el["from"], el["to"]
            cz = (f[2] + t[2]) * 0.5
            # Draw player's head at its real depth (z=8.0) in front of back hood & behind front tiara/rim!
            if view == "front" and not face_drawn and cz < 8.0:
                draw_face_placeholder()
                face_drawn = True
            face_name = "north" if view == "front" else ("south" if view == "back" else "west")
            uv = el["faces"][face_name]["uv"]
            u0, v0, u1, v1 = [int(round(c * 4)) for c in uv]
            patch = helm_tex.crop((u0, v0, max(u0 + 1, u1), max(v0 + 1, v1)))
            if view == "front":
                px0, py0 = int((f[0] + ox) * scale), int((17.0 - t[1]) * scale)
                px1, py1 = int((t[0] + ox) * scale), int((17.0 - f[1]) * scale)
            elif view == "back":
                px0, py0 = int((16.0 - t[0] + ox) * scale), int((17.0 - t[1]) * scale)
                px1, py1 = int((16.0 - f[0] + ox) * scale), int((17.0 - f[1]) * scale)
            else:
                px0, py0 = int((f[2] + ox) * scale), int((17.0 - t[1]) * scale)
                px1, py1 = int((t[2] + ox) * scale), int((17.0 - f[1]) * scale)
            w, h = max(1, px1 - px0), max(1, py1 - py0)
            resized = patch.resize((w, h), Image.Resampling.NEAREST)
            img.paste(resized, (px0, py0), resized)
        return img

    def render_body(view: str):
        canvas = Image.new("RGBA", (80, 144), (242, 245, 250, 255))
        dc = ImageDraw.Draw(canvas)
        skin = (92, 92, 96, 255)
        dc.rectangle([24, 8, 55, 39], fill=skin)
        dc.rectangle([24, 40, 55, 87], fill=skin)
        dc.rectangle([8, 40, 23, 87], fill=skin)
        dc.rectangle([56, 40, 71, 87], fill=skin)
        dc.rectangle([24, 88, 39, 135], fill=skin)
        dc.rectangle([40, 88, 55, 135], fill=skin)

        if view == "front":
            hip = alb_l.crop((80, 80, 112, 128))
            leg_f = alb_l.crop((16, 80, 32, 128))
            canvas.alpha_composite(hip, (24, 40))
            canvas.alpha_composite(leg_f, (24, 88))
            canvas.alpha_composite(leg_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (40, 88))
            torso = alb_h.crop((80, 80, 112, 128))
            arm_f = alb_h.crop((176, 80, 192, 128))
            boot_f = alb_h.crop((16, 80, 32, 128))
            canvas.alpha_composite(torso, (24, 40))
            canvas.alpha_composite(arm_f, (8, 40))
            canvas.alpha_composite(arm_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (56, 40))
            canvas.alpha_composite(boot_f, (24, 88))
            canvas.alpha_composite(boot_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (40, 88))
        else:
            hip = alb_l.crop((128, 80, 160, 128))
            leg_b = alb_l.crop((48, 80, 64, 128))
            canvas.alpha_composite(hip, (24, 40))
            canvas.alpha_composite(leg_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (24, 88))
            canvas.alpha_composite(leg_b, (40, 88))
            torso = alb_h.crop((128, 80, 160, 128))
            arm_b = alb_h.crop((208, 80, 224, 128))
            boot_b = alb_h.crop((48, 80, 64, 128))
            canvas.alpha_composite(torso, (24, 40))
            canvas.alpha_composite(arm_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (8, 40))
            canvas.alpha_composite(arm_b, (56, 40))
            canvas.alpha_composite(boot_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (24, 88))
            canvas.alpha_composite(boot_b, (40, 88))

        h_small = render_helm_ortho(view, size=42)
        hpix = h_small.load()
        for yy in range(42):
            for xx in range(42):
                if hpix[xx, yy][:3] == (235, 240, 248):
                    hpix[xx, yy] = (0, 0, 0, 0)
        canvas.alpha_composite(h_small, (19, 2))
        return canvas.resize((240, 432), Image.Resampling.NEAREST)

    qa.paste(render_body("front"), (20, 40))
    qa.paste(render_body("back"), (275, 40))
    dq.text((90, 15), "COBALT FRONT (3D HOOD + PBR)", fill=(17, 22, 66, 255))
    dq.text((345, 15), "COBALT BACK (3D HOOD + PBR)", fill=(17, 22, 66, 255))

    qa.paste(render_helm_ortho("front", 180), (540, 40))
    qa.paste(render_helm_ortho("back", 180), (740, 40))
    qa.paste(render_helm_ortho("side", 180), (940, 40))
    dq.text((585, 18), "HOOD 3D FRONT", fill=(17, 22, 66, 255))
    dq.text((790, 18), "HOOD 3D BACK", fill=(17, 22, 66, 255))
    dq.text((990, 18), "HOOD 3D SIDE", fill=(17, 22, 66, 255))

    qa.paste(alb_h.resize((256, 128), Image.Resampling.NEAREST), (540, 250))
    qa.paste(dat_h.resize((256, 128), Image.Resampling.NEAREST), (820, 250))
    qa.paste(alb_l.resize((256, 128), Image.Resampling.NEAREST), (540, 410))
    qa.paste(dat_l.resize((256, 128), Image.Resampling.NEAREST), (820, 410))
    dq.text((540, 234), "HUMANOID ALBEDO (UV CLEAN)", fill=(17, 22, 66, 255))
    dq.text((820, 234), "HUMANOID PBR (R:POM G:MET B:EMI)", fill=(17, 22, 66, 255))
    dq.text((540, 394), "LEGGINGS ALBEDO (UV CLEAN)", fill=(17, 22, 66, 255))
    dq.text((820, 394), "LEGGINGS PBR (R:POM G:MET B:EMI)", fill=(17, 22, 66, 255))

    for idx, nm in enumerate(("cobalt_helmet", "cobalt_chestplate", "cobalt_leggings", "cobalt_boots")):
        ic = Image.open(f"{ITEM_TEX}/{nm}.png").resize((64, 64), Image.Resampling.NEAREST)
        qa.paste(ic, (40 + idx * 96, 520), ic)
        dq.text((34 + idx * 96, 592), nm.replace("cobalt_", ""), fill=(17, 22, 66, 255))

    qa.save(SCRATCH_QA)
    print(f"Saved visual QA preview sheet: {SCRATCH_QA}")


if __name__ == "__main__":
    build_cobalt_humanoid()
    build_cobalt_leggings()
    helm_els, helm_tex = build_cobalt_3d_helmet()
    build_cobalt_icons()
    render_visual_qa_sheet(helm_els, helm_tex)
    print("ALL COBALT MAGE ASSETS BUILT & QA-VERIFIED!")
