#!/usr/bin/env python3
"""Final Clean & Majestic Redesign — Armadura de Iridio / Platino (Tier 3 Reliquia — Paladín).

Fixes every visual flaw from v1 (no grey noise, no horizontal striping, no harsh dark outlines
cutting across platinum plates, no wide boxy helmet face cutout):
  1. cosmetics/helm3d_iridium.json + 64x64 luminous clean helm3d_iridium.png
     - 32 clean non-overlapping cubes (15..35 budget, zero z-fighting)
     - Sculpted angled/stepped white-platinum cheekguards + golden V-brow framing ONLY the
       face/eyes in deep abyssal shadow (#2A1C3E) — NO boxy rectangular opening!
     - Elevated 3-peak Inca gold V-crown holding a protruding diamond-faceted Iridium gem
     - Tall, slender, graceful 3D soaring golden temple wings (NOT short chunky ears!)
     - Smooth luminous white-platinum draped rear hood + clean continuous golden halo band
  2. humanoid/iridium.png & humanoid_leggings/iridium.png (256x256 4x-HD PBR/POM)
     - Wide, clean, gleaming white-platinum plates (#FFFDF0/#F4F1FA/#DCD5F2) with soft pearl
       bevels (#C8BEE0) — ZERO dirty grey noise, ZERO horizontal striping, ZERO #000000!
     - Smooth white-platinum pauldrons with single crisp gold border; matte #2A1C3E sleeves;
       clean platinum gauntlets with peaked golden elbow & wrist cuffs + exposed skin hands
     - Front chest winged golden V-filigree converging on central glowing diamond Iridium gem,
       flowing down a golden midline into a second smaller glowing diamond belt gem
     - Back large crisp flat-POM spread golden wings + tall vertical glowing Iridium crystal
     - Straight vertical white-platinum & gold tabard (front & back) over matte #2A1C3E legs,
       peaked gold knee guards with glowing Iridium sparks, clean platinum greaves/boots & heel gems
     - Strict active-UV-island whitelist mask, 100% binary alpha, 0 #000000, emissive <= 15%
  3. Crisp 16x16 matching inventory icons (iridium_helmet/chestplate/leggings/boots.png)
  4. Automatic QA validator + visual diagnostic sheet.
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
ASSET_OUT = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/assets-source/06_ARMADURAS_CLASES/set_reliquia_iridio"
SCRATCH_QA = "/home/elfr8d/.gemini/antigravity/brain/addd7294-f4b6-444f-bad6-3dfd7253db7e/scratch/iridium_v3_qa.png"

for d in (EQ_H, EQ_L, ITEM_TEX, COS_TEX, COS_MOD, ASSET_OUT, os.path.dirname(SCRATCH_QA)):
    os.makedirs(d, exist_ok=True)

# =============================================================================
# OFFICIAL LUMINOUS PALETTE — ZERO #000000 PURE BLACK, ZERO DIRTY GREY NOISE!
# =============================================================================
# Polished White-Platinum (brightened & radiant so plates NEVER look dull/greyish under MC lighting!)
PLT_SPC = (255, 254, 246, 255)  # #FFFEF6 radiant warm pearl-white specular
PLT_BRI = (251, 249, 255, 255)  # #FBF9FF luminous bright white-platinum main face
PLT_BAS = (236, 232, 250, 255)  # #ECE8FA lifted crisp pearl-platinum midtone (never greyish!)
PLT_SHD = (220, 213, 242, 255)  # #DCD5F2 official pearl bevel shadow (clean, luminous!)

# Polished Inca Solar Gold (warm golden shadows, crisp bright ridge)
GLD_SPC = (255, 245, 180, 255)  # #FFF5B4 bright solar gold highlight
GLD_BAS = (242, 201, 76, 255)   # #F2C94C official Inca solar gold
GLD_SHD = (196, 144, 38, 255)   # #C49026 warm golden bevel shadow
GLD_OUT = (128, 86, 22, 255)    # #805616 refined deep warm gold contour (NOT black!)

# Matte Abyssal Sub-armor (replaces pure black cleanly)
ABY_OUT = (42, 28, 62, 255)     # #2A1C3E official darkest abyssal purple cloth/shadow
ABY_MID = (62, 42, 90, 255)     # #3E2A5A matte abyssal cloth fold
ABY_LIT = (88, 62, 125, 255)    # #583E7D official deep shadow / gem dark facet

# Glowing Iridium Crystal Gems (exclusively for gems!)
IRD_SHD = (88, 62, 125, 255)    # #583E7D deep crystal facet
IRD_BAS = (154, 131, 196, 255)  # #9A83C4 official nacarada crystal mid
IRD_BRI = (198, 166, 245, 255)  # #C6A6F5 vivid luminescent violet-pearl facet
IRD_LIT = (220, 213, 242, 255)  # #DCD5F2 official bright pearl facet
IRD_SPC = (255, 253, 240, 255)  # #FFFDF0 official specular core spark

# Exact active Minecraft 26.3 Humanoid UV islands scaled 4x (256x128 top half)
ACTIVE_UV_HUMANOID = [
    (80, 64, 111, 79),    # Torso Top (Torso Bottom omitted -> cleanly cut out, zero floating hip line!)
    (64, 80, 159, 127),   # Torso Right, Front, Left, Back
    (176, 64, 191, 79),   # Arm Top (Arm Bottom omitted -> wrists cleanly cleared!)
    (160, 80, 223, 127),  # Arm Outer, Front, Inner, Back (biceps/elbow & lower wrist cut out!)
    (32, 64, 47, 79),     # Boot Sole Bottom
    (0, 80, 63, 127),     # Boot Outer, Front, Inner, Back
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

    def px(self, x: int, y: int, col, h=0.70, m=0.92, e=0.0):
        ix, iy = int(x), int(y)
        if 0 <= ix < 256 and 0 <= iy < 128:
            self.alb.putpixel((ix, iy), col)
            self.dat.putpixel((ix, iy), (int(h * 255), int(m * 255), int(e * 255), 255))

    def rect(self, x0, y0, x1, y1, col, h=0.70, m=0.92, e=0.0):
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

    def clean_platinum(self, x0, y0, x1, y1, h=0.74, m=0.94):
        """Wide, spotless gleaming white-platinum plate with soft pearl bevels (NO harsh black outline!)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        w, ht = ix1 - ix0 + 1, iy1 - iy0 + 1
        self.rect(ix0, iy0, ix1, iy1, PLT_BRI, h=h, m=m)
        if ht >= 4:
            self.rect(ix0, iy1 - max(1, ht // 5) + 1, ix1, iy1, PLT_BAS, h=max(0.45, h - 0.06), m=m)
        if w >= 3 and ht >= 3:
            self.rect(ix0, iy0, ix1, iy0, PLT_SPC, h=min(1.0, h + 0.05), m=min(1.0, m + 0.04))
            self.rect(ix0, iy0, ix0, iy1 - 1, PLT_SPC, h=h, m=m)
            self.rect(ix0, iy1, ix1, iy1, PLT_SHD, h=max(0.38, h - 0.10), m=m)
            self.rect(ix1, iy0 + 1, ix1, iy1, PLT_SHD, h=max(0.38, h - 0.10), m=m)

    def clean_gold(self, x0, y0, x1, y1, h=0.94, m=0.98, warm_edge=False):
        """Sleek polished Inca gold filigree/trim (warm gold shading, ZERO dark black borders!)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        ht = iy1 - iy0 + 1
        self.rect(ix0, iy0, ix1, iy1, GLD_BAS, h=h, m=m)
        if ht >= 2:
            self.rect(ix0, iy0, ix1, iy0, GLD_SPC, h=min(1.0, h + 0.04), m=1.0)
            self.rect(ix0, iy1, ix1, iy1, GLD_SHD, h=max(0.50, h - 0.10), m=m)
        if warm_edge and ht >= 3:
            self.rect(ix0, iy1, ix1, iy1, GLD_OUT, h=0.35, m=0.55)

    def diamond_iridium_gem(self, cx: float, cy: float, rx: float, ry: float, bezel=True):
        """Glowing diamond-cut faceted Iridium gem (#583E7D -> #9A83C4 -> #DCD5F2 -> #FFFDF0) with raised gold bezel."""
        x0, x1 = int(cx - rx - 3), int(cx + rx + 3)
        y0, y1 = int(cy - ry - 3), int(cy + ry + 3)
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                dx = (x - cx) / max(0.5, rx)
                dy = (y - cy) / max(0.5, ry)
                d_dia = abs(dx) + abs(dy)
                if bezel:
                    if d_dia > 1.55:
                        continue
                    if d_dia > 1.32:
                        self.px(x, y, GLD_OUT, h=0.40, m=0.60, e=0.0)
                        continue
                    if d_dia > 1.00:
                        gcol = GLD_SPC if (dx + dy < -0.2) else (GLD_BAS if (dx + dy < 0.5) else GLD_SHD)
                        self.px(x, y, gcol, h=0.96, m=0.98, e=0.0)
                        continue
                else:
                    if d_dia > 1.05:
                        continue
                # Inside glowing faceted Iridium diamond!
                if d_dia > 0.85:
                    self.px(x, y, IRD_SHD, h=0.90, m=0.78, e=0.72)
                elif dx <= 0.05 and dy <= 0.05:
                    self.px(x, y, IRD_SPC if d_dia < 0.45 else IRD_LIT, h=1.0, m=0.86, e=1.0)
                elif dx > 0.15 and dy > 0.15:
                    self.px(x, y, IRD_SHD if d_dia > 0.62 else IRD_BAS, h=0.94, m=0.80, e=0.88)
                else:
                    self.px(x, y, IRD_BRI if dy < 0 else IRD_BAS, h=0.98, m=0.84, e=1.0)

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


def build_iridium_humanoid():
    s = ShaderSheet()

    # =========================================================================
    # 1. CHESTPLATE TORSO (Top 80..111,64..79 | Front 80..111 | Back 128..159)
    # =========================================================================
    # Top clean white-platinum shoulder yoke + slim golden collar trim
    s.clean_platinum(80, 64, 111, 79, h=0.74, m=0.94)
    s.clean_gold(80, 64, 83, 79, h=0.94, m=0.98)
    s.clean_gold(108, 64, 111, 79, h=0.94, m=0.98)
    s.cutout(91, 66, 100, 76)
    # Cut out Torso Bottom completely so NO floating hip rim ever appears below cut-out waist!
    s.cutout(112, 64, 143, 79)

    # Torso SIDES: Right (64..79) & Left (112..127) — matte #2A1C3E sides (min R, G=0) + clean waist cutout!
    for sx in (64, 112):
        s.rect(sx, 80, sx + 15, 120, ABY_OUT, h=0.05, m=0.0)
        s.clean_platinum(sx + 1, 80, sx + 14, 100, h=0.74, m=0.94)
        s.clean_gold(sx, 101, sx + 15, 103, h=0.92, m=0.98)
        s.rect(sx + 1, 104, sx + 14, 116, ABY_MID, h=0.08, m=0.0)
        s.clean_gold(sx, 117, sx + 15, 120, h=0.92, m=0.98)
        s.cutout(sx, 121, sx + 15, 127)

    # TORSO FRONT (x=80..111, y=80..127) — CLEAN V-SCULPTED WHITE-PLATINUM CUIRASS + WINGED GOLD V-FILIGREE!
    # Matte abyssal purple waist/ribs background underneath V-tapered white-platinum cuirass (min R, G=0!)
    s.rect(80, 80, 111, 120, ABY_OUT, h=0.05, m=0.0)
    s.cutout(80, 121, 111, 127)  # Strict clean waist cut on hips (zero stray pixels on left/right hip!)

    # Smooth sweeping V-tapered gleaming white-platinum chestplate (ZERO horizontal stripes!)
    for y in range(80, 123):
        if y <= 98:
            half = 15
        elif y <= 116:
            # Elegant paladin V-taper down toward belt gem!
            half = max(6, int(round(15 - (y - 98) * 0.50)))
        else:
            half = max(5, 6 - (y - 116) // 3)
        x0, x1 = 95 - half, 96 + half
        # Clean wide white-platinum interior with subtle pearl side chamfer
        for x in range(x0, x1 + 1):
            dist_edge = min(x - x0, x1 - x)
            if dist_edge == 0:
                # Crisp golden V-edge border separating white cuirass from matte #2A1C3E sides!
                s.px(x, y, GLD_BAS, h=0.92, m=0.98)
            elif dist_edge == 1:
                s.px(x, y, GLD_SPC if y < 105 else GLD_SHD, h=0.94, m=0.98)
            elif dist_edge == 2:
                s.px(x, y, PLT_SHD, h=0.70, m=0.92)
            else:
                col = PLT_SPC if (abs(x - 95.5) < 5 and y < 102) else (PLT_BRI if y < 110 else PLT_BAS)
                s.px(x, y, col, h=0.76, m=0.94)

    # Clean golden V-collar neck trim (y=80..84)
    for dy in range(4):
        s.px(88 + dy, 80 + dy, GLD_BAS, h=0.94, m=0.98)
        s.px(89 + dy, 80 + dy, GLD_SPC, h=0.96, m=1.0)
        s.px(103 - dy, 80 + dy, GLD_BAS, h=0.94, m=0.98)
        s.px(102 - dy, 80 + dy, GLD_SPC, h=0.96, m=1.0)
    s.clean_gold(91, 82, 100, 84, h=0.94, m=0.98)
    s.cutout(92, 80, 99, 81)

    # WINGED GOLDEN V-FILIGREE ON CHEST CONVERGING INTO CENTRAL DIAMOND IRIDIUM GEM!
    # 3 crisp feathered golden wing strokes fanning upward-outward from center (95.5, 93)
    chest_wing_l = [
        "G..........",
        "GG.........",
        ".GGG.......",
        "..GGGG.....",
        ".GGGGGG....",
        "..oGGGGGG..",
        "...GGGGGGG.",
        "....oGGGGG.",
        ".....GGGG..",
        "......oGG..",
    ]
    for ry, row in enumerate(chest_wing_l):
        for rx, ch in enumerate(row):
            for px_x in (83 + rx, 108 - rx):
                py_y = 85 + ry
                if ch == "G":
                    col = GLD_SPC if ry <= 3 else (GLD_BAS if ry <= 7 else GLD_SHD)
                    s.px(px_x, py_y, col, h=0.94, m=0.98, e=0.0)
                elif ch == "o":
                    s.px(px_x, py_y, GLD_OUT, h=0.28, m=0.45, e=0.0)

    # Sleek vertical golden midline dropping from central chest gem straight into belt gem!
    s.clean_gold(94, 98, 97, 117, h=0.94, m=0.98)
    s.rect(95, 99, 96, 116, GLD_SPC, h=0.96, m=1.0)
    # Small ornate gold chevron wings flanking lower midline (exact FRONT reference!)
    for i in range(4):
        s.px(93 - i, 100 + i // 2, GLD_BAS, h=0.92, m=0.98)
        s.px(98 + i, 100 + i // 2, GLD_BAS, h=0.92, m=0.98)

    # 1. CENTRAL GLOWING DIAMOND IRIDIUM CHEST GEM (center 95.5, 93.5, emissive=1.0!)
    s.diamond_iridium_gem(95.5, 93.5, 3.6, 4.6, bezel=True)
    # 2. SECOND SMALLER GLOWING DIAMOND IRIDIUM BELT BUCKLE GEM (center 95.5, 119.5, emissive=1.0!)
    s.diamond_iridium_gem(95.5, 119.5, 2.8, 2.6, bezel=True)
    # Clean slim gold belt straps extending to hip corners beside buckle gem (flush at y=118..120!)
    s.clean_gold(80, 118, 90, 120, h=0.92, m=0.98)
    s.clean_gold(101, 118, 111, 120, h=0.92, m=0.98)
    # Guarantee ZERO stray pixels below belt on left/right hips (x=80..90 & x=101..111, y=121..127)!
    s.cutout(80, 121, 90, 127)
    s.cutout(101, 121, 111, 127)

    # TORSO BACK (x=128..159, y=80..127) — CLEAN PLATINUM BACKPLATE + LARGE MAJESTIC FLAT-POM GOLDEN WINGS + VERTICAL IRIDIUM CRYSTAL!
    s.rect(128, 80, 159, 120, ABY_OUT, h=0.05, m=0.0)
    s.cutout(128, 121, 159, 127)
    # Wide, smooth gleaming white-platinum backplate (NO stripes, NO dark noise!)
    s.clean_platinum(128, 80, 159, 117, h=0.72, m=0.94)
    # Subtle soft pearl vertical seams flanking center back
    s.rect(133, 104, 133, 117, PLT_SHD, h=0.55, m=0.88)
    s.rect(154, 104, 154, 117, PLT_SHD, h=0.55, m=0.88)

    # LARGE CRISP FLAT-POM SPREAD GOLDEN BACK WINGS (14px per wing sweeping cleanly to shoulders!)
    # Sculpted with 5 sweeping feather tiers + recessed warm bronze grooves (h=0.24) + bright gold specular tips!
    back_wing_l = [
        "G.............",
        "GGG...........",
        "sGGGG.........",
        ".oGGGGG.......",
        ".sGGGGGG......",
        "..oGGGGGGG....",
        "..sGGGGGGGG...",
        "...oGGGGGGGG..",
        "...sGGGGGGGGG.",
        "....oGGGGGGGG.",
        ".....sGGGGGGG.",
        "......oGGGGGG.",
        ".......sGGGGG.",
        "........oGGGG.",
        ".........sGGG.",
        ".........sGGG.",
        "..........oGG.",
        "...........GG.",
        "...........oG.",
    ]
    for ry, row in enumerate(back_wing_l):
        for rx, ch in enumerate(row):
            # Left wing (x=128+rx) & Mirrored right wing (x=159-rx), y=81+ry
            for px_x in (128 + rx, 159 - rx):
                py_y = 81 + ry
                if ch == "s":
                    s.px(px_x, py_y, GLD_SPC, h=0.98, m=1.0, e=0.0)
                elif ch == "G":
                    s.px(px_x, py_y, GLD_BAS, h=0.95, m=0.98, e=0.0)
                elif ch == "o":
                    # Recessed warm bronze feather groove for crisp 10-step POM feather depth!
                    s.px(px_x, py_y, GLD_OUT, h=0.22, m=0.50, e=0.0)
    # Crisp horizontal feather separations inside the golden wing blades
    for gy, gx0, gx1 in ((85, 129, 139), (89, 131, 140), (93, 133, 140)):
        s.rect(gx0, gy, gx1, gy, GLD_SHD, h=0.30, m=0.75)
        s.rect(287 - gx1, gy, 287 - gx0, gy, GLD_SHD, h=0.30, m=0.75)

    # TALL VERTICAL GLOWING FACETED IRIDIUM CRYSTAL CORE BETWEEN THE GOLDEN WINGS (x=140..147, y=85..103!)
    s.diamond_iridium_gem(143.5, 94.0, 3.2, 8.2, bezel=True)

    # Clean back platinum waist band (flush at y=118..120 -> clean handoff to leggings rear tabard!)
    s.clean_platinum(128, 118, 159, 120, h=0.74, m=0.94)
    s.rect(128, 118, 159, 118, PLT_SHD, h=0.45, m=0.88)
    s.rect(137, 118, 150, 120, PLT_SPC, h=0.80, m=0.14)
    s.clean_gold(136, 118, 137, 120, h=0.94, m=0.98)
    s.clean_gold(150, 118, 151, 120, h=0.94, m=0.98)

    # =========================================================================
    # 2. ARMS — SLIM SILHOUETTE: COMPACT PAULDRON + BINARY ALPHA BICEP/ELBOW CUTOUT + SHORTENED GAUNTLET!
    #    Breaks layer_1 cylinder inflation by cutting out bicep/elbow (y=93..105) AND 7px lower wrist (y=121..127)!
    # =========================================================================
    # Top shoulder cap (176..191, 64..79): smooth gleaming white-platinum + single slim gold inner edge
    s.clean_platinum(176, 64, 191, 79, h=0.88, m=0.96)
    s.clean_gold(189, 64, 191, 79, h=0.96, m=0.98)
    # Arm Bottom cut out so exposed hands sit cleanly beneath golden wrist cuffs (y=121..127 cutout)
    s.cutout(192, 64, 207, 79)
    s.cutout(160, 121, 223, 127)

    # Arm faces: Outer(160..175), Front(176..191), Inner(192..207), Back(208..223)
    # Full vertical paladin arm restored (horizontal width is now physically slimmed to 4.66px in armor_3d.glsl!)
    for ax in (160, 176, 192, 208):
        # 1. WHITE-PLATINUM PAULDRON (y=80..91) with crisp golden lower & inner borders
        if ax == 192:  # INNER arm: clean compact top + matte dark armpit/bicep (zero chest bleed)
            s.clean_platinum(ax, 80, ax + 15, 87, h=0.80, m=0.92)
            s.clean_gold(ax, 88, ax + 15, 89, h=0.90, m=0.96)
            s.rect(ax, 90, ax + 15, 103, ABY_OUT, h=0.05, m=0.0)
        else:
            s.clean_platinum(ax, 80, ax + 15, 89, h=0.88, m=0.96)
            s.clean_gold(ax, 89, ax + 15, 91, h=0.96, m=0.98, warm_edge=True)
            if ax == 176:
                s.clean_gold(ax + 13, 80, ax + 15, 90, h=0.96, m=0.98)
            elif ax == 208:
                s.clean_gold(ax, 80, ax + 2, 90, h=0.96, m=0.98)

            # 2. MATTE DEEP ABYSSAL UPPER SLEEVE / BICEP (y=92..103, POM R=0.05, G=0.0 so it sinks cleanly!)
            s.rect(ax, 92, ax + 15, 103, ABY_OUT, h=0.05, m=0.0)
            s.rect(ax + 1, 93, ax + 14, 101, ABY_MID, h=0.07, m=0.0)

        # 3. PEAKED GOLDEN ELBOW CUFF + LUMINOUS PLATINUM GAUNTLET + GOLDEN WRIST CUFF (y=102..120)
        #    Matches reference V-slanted elbow cuff rising toward the outer shoulder side!
        for ci in range(16):
            if ax == 176:      # FRONT: outer side is left (ci=0), inner is right (ci=15)
                elbow_y = 102 + (ci * 4) // 15
            elif ax == 208:    # BACK: outer side is right (ci=15), inner is left (ci=0)
                elbow_y = 106 - (ci * 4) // 15
            elif ax == 160:    # OUTER: high crest across outer elbow
                elbow_y = 102
            else:              # INNER: low clean join
                elbow_y = 106

            # Crisp 3px golden elbow cuff rim (y = elbow_y .. elbow_y+2)
            s.px(ax + ci, elbow_y, GLD_SPC, h=0.98, m=0.98)
            s.px(ax + ci, elbow_y + 1, GLD_BAS, h=0.96, m=0.98)
            s.px(ax + ci, elbow_y + 2, GLD_SHD, h=0.92, m=0.96)
            # Luminous white-platinum forearm gauntlet plate below elbow cuff down to wrist cuff (y=117)
            for y in range(elbow_y + 3, 117):
                col = PLT_SPC if y <= elbow_y + 4 else (PLT_BRI if ci in (2, 3, 4, 5, 10, 11, 12, 13) else PLT_BAS)
                if y == 116:
                    col = PLT_SHD
                s.px(ax + ci, y, col, h=0.86, m=0.96)

        # Crisp 4px golden wrist cuff (y=117..120), hands cleanly exposed y=121..127!
        s.clean_gold(ax, 117, ax + 15, 120, h=0.96, m=0.98, warm_edge=True)
        # Subtle upward gold peak on outer-front & outer-back wrist rim
        if ax == 176:
            s.clean_gold(ax, 116, ax + 4, 117, h=0.98, m=0.98)
        elif ax == 208:
            s.clean_gold(ax + 11, 116, ax + 15, 117, h=0.98, m=0.98)
        elif ax == 160:
            s.clean_gold(ax, 116, ax + 15, 117, h=0.98, m=0.98)

    # =========================================================================
    # 3. CLEAN WHITE-PLATINUM GREAVES & BOOTS + GLOWING IRIDIUM HEEL ACCENTS (u=0..63, y=111..127)
    # =========================================================================
    s.cutout(0, 80, 63, 110)
    s.rect(32, 64, 47, 79, GLD_OUT, h=0.62, m=0.55)

    for bx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # Clean wide white-platinum lower greave & boot (ZERO horizontal stripe clutter!)
        s.clean_platinum(bx, 111, bx + 15, 125, h=0.84, m=0.96)
        if bx == 16:  # FRONT BOOT: smooth white-platinum shin + ONE peaked gold ankle band + pearl toe!
            # Subtle peaked golden ankle collar (y=119..121)
            s.clean_gold(bx, 119, bx + 15, 121, h=0.94, m=0.98, warm_edge=True)
            s.px(bx + 7, 118, GLD_SPC, h=0.96, m=1.0)
            s.px(bx + 8, 118, GLD_SPC, h=0.96, m=1.0)
            # Smooth white-platinum toe cap over warm golden-bronze sole
            s.clean_platinum(bx, 122, bx + 15, 125, h=0.90, m=0.96)
            s.clean_gold(bx, 126, bx + 15, 127, h=0.86, m=0.92)
        elif bx == 48:  # BACK BOOT: spotless white-platinum calf/heel + golden sole + glowing Iridium heel accent!
            s.clean_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94)
            # Subtle glowing Iridium side-heel gem accent (outer edge matching BACK reference!)
            s.diamond_iridium_gem(bx + 13.5, 122.0, 1.8, 2.2, bezel=False)
        elif bx == 0:  # OUTER BOOT SIDE: crisp glowing Iridium ankle crystal accent!
            s.clean_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94)
            s.diamond_iridium_gem(bx + 7.5, 122.0, 2.0, 2.4, bezel=False)
        else:  # INNER BOOT SIDE
            s.clean_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94)

    out_path = f"{EQ_H}/iridium.png"
    s.save(out_path, ACTIVE_UV_HUMANOID, "humanoid/iridium.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_iridium.png")


def build_iridium_leggings():
    s = ShaderSheet()

    # =========================================================================
    # 1. HIP / WAISTBAND (Torso lower y=120..127 -> flush under chestplate belt, ZERO floating lines!)
    # =========================================================================
    for wx, ww in ((64, 16), (80, 32), (112, 16), (128, 32)):
        s.rect(wx, 120, wx + ww - 1, 127, ABY_OUT, h=0.05, m=0.0)
    # Front waist: smooth white-platinum outer hip guards + centered white-gold tabard top!
    s.clean_platinum(80, 120, 86, 127, h=0.82, m=0.94)
    s.clean_gold(86, 120, 87, 127, h=0.94, m=0.98)
    s.clean_platinum(105, 120, 111, 127, h=0.82, m=0.94)
    s.clean_gold(104, 120, 105, 127, h=0.94, m=0.98)
    # Centered white-platinum + central golden rib front tabard top
    s.rect(90, 120, 101, 127, PLT_SPC, h=0.76, m=0.14)
    s.clean_gold(94, 120, 97, 127, h=0.94, m=0.98)
    s.clean_gold(89, 120, 90, 127, h=0.94, m=0.98)
    s.clean_gold(101, 120, 102, 127, h=0.94, m=0.98)
    # Back waist: smooth white-platinum hip flaps + pure white & gold rear tabard top!
    s.clean_platinum(128, 120, 134, 127, h=0.82, m=0.94)
    s.clean_gold(134, 120, 135, 127, h=0.94, m=0.98)
    s.clean_platinum(153, 120, 159, 127, h=0.82, m=0.94)
    s.clean_gold(152, 120, 153, 127, h=0.94, m=0.98)
    s.rect(137, 120, 150, 127, PLT_SPC, h=0.76, m=0.14)
    s.clean_gold(136, 120, 137, 127, h=0.94, m=0.98)
    s.clean_gold(150, 120, 151, 127, h=0.94, m=0.98)

    # =========================================================================
    # 2. CONTINUOUS STRAIGHT VERTICAL PALADIN TABARD + PEAKED GOLD KNEE GUARDS (y=80..113)
    #    Strictly straight on vanilla legs, cutout y=114..127 so boots stay crisp!
    # =========================================================================
    s.rect(16, 64, 31, 79, ABY_OUT, h=0.30, m=0.08)
    s.cutout(0, 114, 63, 127)

    for lx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # Matte abyssal purple #2A1C3E trousers cleanly contrasting the gleaming white-gold tabard!
        s.rect(lx, 80, lx + 15, 113, ABY_OUT, h=0.26, m=0.08)
        s.rect(lx + 1, 86, lx + 14, 102, ABY_MID, h=0.32, m=0.08)

        if lx == 16:  # FRONT LEG: outer white hip flap & peaked gold knee + inner straight white/gold V-tabard!
            # Outer small curved white-platinum hip tasset (y=80..88) with crisp gold border
            for dy in range(9):
                w_hip = max(2, 5 - dy // 2)
                s.rect(lx, 80 + dy, lx + w_hip - 1, 80 + dy, PLT_BRI, h=0.82, m=0.94)
                s.px(lx + w_hip, 80 + dy, GLD_BAS, h=0.94, m=0.98)
                s.px(lx + w_hip - 1, 88 if dy == 8 else 80 + dy, GLD_BAS if dy == 8 else PLT_BRI, h=0.88, m=0.94)
            s.clean_gold(lx, 88, lx + 2, 89, h=0.94, m=0.98)

            # Outer PEAKED GOLDEN KNEE GUARD (y=101..113) with small glowing Iridium knee spark!
            for ci in range(8):
                peak_y = 102 + abs(ci - 3)
                s.rect(lx + ci, peak_y + 2, lx + ci, 113, PLT_BRI, h=0.86, m=0.96)
                s.px(lx + ci, peak_y, GLD_SPC, h=0.96, m=1.0)
                s.px(lx + ci, peak_y + 1, GLD_BAS, h=0.94, m=0.98)
            s.diamond_iridium_gem(lx + 3.5, 107.0, 1.9, 2.2, bezel=False)

            # Inner STRAIGHT CONTINUOUS VERTICAL PALADIN TABARD (x=24..31 -> mirrors into 16px center banner!)
            # Clean gleaming pearl-white cloth + bold central golden stripe + crisp golden outer border & V-tip!
            for y in range(80, 114):
                # V-point taper on last 4 pixels of tabard bottom (y=110..113)
                inset = max(0, (y - 109) * 2)
                tx0 = lx + 8 + inset
                if tx0 <= lx + 15:
                    s.rect(tx0, y, lx + 15, y, PLT_SPC, h=0.76, m=0.14)
                    # Subtle pearl cloth shading near border
                    if tx0 + 2 <= lx + 13:
                        s.px(tx0 + 2, y, PLT_BAS, h=0.72, m=0.14)
                    # Bold golden central vertical ribbon (x=29..31 on leg UV -> 6px central gold stripe!)
                    s.rect(max(tx0, lx + 13), y, lx + 15, y, GLD_BAS if y < 110 else GLD_SPC, h=0.92, m=0.98)
                    if lx + 13 >= tx0:
                        s.px(lx + 13, y, GLD_SPC, h=0.94, m=1.0)
                    # Crisp golden outer border of tabard!
                    s.px(tx0, y, GLD_BAS, h=0.94, m=0.98)
                    if tx0 + 1 <= lx + 15:
                        s.px(tx0 + 1, y, GLD_SPC if y < 109 else GLD_BAS, h=0.94, m=0.98)

        elif lx == 48:  # BACK LEG: inner spotless pearl-white & gold rear tabard + outer hip flap & clean lower greave!
            # Outer hip tasset flap (x=59..63, y=80..88)
            for dy in range(9):
                w_hip = max(2, 5 - dy // 2)
                s.rect(lx + 16 - w_hip, 80 + dy, lx + 15, 80 + dy, PLT_BRI, h=0.82, m=0.94)
                s.px(lx + 15 - w_hip, 80 + dy, GLD_BAS, h=0.94, m=0.98)
            s.clean_gold(lx + 13, 88, lx + 15, 89, h=0.94, m=0.98)
            # Clean lower platinum calf below matte dark back knee (y=107..113)
            s.clean_gold(lx + 8, 106, lx + 15, 107, h=0.94, m=0.98)
            s.clean_platinum(lx + 8, 108, lx + 15, 113, h=0.84, m=0.96)

            # Inner STRAIGHT PURE WHITE-PLATINUM REAR TABARD WITH CLEAN GOLD BORDER (x=48..55, y=80..112)!
            s.rect(lx, 80, lx + 6, 110, PLT_SPC, h=0.76, m=0.14)
            s.rect(lx + 4, 80, lx + 5, 109, PLT_BRI, h=0.74, m=0.14)
            s.clean_gold(lx + 6, 80, lx + 7, 112, h=0.94, m=0.98)  # vertical gold edge
            s.clean_gold(lx, 110, lx + 7, 112, h=0.94, m=0.98)     # horizontal gold bottom hem

        elif lx == 0:  # OUTER LEG: clean white hip flap + matte #2A1C3E thigh + clean peaked knee side!
            s.clean_platinum(lx, 80, lx + 15, 88, h=0.82, m=0.94)
            s.clean_gold(lx, 88, lx + 15, 89, h=0.94, m=0.98)
            s.clean_gold(lx, 105, lx + 15, 107, h=0.94, m=0.98)
            s.clean_platinum(lx, 108, lx + 15, 113, h=0.84, m=0.96)

        # else lx == 32 (INNER LEG): spotless matte #2A1C3E sub-armor!

    out_path = f"{EQ_L}/iridium.png"
    s.save(out_path, ACTIVE_UV_LEGGINGS, "humanoid_leggings/iridium.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_leggings_iridium.png")


def build_iridium_3d_helmet():
    """Rebuilds helm3d_iridium.json (32 non-overlapping cubes) matching the majestic final Valkyrie/Paladin hood:
    - Narrow V-pointed sculpted face opening with angled cheekguards & golden V-brow framing eyes in #2A1C3E
    - Elevated 3-peak Inca gold V-crown + protruding diamond-faceted Iridium gem
    - Tall, slender, graceful 3D soaring golden temple wings (NOT short chunky ears!)
    - Clean luminous white-platinum draped rear hood + continuous horizontal golden halo band!
    """
    tex = Image.new("RGBA", (64, 64), ABY_OUT)
    d = ImageDraw.Draw(tex)

    def paint_tile(tx: int, ty: int, fn):
        fn(tx * 8, ty * 8)

    def tile_plt_luminous(x0, y0):
        # Wide, spotless luminous white-platinum (soft pearl bevel ONLY, ZERO dark lines/grey noise!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=PLT_BRI)
        d.rectangle([x0, y0, x0 + 7, y0 + 1], fill=PLT_SPC)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=PLT_BAS)

    def tile_plt_cheek(x0, y0):
        # Smooth gleaming white-platinum cheekplate with warm pearl sheen (matches FRONT reference!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=PLT_SPC)
        d.rectangle([x0, y0 + 5, x0 + 7, y0 + 7], fill=PLT_BRI)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=PLT_BAS)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=PLT_BAS)

    def tile_plt_back_fold(x0, y0):
        # Clean, silky white-platinum draped hood fold with subtle soft pearl shadow (#C2B8E0)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=PLT_BRI)
        d.line([(x0, y0), (x0 + 7, y0)], fill=PLT_SPC)
        d.rectangle([x0, y0 + 1, x0 + 7, y0 + 4], fill=PLT_BRI)
        d.line([(x0, y0 + 6), (x0 + 7, y0 + 6)], fill=PLT_BAS)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=PLT_SHD)

    def tile_abyssal_shadow(x0, y0):
        # Pure deep matte #2A1C3E interior hood shadow (ZERO #000000!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=ABY_OUT)

    def tile_gold_clean(x0, y0):
        # Clean luminous Inca gold crown/halo band (warm golden bevel, NO harsh black bars!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_BAS)
        d.rectangle([x0, y0, x0 + 7, y0 + 1], fill=GLD_SPC)
        d.rectangle([x0, y0 + 6, x0 + 7, y0 + 7], fill=GLD_SHD)

    def tile_gold_vert(x0, y0):
        # Sleek vertical golden visor trim framing the face opening
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_BAS)
        d.rectangle([x0 + 1, y0, x0 + 3, y0 + 7], fill=GLD_SPC)
        d.rectangle([x0 + 6, y0, x0 + 7, y0 + 7], fill=GLD_SHD)

    def tile_gold_wing_slender(x0, y0):
        # Sleek sculpted soaring golden wing feather blade (high contrast gold + subtle carved ribs)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_BAS)
        d.rectangle([x0, y0, x0 + 2, y0 + 7], fill=GLD_SPC)
        d.line([(x0 + 3, y0), (x0 + 3, y0 + 7)], fill=GLD_SPC)
        d.line([(x0 + 5, y0), (x0 + 5, y0 + 7)], fill=GLD_SHD)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=GLD_OUT)

    def tile_iridium_diamond(x0, y0):
        # Crisp high-contrast diamond-cut Iridium gem (no emissive shader on helmet -> maximum albedo pop!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=GLD_BAS)
        # Paint sharp diamond inside the 8x8 tile
        for dy in range(8):
            for dx in range(8):
                dist = abs(dx - 3.5) + abs(dy - 3.5)
                if dist <= 3.6:
                    if dist > 2.9:
                        col = ABY_OUT
                    elif dx <= 3 and dy <= 3:
                        col = IRD_SPC if dist < 1.6 else IRD_LIT
                    elif dx >= 4 and dy >= 4:
                        col = IRD_SHD
                    else:
                        col = IRD_BRI if dy < 4 else IRD_BAS
                    d.point((x0 + dx, y0 + dy), fill=col)

    paint_tile(0, 0, tile_plt_luminous)       # 0: wide luminous white-platinum
    paint_tile(1, 0, tile_plt_cheek)          # 1: smooth sculpted cheekplate platinum
    paint_tile(2, 0, tile_plt_back_fold)      # 2: silky white-platinum draped rear fold
    paint_tile(3, 0, tile_abyssal_shadow)     # 3: #2A1C3E deep abyssal interior
    paint_tile(4, 0, tile_gold_clean)         # 4: clean Inca gold crown / halo band
    paint_tile(5, 0, tile_gold_vert)          # 5: vertical gold visor / cheek trim
    paint_tile(6, 0, tile_gold_wing_slender)  # 6: tall slender soaring golden wing blade
    paint_tile(7, 0, tile_iridium_diamond)    # 7: high-contrast diamond Iridium gem

    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x, y))
            assert a in (0, 255), "Non-binary alpha in helm3d_iridium.png"
            assert not (r == 0 and g == 0 and b == 0), "Pure #000000 in helm3d_iridium.png"

    tex.save(f"{COS_TEX}/helm3d_iridium.png")
    tex.save(f"{ASSET_OUT}/helm3d_iridium.png")

    def uv_tile(idx: int):
        tx, ty = idx % 8, idx // 8
        return [round(tx * 2.0 + 0.06, 3), round(ty * 2.0 + 0.06, 3), round(tx * 2.0 + 1.94, 3), round(ty * 2.0 + 1.94, 3)]

    def cube(name, frm, to, tile_default, face_tiles=None, shade=True):
        ft = face_tiles or {}
        faces = {f: {"uv": uv_tile(ft.get(f, tile_default)), "texture": "#0"} for f in ("north", "south", "east", "west", "up", "down")}
        return {"name": name, "from": frm, "to": to, "shade": shade, "faces": faces}

    # -------------------------------------------------------------------------
    # 32 Clean Non-Overlapping Cubes (Z=0 FRONT north, Z=16 BACK south, 0 z-fighting!)
    # -------------------------------------------------------------------------
    els = [
        # ---- 1. SMOOTH LUMINOUS WHITE-PLATINUM PALADIN HOOD SHELL (flush at y=13.4 on halo band, covers hair to y=15.2!) ----
        cube("hood_crown",      [1.2, 13.4, 1.2], [14.8, 15.2, 14.8], 0, {"down": 3}),
        cube("hood_side_L",     [1.0, 2.0, 1.8],  [2.2, 12.2, 14.2],  0, {"east": 3}),
        cube("hood_side_R",     [13.8, 2.0, 1.8], [15.0, 12.2, 14.2], 0, {"west": 3}),

        # ---- 2. SCULPTED FRONT HOOD WITH LOWERED V-BROW COVERING 100% OF FOREHEAD & FRAMING EYES (Y=3..4)! ----
        cube("front_brow_L",    [1.0, 9.4, 0.8],  [6.6, 13.8, 1.2],   0, {"south": 3}),
        cube("front_brow_R",    [9.4, 9.4, 0.8],  [15.0, 13.8, 1.2],  0, {"south": 3}),
        cube("front_brow_mid",  [6.6, 8.7, 0.8],  [9.4, 13.8, 1.2],   0, {"south": 3}),
        # Sculpted white-platinum lateral cheekplates closing inward cleanly around the golden visor!
        cube("cheek_upper_L",   [1.0, 5.7, 0.85], [3.2, 9.4, 1.8],   1, {"south": 3}),
        cube("cheek_upper_R",   [12.8, 5.7, 0.85],[15.0, 9.4, 1.8],  1, {"south": 3}),
        cube("cheek_lower_L",   [1.0, 2.0, 0.85], [5.2, 5.7, 1.8],   1, {"south": 3}),
        cube("cheek_lower_R",   [10.8, 2.0, 0.85],[15.0, 5.7, 1.8],  1, {"south": 3}),

        # ---- 3. GOLDEN V-POINTED VISOR TRIM FRAMING EYES (Y=3..4) WITH ZERO FOREHEAD EXPOSED! ----
        # Brow bar sits cleanly at y=8.7..9.4 (y_head=4.55..5.05) -> 0% forehead, eyes 100% framed!
        cube("visor_gold_top_L",[3.2, 8.7, 0.6],  [6.6, 9.4, 1.35],  4, {"down": 3}),
        cube("visor_gold_top_R",[9.4, 8.7, 0.6],  [12.8, 9.4, 1.35], 4, {"down": 3}),
        cube("visor_gold_vtip", [6.6, 8.0, 0.55], [9.4, 8.7, 1.35],  4, {"down": 3}),
        # Outer eye-frame vertical gold trim -> inward cheek gold step -> vertical jaw gold rim!
        cube("visor_gold_out_L",[3.2, 6.4, 0.6],  [3.9, 8.7, 1.35],  5, {"east": 3}),
        cube("visor_gold_out_R",[12.1, 6.4, 0.6], [12.8, 8.7, 1.35], 5, {"west": 3}),
        cube("visor_gold_mid_L",[3.2, 5.7, 0.6],  [5.9, 6.4, 1.6],   4, {"up": 3, "south": 3}),
        cube("visor_gold_mid_R",[10.1, 5.7, 0.6], [12.8, 6.4, 1.6],  4, {"up": 3, "south": 3}),
        cube("visor_gold_jaw_L",[5.2, 2.0, 0.6],  [5.9, 5.7, 1.6],   5, {"east": 3, "south": 3}),
        cube("visor_gold_jaw_R",[10.1, 2.0, 0.6], [10.8, 5.7, 1.6],  5, {"west": 3, "south": 3}),

        # ---- 4. ELEVATED 3-PEAK V-CROWN INCA GOLD DIADEM + PROTRUDING DIAMOND IRIDIUM GEM ----
        cube("crown_center",    [6.5, 12.6, 0.2], [9.5, 15.8, 0.75], 4),
        cube("crown_peak_top",  [7.3, 15.8, 0.25],[8.7, 16.9, 0.75], 4),
        # Protruding high-contrast DIAMOND IRIDIUM GEM (shade=False for vivid shine!)
        cube("crown_irid_gem",  [6.9, 13.0, -0.1],[9.1, 15.3, 0.2],  7, shade=False),
        # Flanking pointed golden V-crown spikes!
        cube("crown_spike_L",   [4.4, 13.4, 0.28],[6.5, 16.0, 0.75], 4),
        cube("crown_spike_R",   [9.5, 13.4, 0.28],[11.6, 16.0, 0.75], 4),

        # ---- 5. TALL, SLENDER, SOARING 3D GOLDEN TEMPLE WINGS (3 GRACEFUL TIERS PER SIDE!) ----
        # Cleanly outside hood_side (left x<=0.8, right x>=15.2) rising high & slender from y=9.4 to y=18.2!
        cube("wing_L_base",  [0.1, 9.4, 4.8],   [0.8, 12.6, 7.8],   6),
        cube("wing_R_base",  [15.2, 9.4, 4.8],  [15.9, 12.6, 7.8],  6),
        cube("wing_L_mid",   [-0.6, 12.6, 4.6], [0.5, 15.6, 7.6],   6),
        cube("wing_R_mid",   [15.5, 12.6, 4.6], [16.6, 15.6, 7.6],  6),
        cube("wing_L_spire", [-1.1, 15.6, 4.8], [-0.2, 18.4, 7.0],  6),
        cube("wing_R_spire", [16.2, 15.6, 4.8], [17.1, 18.4, 7.0],  6),

        # ---- 6. CONTINUOUS GOLDEN BACK HALO BAND + SILKY WHITE-PLATINUM DRAPED REAR HOOD ----
        cube("halo_back_band", [0.8, 12.2, 14.2], [15.2, 13.4, 15.1], 4, {"north": 3}),
        cube("halo_side_L",    [0.8, 12.2, 1.8],  [2.2, 13.4, 14.2],  4, {"east": 3}),
        cube("halo_side_R",    [13.8, 12.2, 1.8], [15.2, 13.4, 14.2], 4, {"west": 3}),
        # Clean luminous white-platinum draped back hood (2 smooth flowing sculpted folds!)
        cube("back_drape_hi",  [1.4, 7.4, 14.2],  [14.6, 12.2, 15.05], 2, {"north": 3}),
        cube("back_drape_lo",  [1.4, 2.0, 14.2],  [14.6, 7.4, 15.45],  2, {"north": 3, "up": 0}),
    ]

    # QA: strictly 15..35 cubes and ZERO overlaps / z-fighting!
    assert 15 <= len(els) <= 35, f"Iridium v3 helmet cube count {len(els)} outside 15..35!"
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
        "credit": "Chicha tu Minecraft — Armadura Reliquia de Iridio/Platino v3 (Clean Paladin Hood)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/cosmetics/helm3d_iridium",
            "particle": "ctm:item/cosmetics/helm3d_iridium",
        },
        "elements": els,
        "display": {
            # translation=[0, 0.1, 0], scale=[1.14, 1.14, 1.14] locks lowered V-brow cleanly over forehead & frames eyes Y=3..4!
            "head": {"rotation": [0, 0, 0], "translation": [0, 0.1, 0], "scale": [1.14, 1.14, 1.14]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [24, 35, 0], "translation": [0, -1.4, 0], "scale": [0.58, 0.58, 0.58]},
        },
    }
    with open(f"{COS_MOD}/helm3d_iridium.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    with open(f"{ASSET_OUT}/helm3d_iridium.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(f"[QA PASS] helm3d_iridium.json: {len(els)} cubes (15..35), 0 overlaps, 64x64 luminous atlas")
    return els, tex


def build_iridium_icons():
    """Crisp 16x16 matching inventory icons (spotless white-platinum + Inca gold + Iridium diamonds, ZERO #000000)."""
    pal = {
        ".": (0, 0, 0, 0),
        "0": ABY_OUT,
        "m": PLT_SHD,
        "b": PLT_BAS,
        "p": PLT_BRI,
        "w": PLT_SPC,
        "o": GLD_OUT,
        "k": GLD_SHD,
        "g": GLD_BAS,
        "y": GLD_SPC,
        "d": IRD_SHD,
        "i": IRD_BAS,
        "v": IRD_BRI,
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

    # Slender Winged Paladin Hood + V-Crown + Diamond Gem + Narrow V-Opening Icon
    save_grid("iridium_helmet", [
        ".o.....oo.....o.",
        "oy0...0yy0...0yo",
        "oy0000yvwy0000yo",
        "og0ppgyivygpp0go",
        ".o0pppgyygppp0o.",
        "..0pggggggggp0..",
        "..0pg00gg00gp0..",
        "..0pg000000gp0..",
        "..0ppgg00ggpp0..",
        "..0wwpg00gpww0..",
        "..0pppg00gppp0..",
        "..0bbpg00gpbb0..",
        "...0000..0000...",
        "................",
        "................",
        "................",
    ])

    # Clean White-Platinum Chestplate + Winged V-Filigree + Twin Diamond Iridium Gems Icon
    save_grid("iridium_chestplate", [
        "................",
        ".0000......0000.",
        "0wppg0g..g0gppw0",
        "0pppg0yppyg0ppp0",
        "0gggk0gvwgg0ggg0",
        "00000pgivgp00000",
        ".0g00ppggpp00g0.",
        ".0p000pggp000p0.",
        ".0g0.0pggp0.0g0.",
        ".00..0gvwg0..00.",
        ".....0givg0.....",
        ".....00gg00.....",
        "......0000......",
        "................",
        "................",
        "................",
    ])

    # Straight White-Gold Paladin Tabard + Peaked Gold Knees + Iridium Sparks Icon
    save_grid("iridium_leggings", [
        "................",
        "...0000000000...",
        "...0gppyyppg0...",
        "..0p00gyyg00p0..",
        "..0g00gpyg00g0..",
        "..0000gpyg0000..",
        "..0000gpyg0000..",
        "..0gy0gpyg0yg0..",
        "..0iv0gpyg0vi0..",
        "..0pp0gpyg0pp0..",
        "..0pp00gg00pp0..",
        "..0bb0.00.0bb0..",
        "..0000....0000..",
        "................",
        "................",
        "................",
    ])

    # Clean White-Platinum & Inca Gold Paladin Boots Icon
    save_grid("iridium_boots", [
        "................",
        "................",
        "................",
        "..0000....0000..",
        "..0wp0....0pw0..",
        "..0pp0....0pp0..",
        "..0pp0....0pp0..",
        "..0pb0....0bp0..",
        "..0yg0....0gy0..",
        ".00gg0....0gg00.",
        "0wwpp0....0ppww0",
        "0bbgg0....0ggbb0",
        "000000....000000",
        "................",
        "................",
        "................",
    ])
    print("[QA PASS] 4 crisp 16x16 iridium v3 icons generated (0 pure black, 100% binary alpha)")


def render_visual_qa_sheet(helm_els, helm_tex):
    hum = Image.open(f"{EQ_H}/iridium.png")
    leg = Image.open(f"{EQ_L}/iridium.png")
    alb_h = hum.crop((0, 0, 256, 128))
    dat_h = hum.crop((0, 128, 256, 256))
    alb_l = leg.crop((0, 0, 256, 128))
    dat_l = leg.crop((0, 128, 256, 256))

    qa = Image.new("RGBA", (1200, 720), (236, 239, 245, 255))
    dq = ImageDraw.Draw(qa)

    def render_helm_ortho(view: str, size=180):
        img = Image.new("RGBA", (size, size), (226, 230, 238, 255))
        dr = ImageDraw.Draw(img)
        scale = size / 21.5
        ox = 2.75

        def depth_key(el):
            f, t = el["from"], el["to"]
            cx, cz = (f[0] + t[0]) * 0.5, (f[2] + t[2]) * 0.5
            if view == "front":
                return -cz
            if view == "back":
                return cz
            return -cx

        def draw_face_placeholder():
            # EXACT Minecraft head projection for translation=0.1, scale=1.14 (y_m = 8.0 + (y_head - 4.0625) / 0.7125):
            # Green forehead hair (y_head=5..8 -> y_m=9.3..13.5) MUST be covered by lowered V-brow!
            # Blue player EYES (y_head=3..4 -> y_m=6.5..7.9) MUST be cleanly framed!
            def ym_to_py(ym):
                return (19.8 - ym) * scale

            def xm_to_px(xm):
                return (xm + ox) * scale

            dr.rectangle([xm_to_px(2.4), ym_to_py(9.3), xm_to_px(13.6), ym_to_py(2.3)], fill=(62, 62, 70, 255))
            dr.rectangle([xm_to_px(2.4), ym_to_py(13.5), xm_to_px(13.6), ym_to_py(9.3)], fill=(45, 165, 55, 255))
            dr.rectangle([xm_to_px(3.8), ym_to_py(7.9), xm_to_px(6.6), ym_to_py(6.5)], fill=(235, 240, 250, 255))
            dr.rectangle([xm_to_px(5.2), ym_to_py(7.9), xm_to_px(6.6), ym_to_py(6.5)], fill=(60, 110, 225, 255))
            dr.rectangle([xm_to_px(9.4), ym_to_py(7.9), xm_to_px(12.2), ym_to_py(6.5)], fill=(235, 240, 250, 255))
            dr.rectangle([xm_to_px(9.4), ym_to_py(7.9), xm_to_px(10.8), ym_to_py(6.5)], fill=(60, 110, 225, 255))

        face_drawn = False
        for el in sorted(helm_els, key=depth_key):
            f, t = el["from"], el["to"]
            cz = (f[2] + t[2]) * 0.5
            if view == "front" and not face_drawn and cz < 8.0:
                draw_face_placeholder()
                face_drawn = True
            face_name = "north" if view == "front" else ("south" if view == "back" else "west")
            uv = el["faces"][face_name]["uv"]
            u0, v0, u1, v1 = [int(round(c * 4)) for c in uv]
            patch = helm_tex.crop((u0, v0, max(u0 + 1, u1), max(v0 + 1, v1)))
            if view == "front":
                px0, py0 = int((f[0] + ox) * scale), int((19.8 - t[1]) * scale)
                px1, py1 = int((t[0] + ox) * scale), int((19.8 - f[1]) * scale)
            elif view == "back":
                px0, py0 = int((16.0 - t[0] + ox) * scale), int((19.8 - t[1]) * scale)
                px1, py1 = int((16.0 - f[0] + ox) * scale), int((19.8 - f[1]) * scale)
            else:
                px0, py0 = int((f[2] + ox) * scale), int((19.8 - t[1]) * scale)
                px1, py1 = int((t[2] + ox) * scale), int((19.8 - f[1]) * scale)
            w, h = max(1, px1 - px0), max(1, py1 - py0)
            resized = patch.resize((w, h), Image.Resampling.NEAREST)
            img.paste(resized, (px0, py0), resized)
        return img

    def render_body(view: str):
        canvas = Image.new("RGBA", (84, 152), (236, 239, 245, 255))
        dc = ImageDraw.Draw(canvas)
        skin = (92, 92, 96, 255)
        dc.rectangle([26, 16, 57, 47], fill=skin)
        dc.rectangle([26, 48, 57, 95], fill=skin)
        dc.rectangle([10, 48, 25, 95], fill=skin)
        dc.rectangle([58, 48, 73, 95], fill=skin)
        dc.rectangle([26, 96, 41, 143], fill=skin)
        dc.rectangle([42, 96, 57, 143], fill=skin)

        if view == "front":
            hip = alb_l.crop((80, 80, 112, 128))
            leg_f = alb_l.crop((16, 80, 32, 128))
            canvas.alpha_composite(hip, (26, 48))
            canvas.alpha_composite(leg_f, (26, 96))
            canvas.alpha_composite(leg_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (42, 96))
            torso = alb_h.crop((80, 80, 112, 128))
            arm_f = alb_h.crop((176, 80, 192, 128))
            boot_f = alb_h.crop((16, 80, 32, 128))
            canvas.alpha_composite(torso, (26, 48))
            canvas.alpha_composite(arm_f, (10, 48))
            canvas.alpha_composite(arm_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (58, 48))
            canvas.alpha_composite(boot_f, (26, 96))
            canvas.alpha_composite(boot_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (42, 96))
        else:
            hip = alb_l.crop((128, 80, 160, 128))
            leg_b = alb_l.crop((48, 80, 64, 128))
            canvas.alpha_composite(hip, (26, 48))
            canvas.alpha_composite(leg_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (26, 96))
            canvas.alpha_composite(leg_b, (42, 96))
            torso = alb_h.crop((128, 80, 160, 128))
            arm_b = alb_h.crop((208, 80, 224, 128))
            boot_b = alb_h.crop((48, 80, 64, 128))
            canvas.alpha_composite(torso, (26, 48))
            canvas.alpha_composite(arm_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (10, 48))
            canvas.alpha_composite(arm_b, (58, 48))
            canvas.alpha_composite(boot_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (26, 96))
            canvas.alpha_composite(boot_b, (42, 96))

        h_small = render_helm_ortho(view, size=50)
        hpix = h_small.load()
        for yy in range(50):
            for xx in range(50):
                if hpix[xx, yy][:3] == (226, 230, 238):
                    hpix[xx, yy] = (0, 0, 0, 0)
        canvas.alpha_composite(h_small, (17, 1))
        return canvas.resize((252, 456), Image.Resampling.NEAREST)

    qa.paste(render_body("front"), (14, 32))
    qa.paste(render_body("back"), (274, 32))
    dq.text((62, 12), "IRIDIUM FINAL FRONT (CLEAN + V-VISOR)", fill=ABY_OUT)
    dq.text((322, 12), "IRIDIUM FINAL BACK (CLEAN + WINGS)", fill=ABY_OUT)

    qa.paste(render_helm_ortho("front", 180), (540, 40))
    qa.paste(render_helm_ortho("back", 180), (740, 40))
    qa.paste(render_helm_ortho("side", 180), (940, 40))
    dq.text((575, 18), "HOOD 3D FRONT", fill=ABY_OUT)
    dq.text((780, 18), "HOOD 3D BACK", fill=ABY_OUT)
    dq.text((985, 18), "HOOD 3D SIDE", fill=ABY_OUT)

    qa.paste(alb_h.resize((256, 128), Image.Resampling.NEAREST), (540, 250))
    qa.paste(dat_h.resize((256, 128), Image.Resampling.NEAREST), (820, 250))
    qa.paste(alb_l.resize((256, 128), Image.Resampling.NEAREST), (540, 410))
    qa.paste(dat_l.resize((256, 128), Image.Resampling.NEAREST), (820, 410))
    dq.text((540, 234), "HUMANOID ALBEDO (UV CLEAN)", fill=ABY_OUT)
    dq.text((820, 234), "HUMANOID PBR (R:POM G:MET B:EMI)", fill=ABY_OUT)
    dq.text((540, 394), "LEGGINGS ALBEDO (UV CLEAN)", fill=ABY_OUT)
    dq.text((820, 394), "LEGGINGS PBR (R:POM G:MET B:EMI)", fill=ABY_OUT)

    for idx, nm in enumerate(("iridium_helmet", "iridium_chestplate", "iridium_leggings", "iridium_boots")):
        ic = Image.open(f"{ITEM_TEX}/{nm}.png").resize((64, 64), Image.Resampling.NEAREST)
        qa.paste(ic, (40 + idx * 96, 520), ic)
        dq.text((34 + idx * 96, 592), nm.replace("iridium_", ""), fill=ABY_OUT)

    qa.save(SCRATCH_QA)
    print(f"Saved visual QA preview sheet: {SCRATCH_QA}")


if __name__ == "__main__":
    build_iridium_humanoid()
    build_iridium_leggings()
    helm_els, helm_tex = build_iridium_3d_helmet()
    build_iridium_icons()
    render_visual_qa_sheet(helm_els, helm_tex)
    print("ALL IRIDIUM V3 FINAL ASSETS BUILT & QA-VERIFIED!")
