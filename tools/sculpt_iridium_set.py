#!/usr/bin/env python3
"""Majestic v4 Redesign — Armadura Reliquia de Iridio / Platino (Tier 3 Reliquia — Paladín Andino).

Faithful to assets-source/06_ARMADURAS_CLASES/set_reliquia_iridio/reference_full.png while
maximizing every internal rendering feature of Chicha tu Minecraft (Paper 26.3 / CraftEngine 26.11):
  1. cosmetics/helm3d_iridium.json + 64x64 helm3d_iridium.png (+ LabPBR _n.png / _s.png)
     - 39 clean Blockbench-compatible Java Block/Item elements (<= 45 FPS cap)
     - Valid discrete rotations (-45, -22.5, 0, 22.5, 45) on a single axis per element
     - weapon_3d.glsl Core Shader tintindex binding:
         * tintindex 0 -> matId 1.0 (Sculpted PBR Metal: Blinn-Phong + Fresnel rim)
         * tintindex 1 -> matId 2.0 (Emissive Arcane Gem: full-bright violet-cyan sparkle)
         * untinted    -> matId 0.0 (Matte abyssal interior cowl shadow)
     - Sculpted beveled paladin hood + dorsal golden ridge + angled draped rear fold
     - Imperial Inca 3-peak golden V-diadem crown + protruding faceted Iridium crystal
     - Sweeping 3-tier feathered Valkyrie/Condor temple wings (platinum + gold edge) + temple orbs
  2. humanoid/iridium.png & humanoid_leggings/iridium.png (256x256 split PBR/POM sheets)
     - High-contrast 6-step pearlescent platinum-silver ramp (NO flat plastic white!)
     - Iconic Inca Sun (Inti) octagonal gold medallion + 8 rays + violet-cyan Iridium core
     - Symmetrical Andean step-fret (greca) gold inlays + 3 overlapping abdominal fauld plates
     - Sweeping layered golden back wings with deep feather grooves + vertical spine crystal
     - Layered 2-tier feathered pauldrons, ribbed abyssal sleeves, peaked elbow/wrist cuffs
     - Imperial tabards (front & back), sculpted hip tassets, winged knee-guards & ornate greaves
     - Compiled into LabPBR 1.3 _n.png + _s.png via tools/build_shader_pbr_assets.py
  3. Refreshed 16x16 inventory icons matching v4 palette & details
  4. Automatic QA validator + multi-angle 3D diagnostic preview sheet (with proper rotation projection!)
"""
import json
import math
import os
from pathlib import Path
from PIL import Image, ImageDraw

REPO_ROOT = Path(__file__).resolve().parent.parent
CE_RP = str(REPO_ROOT / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm")
EQ_H = f"{CE_RP}/textures/entity/equipment/humanoid"
EQ_L = f"{CE_RP}/textures/entity/equipment/humanoid_leggings"
ITEM_TEX = f"{CE_RP}/textures/item"
COS_TEX = f"{CE_RP}/textures/item/cosmetics"
COS_MOD = f"{CE_RP}/models/item/cosmetics"
ASSET_OUT = str(REPO_ROOT / "assets-source/06_ARMADURAS_CLASES/set_reliquia_iridio")
SCRATCH_QA = "/tmp/iridium_v4_qa.png"

for d in (EQ_H, EQ_L, ITEM_TEX, COS_TEX, COS_MOD, ASSET_OUT, os.path.dirname(SCRATCH_QA)):
    os.makedirs(d, exist_ok=True)

# =============================================================================
# v4 HIGH-CONTRAST OFFICIAL PALETTE — ZERO #000000 PURE BLACK, 100% BINARY ALPHA
# =============================================================================
# 6-step Pearlescent Platinum-Silver (strong tonal curvature so plates read as real forged metal!)
PLT_SPC = (255, 254, 248, 255)  # #FFFEF8 warm specular rim / peak highlight
PLT_BRI = (242, 239, 252, 255)  # #F2EFFC luminous primary face
PLT_MID = (214, 208, 234, 255)  # #D6D0EA cool lavender-silver midtone
PLT_SHD = (176, 168, 204, 255)  # #B0A8CC crisp cool-violet bevel shadow
PLT_DEP = (132, 122, 166, 255)  # #847AA6 recessed plate seam / lower curvature
PLT_OUT = (86, 74, 120, 255)    # #564A78 refined metallic separation contour

# 5-step Inca Solar Gold (warm rich bronze-gold shadows + bright solar ridge)
GLD_SPC = (255, 246, 178, 255)  # #FFF6B2 bright solar highlight
GLD_BRI = (249, 218, 102, 255)  # #F9DA66 radiant gold upper bevel
GLD_BAS = (232, 184, 58, 255)   # #E8B83A rich Inca solar gold
GLD_SHD = (182, 128, 30, 255)   # #B6801E warm antique gold shadow
GLD_OUT = (118, 76, 18, 255)    # #764C12 deep carved bronze groove

# 4-step Matte Abyssal Violet Cloth (rich sub-armor contrast, metallic < 0.30)
ABY_OUT = (34, 22, 52, 255)     # #221634 deepest cowl/shadow violet
ABY_BAS = (46, 31, 70, 255)     # #2E1F46 primary matte cloth
ABY_MID = (64, 44, 96, 255)     # #402C60 woven fold highlight
ABY_LIT = (88, 62, 128, 255)    # #583E80 ribbed edge / soft specular cloth

# 6-step Glowing Violet-Cyan Iridium Crystal (strictly for gems/crystals!)
IRD_OUT = (72, 48, 108, 255)    # #48306C deep gem rim
IRD_SHD = (104, 72, 152, 255)   # #684898 lower dark facet
IRD_BAS = (152, 118, 214, 255)  # #9876D6 primary violet core
IRD_BRI = (196, 162, 248, 255)  # #C4A2F8 bright luminescent violet facet
IRD_CYN = (162, 224, 255, 255)  # #A2E0FF prismatic cyan glint
IRD_SPC = (255, 253, 244, 255)  # #FFFDF4 pure specular crystal spark

# Exact active Minecraft 26.3 Humanoid UV islands scaled 4x (256x128 top half)
ACTIVE_UV_HUMANOID = [
    (80, 64, 111, 79),    # Torso Top (Torso Bottom omitted -> clean waist edge!)
    (64, 80, 159, 127),   # Torso Right, Front, Left, Back
    (176, 64, 191, 79),   # Arm Top (Arm Bottom omitted -> clean wrist cuff!)
    (160, 80, 223, 127),  # Arm Outer, Front, Inner, Back
    (32, 64, 47, 79),     # Boot Sole Bottom
    (0, 80, 63, 127),     # Boot Outer, Front, Inner, Back
]

ACTIVE_UV_LEGGINGS = [
    (64, 80, 159, 127),   # Waist / Hip lower torso
    (16, 64, 31, 79),     # Leg Top
    (0, 80, 63, 127),     # Leg Outer, Front, Inner, Back
]

VALID_ROT_ANGLES = {-45, -45.0, -22.5, 0, 0.0, 22.5, 45, 45.0}


def clamp_int(val: float, lo: int = 0, hi: int = 255) -> int:
    return max(lo, min(hi, int(round(val))))


def write_labpbr_maps(alb: Image.Image, dat: Image.Image, n_path: str, s_path: str, is_platinum_default=True):
    """Generates LabPBR 1.3 normal (_n.png) and specular/emissive (_s.png) maps from albedo + R:H G:M B:E buffer."""
    w, h_img = alb.size
    alb_px = alb.load()
    dat_px = dat.load()
    norm_img = Image.new("RGBA", (w, h_img), (128, 128, 255, 255))
    spec_img = Image.new("RGBA", (w, h_img), (0, 0, 0, 255))
    norm_px = norm_img.load()
    spec_px = spec_img.load()

    for y in range(h_img):
        for x in range(w):
            ar, ag, ab, aa = alb_px[x, y]
            if aa == 0:
                norm_px[x, y] = (128, 128, 255, 255)
                spec_px[x, y] = (0, 0, 0, 255)
                continue
            dh, dm, de, _ = dat_px[x, y]

            def sample_h(sx: int, sy: int) -> float:
                if 0 <= sx < w and 0 <= sy < h_img and alb_px[sx, sy][3] > 0:
                    return dat_px[sx, sy][0] / 255.0
                return dh / 255.0

            dx = (sample_h(x - 1, y) - sample_h(x + 1, y)) * 2.2
            dy = (sample_h(x, y - 1) - sample_h(x, y + 1)) * 2.2
            inv_len = 1.0 / math.sqrt(dx * dx + dy * dy + 1.0)
            nr = clamp_int((dx * inv_len * 0.5 + 0.5) * 255.0)
            ng = clamp_int((dy * inv_len * 0.5 + 0.5) * 255.0)
            nb = clamp_int(190.0 + (dh / 255.0) * 65.0)  # AO
            na = max(1, dh)  # height
            norm_px[x, y] = (nr, ng, nb, na)

            if de > 20:
                smoothness = clamp_int(215.0 + (de / 255.0) * 30.0, 215, 245)
                f0 = 195  # Amethyst-iridium crystal reflectance
                porosity = 85  # LabPBR 1.3 crystalline subsurface scattering
                emissive = clamp_int((de / 255.0) * 254.0, 1, 254)
            else:
                smoothness = clamp_int(45.0 + (dm / 255.0) * 195.0, 0, 245)
                if dm >= 115:
                    if ar > ab + 35 and ag > ab + 15:
                        f0 = 231  # Inca Solar Gold
                    elif is_platinum_default:
                        f0 = 236  # Platinum
                    else:
                        f0 = 230
                else:
                    f0 = clamp_int(10.0 + (dm / 255.0) * 60.0, 0, 229)
                porosity = 0
                emissive = 255  # LabPBR 1.3: 255 = NO emission
            spec_px[x, y] = (smoothness, f0, porosity, emissive)

    norm_img.save(n_path)
    spec_img.save(s_path)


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
            self.dat.putpixel((ix, iy), (clamp_int(h * 255), clamp_int(m * 255), clamp_int(e * 255), 255))

    def rect(self, x0, y0, x1, y1, col, h=0.70, m=0.92, e=0.0):
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        hv, mv, ev = clamp_int(h * 255), clamp_int(m * 255), clamp_int(e * 255)
        self.da.rectangle([ix0, iy0, ix1, iy1], fill=col)
        self.dd.rectangle([ix0, iy0, ix1, iy1], fill=(hv, mv, ev, 255))

    def cutout(self, x0, y0, x1, y1):
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        self.da.rectangle([ix0, iy0, ix1, iy1], fill=(0, 0, 0, 0))
        self.dd.rectangle([ix0, iy0, ix1, iy1], fill=(0, 0, 0, 255))

    def sculpted_platinum(self, x0, y0, x1, y1, h=0.76, m=0.94, center_ridge=False, top_bright=True):
        """High-contrast pearlescent platinum plate with smooth tonal ramp & recessed bevel shadow."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        w, ht = ix1 - ix0 + 1, iy1 - iy0 + 1
        cx = (ix0 + ix1) * 0.5
        for y in range(iy0, iy1 + 1):
            ty = (y - iy0) / max(1, ht - 1)
            for x in range(ix0, ix1 + 1):
                tx = (x - ix0) / max(1, w - 1)
                dist_edge = min(x - ix0, ix1 - x, y - iy0, iy1 - y)
                if dist_edge == 0 and w >= 4 and ht >= 4:
                    if y == iy0 or x == ix0:
                        self.px(x, y, PLT_SPC, h=min(1.0, h + 0.08), m=min(1.0, m + 0.04))
                    elif y == iy1:
                        self.px(x, y, PLT_DEP, h=max(0.32, h - 0.22), m=m)
                    else:
                        self.px(x, y, PLT_SHD, h=max(0.40, h - 0.14), m=m)
                    continue
                if center_ridge:
                    rd = abs(x - cx) / max(0.5, w * 0.5)
                    if rd < 0.16:
                        self.px(x, y, PLT_SPC if ty < 0.7 else PLT_BRI, h=min(1.0, h + 0.12), m=min(1.0, m + 0.04))
                    elif rd < 0.45:
                        self.px(x, y, PLT_BRI if ty < 0.6 else PLT_MID, h=min(1.0, h + 0.04), m=m)
                    elif rd < 0.78:
                        self.px(x, y, PLT_MID if ty < 0.65 else PLT_SHD, h=max(0.42, h - 0.08), m=m)
                    else:
                        self.px(x, y, PLT_SHD if ty < 0.75 else PLT_DEP, h=max(0.34, h - 0.16), m=m)
                else:
                    light = (1.0 - ty) * (0.72 if top_bright else 0.45) + (1.0 - abs(tx - 0.42) * 1.1) * 0.32
                    if light > 0.76:
                        self.px(x, y, PLT_BRI, h=min(1.0, h + 0.05), m=m)
                    elif light > 0.48:
                        self.px(x, y, PLT_MID, h=h, m=m)
                    elif light > 0.24:
                        self.px(x, y, PLT_SHD, h=max(0.38, h - 0.10), m=m)
                    else:
                        self.px(x, y, PLT_DEP, h=max(0.30, h - 0.18), m=m)

    def clean_gold(self, x0, y0, x1, y1, h=0.94, m=0.98, warm_edge=False, vert=False):
        """Rich 5-step sculpted Inca solar gold trim with crisp top specular ridge."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        w, ht = ix1 - ix0 + 1, iy1 - iy0 + 1
        for y in range(iy0, iy1 + 1):
            for x in range(ix0, ix1 + 1):
                if vert:
                    if x == ix0:
                        self.px(x, y, GLD_SPC if w >= 3 else GLD_BRI, h=min(1.0, h + 0.05), m=1.0)
                    elif x == ix1 and w >= 2:
                        self.px(x, y, GLD_OUT if (warm_edge and w >= 3) else GLD_SHD, h=max(0.35, h - 0.14), m=m)
                    else:
                        self.px(x, y, GLD_BAS if x > ix0 + 1 else GLD_BRI, h=h, m=m)
                else:
                    if y == iy0:
                        self.px(x, y, GLD_SPC if ht >= 3 else GLD_BRI, h=min(1.0, h + 0.05), m=1.0)
                    elif y == iy1 and ht >= 2:
                        self.px(x, y, GLD_OUT if (warm_edge and ht >= 3) else GLD_SHD, h=max(0.35, h - 0.14), m=m)
                    else:
                        self.px(x, y, GLD_BRI if y == iy0 + 1 else GLD_BAS, h=h, m=m)

    def ribbed_cloth(self, x0, y0, x1, y1, base_h=0.14):
        """Rich woven matte abyssal violet sub-armor cloth (metallic < 0.25 so LabPBR keeps it matte!)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        for y in range(iy0, iy1 + 1):
            for x in range(ix0, ix1 + 1):
                stripe = ((y - iy0) % 4)
                weave = (x + y) % 2
                if stripe == 0:
                    self.px(x, y, ABY_MID if weave == 0 else ABY_LIT, h=base_h + 0.06, m=0.14)
                elif stripe == 3:
                    self.px(x, y, ABY_OUT, h=max(0.04, base_h - 0.08), m=0.06)
                else:
                    self.px(x, y, ABY_BAS if weave == 0 else ABY_MID, h=base_h, m=0.10)

    def diamond_iridium_gem(self, cx: float, cy: float, rx: float, ry: float, bezel=True, emissive_scale=1.0):
        """Glowing violet-cyan faceted Iridium diamond gem with optional sculpted Inca gold bezel."""
        x0, x1 = int(cx - rx - 3), int(cx + rx + 3)
        y0, y1 = int(cy - ry - 3), int(cy + ry + 3)
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                dx = (x - cx) / max(0.5, rx)
                dy = (y - cy) / max(0.5, ry)
                d_dia = abs(dx) + abs(dy)
                if bezel:
                    if d_dia > 1.56:
                        continue
                    if d_dia > 1.32:
                        self.px(x, y, GLD_OUT, h=0.38, m=0.60, e=0.0)
                        continue
                    if d_dia > 1.00:
                        gcol = GLD_SPC if (dx + dy < -0.25) else (GLD_BRI if (dx + dy < 0.25) else (GLD_BAS if dx + dy < 0.7 else GLD_SHD))
                        self.px(x, y, gcol, h=0.96, m=0.98, e=0.0)
                        continue
                else:
                    if d_dia > 1.04:
                        continue
                # Faceted violet-cyan interior
                if d_dia > 0.84:
                    self.px(x, y, IRD_OUT, h=0.88, m=0.76, e=0.55 * emissive_scale)
                elif dx <= 0.0 and dy <= 0.0:
                    col = IRD_SPC if d_dia < 0.36 else (IRD_CYN if d_dia < 0.62 else IRD_BRI)
                    self.px(x, y, col, h=1.0, m=0.88, e=1.0 * emissive_scale)
                elif dx > 0.0 and dy <= 0.0:
                    self.px(x, y, IRD_BRI if d_dia < 0.62 else IRD_BAS, h=0.98, m=0.85, e=0.92 * emissive_scale)
                elif dx <= 0.0 and dy > 0.0:
                    self.px(x, y, IRD_CYN if d_dia < 0.38 else IRD_BAS, h=0.96, m=0.84, e=0.90 * emissive_scale)
                else:
                    self.px(x, y, IRD_SHD if d_dia > 0.56 else IRD_BAS, h=0.92, m=0.78, e=0.76 * emissive_scale)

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
                    if db > 20:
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
        # Magic signature pixel (0,0) cleared automatically by build_shader_pbr_assets.py when converting to 256x128 LabPBR
        out.putpixel((0, 0), (19, 77, 131, 255))
        out.save(path)


def build_iridium_humanoid():
    s = ShaderSheet()

    # =========================================================================
    # 1. CHESTPLATE TORSO (Top 80..111,64..79 | Front 80..111 | Back 128..159)
    # =========================================================================
    s.sculpted_platinum(80, 64, 111, 79, h=0.78, m=0.94)
    s.clean_gold(80, 64, 83, 79, h=0.96, m=0.98, vert=True)
    s.clean_gold(108, 64, 111, 79, h=0.96, m=0.98, vert=True)
    # Andean step-fret shoulders hint
    s.px(85, 67, GLD_BAS, h=0.92, m=0.98)
    s.px(86, 67, GLD_SPC, h=0.94, m=0.98)
    s.px(106, 67, GLD_BAS, h=0.92, m=0.98)
    s.px(105, 67, GLD_SPC, h=0.94, m=0.98)
    s.cutout(91, 66, 100, 76)
    s.cutout(112, 64, 143, 79)

    # Torso SIDES: Right (64..79) & Left (112..127)
    for sx in (64, 112):
        s.ribbed_cloth(sx, 80, sx + 15, 120, base_h=0.12)
        s.sculpted_platinum(sx + 1, 80, sx + 14, 99, h=0.78, m=0.94)
        s.clean_gold(sx, 99, sx + 15, 102, h=0.94, m=0.98, warm_edge=True)
        # Side buckle strap plates
        s.sculpted_platinum(sx + 3, 106, sx + 12, 112, h=0.72, m=0.92)
        s.clean_gold(sx + 2, 105, sx + 13, 106, h=0.92, m=0.98)
        s.clean_gold(sx, 116, sx + 15, 120, h=0.94, m=0.98, warm_edge=True)
        s.cutout(sx, 121, sx + 15, 127)

    # ---- TORSO FRONT (x=80..111, y=80..127) ----
    # Matte ribbed abyssal violet ribs underneath V-tapered forged platinum breastplate
    s.ribbed_cloth(80, 80, 111, 120, base_h=0.10)
    s.cutout(80, 121, 111, 127)

    # Sculpted breastplate silhouette with real metallic curvature (center highlight -> cool lavender bevel!)
    for y in range(80, 121):
        if y <= 98:
            half = 15
        elif y <= 116:
            half = max(7, int(round(15 - (y - 98) * 0.46)))
        else:
            half = 7
        x0, x1 = 95 - half, 96 + half
        for x in range(x0, x1 + 1):
            dist_edge = min(x - x0, x1 - x)
            dx_c = abs(x - 95.5) / max(1.0, half)
            if dist_edge == 0:
                s.px(x, y, GLD_OUT if y > 102 else GLD_SHD, h=0.50, m=0.80)
            elif dist_edge == 1:
                s.px(x, y, GLD_BAS, h=0.92, m=0.98)
            elif dist_edge == 2:
                s.px(x, y, GLD_SPC if y < 106 else GLD_BRI, h=0.96, m=1.0)
            elif dist_edge == 3:
                s.px(x, y, PLT_OUT, h=0.38, m=0.72)
            else:
                # 3D sculpted chest curvature (bright pectoral crest -> cool silver rib curve)
                if y <= 102:
                    if dx_c < 0.35:
                        col, hv = PLT_SPC, 0.86
                    elif dx_c < 0.62:
                        col, hv = PLT_BRI, 0.80
                    elif dx_c < 0.82:
                        col, hv = PLT_MID, 0.70
                    else:
                        col, hv = PLT_SHD, 0.58
                    # Subtle chest lower curve groove
                    if y in (101, 102) and dx_c > 0.25:
                        col, hv = (PLT_DEP if y == 102 else PLT_SHD), 0.44
                else:
                    # Abdominal articulated plates (3 overlapping curved fauld lames!)
                    plate_phase = (y - 103) % 5
                    if plate_phase == 0:
                        col, hv = PLT_SPC if dx_c < 0.42 else PLT_BRI, 0.82
                    elif plate_phase == 4:
                        col, hv = PLT_OUT if dx_c > 0.2 else PLT_DEP, 0.32
                    elif dx_c < 0.38:
                        col, hv = PLT_BRI, 0.78
                    elif dx_c < 0.70:
                        col, hv = PLT_MID, 0.68
                    else:
                        col, hv = PLT_SHD, 0.56
                s.px(x, y, col, h=hv, m=0.94)

    # Ornate V-collar Inca gold neckline
    for dy in range(5):
        s.px(88 + dy, 80 + dy, GLD_SHD, h=0.72, m=0.92)
        s.px(89 + dy, 80 + dy, GLD_BAS, h=0.92, m=0.98)
        s.px(90 + dy, 80 + dy, GLD_SPC, h=0.98, m=1.0)
        s.px(103 - dy, 80 + dy, GLD_SHD, h=0.72, m=0.92)
        s.px(102 - dy, 80 + dy, GLD_BAS, h=0.92, m=0.98)
        s.px(101 - dy, 80 + dy, GLD_SPC, h=0.98, m=1.0)
    s.clean_gold(91, 82, 100, 84, h=0.95, m=0.98)
    s.cutout(92, 80, 99, 81)

    # Symmetrical Andean Step-Fret (Greca) gold inlays at upper pectorals (matching reference_full.png!)
    greca_l = [
        "GGGG",
        "G..G",
        "GG.G",
    ]
    for ry, row in enumerate(greca_l):
        for rx, ch in enumerate(row):
            if ch == "G":
                s.px(84 + rx, 84 + ry, GLD_SPC if ry == 0 else GLD_BAS, h=0.94, m=0.98)
                s.px(107 - rx, 84 + ry, GLD_SPC if ry == 0 else GLD_BAS, h=0.94, m=0.98)
            else:
                s.px(84 + rx, 84 + ry, PLT_DEP, h=0.40, m=0.80)
                s.px(107 - rx, 84 + ry, PLT_DEP, h=0.40, m=0.80)
    # Glowing Iridium core pips inside the upper pectoral greca centers
    for gx in (85, 86, 105, 106):
        s.px(gx, 85, IRD_CYN if gx in (85, 106) else IRD_BRI, h=0.95, m=0.88, e=0.88)

    # ICONIC INCA SUN (INTI) MEDALLION — 8 radiating golden sunbeams around glowing violet-cyan chest gem!
    # Vertical/horizontal major rays + diagonal minor rays + carved outer ring
    sun_rays = [
        (0, -7, GLD_SPC), (0, -6, GLD_BRI), (0, 6, GLD_BAS), (0, 7, GLD_OUT),
        (-7, 0, GLD_BRI), (-6, 0, GLD_SPC), (6, 0, GLD_SPC), (7, 0, GLD_SHD),
        (-5, -5, GLD_SPC), (-4, -4, GLD_BRI), (5, -5, GLD_BRI), (4, -4, GLD_BAS),
        (-5, 5, GLD_BAS), (-4, 4, GLD_SHD), (5, 5, GLD_SHD), (4, 4, GLD_OUT),
        (-8, -2, GLD_BRI), (-7, -2, GLD_BAS), (-9, -1, GLD_SPC),
        (8, -2, GLD_BRI), (7, -2, GLD_BAS), (9, -1, GLD_SPC),
        (-8, 1, GLD_BAS), (-7, 1, GLD_SHD), (8, 1, GLD_BAS), (7, 1, GLD_SHD),
    ]
    for dx, dy, col in sun_rays:
        s.px(95 + dx, 93 + dy, col, h=0.95, m=0.98)
        if dx == 0:
            s.px(96, 93 + dy, col, h=0.95, m=0.98)
    # Luminous violet-cyan Iridium energy sparks at the 4 cardinal tips of the Inti Sun medallion
    for sx, sy, scol in (
        (95, 86, IRD_CYN), (96, 86, IRD_SPC),
        (95, 99, IRD_BRI), (96, 99, IRD_CYN),
        (88, 93, IRD_CYN), (103, 93, IRD_CYN),
    ):
        s.px(sx, sy, scol, h=0.98, m=0.88, e=0.92)

    # Feathered pectoral gold wings flanking the Inti Sun medallion
    chest_wing_l = [
        "G........",
        "sG.......",
        ".sGG.....",
        ".osGG....",
        "..osGG...",
        "...oGG...",
    ]
    for ry, row in enumerate(chest_wing_l):
        for rx, ch in enumerate(row):
            for px_x in (81 + rx, 110 - rx):
                py_y = 89 + ry
                if ch == "s":
                    s.px(px_x, py_y, GLD_SPC, h=0.98, m=1.0)
                elif ch == "G":
                    s.px(px_x, py_y, GLD_BAS, h=0.94, m=0.98)
                elif ch == "o":
                    s.px(px_x, py_y, GLD_OUT, h=0.28, m=0.55)

    # Vertical Inca gold midline rib descending into the imperial belt gem
    s.clean_gold(94, 99, 97, 116, h=0.94, m=0.98, vert=True)
    s.rect(95, 100, 96, 115, GLD_SPC, h=0.98, m=1.0)
    # Subtle glowing Iridium crystal inlay pips along the vertical chest midline conduit
    for my in (103, 107, 111, 114):
        s.px(95, my, IRD_CYN if my in (103, 111) else IRD_BRI, h=0.98, m=0.88, e=0.86)
        s.px(96, my, IRD_SPC if my == 103 else IRD_BRI, h=0.98, m=0.88, e=0.86)
    # Subtle chevron accent at upper abdomen
    for i in range(4):
        s.px(93 - i, 103 + i // 2, GLD_BAS, h=0.92, m=0.98)
        s.px(98 + i, 103 + i // 2, GLD_BAS, h=0.92, m=0.98)

    # Central glowing faceted violet-cyan Iridium Inti crystal
    s.diamond_iridium_gem(95.5, 93.0, 3.6, 4.4, bezel=True)
    # Secondary belt buckle gem
    s.clean_gold(80, 117, 90, 120, h=0.94, m=0.98, warm_edge=True)
    s.clean_gold(101, 117, 111, 120, h=0.94, m=0.98, warm_edge=True)
    s.diamond_iridium_gem(95.5, 118.5, 2.8, 2.5, bezel=True)
    s.cutout(80, 121, 90, 127)
    s.cutout(101, 121, 111, 127)

    # ---- TORSO BACK (x=128..159, y=80..127) ----
    s.ribbed_cloth(128, 80, 159, 120, base_h=0.10)
    s.cutout(128, 121, 159, 127)
    s.sculpted_platinum(128, 80, 159, 117, h=0.76, m=0.94, center_ridge=True)
    # Clean scapular & lower lumbar curved seams
    s.rect(133, 104, 133, 116, PLT_OUT, h=0.38, m=0.80)
    s.rect(154, 104, 154, 116, PLT_OUT, h=0.38, m=0.80)
    s.rect(134, 104, 134, 116, PLT_SPC, h=0.84, m=0.96)
    s.rect(153, 104, 153, 116, PLT_SHD, h=0.50, m=0.88)

    # Lower gold V-chevron back plate trim (matching reference_full.png!)
    for i in range(11):
        s.px(133 + i, 104 + i // 2, GLD_OUT, h=0.35, m=0.60)
        s.px(133 + i, 103 + i // 2, GLD_BAS, h=0.94, m=0.98)
        s.px(133 + i, 102 + i // 2, GLD_SPC, h=0.98, m=1.0)
        s.px(154 - i, 104 + i // 2, GLD_OUT, h=0.35, m=0.60)
        s.px(154 - i, 103 + i // 2, GLD_BAS, h=0.94, m=0.98)
        s.px(154 - i, 102 + i // 2, GLD_SPC, h=0.98, m=1.0)

    # LARGE HIGH-RELIEF INCA GOLDEN BACK WINGS (14px per wing with sculpted feather grooves!)
    back_wing_l = [
        "G.............",
        "sGG...........",
        "ssGGG.........",
        ".osGGGG.......",
        ".ssGGGGG......",
        "..osGGGGGG....",
        "..ssGGGGGGG...",
        "...osGGGGGGG..",
        "...ssGGGGGGGG.",
        "....osGGGGGGG.",
        ".....ssGGGGGG.",
        "......osGGGGG.",
        ".......ssGGGG.",
        "........osGGG.",
        ".........sGGG.",
        ".........oGG..",
        "..........GG..",
        "..........oG..",
    ]
    for ry, row in enumerate(back_wing_l):
        for rx, ch in enumerate(row):
            for px_x in (128 + rx, 159 - rx):
                py_y = 81 + ry
                if ch == "s":
                    s.px(px_x, py_y, GLD_SPC, h=0.98, m=1.0)
                elif ch == "G":
                    s.px(px_x, py_y, GLD_BRI if ry < 6 else GLD_BAS, h=0.94, m=0.98)
                elif ch == "o":
                    s.px(px_x, py_y, GLD_OUT, h=0.22, m=0.50)
    # Recessed horizontal feather barbs
    for gy, gx0, gx1 in ((85, 129, 139), (89, 131, 140), (93, 133, 140)):
        s.rect(gx0, gy, gx1, gy, GLD_SHD, h=0.30, m=0.72)
        s.rect(287 - gx1, gy, 287 - gx0, gy, GLD_SHD, h=0.30, m=0.72)
    # Luminous violet-cyan Iridium energy veins tracing the inner feather spine of both golden back wings
    for wx_off, wy in ((2, 83), (3, 84), (4, 86), (5, 87), (6, 88), (7, 90), (8, 91), (9, 92)):
        ecol = IRD_CYN if wy % 2 == 0 else IRD_BRI
        s.px(128 + wx_off, wy, ecol, h=0.98, m=0.88, e=0.92)
        s.px(159 - wx_off, wy, ecol, h=0.98, m=0.88, e=0.92)
    # Subtle glowing Iridium wing-junction sparks flanking the dorsal reliquary
    for sy in (87, 92, 97):
        s.px(139, sy, IRD_CYN if sy == 92 else IRD_BRI, h=0.98, m=0.88, e=0.95)
        s.px(148, sy, IRD_CYN if sy == 92 else IRD_BRI, h=0.98, m=0.88, e=0.95)

    # Ornate tall vertical glowing Iridium spine crystal reliquary
    s.diamond_iridium_gem(143.5, 93.0, 3.2, 8.0, bezel=True)

    # Seamless back waist band connecting cleanly into leggings rear tabard
    s.sculpted_platinum(128, 117, 159, 120, h=0.78, m=0.94)
    s.rect(128, 117, 159, 117, GLD_BAS, h=0.92, m=0.98)
    s.rect(137, 117, 150, 120, PLT_BRI, h=0.80, m=0.14)
    s.clean_gold(136, 117, 137, 120, h=0.94, m=0.98, vert=True)
    s.clean_gold(150, 117, 151, 120, h=0.94, m=0.98, vert=True)

    # =========================================================================
    # 2. ARMS — 2-TIER FEATHERED PAULDRONS + RIBBED SLEEVES + SCULPTED GAUNTLETS
    # =========================================================================
    s.sculpted_platinum(176, 64, 191, 79, h=0.88, m=0.96, center_ridge=True)
    s.clean_gold(189, 64, 191, 79, h=0.96, m=0.98, vert=True)
    s.clean_gold(176, 64, 178, 79, h=0.96, m=0.98, vert=True)
    s.cutout(192, 64, 207, 79)
    s.cutout(160, 121, 223, 127)

    for ax in (160, 176, 192, 208):  # Outer, Front, Inner, Back
        if ax == 192:  # INNER arm
            s.sculpted_platinum(ax, 80, ax + 15, 86, h=0.78, m=0.92)
            s.clean_gold(ax, 87, ax + 15, 88, h=0.90, m=0.96)
            s.ribbed_cloth(ax, 89, ax + 15, 104, base_h=0.10)
        else:
            # 2-tier layered platinum & gold pauldron
            s.sculpted_platinum(ax, 80, ax + 15, 85, h=0.90, m=0.96, center_ridge=(ax == 160))
            s.clean_gold(ax, 85, ax + 15, 86, h=0.96, m=0.98)
            s.sculpted_platinum(ax, 87, ax + 15, 90, h=0.86, m=0.96)
            s.clean_gold(ax, 90, ax + 15, 92, h=0.96, m=0.98, warm_edge=True)
            if ax == 176:
                s.clean_gold(ax + 13, 80, ax + 15, 91, h=0.96, m=0.98, vert=True)
            elif ax == 208:
                s.clean_gold(ax, 80, ax + 2, 91, h=0.96, m=0.98, vert=True)
            elif ax == 160:
                # Subtle golden wing-chevron emblem on outer shoulder pauldron + glowing Iridium core!
                for k in range(5):
                    s.px(ax + 3 + k, 82 + abs(k - 4), GLD_SPC if k < 2 else GLD_BAS, h=0.98, m=1.0)
                    s.px(ax + 12 - k, 82 + abs(k - 4), GLD_SPC if k < 2 else GLD_BAS, h=0.98, m=1.0)
                s.px(ax + 7, 83, IRD_CYN, h=0.98, m=0.88, e=0.96)
                s.px(ax + 8, 83, IRD_SPC, h=1.0, m=0.88, e=1.0)
                s.px(ax + 7, 84, IRD_BRI, h=0.96, m=0.86, e=0.90)
                s.px(ax + 8, 84, IRD_BRI, h=0.96, m=0.86, e=0.90)

            # Ribbed matte abyssal upper sleeve + thin golden bicep armband (reference_full.png!)
            s.ribbed_cloth(ax, 93, ax + 15, 103, base_h=0.12)
            s.clean_gold(ax, 96, ax + 15, 98, h=0.92, m=0.98, warm_edge=True)

        # Peaked golden elbow cuff + sculpted faceted platinum vambrace
        for ci in range(16):
            if ax == 176:
                elbow_y = 102 + (ci * 4) // 15
            elif ax == 208:
                elbow_y = 106 - (ci * 4) // 15
            elif ax == 160:
                elbow_y = 101 + abs(ci - 7) // 3
            else:
                elbow_y = 106

            s.px(ax + ci, elbow_y, GLD_SPC, h=0.98, m=1.0)
            s.px(ax + ci, elbow_y + 1, GLD_BAS, h=0.96, m=0.98)
            s.px(ax + ci, elbow_y + 2, GLD_OUT, h=0.40, m=0.65)
            # Curvature highlight down the center of the gauntlet
            center_d = abs(ci - 7.5)
            for y in range(elbow_y + 3, 117):
                if y == 116:
                    col, hv = PLT_DEP, 0.38
                elif center_d < 2.2:
                    col, hv = PLT_SPC if y < 112 else PLT_BRI, 0.92
                elif center_d < 4.8:
                    col, hv = PLT_BRI if y < 111 else PLT_MID, 0.84
                elif center_d < 6.8:
                    col, hv = PLT_MID, 0.72
                else:
                    col, hv = PLT_SHD, 0.58
                s.px(ax + ci, y, col, h=hv, m=0.96)

        # Raised golden wrist cuff (clean hand cutout y=121..127)
        s.clean_gold(ax, 117, ax + 15, 120, h=0.96, m=0.98, warm_edge=True)
        # Slim vertical luminous Iridium energy rune along the outer & front vambrace ridge
        if ax in (160, 176):
            for ry in (108, 110, 111, 113, 114):
                s.px(ax + 7, ry, IRD_CYN if ry in (108, 111) else IRD_BRI, h=0.96, m=0.88, e=0.90)
                s.px(ax + 8, ry, IRD_SPC if ry == 111 else IRD_BRI, h=0.96, m=0.88, e=0.90)
        if ax == 176:
            s.clean_gold(ax, 115, ax + 4, 117, h=0.98, m=1.0)
        elif ax == 208:
            s.clean_gold(ax + 11, 115, ax + 15, 117, h=0.98, m=1.0)
        elif ax == 160:
            s.clean_gold(ax + 4, 115, ax + 11, 117, h=0.98, m=1.0)

    # =========================================================================
    # 3. BOOTS & GREAVES (u=0..63, y=111..127) — ARTICULATED SHIN, ANKLE & HEEL CRYSTALS
    # =========================================================================
    s.cutout(0, 80, 63, 110)
    s.rect(32, 64, 47, 79, GLD_OUT, h=0.60, m=0.55)

    for bx in (0, 16, 32, 48):
        s.sculpted_platinum(bx, 111, bx + 15, 125, h=0.86, m=0.96, center_ridge=(bx in (16, 48)))
        if bx == 16:  # FRONT BOOT: ridge shin + peaked ankle collar + golden toe cap + bronze sole
            s.clean_gold(bx, 117, bx + 15, 119, h=0.96, m=0.98, warm_edge=True)
            s.rect(bx + 6, 115, bx + 9, 117, GLD_SPC, h=0.98, m=1.0)
            s.px(bx + 7, 114, GLD_SPC, h=1.0, m=1.0)
            s.px(bx + 8, 114, GLD_SPC, h=1.0, m=1.0)
            # Small luminous Iridium front shin crest pip (Complementary bloom anchor on boots)
            s.px(bx + 7, 118, IRD_CYN, h=0.98, m=0.88, e=0.96)
            s.px(bx + 8, 118, IRD_SPC, h=1.0, m=0.88, e=1.0)
            s.sculpted_platinum(bx + 1, 120, bx + 14, 123, h=0.92, m=0.96, center_ridge=True)
            # Reinforced Inca golden toe bumper & sole
            s.clean_gold(bx, 124, bx + 4, 127, h=0.92, m=0.96, warm_edge=True)
            s.clean_gold(bx + 11, 124, bx + 15, 127, h=0.92, m=0.96, warm_edge=True)
            s.clean_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94, warm_edge=True)
        elif bx == 48:  # BACK BOOT: golden ankle trim + heel crystal
            s.clean_gold(bx, 117, bx + 15, 119, h=0.94, m=0.98, warm_edge=True)
            s.clean_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94, warm_edge=True)
            s.diamond_iridium_gem(bx + 12.5, 122.0, 1.8, 2.2, bezel=False)
        elif bx == 0:  # OUTER BOOT: ankle crystal wing accent
            s.clean_gold(bx, 117, bx + 15, 119, h=0.94, m=0.98, warm_edge=True)
            s.clean_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94, warm_edge=True)
            s.diamond_iridium_gem(bx + 7.5, 122.0, 2.0, 2.4, bezel=False)
        else:  # INNER BOOT
            s.clean_gold(bx, 117, bx + 15, 119, h=0.92, m=0.96)
            s.clean_gold(bx, 125, bx + 15, 127, h=0.86, m=0.92)

    out_path = f"{EQ_H}/iridium.png"
    s.save(out_path, ACTIVE_UV_HUMANOID, "humanoid/iridium.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_iridium.png")


def build_iridium_leggings():
    s = ShaderSheet()

    # =========================================================================
    # 1. HIP / WAISTBAND (Torso lower y=120..127 -> flush under chestplate belt)
    # =========================================================================
    for wx, ww in ((64, 16), (80, 32), (112, 16), (128, 32)):
        s.ribbed_cloth(wx, 120, wx + ww - 1, 127, base_h=0.10)

    # Front waist: platinum hip plates + centered white-gold tabard top
    s.sculpted_platinum(80, 120, 86, 127, h=0.84, m=0.94)
    s.clean_gold(86, 120, 87, 127, h=0.94, m=0.98, vert=True)
    s.sculpted_platinum(105, 120, 111, 127, h=0.84, m=0.94)
    s.clean_gold(104, 120, 105, 127, h=0.94, m=0.98, vert=True)
    s.rect(90, 120, 101, 127, PLT_BRI, h=0.76, m=0.14)
    s.rect(91, 120, 92, 127, PLT_MID, h=0.72, m=0.12)
    s.rect(99, 120, 100, 127, PLT_MID, h=0.72, m=0.12)
    s.clean_gold(94, 120, 97, 127, h=0.96, m=0.98, vert=True)
    s.clean_gold(89, 120, 90, 127, h=0.94, m=0.98, vert=True)
    s.clean_gold(101, 120, 102, 127, h=0.94, m=0.98, vert=True)

    # Back waist: platinum hip flaps + white-gold rear tabard top
    s.sculpted_platinum(128, 120, 134, 127, h=0.84, m=0.94)
    s.clean_gold(134, 120, 135, 127, h=0.94, m=0.98, vert=True)
    s.sculpted_platinum(153, 120, 159, 127, h=0.84, m=0.94)
    s.clean_gold(152, 120, 153, 127, h=0.94, m=0.98, vert=True)
    s.rect(137, 120, 150, 127, PLT_BRI, h=0.76, m=0.14)
    s.rect(138, 120, 141, 127, PLT_SPC, h=0.78, m=0.14)
    s.rect(146, 120, 149, 127, PLT_MID, h=0.72, m=0.12)
    s.clean_gold(136, 120, 137, 127, h=0.94, m=0.98, vert=True)
    s.clean_gold(150, 120, 151, 127, h=0.94, m=0.98, vert=True)

    # =========================================================================
    # 2. IMPERIAL TABARDS, HIP TASSETS, TEXTURED TROUSERS & WINGED KNEE-GUARDS
    # =========================================================================
    s.ribbed_cloth(16, 64, 31, 79, base_h=0.16)
    s.cutout(0, 114, 63, 127)

    for lx in (0, 16, 32, 48):
        s.ribbed_cloth(lx, 80, lx + 15, 113, base_h=0.16)

        if lx == 16:  # FRONT LEG
            # Outer sculpted hip tasset with gold trim
            for dy in range(10):
                w_hip = max(2, 6 - dy // 2)
                for dx in range(w_hip):
                    col = PLT_SPC if dx == 0 else (PLT_BRI if dx < w_hip - 1 else PLT_MID)
                    s.px(lx + dx, 80 + dy, col, h=0.84, m=0.94)
                s.px(lx + w_hip, 80 + dy, GLD_BAS, h=0.94, m=0.98)
            s.clean_gold(lx, 89, lx + 3, 90, h=0.94, m=0.98)

            # Winged golden knee-guard with faceted glowing Iridium spark
            for ci in range(8):
                peak_y = 101 + abs(ci - 3)
                s.px(lx + ci, peak_y, GLD_SPC, h=0.98, m=1.0)
                s.px(lx + ci, peak_y + 1, GLD_BAS, h=0.95, m=0.98)
                s.px(lx + ci, peak_y + 2, GLD_OUT, h=0.38, m=0.65)
                for y in range(peak_y + 3, 114):
                    col = PLT_SPC if ci in (2, 3, 4) else (PLT_MID if ci in (1, 5) else PLT_SHD)
                    s.px(lx + ci, y, col, h=0.86, m=0.96)
            s.diamond_iridium_gem(lx + 3.5, 107.0, 2.0, 2.4, bezel=False)

            # Vertical front paladin tabard with cloth-fold shading & Andean hem diamond
            for y in range(80, 114):
                inset = max(0, (y - 109) * 2)
                tx0 = lx + 8 + inset
                if tx0 <= lx + 15:
                    for tx in range(tx0, lx + 16):
                        if tx == tx0:
                            s.px(tx, y, GLD_BAS, h=0.94, m=0.98)
                        elif tx == tx0 + 1:
                            s.px(tx, y, GLD_SPC if y < 109 else GLD_BAS, h=0.96, m=1.0)
                        elif tx >= lx + 13:
                            s.px(tx, y, GLD_SPC if tx == lx + 13 else GLD_BAS, h=0.94, m=0.98)
                        else:
                            # Soft vertical cloth fold shading
                            fcol = PLT_SPC if tx == lx + 11 else (PLT_BRI if tx == lx + 10 else PLT_MID)
                            s.px(tx, y, fcol, h=0.74, m=0.14)
            # Glowing violet-cyan Andean diamond rune near lower front tabard hem
            s.px(lx + 11, 104, GLD_BAS, h=0.94, m=0.98)
            s.px(lx + 10, 105, GLD_SPC, h=0.96, m=1.0)
            s.px(lx + 12, 105, GLD_SHD, h=0.88, m=0.94)
            s.px(lx + 11, 105, IRD_CYN, h=0.98, m=0.88, e=0.96)
            s.px(lx + 11, 106, IRD_SPC, h=1.0, m=0.88, e=1.0)
            s.px(lx + 10, 106, IRD_BRI, h=0.96, m=0.86, e=0.90)
            s.px(lx + 12, 106, IRD_BRI, h=0.96, m=0.86, e=0.90)
            s.px(lx + 11, 107, IRD_BAS, h=0.94, m=0.84, e=0.86)
            s.px(lx + 11, 108, GLD_BAS, h=0.94, m=0.98)

        elif lx == 48:  # BACK LEG
            for dy in range(10):
                w_hip = max(2, 6 - dy // 2)
                for dx in range(w_hip):
                    col = PLT_BRI if dx < w_hip - 1 else PLT_MID
                    s.px(lx + 15 - dx, 80 + dy, col, h=0.82, m=0.94)
                s.px(lx + 15 - w_hip, 80 + dy, GLD_BAS, h=0.94, m=0.98)
            s.clean_gold(lx + 12, 89, lx + 15, 90, h=0.94, m=0.98)
            # Back lower calf plate below knee
            s.clean_gold(lx + 8, 105, lx + 15, 107, h=0.94, m=0.98, warm_edge=True)
            s.sculpted_platinum(lx + 8, 108, lx + 15, 113, h=0.86, m=0.96)

            # Rear white-platinum tabard with subtle vertical cloth folds & Andean gold hem
            for y in range(80, 110):
                for tx in range(lx, lx + 6):
                    fcol = PLT_SPC if tx in (lx + 1, lx + 2) else (PLT_BRI if tx in (lx, lx + 3) else PLT_MID)
                    s.px(tx, y, fcol, h=0.76, m=0.14)
            # Subtle golden step-fret trim band + glowing violet-cyan Andean hem rune above rear tabard hem
            for tx in range(lx, lx + 6):
                if (tx - lx) % 2 == 0:
                    s.px(tx, 106, GLD_BRI, h=0.92, m=0.96)
                else:
                    s.px(tx, 107, GLD_SHD, h=0.88, m=0.94)
            s.px(lx + 2, 102, IRD_CYN, h=0.98, m=0.88, e=0.94)
            s.px(lx + 1, 103, IRD_BRI, h=0.96, m=0.86, e=0.90)
            s.px(lx + 2, 103, IRD_SPC, h=1.0, m=0.88, e=1.0)
            s.px(lx + 3, 103, IRD_BRI, h=0.96, m=0.86, e=0.90)
            s.px(lx + 2, 104, IRD_BAS, h=0.94, m=0.84, e=0.86)
            s.clean_gold(lx + 6, 80, lx + 7, 112, h=0.95, m=0.98, vert=True)
            s.clean_gold(lx, 110, lx + 7, 112, h=0.95, m=0.98, warm_edge=True)

        elif lx == 0:  # OUTER LEG
            s.sculpted_platinum(lx, 80, lx + 15, 88, h=0.84, m=0.94)
            s.clean_gold(lx, 88, lx + 15, 90, h=0.94, m=0.98, warm_edge=True)
            # Outer side leather/gold knee buckle strap
            s.clean_gold(lx, 104, lx + 15, 106, h=0.94, m=0.98, warm_edge=True)
            s.sculpted_platinum(lx, 107, lx + 15, 113, h=0.86, m=0.96)

    out_path = f"{EQ_L}/iridium.png"
    s.save(out_path, ACTIVE_UV_LEGGINGS, "humanoid_leggings/iridium.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_leggings_iridium.png")


def build_iridium_3d_helmet():
    """Rebuilds helm3d_iridium.json (39 clean Blockbench-compatible elements, <= 45 FPS limit):
    - Uses valid discrete rotations (-45, -22.5, 0, 22.5, 45) on a single axis per element
    - Binds weapon_3d.glsl PBR/emissive tintindex (0=PBR Metal, 1=Emissive Gem, omitted=Matte Shadow)
    - Generates matching 64x64 albedo + LabPBR 1.3 _n.png / _s.png normal/specular/emissive maps
    """
    tex = Image.new("RGBA", (64, 64), ABY_OUT)
    dat = Image.new("RGBA", (64, 64), (32, 20, 0, 255))
    d = ImageDraw.Draw(tex)
    dd = ImageDraw.Draw(dat)

    def hpx(x, y, col, h=0.75, m=0.94, e=0.0):
        tex.putpixel((x, y), col)
        dat.putpixel((x, y), (clamp_int(h * 255), clamp_int(m * 255), clamp_int(e * 255), 255))

    def paint_tile(tx: int, ty: int, fn):
        fn(tx * 8, ty * 8)

    def tile_plt_main(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dy == 0:
                    col, hv = PLT_SPC, 0.90
                elif dy == 7:
                    col, hv = PLT_DEP, 0.42
                elif dx == 0:
                    col, hv = PLT_SPC, 0.86
                elif dx == 7:
                    col, hv = PLT_SHD, 0.56
                elif dy <= 3:
                    col, hv = PLT_BRI, 0.80
                elif dy <= 5:
                    col, hv = PLT_MID, 0.72
                else:
                    col, hv = PLT_SHD, 0.58
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.95)

    def tile_plt_cheek(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dy == 0 or dx == 0:
                    col, hv = PLT_SPC, 0.90
                elif dy == 7 or dx == 7:
                    col, hv = PLT_DEP, 0.44
                elif dx + dy < 7:
                    col, hv = PLT_BRI, 0.82
                elif dx + dy < 11:
                    col, hv = PLT_MID, 0.72
                else:
                    col, hv = PLT_SHD, 0.58
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.95)
        # Sculpted small golden corner rivet
        hpx(x0 + 2, y0 + 5, GLD_SPC, h=0.96, m=0.99)
        hpx(x0 + 2, y0 + 6, GLD_SHD, h=0.80, m=0.94)

    def tile_plt_hood_fold(x0, y0):
        for dy in range(8):
            for dx in range(8):
                fold = (dx in (2, 3, 5))
                if dy == 0:
                    col, hv = PLT_SPC, 0.88
                elif dy == 7:
                    col, hv = PLT_DEP, 0.42
                elif fold:
                    col, hv = PLT_BRI if dy < 5 else PLT_MID, 0.80
                elif dx in (1, 4):
                    col, hv = PLT_SHD, 0.56
                else:
                    col, hv = PLT_MID, 0.68
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.92)

    def tile_plt_crown_cap(x0, y0):
        for dy in range(8):
            for dx in range(8):
                dist = max(abs(dx - 3.5), abs(dy - 3.5))
                if dist < 1.8:
                    col, hv = PLT_SPC, 0.92
                elif dist < 2.8:
                    col, hv = PLT_BRI, 0.84
                elif dist < 3.6:
                    col, hv = PLT_MID, 0.72
                else:
                    col, hv = PLT_SHD, 0.54
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.95)

    def tile_gold_greca(x0, y0):
        # Engraved Inca solar gold band with subtle step-fret (greca) relief
        for dy in range(8):
            for dx in range(8):
                if dy == 0:
                    col, hv = GLD_SPC, 0.98
                elif dy == 1:
                    col, hv = GLD_BRI, 0.95
                elif dy == 7:
                    col, hv = GLD_OUT, 0.36
                elif dy == 6:
                    col, hv = GLD_SHD, 0.68
                elif (dy == 3 and dx in (1, 2, 5, 6)) or (dy == 4 and dx in (2, 3, 4, 5)):
                    col, hv = GLD_OUT, 0.32
                elif dy == 2 and dx in (0, 3, 4, 7):
                    col, hv = GLD_SPC, 0.96
                else:
                    col, hv = GLD_BAS, 0.90
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.98)

    def tile_gold_visor(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dx in (1, 2):
                    col, hv = GLD_SPC, 1.0
                elif dx in (0, 3, 4):
                    col, hv = GLD_BRI if dy < 5 else GLD_BAS, 0.94
                elif dx in (5, 6):
                    col, hv = GLD_SHD, 0.72
                else:
                    col, hv = GLD_OUT, 0.40
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.98)

    def tile_gold_crown_crest(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dy == 0 or dx in (3, 4):
                    col, hv = GLD_SPC, 1.0
                elif dx in (2, 5):
                    col, hv = GLD_BRI, 0.94
                elif dx in (1, 6):
                    col, hv = GLD_BAS, 0.88
                else:
                    col, hv = GLD_OUT if dy > 5 else GLD_SHD, 0.56
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.99)

    def tile_abyssal_cowl(x0, y0):
        for dy in range(8):
            for dx in range(8):
                weave = (dx + dy) % 2
                col = ABY_OUT if weave == 0 else ABY_BAS
                hpx(x0 + dx, y0 + dy, col, h=0.08, m=0.06)

    def tile_abyssal_flat(x0, y0):
        for dy in range(8):
            for dx in range(8):
                hpx(x0 + dx, y0 + dy, ABY_OUT, h=0.04, m=0.04)

    def make_wing_feather(x0, y0, mode: str, flip=False):
        for dy in range(8):
            for dx in range(8):
                sx = (7 - dx) if flip else dx
                if sx <= 1:
                    col, hv = GLD_SPC if dy < 4 else GLD_BRI, 0.98
                elif sx == 2:
                    col, hv = GLD_BAS if mode != "tip" else GLD_BRI, 0.92
                elif sx == 3 and mode == "hi":
                    col, hv = GLD_OUT, 0.34
                else:
                    # Feathered platinum vane with carved diagonal barb grooves
                    barb = ((sx + dy) % 3 == 0)
                    if barb and sx >= 4:
                        col, hv = PLT_SHD, 0.52
                    elif dy <= 2:
                        col, hv = PLT_SPC, 0.88
                    elif dy <= 5:
                        col, hv = PLT_BRI, 0.80
                    else:
                        col, hv = PLT_MID, 0.68
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.96)

    def tile_wing_gold_spine(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dx in (0, 1):
                    col, hv = GLD_SPC, 1.0
                elif dx in (2, 3, 4):
                    col, hv = GLD_BRI if dy % 2 == 0 else GLD_BAS, 0.94
                elif dx in (5, 6):
                    col, hv = GLD_SHD, 0.72
                else:
                    col, hv = GLD_OUT, 0.38
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.99)

    def tile_gem_diamond(x0, y0):
        for dy in range(8):
            for dx in range(8):
                dist = abs(dx - 3.5) + abs(dy - 3.5)
                if dist <= 3.6:
                    if dist > 2.95:
                        hpx(x0 + dx, y0 + dy, IRD_OUT, h=0.88, m=0.78, e=0.62)
                    elif dx <= 3 and dy <= 3:
                        col = IRD_SPC if dist < 1.3 else IRD_CYN
                        hpx(x0 + dx, y0 + dy, col, h=1.0, m=0.88, e=1.0)
                    elif dx >= 4 and dy >= 4:
                        hpx(x0 + dx, y0 + dy, IRD_SHD, h=0.90, m=0.78, e=0.78)
                    else:
                        col = IRD_BRI if dy < 4 else IRD_BAS
                        hpx(x0 + dx, y0 + dy, col, h=0.96, m=0.85, e=0.96)
                else:
                    hpx(x0 + dx, y0 + dy, GLD_BRI if (dx + dy < 7) else GLD_SHD, h=0.94, m=0.98)

    def tile_gem_orb(x0, y0):
        for dy in range(8):
            for dx in range(8):
                r = math.hypot(dx - 3.5, dy - 3.5)
                if r <= 2.9:
                    if r > 2.2:
                        hpx(x0 + dx, y0 + dy, IRD_OUT, h=0.86, m=0.78, e=0.60)
                    elif dx <= 3 and dy <= 3:
                        col = IRD_SPC if r < 1.1 else IRD_CYN
                        hpx(x0 + dx, y0 + dy, col, h=1.0, m=0.88, e=1.0)
                    else:
                        hpx(x0 + dx, y0 + dy, IRD_BRI if dy < 4 else IRD_BAS, h=0.96, m=0.84, e=0.94)
                else:
                    hpx(x0 + dx, y0 + dy, GLD_BAS if r < 3.6 else GLD_OUT, h=0.90, m=0.96)

    def tile_plt_ridge_trim(x0, y0):
        tile_plt_main(x0, y0)
        for dx in range(8):
            hpx(x0 + dx, y0 + 6, GLD_BAS, h=0.94, m=0.98)
            hpx(x0 + dx, y0 + 7, GLD_SHD, h=0.74, m=0.94)

    def tile_gold_spine_ridge(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dx in (2, 3, 4, 5):
                    col, hv = GLD_SPC if dx in (3, 4) else GLD_BRI, 0.98
                elif dx in (1, 6):
                    col, hv = GLD_BAS, 0.90
                else:
                    col, hv = GLD_OUT, 0.42
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.99)

    def tile_plt_brow(x0, y0, flip=False):
        tile_plt_main(x0, y0)
        pattern = [(1, 6), (2, 6), (2, 5), (3, 5)]
        for px, py in pattern:
            rx = (7 - px) if flip else px
            hpx(x0 + rx, y0 + py, GLD_BAS if py == 5 else GLD_SPC, h=0.94, m=0.98)

    def tile_gold_back_buckle(x0, y0):
        tile_gold_greca(x0, y0)
        for dy in range(2, 6):
            for dx in range(2, 6):
                if abs(dx - 3.5) + abs(dy - 3.5) <= 1.8:
                    hpx(x0 + dx, y0 + dy, IRD_BRI if (dx + dy < 7) else IRD_SHD, h=0.95, m=0.84, e=0.92)

    def tile_plt_hood_hem(x0, y0):
        tile_plt_hood_fold(x0, y0)
        for dx in range(8):
            hpx(x0 + dx, y0 + 5, GLD_SPC if dx % 2 == 0 else GLD_BAS, h=0.95, m=0.98)
            hpx(x0 + dx, y0 + 6, GLD_BAS, h=0.94, m=0.98)
            hpx(x0 + dx, y0 + 7, GLD_OUT, h=0.40, m=0.65)

    # Paint all 24 atlas tiles (3 rows of 8)
    paint_tile(0, 0, tile_plt_main)           # 0
    paint_tile(1, 0, tile_plt_cheek)          # 1
    paint_tile(2, 0, tile_plt_hood_fold)      # 2
    paint_tile(3, 0, tile_plt_crown_cap)      # 3
    paint_tile(4, 0, tile_gold_greca)         # 4
    paint_tile(5, 0, tile_gold_visor)         # 5
    paint_tile(6, 0, tile_gold_crown_crest)   # 6
    paint_tile(7, 0, tile_abyssal_cowl)       # 7

    paint_tile(0, 1, lambda x, y: make_wing_feather(x, y, "hi", False))   # 8
    paint_tile(1, 1, lambda x, y: make_wing_feather(x, y, "mid", False))  # 9
    paint_tile(2, 1, lambda x, y: make_wing_feather(x, y, "tip", False))  # 10
    paint_tile(3, 1, tile_wing_gold_spine)                                # 11
    paint_tile(4, 1, tile_gem_diamond)                                    # 12
    paint_tile(5, 1, tile_gem_orb)                                        # 13
    paint_tile(6, 1, tile_plt_ridge_trim)                                 # 14
    paint_tile(7, 1, tile_gold_spine_ridge)                               # 15

    def tile_iridium_energy(x0, y0):
        # Crisp glowing violet-cyan Iridium energy vein (emissive=1.0, tintindex=2, light_emission=15)
        for dy in range(8):
            for dx in range(8):
                if dx in (3, 4):
                    col, hv = (IRD_SPC if dy % 2 == 0 else IRD_CYN), 1.0
                elif dx in (2, 5):
                    col, hv = IRD_BRI, 0.96
                elif dx in (1, 6):
                    col, hv = IRD_BAS, 0.90
                else:
                    col, hv = IRD_SHD, 0.84
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.88, e=1.0)

    paint_tile(0, 2, lambda x, y: make_wing_feather(x, y, "hi", True))    # 16
    paint_tile(1, 2, lambda x, y: make_wing_feather(x, y, "mid", True))   # 17
    paint_tile(2, 2, lambda x, y: make_wing_feather(x, y, "tip", True))   # 18
    paint_tile(3, 2, lambda x, y: tile_plt_brow(x, y, False))             # 19
    paint_tile(4, 2, lambda x, y: tile_plt_brow(x, y, True))              # 20
    paint_tile(5, 2, tile_gold_back_buckle)                               # 21
    paint_tile(6, 2, tile_plt_hood_hem)                                   # 22
    paint_tile(7, 2, tile_abyssal_flat)                                   # 23
    paint_tile(0, 3, tile_iridium_energy)                                 # 24: glowing energy conduit vein

    # QA binary alpha & zero pure black
    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x, y))
            assert a in (0, 255), "Non-binary alpha in helm3d_iridium.png"
            assert not (r == 0 and g == 0 and b == 0), "Pure #000000 in helm3d_iridium.png"

    tex.save(f"{COS_TEX}/helm3d_iridium.png")
    tex.save(f"{ASSET_OUT}/helm3d_iridium.png")
    write_labpbr_maps(tex, dat, f"{COS_TEX}/helm3d_iridium_n.png", f"{COS_TEX}/helm3d_iridium_s.png")
    write_labpbr_maps(tex, dat, f"{ASSET_OUT}/helm3d_iridium_n.png", f"{ASSET_OUT}/helm3d_iridium_s.png")

    def uv_tile(idx: int):
        tx, ty = idx % 8, idx // 8
        return [
            round(tx * 2.0 + 0.06, 3),
            round(ty * 2.0 + 0.06, 3),
            round(tx * 2.0 + 1.94, 3),
            round(ty * 2.0 + 1.94, 3),
        ]

    # Tiles that stay untinted (matte abyssal shadow interior -> matId 0.0)
    MATTE_TILES = {7, 23}
    # Tiles that glow as Emissive Arcane Gem (matId 2.0 -> tintindex 1)
    GEM_TILES = {12, 13}
    # Tiles that glow as Emissive Elemental Energy Edge (matId 3.0 -> tintindex 2)
    ENERGY_TILES = {24}

    def cube(name, frm, to, tile_default, face_tiles=None, shade=True, rotation=None, force_tint=None, light_emission=None):
        ft = face_tiles or {}
        faces = {}
        for f in ("north", "south", "east", "west", "up", "down"):
            t_idx = ft.get(f, tile_default)
            face_obj = {"uv": uv_tile(t_idx), "texture": "#0"}
            if force_tint is not None:
                if force_tint >= 0:
                    face_obj["tintindex"] = force_tint
            elif t_idx in ENERGY_TILES:
                face_obj["tintindex"] = 2
            elif t_idx in GEM_TILES:
                face_obj["tintindex"] = 1
            elif t_idx not in MATTE_TILES:
                face_obj["tintindex"] = 0
            faces[f] = face_obj
        el = {"name": name, "from": frm, "to": to, "shade": shade, "faces": faces}
        if rotation is not None:
            el["rotation"] = rotation
        if light_emission is not None:
            el["light_emission"] = light_emission
        return el

    # -------------------------------------------------------------------------
    # 39 Sculpted Blockbench Elements (Z=0 FRONT north, Z=16 BACK south)
    # Discrete rotations strictly in {-45, -22.5, 0, 22.5, 45} on single axis
    # -------------------------------------------------------------------------
    els = [
        # ---- 1. SCULPTED BEVELED PALADIN HOOD SHELL (8 elements) ----
        cube("hood_crown",       [1.2, 13.4, 1.2], [14.8, 15.0, 14.8], 3, {"down": 23}),
        cube("hood_crown_crest", [2.6, 15.0, 2.2], [13.4, 15.7, 14.0], 0, {"down": 23}),
        cube("hood_spine_gold",  [7.2, 15.7, 1.6], [8.8, 16.2, 14.5],  15),
        cube("hood_side_L",      [1.0, 2.2, 1.8],  [2.2, 12.2, 14.2],  14, {"east": 7}),
        cube("hood_side_R",      [13.8, 2.2, 1.8], [15.0, 12.2, 14.2], 14, {"west": 7}),
        # Lowered stepped V-brow panels + crisp side framing (flush to z=1.8 -> airtight corner!)
        cube("front_brow_L",     [1.0, 9.4, 0.8],  [6.6, 13.4, 1.8],   19, {"south": 23}),
        cube("front_brow_R",     [9.4, 9.4, 0.8],  [15.0, 13.4, 1.8],  20, {"south": 23}),
        cube("front_brow_mid",   [6.6, 8.7, 0.8],  [9.4, 13.4, 1.8],   0,  {"south": 23}),

        # ---- 2. SCULPTED CHEEKGUARDS & GOLDEN V-VISOR TRIM (11 elements) ----
        cube("cheek_upper_L",    [1.0, 5.7, 0.85], [3.1, 9.4, 1.8],    1, {"south": 23}),
        cube("cheek_upper_R",    [12.9, 5.7, 0.85],[15.0, 9.4, 1.8],   1, {"south": 23}),
        cube("cheek_lower_L",    [1.0, 2.0, 0.85], [5.1, 5.7, 1.8],    1, {"south": 23}),
        cube("cheek_lower_R",    [10.9, 2.0, 0.85],[15.0, 5.7, 1.8],   1, {"south": 23}),
        cube("visor_gold_top_L", [3.1, 8.7, 0.55], [6.6, 9.4, 1.35],   4, {"down": 23}),
        cube("visor_gold_top_R", [9.4, 8.7, 0.55], [12.9, 9.4, 1.35],  4, {"down": 23}),
        cube("visor_gold_vtip",  [6.6, 7.9, 0.45], [9.4, 8.7, 1.35],   5, {"down": 23}),
        cube("visor_gold_out_L", [3.1, 5.7, 0.55], [3.8, 8.7, 1.35],   5, {"east": 23}),
        cube("visor_gold_out_R", [12.2, 5.7, 0.55],[12.9, 8.7, 1.35],  5, {"west": 23}),
        cube("visor_gold_jaw_L", [5.1, 2.0, 0.55], [5.8, 5.7, 1.6],    5, {"east": 23, "south": 23}),
        cube("visor_gold_jaw_R", [10.2, 2.0, 0.55],[10.9, 5.7, 1.6],   5, {"west": 23, "south": 23}),

        # ---- 3. IMPERIAL INCA 3-PEAK GOLDEN V-DIADEM + EMISSIVE IRIDIUM CRYSTAL (6 elements) ----
        cube("crown_center",     [6.5, 12.6, 0.15], [9.5, 15.8, 0.78], 6),
        cube("crown_peak_top",   [7.3, 15.8, 0.22], [8.7, 17.3, 0.75], 6),
        # Protruding faceted violet-cyan Iridium diamond gem (full-bright emissive tintindex 1 + light_emission 15!)
        cube("crown_irid_gem",   [6.9, 13.0, -0.22],[9.1, 15.3, 0.15], 12, shade=False, light_emission=15),
        # Flanking angled Inca gold diadem spikes (±22.5° on Z!)
        cube("crown_spike_L",    [4.4, 13.4, 0.25], [6.4, 16.4, 0.76], 6,
             rotation={"origin": [5.8, 13.6, 0.5], "axis": "z", "angle": 22.5}),
        cube("crown_spike_R",    [9.6, 13.4, 0.25], [11.6, 16.4, 0.76], 6,
             rotation={"origin": [10.2, 13.6, 0.5], "axis": "z", "angle": -22.5}),
        # Lower chin-collar subtle dark hood rim closing shadow cleanly under visor
        cube("visor_step_L",     [3.8, 5.7, 0.6],   [5.8, 6.4, 1.6],   4, {"up": 23, "south": 23}),
        cube("visor_step_R",     [10.2, 5.7, 0.6],  [12.2, 6.4, 1.6],  4, {"up": 23, "south": 23}),

        # ---- 4. SWEEPING 3-TIER FEATHERED VALKYRIE / CONDOR TEMPLE WINGS + GLOWING ORBS & VEINS (10 elements) ----
        # Angled ±22.5° outward on Z for a dramatic soaring silhouette (faithful to reference_full.png!)
        cube("wing_orb_L",       [0.2, 9.6, 4.9],   [0.85, 11.4, 6.7], 13, shade=False, light_emission=15),
        cube("wing_orb_R",       [15.15, 9.6, 4.9], [15.8, 11.4, 6.7], 13, shade=False, light_emission=15),
        cube("wing_L_low",       [-0.4, 10.4, 5.1], [0.75, 13.4, 8.6], 8,  {"west": 8, "east": 16, "north": 11},
             rotation={"origin": [0.55, 10.6, 6.2], "axis": "z", "angle": 22.5}),
        cube("wing_R_low",       [15.25, 10.4, 5.1],[16.4, 13.4, 8.6], 16, {"east": 16, "west": 8, "north": 11},
             rotation={"origin": [15.45, 10.6, 6.2], "axis": "z", "angle": -22.5}),
        cube("wing_L_mid",       [-1.2, 12.7, 5.4], [0.15, 16.4, 9.4], 9,  {"west": 9, "east": 17, "north": 11},
             rotation={"origin": [-0.15, 12.9, 6.5], "axis": "z", "angle": 22.5}),
        cube("wing_R_mid",       [15.85, 12.7, 5.4],[17.2, 16.4, 9.4], 17, {"east": 17, "west": 9, "north": 11},
             rotation={"origin": [16.15, 12.9, 6.5], "axis": "z", "angle": -22.5}),
        # Sleek glowing violet-cyan energy ribs along mid-tier Valkyrie wings (native light_emission: 15!)
        cube("wing_glow_L",      [-1.35, 13.1, 6.3],[-1.18, 16.0, 7.1], 24, shade=False, light_emission=15,
             rotation={"origin": [-0.15, 12.9, 6.5], "axis": "z", "angle": 22.5}),
        cube("wing_glow_R",      [17.18, 13.1, 6.3],[17.35, 16.0, 7.1], 24, shade=False, light_emission=15,
             rotation={"origin": [16.15, 12.9, 6.5], "axis": "z", "angle": -22.5}),
        cube("wing_L_tip",       [-2.1, 15.1, 5.9], [-0.75, 19.0, 9.5],10, {"west": 10, "east": 18, "north": 11},
             rotation={"origin": [-1.0, 15.3, 6.9], "axis": "z", "angle": 45}),
        cube("wing_R_tip",       [16.75, 15.1, 5.9],[18.1, 19.0, 9.5], 18, {"east": 18, "west": 10, "north": 11},
             rotation={"origin": [17.0, 15.3, 6.9], "axis": "z", "angle": -45}),

        # ---- 5. CONTINUOUS ENGRAVED GOLDEN HALO BAND + ANGLED DRAPED BACK HOOD (7 elements) ----
        cube("halo_back_band",   [0.8, 12.2, 14.2], [15.2, 13.4, 15.15], 4, {"north": 23}),
        cube("halo_back_clasp",  [6.8, 12.0, 15.15],[9.2, 13.6, 15.6],  21),
        cube("back_clasp_gem",   [7.4, 12.3, 15.6], [8.6, 13.3, 15.85], 12, shade=False, light_emission=15),
        cube("halo_side_L",      [0.8, 12.2, 1.8],  [2.2, 13.4, 14.2],  4, {"east": 23}),
        cube("halo_side_R",      [13.8, 12.2, 1.8], [15.2, 13.4, 14.2], 4, {"west": 23}),
        cube("back_drape_hi",    [1.4, 7.4, 14.2],  [14.6, 12.2, 15.05], 2, {"north": 23}),
        cube("back_drape_lo",    [1.4, 2.2, 14.2],  [14.6, 7.4, 15.35], 22, {"north": 23, "up": 0},
             rotation={"origin": [8.0, 7.4, 14.6], "axis": "x", "angle": -22.5}),
    ]

    # Strict QA checks (Minecraft 26.3 / Blockbench format compliance)
    assert len(els) <= 45, f"Element count {len(els)} exceeds 45 FPS cap!"
    for el in els:
        a0, a1 = el["from"], el["to"]
        for k in range(3):
            assert -16.0 <= a0[k] < a1[k] <= 32.0, f"Invalid bounds on {el['name']}: {a0} -> {a1}"
        if "rotation" in el:
            rot = el["rotation"]
            assert rot["angle"] in VALID_ROT_ANGLES, f"Invalid angle {rot['angle']} on {el['name']}"
            assert rot["axis"] in ("x", "y", "z"), f"Invalid axis {rot['axis']} on {el['name']}"
        for fname, fobj in el["faces"].items():
            u0, v0, u1, v1 = fobj["uv"]
            assert 0.0 <= u0 < u1 <= 16.0 and 0.0 <= v0 < v1 <= 16.0, f"Invalid UV on {el['name']}.{fname}: {fobj['uv']}"

    # Zero AABB overlaps among axis-aligned elements (rotated wings/spikes excluded from AABB check)
    aa_els = [e for e in els if "rotation" not in e]
    for i in range(len(aa_els)):
        a0, a1 = aa_els[i]["from"], aa_els[i]["to"]
        for j in range(i + 1, len(aa_els)):
            b0, b1 = aa_els[j]["from"], aa_els[j]["to"]
            ox = min(a1[0], b1[0]) - max(a0[0], b0[0])
            oy = min(a1[1], b1[1]) - max(a0[1], b0[1])
            oz = min(a1[2], b1[2]) - max(a0[2], b0[2])
            assert not (ox > 0.01 and oy > 0.01 and oz > 0.01), (
                f"AABB overlap between {aa_els[i]['name']} and {aa_els[j]['name']}: ({ox:.2f},{oy:.2f},{oz:.2f})"
            )

    model = {
        "credit": "Chicha tu Minecraft — Armadura Reliquia de Iridio/Platino v4 (PBR Winged Paladin Hood)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/cosmetics/helm3d_iridium",
            "particle": "ctm:item/cosmetics/helm3d_iridium",
        },
        "elements": els,
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, 0.1, 0], "scale": [1.13, 1.13, 1.13]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.74, 0.74, 0.74]},
            "gui": {"rotation": [22, 34, 0], "translation": [0, -1.2, 0], "scale": [0.56, 0.56, 0.56]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2.0, 0], "scale": [0.45, 0.45, 0.45]},
        },
    }
    with open(f"{COS_MOD}/helm3d_iridium.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    with open(f"{ASSET_OUT}/helm3d_iridium.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(
        f"[QA PASS] helm3d_iridium.json: {len(els)} elements (<=45), valid discrete rotations, "
        f"0 AA overlaps, 64x64 albedo + LabPBR _n/_s, weapon_3d.glsl tintindex bound"
    )
    return els, tex


def build_iridium_icons():
    """Refreshed crisp 16x16 v4 inventory icons (shaded platinum-silver + Inca gold + violet-cyan Iridium)."""
    pal = {
        ".": (0, 0, 0, 0),
        "0": ABY_OUT,
        "d": PLT_DEP,
        "m": PLT_SHD,
        "b": PLT_MID,
        "p": PLT_BRI,
        "w": PLT_SPC,
        "o": GLD_OUT,
        "k": GLD_SHD,
        "g": GLD_BAS,
        "r": GLD_BRI,
        "y": GLD_SPC,
        "s": IRD_SHD,
        "i": IRD_BAS,
        "v": IRD_BRI,
        "c": IRD_CYN,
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

    # Winged Paladin Hood + 3-Peak V-Crown + Violet-Cyan Iridium Gem
    save_grid("iridium_helmet", [
        "o......oo......o",
        "yw0...0yy0...0wy",
        "wp0000yrry0000pw",
        "gb0pwgycvygwp0bg",
        "oo0pppgisgppp0oo",
        ".00pwgyggygwp00.",
        "..0pg00gg00gp0..",
        "..0pg000000gp0..",
        "..0ppgg00ggpp0..",
        "..0wwpg00gpww0..",
        "..0ppmg00gmpp0..",
        "..0bbdg00gdbb0..",
        "...0000..0000...",
        "................",
        "................",
        "................",
    ])

    # Sculpted Platinum Chestplate + Inca Sun Medallion + Greca Shoulders + Twin Gems
    save_grid("iridium_chestplate", [
        "................",
        ".0000......0000.",
        "0wppg0r..r0gppw0",
        "0pmbg0ywwy0gbmp0",
        "0ggko0ycvy0okgg0",
        "00000pgisgp00000",
        ".0r00ppggpp00r0.",
        ".0p000wggw000p0.",
        ".0b0.0pggp0.0b0.",
        ".00..0ycvy0..00.",
        ".....0gisg0.....",
        ".....00kg00.....",
        "......0000......",
        "................",
        "................",
        "................",
    ])

    # Imperial Tabard + Sculpted Hip Tassets + Winged Gold Knees + Iridium Sparks
    save_grid("iridium_leggings", [
        "................",
        "...0000000000...",
        "...0gppyyppg0...",
        "..0w00grrg00w0..",
        "..0g00gpyg00g0..",
        "..0000gpyg0000..",
        "..0000gbwg0000..",
        "..0ry0gpyg0yr0..",
        "..0cv0gpyg0vc0..",
        "..0ps0gbwg0sp0..",
        "..0pm00gg00mp0..",
        "..0bd0.00.0db0..",
        "..0000....0000..",
        "................",
        "................",
        "................",
    ])

    # Articulated Platinum & Inca Gold Paladin Boots + Ankle Crystals
    save_grid("iridium_boots", [
        "................",
        "................",
        "................",
        "..0000....0000..",
        "..0wp0....0pw0..",
        "..0pb0....0bp0..",
        "..0pm0....0mp0..",
        "..0yg0....0gy0..",
        "..0gr0....0rg0..",
        ".00cg0....0gc00.",
        "0wwpp0....0ppww0",
        "0bogg0....0ggob0",
        "000000....000000",
        "................",
        "................",
        "................",
    ])
    print("[QA PASS] 4 crisp 16x16 iridium v4 icons generated (0 pure black, 100% binary alpha)")


def _rotate_pt(p, origin, axis, angle_deg):
    rad = math.radians(angle_deg)
    c, s = math.cos(rad), math.sin(rad)
    x, y, z = p[0] - origin[0], p[1] - origin[1], p[2] - origin[2]
    if axis == "x":
        y, z = y * c - z * s, y * s + z * c
    elif axis == "y":
        x, z = x * c + z * s, -x * s + z * c
    elif axis == "z":
        x, y = x * c - y * s, x * s + y * c
    return (x + origin[0], y + origin[1], z + origin[2])


def _element_faces_3d(el):
    x0, y0, z0 = el["from"]
    x1, y1, z1 = el["to"]
    verts = [
        (x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0),  # 0..3 north (z=z0)
        (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1),  # 4..7 south (z=z1)
    ]
    if "rotation" in el:
        rot = el["rotation"]
        verts = [_rotate_pt(v, rot["origin"], rot["axis"], rot["angle"]) for v in verts]
    # Quads ordered CCWs from outside
    quads = {
        "north": [verts[1], verts[0], verts[3], verts[2]],
        "south": [verts[4], verts[5], verts[6], verts[7]],
        "west":  [verts[0], verts[4], verts[7], verts[3]],
        "east":  [verts[5], verts[1], verts[2], verts[6]],
        "up":    [verts[3], verts[2], verts[6], verts[7]],
        "down":  [verts[0], verts[1], verts[5], verts[4]],
    }
    return quads


def _avg_tile_color(helm_tex: Image.Image, uv, brighten=1.0):
    u0, v0, u1, v1 = [int(round(c * 4)) for c in uv]
    patch = helm_tex.crop((u0, v0, max(u0 + 1, u1), max(v0 + 1, v1))).convert("RGBA")
    px = list(patch.get_flattened_data())
    r = sum(c[0] for c in px) / len(px)
    g = sum(c[1] for c in px) / len(px)
    b = sum(c[2] for c in px) / len(px)
    return (clamp_int(r * brighten), clamp_int(g * brighten), clamp_int(b * brighten), 255)


def render_visual_qa_sheet(helm_els, helm_tex):
    hum = Image.open(f"{EQ_H}/iridium.png")
    leg = Image.open(f"{EQ_L}/iridium.png")
    alb_h = hum.crop((0, 0, 256, 128))
    dat_h = hum.crop((0, 128, 256, 256))
    alb_l = leg.crop((0, 0, 256, 128))
    dat_l = leg.crop((0, 128, 256, 256))

    qa = Image.new("RGBA", (1280, 740), (232, 236, 244, 255))
    dq = ImageDraw.Draw(qa)

    def render_helm_view(yaw_deg: float, pitch_deg: float, size=180, draw_face=False):
        img = Image.new("RGBA", (size, size), (218, 224, 234, 255))
        dr = ImageDraw.Draw(img)
        scale = size / 24.0
        cx, cy = size * 0.5, size * 0.58

        def proj(p):
            p1 = _rotate_pt(p, (8.0, 9.0, 8.0), "y", yaw_deg)
            p2 = _rotate_pt(p1, (8.0, 9.0, 8.0), "x", pitch_deg)
            return (cx + (p2[0] - 8.0) * scale, cy - (p2[1] - 8.0) * scale, p2[2])

        poly_list = []
        if draw_face:
            # Player face proxy inside hood (green hair forehead, skin lower, blue eyes)
            face_quads = [
                ([(2.6, 2.4, 2.0), (13.4, 2.4, 2.0), (13.4, 9.2, 2.0), (2.6, 9.2, 2.0)], (142, 108, 86, 255)),
                ([(2.6, 9.2, 2.0), (13.4, 9.2, 2.0), (13.4, 13.4, 2.0), (2.6, 13.4, 2.0)], (45, 165, 55, 255)),
                ([(3.9, 6.6, 1.98), (6.5, 6.6, 1.98), (6.5, 7.9, 1.98), (3.9, 7.9, 1.98)], (240, 245, 252, 255)),
                ([(5.2, 6.6, 1.96), (6.5, 6.6, 1.96), (6.5, 7.9, 1.96), (5.2, 7.9, 1.96)], (52, 98, 210, 255)),
                ([(9.5, 6.6, 1.98), (12.1, 6.6, 1.98), (12.1, 7.9, 1.98), (9.5, 7.9, 1.98)], (240, 245, 252, 255)),
                ([(9.5, 6.6, 1.96), (10.8, 6.6, 1.96), (10.8, 7.9, 1.96), (9.5, 7.9, 1.96)], (52, 98, 210, 255)),
            ]
            for q, col in face_quads:
                pts = [proj(pt) for pt in q]
                avg_z = sum(pt[2] for pt in pts) / 4.0
                poly_list.append((avg_z, [(pt[0], pt[1]) for pt in pts], col, None))

        shade_mult = {"up": 1.08, "north": 1.02, "south": 0.90, "east": 0.96, "west": 0.86, "down": 0.72}
        for el in helm_els:
            quads = _element_faces_3d(el)
            for fname, q in quads.items():
                pts = [proj(pt) for pt in q]
                avg_z = sum(pt[2] for pt in pts) / 4.0
                col = _avg_tile_color(helm_tex, el["faces"][fname]["uv"], shade_mult[fname])
                # Slight violet-bright accent on emissive gems
                if el["faces"][fname].get("tintindex") == 1:
                    col = (clamp_int(col[0] * 1.15), clamp_int(col[1] * 1.12), clamp_int(col[2] * 1.25), 255)
                poly_list.append((avg_z, [(pt[0], pt[1]) for pt in pts], col, (48, 36, 72, 180)))

        # Painter's sort: draw back (+Z) to front (-Z)
        poly_list.sort(key=lambda item: -item[0])
        for _, pts2d, col, outline in poly_list:
            dr.polygon(pts2d, fill=col, outline=outline)
        return img

    def render_body(view: str):
        canvas = Image.new("RGBA", (84, 152), (232, 236, 244, 255))
        dc = ImageDraw.Draw(canvas)
        skin = (92, 86, 98, 255)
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

        h_small = render_helm_view(0 if view == "front" else 180, 0, size=54, draw_face=(view == "front"))
        hpix = h_small.load()
        for yy in range(54):
            for xx in range(54):
                if hpix[xx, yy][:3] == (218, 224, 234):
                    hpix[xx, yy] = (0, 0, 0, 0)
        canvas.alpha_composite(h_small, (15, 0))
        return canvas.resize((252, 456), Image.Resampling.NEAREST)

    qa.paste(render_body("front"), (14, 34))
    qa.paste(render_body("back"), (276, 34))
    dq.text((54, 12), "IRIDIUM v4 FRONT (INTI SUN + PBR)", fill=ABY_OUT)
    dq.text((314, 12), "IRIDIUM v4 BACK (WINGS + CRYSTAL)", fill=ABY_OUT)

    qa.paste(render_helm_view(0, 0, 170, draw_face=True), (546, 40))
    qa.paste(render_helm_view(180, 0, 170), (726, 40))
    qa.paste(render_helm_view(90, 0, 170), (906, 40))
    qa.paste(render_helm_view(34, 18, 170, draw_face=True), (1086, 40))
    dq.text((585, 18), "3D HOOD FRONT", fill=ABY_OUT)
    dq.text((768, 18), "3D HOOD BACK", fill=ABY_OUT)
    dq.text((948, 18), "3D HOOD SIDE", fill=ABY_OUT)
    dq.text((1128, 18), "3D HOOD ISO", fill=ABY_OUT)

    qa.paste(alb_h.resize((256, 128), Image.Resampling.NEAREST), (546, 250))
    qa.paste(dat_h.resize((256, 128), Image.Resampling.NEAREST), (826, 250))
    qa.paste(alb_l.resize((256, 128), Image.Resampling.NEAREST), (546, 412))
    qa.paste(dat_l.resize((256, 128), Image.Resampling.NEAREST), (826, 412))
    dq.text((546, 232), "HUMANOID ALBEDO (v4 4x-HD)", fill=ABY_OUT)
    dq.text((826, 232), "HUMANOID PBR (R:POM G:MET B:EMI)", fill=ABY_OUT)
    dq.text((546, 394), "LEGGINGS ALBEDO (v4 4x-HD)", fill=ABY_OUT)
    dq.text((826, 394), "LEGGINGS PBR (R:POM G:MET B:EMI)", fill=ABY_OUT)

    qa.paste(helm_tex.resize((128, 128), Image.Resampling.NEAREST), (1106, 250))
    dq.text((1106, 232), "HELM 64x64 ATLAS", fill=ABY_OUT)

    for idx, nm in enumerate(("iridium_helmet", "iridium_chestplate", "iridium_leggings", "iridium_boots")):
        ic = Image.open(f"{ITEM_TEX}/{nm}.png").resize((64, 64), Image.Resampling.NEAREST)
        qa.paste(ic, (40 + idx * 96, 530), ic)
        dq.text((34 + idx * 96, 602), nm.replace("iridium_", ""), fill=ABY_OUT)

    qa.save(SCRATCH_QA)
    print(f"Saved visual QA preview sheet: {SCRATCH_QA}")


if __name__ == "__main__":
    build_iridium_humanoid()
    build_iridium_leggings()
    helm_els, helm_tex = build_iridium_3d_helmet()
    build_iridium_icons()
    render_visual_qa_sheet(helm_els, helm_tex)
    print("ALL IRIDIUM v4 ASSETS BUILT & QA-VERIFIED!")
