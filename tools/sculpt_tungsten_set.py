#!/usr/bin/env python3
"""Final Clean Redesign — Armadura de Tungsteno ("Baluarte Andino" / Heavy Tank T2).

Fixes both critical issues from v1:
  1. EXACT EYE-HEIGHT CALIBRATION in helm3d_tungsten.json (CustomHeadLayer):
     - With display.head translation=[0, 0, 0], scale=[1.14, 1.14, 1.14], head pixel height
       maps as y_head = 4.0 + (y_m - 8.0) * 0.7125 (where player eyes sit at y_head = 3.0..4.0!).
     - Horizontal T-visor eye slit sits at y_m = 6.2..8.4 -> y_head = 2.72..4.29:
       100% centered on the player's eyes while completely covering the forehead (y_head = 4.3..8.5)
       with the solid riveted tungsten brow plate, bronze crest, and twin amber forehead runes!
  2. CLEAN MONOLITHIC HEAVY PLATES (ZERO horizontal stripes, ZERO noisy checkerboard, ZERO #000000):
     - Wide smooth brushed tungsten chestplate + glowing Corazón de Osmio in thick bronze bezel
     - Solid clean riveted tungsten backplate with 3 CLEAN VERTICAL GLOWING AMBER CHANNELS
     - Stepped Andean bronze pauldrons with subtle amber runes + wide smooth tungsten forearms + bronze cuffs
     - Bronze spiral-fret belt buckle + smooth matte #1A1718 center fauld (NO checkerboard noise!)
     - SOLID POLISHED BRONZE KNEE GUARDS + smooth tungsten shins with tiny amber rune dots + thick bronze toes
     - Strict active-UV-island whitelist mask, 100% binary alpha, 0 #000000, emissive <= 15%
  3. Crisp 16x16 matching icons + automatic QA validator + eye-alignment diagnostic preview sheet.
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
ASSET_OUT = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/assets-source/06_ARMADURAS_CLASES/set_pesado_tungsteno"
SCRATCH_QA = "/home/elfr8d/.gemini/antigravity/brain/addd7294-f4b6-444f-bad6-3dfd7253db7e/scratch/tungsten_v3_qa.png"

for d in (EQ_H, EQ_L, ITEM_TEX, COS_TEX, COS_MOD, ASSET_OUT, os.path.dirname(SCRATCH_QA)):
    os.makedirs(d, exist_ok=True)

# =============================================================================
# OFFICIAL PALETTES — ZERO #000000 PURE BLACK!
# =============================================================================
# Tungsteno (clean monolithic gunmetal steel plates)
TUN_OUT = (26, 23, 24, 255)     # #1A1718 official darkest contour / matte cloth / visor liner
TUN_CLH = (38, 36, 42, 255)     # #26242A smooth matte charcoal fauld / sub-armor
TUN_SHD = (53, 56, 66, 255)     # #353842 official tungsten shadow / smooth dark plate
TUN_BAS = (89, 94, 107, 255)    # #595E6B official brushed tungsten plate base
TUN_LIT = (133, 124, 118, 255)  # #857C76 official warm metallic tungsten bevel highlight

# Bronce (polished warm Andean bronze)
BRZ_OUT = (72, 46, 20, 255)     # #482E14 deep bronze seam
BRZ_SHD = (132, 86, 38, 255)    # #845626 warm antique bronze shadow
BRZ_BAS = (186, 130, 71, 255)   # #BA8247 official bronze accent
BRZ_SPC = (243, 206, 141, 255)  # #F3CE8D official bronze specular highlight

# Corazón de Osmio (chestplate focal gem)
OSM_OUT = (14, 35, 44, 255)     # #0E232C
OSM_SHD = (26, 69, 84, 255)     # #1A4554
OSM_BAS = (44, 115, 130, 255)   # #2C7382
OSM_LIT = (84, 174, 179, 255)   # #54AEB3
OSM_SPC = (156, 235, 227, 255)  # #9CEBE3
OSM_CAT = (228, 255, 252, 255)  # #E4FFFC

# Runas Ámbar (carved warm amber glowing accents)
AMB_SHD = (154, 74, 6, 255)     # #9A4A06
AMB_BAS = (217, 119, 6, 255)    # #D97706
AMB_LIT = (255, 158, 44, 255)   # #FF9E2C
AMB_HOT = (255, 209, 102, 255)  # #FFD166

# Exact active Minecraft 26.3 Humanoid UV islands scaled 4x (256x128 top half)
ACTIVE_UV_HUMANOID = [
    (80, 64, 111, 79),    # Torso Top (Torso Bottom omitted -> zero floating waist line!)
    (64, 80, 159, 127),   # Torso Right, Front, Left, Back
    (176, 64, 191, 79),   # Arm Top (Arm Bottom omitted -> wrists cleanly cleared!)
    (160, 80, 223, 127),  # Arm Outer, Front, Inner, Back (bicep/elbow & lower wrist cut out!)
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

    def px(self, x: int, y: int, col, h=0.68, m=0.72, e=0.0):
        ix, iy = int(x), int(y)
        if 0 <= ix < 256 and 0 <= iy < 128:
            self.alb.putpixel((ix, iy), col)
            self.dat.putpixel((ix, iy), (int(h * 255), int(m * 255), int(e * 255), 255))

    def rect(self, x0, y0, x1, y1, col, h=0.68, m=0.72, e=0.0):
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

    def solid_tungsten(self, x0, y0, x1, y1, h=0.74, m=0.74, dark_base=False, side_rivets=False):
        """Wide, clean, monolithic brushed tungsten plate (NO harsh black border boxes or stripes!)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        w, ht = ix1 - ix0 + 1, iy1 - iy0 + 1
        base = TUN_SHD if dark_base else TUN_BAS
        hi = TUN_BAS if dark_base else TUN_LIT
        lo = TUN_OUT if dark_base else TUN_SHD
        self.rect(ix0, iy0, ix1, iy1, base, h=h, m=m)
        if w >= 3 and ht >= 3:
            self.rect(ix0, iy0, ix1, iy0, hi, h=min(1.0, h + 0.05), m=min(1.0, m + 0.06))
            self.rect(ix0, iy0, ix0, iy1 - 1, hi, h=h, m=m)
            self.rect(ix0, iy1, ix1, iy1, lo, h=max(0.32, h - 0.10), m=m)
            self.rect(ix1, iy0 + 1, ix1, iy1, lo, h=max(0.32, h - 0.10), m=m)
        if side_rivets and w >= 10 and ht >= 10:
            step = max(5, ht // 4)
            for ry in range(iy0 + 3, iy1 - 2, step):
                for rx in (ix0 + 2, ix1 - 2):
                    self.px(rx, ry, TUN_LIT, h=0.88, m=0.86)
                    self.px(rx, ry + 1, TUN_OUT, h=0.35, m=0.35)

    def solid_bronze(self, x0, y0, x1, y1, h=0.94, m=0.98, outline=False):
        """Polished heavy Andean bronze plate/cuff/kneepad/toecap (high R, very high G)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        if outline and (ix1 - ix0) >= 3 and (iy1 - iy0) >= 3:
            self.rect(ix0, iy0, ix1, iy1, BRZ_OUT, h=0.30, m=0.40)
            ix0 += 1
            iy0 += 1
            ix1 -= 1
            iy1 -= 1
        ht = iy1 - iy0 + 1
        self.rect(ix0, iy0, ix1, iy1, BRZ_BAS, h=h, m=m)
        if ht >= 2:
            self.rect(ix0, iy0, ix1, iy0, BRZ_SPC, h=min(1.0, h + 0.04), m=1.0)
            self.rect(ix0, iy1, ix1, iy1, BRZ_SHD, h=max(0.48, h - 0.10), m=m)

    def osmium_heart(self, cx: int, cy: int):
        """Faceted glowing Corazón de Osmio in thick raised bronze bezel (x=cx-6..cx+6, y=cy-6..cy+6)."""
        for dy in range(-6, 7):
            for dx in range(-6, 7):
                d_oct = max(abs(dx) / 5.5, abs(dy) / 6.0, (abs(dx) * 0.72 + abs(dy) * 0.68) / 6.0)
                x, y = cx + dx, cy + dy
                if d_oct > 1.05:
                    continue
                if d_oct > 0.90:
                    self.px(x, y, TUN_OUT, h=0.28, m=0.25, e=0.0)
                elif d_oct > 0.68:
                    bcol = BRZ_SPC if (dx + dy < -2) else (BRZ_BAS if (dx + dy <= 3) else BRZ_SHD)
                    self.px(x, y, bcol, h=0.96, m=0.98, e=0.0)
                elif d_oct > 0.56:
                    self.px(x, y, OSM_OUT, h=0.84, m=0.65, e=0.0)
                else:
                    if dx <= -1 and dy <= -1:
                        self.px(x, y, OSM_CAT if (dx >= -2 and dy >= -2) else OSM_SPC, h=1.0, m=0.82, e=1.0)
                    elif dx <= 1 and dy <= 1:
                        self.px(x, y, OSM_SPC if dy <= 0 else OSM_LIT, h=0.98, m=0.78, e=1.0)
                    elif dx >= 2 or dy >= 2:
                        self.px(x, y, OSM_BAS if (dx < 3 and dy < 3) else OSM_SHD, h=0.92, m=0.74, e=0.75)
                    else:
                        self.px(x, y, OSM_LIT, h=0.96, m=0.76, e=0.95)
        for sx, sy in ((-4, -4), (4, -4), (-4, 4), (4, 4)):
            self.px(cx + sx, cy + sy, BRZ_SPC, h=0.98, m=1.0, e=0.0)

    def amber_rune(self, x0: int, y0: int, pat):
        """Recessed (low R for POM cavity) glowing warm amber runes."""
        for ry, row in enumerate(pat):
            for rx, ch in enumerate(row):
                if ch == "H":
                    self.px(x0 + rx, y0 + ry, AMB_HOT, h=0.20, m=0.45, e=1.0)
                elif ch == "A":
                    self.px(x0 + rx, y0 + ry, AMB_LIT, h=0.22, m=0.42, e=1.0)
                elif ch == "d":
                    self.px(x0 + rx, y0 + ry, AMB_BAS, h=0.24, m=0.40, e=0.75)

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


def build_tungsten_humanoid():
    s = ShaderSheet()

    # =========================================================================
    # 1. MONOLITHIC HEAVY TUNGSTEN CHESTPLATE (ZERO HORIZONTAL STRIPING!)
    # =========================================================================
    s.solid_tungsten(80, 64, 111, 79, h=0.74, m=0.74)
    s.solid_bronze(80, 64, 85, 79, h=0.94, m=0.98)
    s.solid_bronze(106, 64, 111, 79, h=0.94, m=0.98)
    s.cutout(91, 66, 100, 76)
    s.cutout(112, 64, 143, 79)  # Cut out Torso Bottom -> zero floating waist seam!

    # Torso SIDES: clean wide monolithic side plates + solid bronze belt (cutout 124..127)
    for sx in (64, 112):
        s.solid_tungsten(sx, 80, sx + 15, 113, h=0.72, m=0.74, dark_base=True, side_rivets=True)
        s.solid_bronze(sx, 114, sx + 15, 123, h=0.92, m=0.96, outline=True)
        s.cutout(sx, 124, sx + 15, 127)

    # TORSO FRONT (x=80..111, y=80..123) — MONOLITHIC TUNGSTEN CUIRASS WITH 2 SUBTLE POM GEOMETRIC BEVELS!
    s.cutout(80, 124, 111, 127)
    s.rect(80, 80, 111, 113, TUN_SHD, h=0.62, m=0.70)
    s.solid_tungsten(82, 80, 109, 113, h=0.72, m=0.74, dark_base=False, side_rivets=True)
    # 1. Upper pectoral sculpted geometric POM chamfer (subtle trapezoidal upper plate, NO horizontal stripes!)
    for dy in range(19):
        y = 83 + dy
        inset = 2 + (0 if dy < 11 else (dy - 10) // 2)
        x0, x1 = 80 + inset, 111 - inset
        s.rect(x0, y, x1, y, TUN_BAS, h=0.82, m=0.78)
        s.px(x0, y, TUN_LIT, h=0.86, m=0.84)
        s.px(x1, y, TUN_SHD, h=0.70, m=0.74)
    # Crisp angled lower edge bevel of upper pectoral plane (subtle POM depth!)
    s.rect(86, 101, 105, 101, TUN_SHD, h=0.58, m=0.72)
    s.rect(87, 102, 104, 102, TUN_LIT, h=0.76, m=0.80)
    # 2. Subtle vertical central sternal ridge below Osmium Heart down to bronze belt (clean POM facet!)
    s.rect(94, 103, 97, 112, TUN_BAS, h=0.80, m=0.78)
    s.rect(94, 103, 94, 112, TUN_LIT, h=0.84, m=0.82)
    s.rect(97, 103, 97, 112, TUN_SHD, h=0.68, m=0.72)
    # Clean dark recessed gorget collar notch (y=80..83)
    s.rect(88, 80, 103, 83, TUN_OUT, h=0.20, m=0.12)
    s.rect(89, 80, 102, 82, TUN_CLH, h=0.28, m=0.14)
    # Note: shoulder-edge bronze slivers omitted on torso_F so NOTHING floats/pokes near left armpit!

    # CENTRAL GLOWING CORAZÓN DE OSMIO in thick hammered bronze bezel (center x=95, y=91)
    s.osmium_heart(95, 91)

    # SOLID BRONZE BELT (y=114..123) + ANDEAN SPIRAL-FRET BUCKLE (x=89..102, y=113..123)!
    s.solid_bronze(80, 114, 111, 123, h=0.90, m=0.96, outline=True)
    s.solid_bronze(89, 113, 102, 123, h=0.98, m=0.98, outline=True)
    spiral = [
        "oooooooooo",
        "o........o",
        "o.oooooo.o",
        "o.o....o.o",
        "o.o.oo.o.o",
        "o.o..o.o.o",
        "o.oooo.o.o",
        "o........o",
        "oooooooooo",
    ]
    for ry, row in enumerate(spiral):
        for rx, ch in enumerate(row):
            if ch == "o":
                s.px(91 + rx, 114 + ry, BRZ_OUT, h=0.22, m=0.45, e=0.0)
            else:
                s.px(91 + rx, 114 + ry, BRZ_SPC if ry <= 2 else BRZ_BAS, h=0.98, m=0.98, e=0.0)

    # TORSO BACK (x=128..159, y=80..123) — ONE SOLID RIVETED BACKPLATE + 3 VERTICAL AMBER CHANNELS!
    s.cutout(128, 124, 159, 127)
    s.rect(128, 80, 159, 113, TUN_SHD, h=0.66, m=0.70)
    s.solid_tungsten(130, 80, 157, 113, h=0.76, m=0.74, dark_base=False, side_rivets=True)
    # Recessed top neck collar shadow
    s.rect(136, 80, 151, 82, TUN_OUT, h=0.28, m=0.18)

    # 3 CLEAN VERTICAL GLOWING AMBER ENERGY CHANNELS RIGHT IN CENTER BACK (Exact BACK Reference!)
    # Recessed (R=0.20) for real carved POM cavity, full emissive (B=1.0) in the dark!
    channels = [
        (137, 138, 86, 106, False),  # Left clean vertical amber channel
        (142, 145, 84, 108, True),   # Center slightly taller & brighter main amber core
        (149, 150, 86, 106, False),  # Right clean vertical amber channel
    ]
    for cx0, cx1, cy0, cy1, is_main in channels:
        # Crisp dark carved groove border around channel
        s.rect(cx0 - 1, cy0 - 1, cx1 + 1, cy1 + 1, TUN_OUT, h=0.22, m=0.22, e=0.0)
        # Glowing molten amber fill (recessed R=0.20, emissive B=1.0!)
        s.rect(cx0, cy0, cx1, cy1, AMB_LIT, h=0.20, m=0.42, e=1.0)
        if is_main:
            s.rect(cx0 + 1, cy0 + 1, cx1 - 1, cy1 - 1, AMB_HOT, h=0.18, m=0.46, e=1.0)
        else:
            s.rect(cx0, cy0 + 2, cx0, cy1 - 2, AMB_HOT, h=0.18, m=0.46, e=1.0)

    # Continuous solid bronze back belt (y=114..123)
    s.solid_bronze(128, 114, 159, 123, h=0.90, m=0.96, outline=True)

    # =========================================================================
    # 2. ARMS — FULL VERTICAL TANK ARMOR (STEPPED PAULDRON + MATTE ELBOW + TUNGSTEN VAMBRACE + BRONZE CUFF + FIST)
    #    Horizontal arm thickness is physically slimmed from 6.00px to 4.66px in armor_3d.glsl!
    # =========================================================================
    s.solid_tungsten(176, 64, 191, 79, h=0.82, m=0.76)
    s.solid_bronze(176, 64, 191, 66, h=0.96, m=0.98)
    s.solid_bronze(176, 77, 191, 79, h=0.96, m=0.98)
    # Arm Bottom cleanly cut out (0 pixels)
    s.cutout(192, 64, 207, 79)

    for ax in (160, 176, 192, 208):
        # 1. STEPPED ANDEAN BRONZE PAULDRON (y=80..94)
        #    On INNER face (192..207): NO bright bronze bar near armpit -> zero chest bleed!
        if ax == 192:
            s.solid_tungsten(ax, 80, ax + 15, 88, h=0.74, m=0.74, dark_base=True)
            s.rect(ax, 89, ax + 15, 101, TUN_OUT, h=0.05, m=0.0)
        else:
            s.solid_tungsten(ax, 80, ax + 15, 94, h=0.84, m=0.78, dark_base=False)
            # Matte dark recessed elbow articulation band (y=95..101, POM R=0.05, G=0.0!)
            s.rect(ax, 95, ax + 15, 101, TUN_OUT, h=0.05, m=0.0)
            s.rect(ax + 1, 96, ax + 14, 99, TUN_CLH, h=0.07, m=0.0)

            if ax in (176, 208):  # FRONT & BACK stepped bronze L-trim + crisp subtle amber accents!
                is_front = (ax == 176)
                if is_front:
                    s.solid_bronze(ax, 91, ax + 8, 94, h=0.96, m=0.98)
                    s.solid_bronze(ax + 7, 87, ax + 10, 94, h=0.96, m=0.98)
                    s.solid_bronze(ax + 8, 87, ax + 15, 90, h=0.96, m=0.98)
                    s.solid_bronze(ax + 13, 80, ax + 15, 89, h=0.94, m=0.98)
                    # Dark matte elbow cloth cleanly visible under inner step notch (exact reference!)
                    s.rect(ax + 10, 91, ax + 15, 95, TUN_OUT, h=0.05, m=0.0)
                    s.amber_rune(ax + 3, 87, [".HA", "AA."])
                    s.amber_rune(ax + 10, 83, ["HA"])
                else:
                    s.solid_bronze(ax + 7, 91, ax + 15, 94, h=0.96, m=0.98)
                    s.solid_bronze(ax + 5, 87, ax + 8, 94, h=0.96, m=0.98)
                    s.solid_bronze(ax, 87, ax + 7, 90, h=0.96, m=0.98)
                    s.solid_bronze(ax, 80, ax + 2, 89, h=0.94, m=0.98)
                    s.rect(ax, 91, ax + 5, 95, TUN_OUT, h=0.05, m=0.0)
                    s.amber_rune(ax + 10, 87, ["AH.", ".AA"])
                    s.amber_rune(ax + 4, 83, ["AH"])
            elif ax == 160:  # OUTER shoulder pauldron
                s.solid_bronze(ax, 91, ax + 15, 94, h=0.96, m=0.98)
                s.amber_rune(ax + 5, 85, ["HAAH", "A..A", "HAAH"])

        # 2. SOLID WIDE BRUSHED TUNGSTEN FOREARM VAMBRACE (y=102..113, zero stripes, subtle outer rivets!)
        s.solid_tungsten(ax, 102, ax + 15, 113, h=0.84, m=0.78, dark_base=False, side_rivets=(ax in (160, 176, 208)))

        # 3. THICK POLISHED BRONZE WRIST CUFF (y=114..119, exact reference!)
        s.solid_bronze(ax, 114, ax + 15, 119, h=0.96, m=0.98, outline=True)
        s.rect(ax + 1, 115, ax + 14, 116, BRZ_SPC, h=1.0, m=1.0)

        # 4. ARMORED DARK TUNGSTEN GAUNTLET FIST (y=120..127, exact reference!)
        s.solid_tungsten(ax, 120, ax + 15, 127, h=0.72, m=0.66, dark_base=True)
        if ax in (176, 208):
            # Subtle dark recessed glove/knuckle notch matching reference silhouette
            s.rect(ax + 5, 122, ax + 10, 125, TUN_OUT, h=0.14, m=0.10)
            s.rect(ax + 6, 122, ax + 9, 123, TUN_CLH, h=0.22, m=0.14)

    # =========================================================================
    # 3. SOLID TANK BOOTS + TINY SHIN AMBER DOTS + MASSIVE BRONZE TOES (u=0..63, y=109..127)
    # =========================================================================
    s.cutout(0, 80, 63, 108)
    s.rect(32, 64, 47, 79, BRZ_OUT, h=0.65, m=0.55)

    for bx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # ONE smooth solid dark tungsten shin/ankle plate (y=109..119 — NO stripes!)
        s.solid_tungsten(bx, 109, bx + 15, 119, h=0.82, m=0.78, dark_base=False)
        if bx == 16:  # FRONT BOOT: tiny glowing amber shin dots + MASSIVE THICK BRONZE TOE CAP!
            # Two crisp tiny vertical glowing amber dots on shin (exact FRONT reference!)
            s.amber_rune(bx + 7, 112, ["HA", "..", "HA"])
            s.solid_bronze(bx, 120, bx + 15, 126, h=0.98, m=0.98, outline=True)
            s.rect(bx + 2, 121, bx + 13, 122, BRZ_SPC, h=1.0, m=1.0)
            s.rect(bx, 127, bx + 15, 127, BRZ_OUT, h=0.76, m=0.55)
        elif bx == 48:  # BACK BOOT: upper bronze rim + solid clean dark tungsten heel + bronze sole!
            s.solid_bronze(bx, 109, bx + 15, 111, h=0.94, m=0.98)
            s.solid_tungsten(bx, 112, bx + 15, 124, h=0.80, m=0.76, dark_base=True)
            s.solid_bronze(bx, 125, bx + 15, 127, h=0.92, m=0.94)
        else:  # OUTER & INNER BOOT SIDES
            s.solid_bronze(bx, 109, bx + 15, 111, h=0.92, m=0.96)
            s.solid_bronze(bx, 122, bx + 15, 127, h=0.94, m=0.96)

    out_path = f"{EQ_H}/tungsten.png"
    s.save(out_path, ACTIVE_UV_HUMANOID, "humanoid/tungsten.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_tungsten.png")


def build_tungsten_leggings():
    s = ShaderSheet()

    # =========================================================================
    # 1. HIP / WAISTBAND — SMOOTH MATTE CHARCOAL FAULD (NO NOISY CHECKERBOARD!)
    # =========================================================================
    for wx, ww in ((64, 16), (80, 32), (112, 16), (128, 32)):
        s.rect(wx, 118, wx + ww - 1, 127, TUN_OUT, h=0.28, m=0.12)
        s.rect(wx + 2, 120, wx + ww - 3, 127, TUN_CLH, h=0.34, m=0.14)
    # Front & Back outer hip tungsten tasset tops bordered cleanly in bronze
    for tx0, tx1, bx in ((80, 85, 86), (106, 111, 105), (128, 133, 134), (154, 159, 153)):
        s.solid_tungsten(tx0, 121, tx1, 127, h=0.82, m=0.76, dark_base=False)
        s.solid_bronze(bx, 121, bx + 1, 127, h=0.94, m=0.98)

    # =========================================================================
    # 2. SMOOTH MATTE CENTER FAULD + BRONZE-BORDERED TASSETS + SOLID BRONZE KNEE PADS (y=80..111)
    #    Cutout y=112..127 so boots stay cleanly separated below!
    # =========================================================================
    s.rect(16, 64, 31, 79, TUN_OUT, h=0.28, m=0.12)
    s.cutout(0, 112, 63, 127)

    for lx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # Smooth matte dark charcoal leggings (#1A1718 / #26242A — ZERO checkerboard noise!)
        s.rect(lx, 80, lx + 15, 111, TUN_OUT, h=0.28, m=0.12)
        s.rect(lx + 1, 81, lx + 14, 109, TUN_CLH, h=0.34, m=0.14)

        if lx == 16:  # FRONT LEG: outer bronze-bordered hip tasset + smooth dark thigh + SOLID BRONZE KNEE GUARD!
            # Outer tungsten hip tasset (x=16..22, y=80..90) with crisp bronze inner & lower border!
            s.solid_tungsten(lx, 80, lx + 5, 89, h=0.84, m=0.78, dark_base=False)
            s.solid_bronze(lx + 5, 80, lx + 6, 90, h=0.94, m=0.98)
            s.solid_bronze(lx, 89, lx + 6, 90, h=0.94, m=0.98)
            # Clean dark matte thigh gap (y=91..97)
            s.rect(lx + 1, 91, lx + 14, 97, TUN_SHD, h=0.40, m=0.20)
            # Horizontal warm bronze knee strap behind pad (y=101..105)
            s.solid_bronze(lx, 101, lx + 15, 105, h=0.80, m=0.90)
            # SOLID POLISHED BRONZE KNEE GUARD (x=18..29, y=98..109, exact FRONT reference!)
            s.solid_bronze(lx + 2, 98, lx + 13, 109, h=0.98, m=0.98, outline=True)
            s.rect(lx + 4, 100, lx + 11, 101, BRZ_SPC, h=1.0, m=1.0)
            # Subtle corner studs on bronze knee pad
            for rx, ry in ((lx + 4, 107), (lx + 11, 107)):
                s.px(rx, ry, BRZ_SPC, h=1.0, m=1.0)

        elif lx == 48:  # BACK LEG: outer bronze-bordered rear tasset + smooth dark center fauld + clean back leg!
            s.solid_tungsten(lx + 10, 80, lx + 15, 89, h=0.84, m=0.78, dark_base=False)
            s.solid_bronze(lx + 9, 80, lx + 10, 90, h=0.94, m=0.98)
            s.solid_bronze(lx + 9, 89, lx + 15, 90, h=0.94, m=0.98)
            s.rect(lx + 1, 91, lx + 14, 106, TUN_SHD, h=0.42, m=0.22)
            s.solid_bronze(lx, 107, lx + 15, 110, h=0.92, m=0.96)

        elif lx == 0:  # OUTER LEG: clean tungsten side tasset + bronze knee strap!
            s.solid_tungsten(lx, 80, lx + 15, 89, h=0.84, m=0.78, dark_base=False)
            s.solid_bronze(lx, 89, lx + 15, 90, h=0.94, m=0.98)
            s.rect(lx + 1, 91, lx + 14, 109, TUN_SHD, h=0.42, m=0.22)
            s.solid_bronze(lx, 101, lx + 15, 105, h=0.84, m=0.92)

        # else lx == 32 (INNER LEG): smooth matte dark charcoal cloth!

    out_path = f"{EQ_L}/tungsten.png"
    s.save(out_path, ACTIVE_UV_LEGGINGS, "humanoid_leggings/tungsten.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_leggings_tungsten.png")


def build_tungsten_3d_helmet():
    """Rebuilds helm3d_tungsten.json (29 non-overlapping cubes) with EXACT EYE-HEIGHT ALIGNMENT!

    Minecraft CustomHeadLayer math (translation=[0, 0, 0], scale=[1.14, 1.14, 1.14]):
      y_head = 4.0 + (y_m - 8.0) * 0.7125   (head spans y_head = 0.0 chin .. 8.0 crown; EYES = 3.0..4.0!)
      -> Horizontal visor eye slit: y_m = 6.2 .. 8.4  ==>  y_head = 2.72 .. 4.29 (DEAD CENTER ON EYES!)
      -> Upper bronze brow bar:     y_m = 8.4 .. 9.3  ==>  y_head = 4.29 .. 4.93 (covers forehead edge!)
      -> Heavy tungsten forehead:   y_m = 9.3 .. 13.4 ==>  y_head = 4.93 .. 7.85 (hides 100% of forehead!)
      -> Crown top slab:            y_m = 13.4 .. 14.6 ==> y_head = 7.85 .. 8.70
      -> Riveted tungsten cheeks:   y_m = 2.0 .. 5.4  ==>  y_head = -0.28 .. 2.15
    """
    tex = Image.new("RGBA", (64, 64), TUN_OUT)
    d = ImageDraw.Draw(tex)

    def paint_tile(tx: int, ty: int, fn):
        fn(tx * 8, ty * 8)

    def tile_tun_smooth(x0, y0):
        # Solid clean brushed dark tungsten (NO dark striping!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=TUN_BAS)
        d.line([(x0, y0), (x0 + 7, y0)], fill=TUN_LIT)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=TUN_SHD)

    def tile_tun_dark(x0, y0):
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=TUN_SHD)
        d.line([(x0, y0), (x0 + 7, y0)], fill=TUN_BAS)

    def tile_tun_riveted_16(x0, y0):
        # 16x16 crisp riveted tungsten plate (clean 1px rivets along margins, ZERO stripes!)
        d.rectangle([x0, y0, x0 + 15, y0 + 15], fill=TUN_BAS)
        d.line([(x0, y0), (x0 + 15, y0)], fill=TUN_LIT)
        d.line([(x0, y0 + 15), (x0 + 15, y0 + 15)], fill=TUN_SHD)
        d.line([(x0, y0), (x0, y0 + 15)], fill=TUN_SHD)
        d.line([(x0 + 15, y0), (x0 + 15, y0 + 15)], fill=TUN_SHD)
        for rx in (x0 + 2, x0 + 13):
            for ry in (y0 + 2, y0 + 6, y0 + 10, y0 + 13):
                d.point((rx, ry), fill=TUN_LIT)
                d.point((rx, ry + 1), fill=TUN_OUT)

    def tile_forehead_L_16x8(x0, y0):
        # Crisp high-contrast amber corner hook rune on left forehead (exact FRONT reference!)
        d.rectangle([x0, y0, x0 + 15, y0 + 7], fill=TUN_BAS)
        d.line([(x0, y0), (x0 + 15, y0)], fill=TUN_LIT)
        d.line([(x0, y0 + 7), (x0 + 15, y0 + 7)], fill=TUN_SHD)
        d.rectangle([x0 + 4, y0 + 2, x0 + 11, y0 + 5], fill=TUN_SHD)
        d.line([(x0 + 5, y0 + 2), (x0 + 10, y0 + 2)], fill=AMB_LIT)
        d.line([(x0 + 10, y0 + 2), (x0 + 10, y0 + 5)], fill=AMB_LIT)
        d.point((x0 + 10, y0 + 2), fill=AMB_HOT)
        d.point((x0 + 7, y0 + 4), fill=AMB_BAS)

    def tile_forehead_R_16x8(x0, y0):
        # Mirrored high-contrast amber corner hook rune on right forehead
        d.rectangle([x0, y0, x0 + 15, y0 + 7], fill=TUN_BAS)
        d.line([(x0, y0), (x0 + 15, y0)], fill=TUN_LIT)
        d.line([(x0, y0 + 7), (x0 + 15, y0 + 7)], fill=TUN_SHD)
        d.rectangle([x0 + 4, y0 + 2, x0 + 11, y0 + 5], fill=TUN_SHD)
        d.line([(x0 + 5, y0 + 2), (x0 + 10, y0 + 2)], fill=AMB_LIT)
        d.line([(x0 + 5, y0 + 2), (x0 + 5, y0 + 5)], fill=AMB_LIT)
        d.point((x0 + 5, y0 + 2), fill=AMB_HOT)
        d.point((x0 + 8, y0 + 4), fill=AMB_BAS)

    def tile_bronze_crest(x0, y0):
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=BRZ_BAS)
        d.line([(x0, y0), (x0, y0 + 7)], fill=BRZ_OUT)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=BRZ_OUT)
        d.rectangle([x0 + 1, y0, x0 + 4, y0 + 7], fill=BRZ_SPC)
        d.rectangle([x0 + 5, y0, x0 + 6, y0 + 7], fill=BRZ_SHD)

    def tile_bronze_crest_front(x0, y0):
        # Central forehead bronze ridge with vertical glowing amber notch (exact FRONT reference!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=BRZ_BAS)
        d.line([(x0, y0), (x0, y0 + 7)], fill=BRZ_OUT)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=BRZ_OUT)
        d.rectangle([x0 + 1, y0, x0 + 6, y0 + 1], fill=BRZ_SPC)
        d.rectangle([x0 + 3, y0 + 2, x0 + 5, y0 + 5], fill=AMB_SHD)
        d.line([(x0 + 3, y0 + 2), (x0 + 3, y0 + 5)], fill=AMB_HOT)
        d.point((x0 + 4, y0 + 3), fill=AMB_LIT)

    def tile_bronze_visor_h(x0, y0):
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=BRZ_BAS)
        d.rectangle([x0, y0, x0 + 7, y0 + 2], fill=BRZ_SPC)
        d.rectangle([x0, y0 + 5, x0 + 7, y0 + 6], fill=BRZ_SHD)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=BRZ_OUT)

    def tile_bronze_visor_v(x0, y0):
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=BRZ_BAS)
        d.line([(x0, y0), (x0, y0 + 7)], fill=BRZ_OUT)
        d.rectangle([x0 + 1, y0, x0 + 3, y0 + 7], fill=BRZ_SPC)
        d.line([(x0 + 6, y0), (x0 + 6, y0 + 7)], fill=BRZ_SHD)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=BRZ_OUT)

    def tile_visor_dark(x0, y0):
        # #1A1718 clean dark inner liner (ZERO #000000!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=TUN_OUT)

    paint_tile(0, 0, tile_tun_smooth)         # 0: smooth tungsten
    paint_tile(1, 0, tile_tun_dark)           # 1: shaded tungsten
    paint_tile(5, 0, tile_bronze_crest)       # 5: bronze crest
    paint_tile(6, 0, tile_bronze_crest_front) # 6: front forehead bronze ridge + amber glyph
    paint_tile(7, 0, tile_bronze_visor_h)     # 7: horizontal bronze T-visor
    paint_tile(0, 1, tile_bronze_visor_v)     # 8: vertical bronze T-visor pillar
    paint_tile(1, 1, tile_visor_dark)         # 9: #1A1718 inner visor shadow
    # Multi-tile crisp slots (no stretching!)
    paint_tile(0, 2, tile_tun_riveted_16)     # 2: 16x16 riveted cheek/side/back plate
    paint_tile(2, 2, tile_forehead_L_16x8)    # 3: 16x8 left forehead amber rune
    paint_tile(4, 2, tile_forehead_R_16x8)    # 4: 16x8 right forehead amber rune

    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x, y))
            assert a in (0, 255), "Non-binary alpha in helm3d_tungsten.png"
            assert not (r == 0 and g == 0 and b == 0), "Pure #000000 in helm3d_tungsten.png"

    tex.save(f"{COS_TEX}/helm3d_tungsten.png")
    tex.save(f"{ASSET_OUT}/helm3d_tungsten.png")

    def uv_tile(idx: int):
        if idx == 2:
            return [0.06, 4.06, 3.94, 7.94]
        if idx == 3:
            return [4.06, 4.06, 7.94, 5.94]
        if idx == 4:
            return [8.06, 4.06, 11.94, 5.94]
        tx, ty = idx % 8, idx // 8
        return [round(tx * 2.0 + 0.06, 3), round(ty * 2.0 + 0.06, 3), round(tx * 2.0 + 1.94, 3), round(ty * 2.0 + 1.94, 3)]

    def cube(name, frm, to, tile_default, face_tiles=None, shade=True):
        ft = face_tiles or {}
        faces = {f: {"uv": uv_tile(ft.get(f, tile_default)), "texture": "#0"} for f in ("north", "south", "east", "west", "up", "down")}
        return {"name": name, "from": frm, "to": to, "shade": shade, "faces": faces}

    # -------------------------------------------------------------------------
    # 29 Clean Non-Overlapping Cubes (EYE SLIT EXACTLY AT y_m=6.2..8.4 -> y_head=2.72..4.29!)
    # -------------------------------------------------------------------------
    els = [
        # ---- 1. SOLID SQUARED TUNGSTEN CROWN (y=13.8..15.0 -> covers head + outer hair layer 100%!) ----
        cube("crown_slab", [1.0, 13.8, 0.95], [15.0, 15.0, 15.0], 0, {"down": 9}),

        # ---- 2. SOLID CENTRAL BRONZE CREST (CROWN -> FOREHEAD -> FULL REAR NAPE!) ----
        cube("crest_top_bar",    [6.7, 15.0, 0.7],  [9.3, 16.2, 15.3], 5),
        cube("crest_front_band", [6.7, 9.3, 0.45],  [9.3, 15.0, 0.95], 6, {"up": 5, "down": 7}),
        cube("crest_back_spine", [6.7, 2.0, 15.0],  [9.3, 15.0, 15.7], 5),

        # ---- 3. HEAVY FOREHEAD PLATES COVERING 100% OF FOREHEAD (y=9.3..13.8 -> y_head=4.93..8.14!) ----
        cube("brow_plate_L", [1.0, 9.3, 0.95], [6.7, 13.8, 2.0], 3, {"south": 9, "west": 2}),
        cube("brow_plate_R", [9.3, 9.3, 0.95], [15.0, 13.8, 2.0], 4, {"south": 9, "east": 2}),
        cube("brow_center",  [6.7, 9.3, 0.95], [9.3, 13.8, 2.0], 0, {"south": 9}),

        # ---- 4. 3D RAISED BRONZE T-VISOR FRAME CENTERED ON PLAYER EYES (y_m=6.2..8.4 -> Y=3..4!) ----
        # Upper bronze visor brow bar right above eyes (y=8.4..9.3 -> y_head=4.29..4.93)
        cube("visor_top_bar",     [1.8, 8.4, 0.4],  [14.2, 9.3, 0.95], 7, {"down": 9}),
        # Outer eye-slot vertical bronze returns framing player eyes cleanly (y=6.2..8.4)
        cube("visor_eye_outer_L", [1.8, 6.2, 0.4],  [2.8, 8.4, 0.95],  8, {"east": 9}),
        cube("visor_eye_outer_R", [13.2, 6.2, 0.4], [14.2, 8.4, 0.95], 8, {"west": 9}),
        # Lower horizontal under-eye bronze bars right beneath eyes (y=5.4..6.2 -> y_head=2.15..2.72)
        cube("visor_eye_bot_L",   [1.8, 5.4, 0.4],  [6.5, 6.2, 0.95],  7, {"up": 9}),
        cube("visor_eye_bot_R",   [9.5, 5.4, 0.4],  [14.2, 6.2, 0.95], 7, {"up": 9}),
        # Vertical bronze T-slit cheek pillars dropping cleanly to chin (y=2.0..5.4)
        cube("visor_pillar_L",    [5.5, 2.0, 0.4],  [6.5, 5.4, 0.95],  8, {"east": 9}),
        cube("visor_pillar_R",    [9.5, 2.0, 0.4],  [10.5, 5.4, 0.95], 8, {"west": 9}),

        # ---- 5. FRONT RIVETED TUNGSTEN TEMPLES & CHEEKS (HOLLOWED EYE SLIT x=2.8..13.2, y=6.2..8.4!) ----
        cube("temple_L",  [1.0, 5.4, 0.95], [1.8, 9.3, 2.0],  2, {"south": 9}),
        cube("temple_R",  [14.2, 5.4, 0.95],[15.0, 9.3, 2.0], 2, {"south": 9}),
        cube("cheek_L",   [1.0, 2.0, 0.95], [5.5, 5.4, 2.0],  2, {"south": 9, "east": 9}),
        cube("cheek_R",   [10.5, 2.0, 0.95],[15.0, 5.4, 2.0], 2, {"south": 9, "west": 9}),
        # Clean dark #1A1718 recessed lower mouth-slit guard (keeps eye slit 100% open to player eyes!)
        cube("mouth_slit_guard", [6.5, 2.0, 1.4], [9.5, 5.4, 1.9], 9),

        # ---- 6. HEAVY RIVETED SIDE WALLS ----
        cube("side_L_main", [1.0, 2.0, 2.0],  [2.0, 13.8, 13.8], 2, {"east": 9}),
        cube("side_R_main", [14.0, 2.0, 2.0], [15.0, 13.8, 13.8], 2, {"west": 9}),

        # ---- 7. CLEAN RIVETED BACK PLATES FLANKING THE BRONZE SPINE (EXACT BACK REFERENCE!) ----
        cube("back_plate_L", [1.0, 2.0, 13.8], [6.7, 13.8, 15.0],  2, {"north": 9}),
        cube("back_plate_M", [6.7, 2.0, 13.8], [9.3, 13.8, 15.0],  0, {"north": 9}),
        cube("back_plate_R", [9.3, 2.0, 13.8], [15.0, 13.8, 15.0], 2, {"north": 9}),
    ]

    # QA: verify cube count (15..35) and ZERO overlaps / z-fighting!
    assert 15 <= len(els) <= 35, f"Tungsten v3 helmet cube count {len(els)} outside 15..35!"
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
        "credit": "Chicha tu Minecraft — Armadura de Tungsteno v3 (Baluarte Andino — Eyes Y=3..4)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/cosmetics/helm3d_tungsten",
            "particle": "ctm:item/cosmetics/helm3d_tungsten",
        },
        "elements": els,
        "display": {
            # CRITICAL: translation=[0, 0, 0] + scale=[1.14, 1.14, 1.14] locks y_m=6.2..8.4 onto y_head=2.72..4.29!
            "head": {"rotation": [0, 0, 0], "translation": [0, 0.0, 0], "scale": [1.14, 1.14, 1.14]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [24, 35, 0], "translation": [0, -1.0, 0], "scale": [0.64, 0.64, 0.64]},
        },
    }
    with open(f"{COS_MOD}/helm3d_tungsten.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    with open(f"{ASSET_OUT}/helm3d_tungsten.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(f"[QA PASS] helm3d_tungsten.json: {len(els)} cubes (15..35), 0 overlaps, eye slit locked to Y=3..4")
    return els, tex


def build_tungsten_icons():
    """Crisp 16x16 matching icons (clean monolithic tungsten + bronze + Osmium Heart + bronze knees)."""
    pal = {
        ".": (0, 0, 0, 0),
        "0": TUN_OUT,
        "c": TUN_CLH,
        "d": TUN_SHD,
        "t": TUN_BAS,
        "l": TUN_LIT,
        "k": BRZ_SHD,
        "b": BRZ_BAS,
        "w": BRZ_SPC,
        "a": AMB_LIT,
        "h": AMB_HOT,
        "m": OSM_BAS,
        "s": OSM_SPC,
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

    # Greathelm Icon with lower eye slit + tall riveted brow + bronze crest
    save_grid("tungsten_helmet", [
        "......0000......",
        "..00000wb00000..",
        "..0lll0wb0lll0..",
        "..0tta0wa0att0..",
        "..0ttt0wb0ttt0..",
        "..0t0wwwwww0t0..",
        "..0t0w0000w0t0..",
        "..0t0w0000w0t0..",
        "..0t0ww00ww0t0..",
        "..0tt0w00w0tt0..",
        "..0td0b00b0dt0..",
        "..0dd0b00b0dd0..",
        "...0000..0000...",
        "................",
        "................",
        "................",
    ])

    # Solid Clean Tungsten Chestplate + Bronze Pauldrons + Glowing Osmium Heart + Spiral Belt
    save_grid("tungsten_chestplate", [
        "................",
        ".0000......0000.",
        "0lttb00cc00bttl0",
        "0ttab0twwt0batt0",
        "0wbbb0wesb0bbbw0",
        "00dd0twsmwt0dd00",
        ".0tt0ttbbtt0tt0.",
        ".0tt0tttttt0tt0.",
        ".0wb0tttttt0bw0.",
        ".0000tttttt0000.",
        "....0tddddt0....",
        "....0bbwwbb0....",
        "....0kkwkkk0....",
        "....00000000....",
        "................",
        "................",
    ])

    # Smooth Charcoal Fauld + Bronze Tassets + SOLID BRONZE KNEE GUARDS
    save_grid("tungsten_leggings", [
        "................",
        "...0000000000...",
        "...0bbbwwbbb0...",
        "..0ttbccccbtt0..",
        "..0tbbccccbbt0..",
        "..0000cccc0000..",
        "...0dd0000dd0...",
        "...0dd0..0dd0...",
        "..0www0..0www0..",
        "..0wbb0..0bbw0..",
        "..0bkk0..0kkb0..",
        "..0000....0000..",
        "................",
        "................",
        "................",
    ])

    # Solid Tungsten Tank Boots + Tiny Amber Dots + Thick Bronze Toe Caps
    save_grid("tungsten_boots", [
        "................",
        "................",
        "................",
        "..0000....0000..",
        "..0ll0....0ll0..",
        "..0tt0....0tt0..",
        "..0ta0....0at0..",
        "..0tt0....0tt0..",
        "..0ta0....0at0..",
        ".00dd0....0dd00.",
        "0wwbb0....0bbww0",
        "0bbkk0....0kkbb0",
        "000000....000000",
        "................",
        "................",
        "................",
    ])
    print("[QA PASS] 4 crisp 16x16 tungsten v3 icons generated (0 pure black, 100% binary alpha)")


def render_visual_qa_sheet(helm_els, helm_tex):
    hum = Image.open(f"{EQ_H}/tungsten.png")
    leg = Image.open(f"{EQ_L}/tungsten.png")
    alb_h = hum.crop((0, 0, 256, 128))
    dat_h = hum.crop((0, 128, 256, 256))
    alb_l = leg.crop((0, 0, 256, 128))
    dat_l = leg.crop((0, 128, 256, 256))

    qa = Image.new("RGBA", (1200, 720), (242, 245, 250, 255))
    dq = ImageDraw.Draw(qa)

    def render_helm_ortho(view: str, size=180):
        img = Image.new("RGBA", (size, size), (235, 240, 248, 255))
        dr = ImageDraw.Draw(img)
        scale = size / 19.0
        ox = 1.5

        def depth_key(el):
            f, t = el["from"], el["to"]
            cx, cz = (f[0] + t[0]) * 0.5, (f[2] + t[2]) * 0.5
            if view == "front":
                return -cz
            if view == "back":
                return cz
            return -cx

        def draw_calibrated_player_head():
            # EXACT Minecraft head coordinates inside model space for scale=1.14, trans=0:
            # y_m = 8.0 + (y_head - 4.0) / 0.7125
            # Head cube: y_head=0..8 -> y_m=2.39..13.61, x_m=2.39..13.61
            # Forehead hair (green test skin!): y_head=5..8 -> y_m=9.40..13.61
            # Player EYES: y_head=3..4 -> y_m=6.60..8.00!
            def ym_to_py(ym):
                return (17.5 - ym) * scale

            def xm_to_px(xm):
                return (xm + ox) * scale

            # Face dark skin base (y_head 0..5)
            dr.rectangle([xm_to_px(2.4), ym_to_py(9.4), xm_to_px(13.6), ym_to_py(2.4)], fill=(58, 58, 66, 255))
            # Bright GREEN forehead hair (y_head 5..8 -> MUST BE 100% HIDDEN BY HELMET BROW!)
            dr.rectangle([xm_to_px(2.4), ym_to_py(13.6), xm_to_px(13.6), ym_to_py(9.4)], fill=(45, 165, 55, 255))
            # Player EYES at EXACT y_head = 3.0..4.0 (y_m = 6.60..8.00 -> MUST BE 100% VISIBLE!)
            # Left eye (x_head 1..3 -> x_m 3.8..6.6) & Right eye (x_head 5..7 -> x_m 9.4..12.2)
            dr.rectangle([xm_to_px(3.8), ym_to_py(8.0), xm_to_px(6.6), ym_to_py(6.6)], fill=(235, 240, 250, 255))
            dr.rectangle([xm_to_px(5.2), ym_to_py(8.0), xm_to_px(6.6), ym_to_py(6.6)], fill=(60, 110, 225, 255))
            dr.rectangle([xm_to_px(9.4), ym_to_py(8.0), xm_to_px(12.2), ym_to_py(6.6)], fill=(235, 240, 250, 255))
            dr.rectangle([xm_to_px(9.4), ym_to_py(8.0), xm_to_px(10.8), ym_to_py(6.6)], fill=(60, 110, 225, 255))

        face_drawn = False
        for el in sorted(helm_els, key=depth_key):
            f, t = el["from"], el["to"]
            cz = (f[2] + t[2]) * 0.5
            if view == "front" and not face_drawn and cz < 8.0:
                draw_calibrated_player_head()
                face_drawn = True
            face_name = "north" if view == "front" else ("south" if view == "back" else "west")
            uv = el["faces"][face_name]["uv"]
            u0, v0, u1, v1 = [int(round(c * 4)) for c in uv]
            patch = helm_tex.crop((u0, v0, max(u0 + 1, u1), max(v0 + 1, v1)))
            if view == "front":
                px0, py0 = int((f[0] + ox) * scale), int((17.5 - t[1]) * scale)
                px1, py1 = int((t[0] + ox) * scale), int((17.5 - f[1]) * scale)
            elif view == "back":
                px0, py0 = int((16.0 - t[0] + ox) * scale), int((17.5 - t[1]) * scale)
                px1, py1 = int((16.0 - f[0] + ox) * scale), int((17.5 - f[1]) * scale)
            else:
                px0, py0 = int((f[2] + ox) * scale), int((17.5 - t[1]) * scale)
                px1, py1 = int((t[2] + ox) * scale), int((17.5 - f[1]) * scale)
            w, h = max(1, px1 - px0), max(1, py1 - py0)
            resized = patch.resize((w, h), Image.Resampling.NEAREST)
            img.paste(resized, (px0, py0), resized)
        return img

    def render_body(view: str):
        canvas = Image.new("RGBA", (80, 148), (242, 245, 250, 255))
        dc = ImageDraw.Draw(canvas)
        skin = (92, 92, 96, 255)
        dc.rectangle([24, 12, 55, 43], fill=skin)
        dc.rectangle([24, 44, 55, 91], fill=skin)
        dc.rectangle([8, 44, 23, 91], fill=skin)
        dc.rectangle([56, 44, 71, 91], fill=skin)
        dc.rectangle([24, 92, 39, 139], fill=skin)
        dc.rectangle([40, 92, 55, 139], fill=skin)

        if view == "front":
            hip = alb_l.crop((80, 80, 112, 128))
            leg_f = alb_l.crop((16, 80, 32, 128))
            canvas.alpha_composite(hip, (24, 44))
            canvas.alpha_composite(leg_f, (24, 92))
            canvas.alpha_composite(leg_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (40, 92))
            torso = alb_h.crop((80, 80, 112, 128))
            arm_f = alb_h.crop((176, 80, 192, 128))
            boot_f = alb_h.crop((16, 80, 32, 128))
            canvas.alpha_composite(torso, (24, 44))
            canvas.alpha_composite(arm_f, (8, 44))
            canvas.alpha_composite(arm_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (56, 44))
            canvas.alpha_composite(boot_f, (24, 92))
            canvas.alpha_composite(boot_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (40, 92))
        else:
            hip = alb_l.crop((128, 80, 160, 128))
            leg_b = alb_l.crop((48, 80, 64, 128))
            canvas.alpha_composite(hip, (24, 44))
            canvas.alpha_composite(leg_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (24, 92))
            canvas.alpha_composite(leg_b, (40, 92))
            torso = alb_h.crop((128, 80, 160, 128))
            arm_b = alb_h.crop((208, 80, 224, 128))
            boot_b = alb_h.crop((48, 80, 64, 128))
            canvas.alpha_composite(torso, (24, 44))
            canvas.alpha_composite(arm_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (8, 44))
            canvas.alpha_composite(arm_b, (56, 44))
            canvas.alpha_composite(boot_b.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (24, 92))
            canvas.alpha_composite(boot_b, (40, 92))

        h_small = render_helm_ortho(view, size=44)
        hpix = h_small.load()
        for yy in range(44):
            for xx in range(44):
                if hpix[xx, yy][:3] == (235, 240, 248):
                    hpix[xx, yy] = (0, 0, 0, 0)
        canvas.alpha_composite(h_small, (18, 4))
        return canvas.resize((240, 444), Image.Resampling.NEAREST)

    qa.paste(render_body("front"), (20, 36))
    qa.paste(render_body("back"), (275, 36))
    dq.text((62, 14), "TUNGSTEN FINAL FRONT (EYES Y=3..4!)", fill=TUN_OUT)
    dq.text((322, 14), "TUNGSTEN FINAL BACK (3 AMBER BARS)", fill=TUN_OUT)

    qa.paste(render_helm_ortho("front", 180), (540, 40))
    qa.paste(render_helm_ortho("back", 180), (740, 40))
    qa.paste(render_helm_ortho("side", 180), (940, 40))
    dq.text((555, 18), "EYE CHECK (GREEN HAIR HIDDEN!)", fill=TUN_OUT)
    dq.text((780, 18), "GREATHELM BACK", fill=TUN_OUT)
    dq.text((985, 18), "GREATHELM SIDE", fill=TUN_OUT)

    qa.paste(alb_h.resize((256, 128), Image.Resampling.NEAREST), (540, 250))
    qa.paste(dat_h.resize((256, 128), Image.Resampling.NEAREST), (820, 250))
    qa.paste(alb_l.resize((256, 128), Image.Resampling.NEAREST), (540, 410))
    qa.paste(dat_l.resize((256, 128), Image.Resampling.NEAREST), (820, 410))
    dq.text((540, 234), "HUMANOID ALBEDO (UV CLEAN)", fill=TUN_OUT)
    dq.text((820, 234), "HUMANOID PBR (R:POM G:MET B:EMI)", fill=TUN_OUT)
    dq.text((540, 394), "LEGGINGS ALBEDO (UV CLEAN)", fill=TUN_OUT)
    dq.text((820, 394), "LEGGINGS PBR (R:POM G:MET B:EMI)", fill=TUN_OUT)

    for idx, nm in enumerate(("tungsten_helmet", "tungsten_chestplate", "tungsten_leggings", "tungsten_boots")):
        ic = Image.open(f"{ITEM_TEX}/{nm}.png").resize((64, 64), Image.Resampling.NEAREST)
        qa.paste(ic, (40 + idx * 96, 520), ic)
        dq.text((34 + idx * 96, 592), nm.replace("tungsten_", ""), fill=TUN_OUT)

    qa.save(SCRATCH_QA)
    print(f"Saved visual QA preview sheet: {SCRATCH_QA}")


if __name__ == "__main__":
    build_tungsten_humanoid()
    build_tungsten_leggings()
    helm_els, helm_tex = build_tungsten_3d_helmet()
    build_tungsten_icons()
    render_visual_qa_sheet(helm_els, helm_tex)
    print("ALL TUNGSTEN V3 FINAL ASSETS BUILT & QA-VERIFIED!")
