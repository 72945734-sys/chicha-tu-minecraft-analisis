#!/usr/bin/env python3
"""Iridio Oscuro (Eclipse) — Tier 3 Relic Armor Set (`ctm:iridium_dark_*`).

Imposing dark Obsidian-Iridium + Molten Inca Solar Gold + Closed Knight/Paladin Greathelm
variant of the Tier 3 Relic Armor, engineered for Complementary Shaders (Reimagined/Unbound),
LabPBR 1.3 (`_n.png` + `_s.png`), weapon_3d.glsl Core Shader, and native Minecraft 26.3
`light_emission: 15` on all 8 glowing helmet elements:
  1. cosmetics/helm3d_iridium_dark.json + 64x64 albedo + LabPBR _n.png / _s.png
     - 42 clean Blockbench-compatible Java Block/Item elements (<= 45 FPS cap)
     - Fully CLOSED knight faceplate with golden T-visor, Andean breath-vent bevor & glowing eye slits
     - Discrete single-axis rotations (-45, -22.5, 0, 22.5, 45), zero AABB overlaps
     - 8 emissive elements with `light_emission: 15` + `shade: false`
  2. humanoid/iridium_dark.png & humanoid_leggings/iridium_dark.png (256x256 split PBR/POM sheets)
     - Compiled into 256x128 albedo + LabPBR 1.3 _n.png/_s.png via tools/build_shader_pbr_assets.py
     - ZERO #000000 pure black, 100% binary alpha {0, 255}, emissive <= 15%
  3. 4 matching 16x16 inventory icons (iridium_dark_helmet/chestplate/leggings/boots.png)
  4. Visual diagnostic QA sheet saved to /tmp/iridium_dark_v1_qa.png AND assets-source/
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
ASSET_OUT = str(REPO_ROOT / "assets-source/06_ARMADURAS_CLASES/set_iridio_oscuro")
SCRATCH_QA = "/tmp/iridium_dark_v1_qa.png"
ASSET_QA = f"{ASSET_OUT}/PREVIEW_IRIDIUM_DARK_QA.png"

for d in (EQ_H, EQ_L, ITEM_TEX, COS_TEX, COS_MOD, ASSET_OUT):
    os.makedirs(d, exist_ok=True)

# =============================================================================
# ECLIPSE PALETTE — ZERO #000000 PURE BLACK, 100% BINARY ALPHA {0, 255}
# =============================================================================
# 6-step Forged Obsidian-Iridium Alloy
OBS_SPC = (128, 118, 162, 255)  # #8076A2 sharp steel-violet specular ridge
OBS_BRI = (84, 74, 114, 255)    # #544A72 lit forged plate face
OBS_MID = (54, 46, 78, 255)     # #362E4E primary obsidian-iridium tone
OBS_SHD = (36, 30, 54, 255)     # #241E36 beveled plate shadow
OBS_DEP = (24, 19, 38, 255)     # #181326 recessed armor seam
OBS_OUT = (16, 12, 28, 255)     # #100C1C deepest contour (NOT pure #000000!)

# 5-step Molten Inca Solar Gold
GLD_SPC = (255, 244, 168, 255)  # #FFF4A8 blazing gold highlight
GLD_BRI = (248, 210, 86, 255)   # #F8D256 radiant upper bevel
GLD_BAS = (224, 168, 42, 255)   # #E0A82A molten Inca solar gold
GLD_SHD = (168, 112, 22, 255)   # #A87016 warm antique gold shadow
GLD_OUT = (104, 64, 14, 255)    # #68400E carved bronze groove

# 4-step Matte Smoked Abyssal Under-cloth (m < 0.25)
CLT_OUT = (20, 14, 30, 255)     # #140E1E deep shadow visor interior & cloth groove
CLT_BAS = (32, 22, 46, 255)     # #20162E primary matte under-armor cloth
CLT_MID = (48, 34, 68, 255)     # #302244 subtle woven fold
CLT_LIT = (66, 48, 92, 255)     # #42305C ribbed fabric edge

# 6-step Radiant Eclipse Amethyst-Cyan Crystals (strictly gems, eye slits & arcane veins!)
GEM_OUT = (78, 30, 118, 255)    # #4E1E76 deep amethyst rim
GEM_SHD = (128, 52, 196, 255)   # #8034C4 dark glowing facet
GEM_BAS = (178, 88, 245, 255)   # #B258F5 vivid amethyst core
GEM_BRI = (224, 152, 255, 255)  # #E098FF radiant violet highlight
GEM_CYN = (146, 234, 255, 255)  # #92EAFF prismatic cyan spark
GEM_SPC = (255, 248, 255, 255)  # #FFF8FF core bloom spark

# Exact active Minecraft 26.3 Humanoid UV islands scaled 4x (256x128 top half)
ACTIVE_UV_HUMANOID = [
    (80, 64, 111, 79),    # Torso Top
    (64, 80, 159, 127),   # Torso Right, Front, Left, Back
    (176, 64, 191, 79),   # Arm Top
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


def write_labpbr_maps(alb: Image.Image, dat: Image.Image, n_path: str, s_path: str):
    """Generates LabPBR 1.3 _n.png and _s.png maps tuned for Complementary Shaders (dark metal f0=230, gold f0=231, gem f0=195)."""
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
            nb = clamp_int(190.0 + (dh / 255.0) * 65.0)
            na = max(1, dh)
            norm_px[x, y] = (nr, ng, nb, na)

            if de > 20:
                smoothness = clamp_int(215.0 + (de / 255.0) * 30.0, 215, 245)
                f0 = 195  # Amethyst-cyan crystal reflectance
                porosity = 85  # LabPBR 1.3 crystalline subsurface scattering
                emissive = clamp_int((de / 255.0) * 254.0, 1, 254)
            else:
                smoothness = clamp_int(45.0 + (dm / 255.0) * 195.0, 0, 245)
                if dm >= 115:
                    if ar > ab + 35 and ag > ab + 15:
                        f0 = 231  # Molten Inca Solar Gold
                    else:
                        f0 = 230  # Dark Forged Obsidian-Iridium Metal
                else:
                    f0 = clamp_int(10.0 + (dm / 255.0) * 60.0, 0, 229)
                porosity = 0
                emissive = 255  # LabPBR 1.3: 255 = NO emission
            spec_px[x, y] = (smoothness, f0, porosity, emissive)

    norm_img.save(n_path)
    spec_img.save(s_path)


class DarkArmorSheet:
    """256x256 split PBR/POM sheet (top=4x-HD Albedo, bottom=R:Height G:Metal B:Emissive)."""

    def __init__(self):
        self.alb = Image.new("RGBA", (256, 128), (0, 0, 0, 0))
        self.dat = Image.new("RGBA", (256, 128), (0, 0, 0, 255))
        self.da = ImageDraw.Draw(self.alb)
        self.dd = ImageDraw.Draw(self.dat)

    def px(self, x: int, y: int, col, h=0.72, m=0.92, e=0.0):
        ix, iy = int(x), int(y)
        if 0 <= ix < 256 and 0 <= iy < 128:
            self.alb.putpixel((ix, iy), col)
            self.dat.putpixel((ix, iy), (clamp_int(h * 255), clamp_int(m * 255), clamp_int(e * 255), 255))

    def rect(self, x0, y0, x1, y1, col, h=0.72, m=0.92, e=0.0):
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

    def forged_obsidian(self, x0, y0, x1, y1, h=0.78, m=0.94, center_ridge=False):
        """Razor-beveled dark obsidian-iridium alloy plate with high-contrast steel-violet sheen."""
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
                        self.px(x, y, OBS_SPC, h=min(1.0, h + 0.10), m=min(1.0, m + 0.04))
                    elif y == iy1:
                        self.px(x, y, OBS_OUT, h=max(0.28, h - 0.24), m=m)
                    else:
                        self.px(x, y, OBS_DEP, h=max(0.36, h - 0.16), m=m)
                    continue
                if center_ridge:
                    rd = abs(x - cx) / max(0.5, w * 0.5)
                    if rd < 0.16:
                        self.px(x, y, OBS_SPC if ty < 0.65 else OBS_BRI, h=min(1.0, h + 0.14), m=min(1.0, m + 0.04))
                    elif rd < 0.45:
                        self.px(x, y, OBS_BRI if ty < 0.6 else OBS_MID, h=min(1.0, h + 0.04), m=m)
                    elif rd < 0.78:
                        self.px(x, y, OBS_MID if ty < 0.65 else OBS_SHD, h=max(0.40, h - 0.08), m=m)
                    else:
                        self.px(x, y, OBS_SHD if ty < 0.75 else OBS_DEP, h=max(0.32, h - 0.18), m=m)
                else:
                    light = (1.0 - ty) * 0.72 + (1.0 - abs(tx - 0.42) * 1.1) * 0.30
                    if light > 0.78:
                        self.px(x, y, OBS_BRI, h=min(1.0, h + 0.06), m=m)
                    elif light > 0.48:
                        self.px(x, y, OBS_MID, h=h, m=m)
                    elif light > 0.24:
                        self.px(x, y, OBS_SHD, h=max(0.36, h - 0.12), m=m)
                    else:
                        self.px(x, y, OBS_DEP, h=max(0.28, h - 0.20), m=m)

    def solar_gold(self, x0, y0, x1, y1, h=0.95, m=0.99, warm_edge=False, vert=False):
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
                        self.px(x, y, GLD_OUT if (warm_edge and w >= 3) else GLD_SHD, h=max(0.34, h - 0.14), m=m)
                    else:
                        self.px(x, y, GLD_BAS if x > ix0 + 1 else GLD_BRI, h=h, m=m)
                else:
                    if y == iy0:
                        self.px(x, y, GLD_SPC if ht >= 3 else GLD_BRI, h=min(1.0, h + 0.05), m=1.0)
                    elif y == iy1 and ht >= 2:
                        self.px(x, y, GLD_OUT if (warm_edge and ht >= 3) else GLD_SHD, h=max(0.34, h - 0.14), m=m)
                    else:
                        self.px(x, y, GLD_BRI if y == iy0 + 1 else GLD_BAS, h=h, m=m)

    def smoked_cloth(self, x0, y0, x1, y1, base_h=0.14):
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        for y in range(iy0, iy1 + 1):
            for x in range(ix0, ix1 + 1):
                stripe = (y - iy0) % 4
                weave = (x + y) % 2
                if stripe == 0:
                    self.px(x, y, CLT_MID if weave == 0 else CLT_LIT, h=base_h + 0.06, m=0.14)
                elif stripe == 3:
                    self.px(x, y, CLT_OUT, h=max(0.04, base_h - 0.08), m=0.06)
                else:
                    self.px(x, y, CLT_BAS if weave == 0 else CLT_MID, h=base_h, m=0.10)

    def eclipse_gem(self, cx: float, cy: float, rx: float, ry: float, bezel=True, emissive_scale=1.0):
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
                        self.px(x, y, gcol, h=0.96, m=0.99, e=0.0)
                        continue
                else:
                    if d_dia > 1.04:
                        continue
                if d_dia > 0.84:
                    self.px(x, y, GEM_OUT, h=0.88, m=0.78, e=0.65 * emissive_scale)
                elif dx <= 0.0 and dy <= 0.0:
                    col = GEM_SPC if d_dia < 0.36 else (GEM_CYN if d_dia < 0.62 else GEM_BRI)
                    self.px(x, y, col, h=1.0, m=0.88, e=1.0 * emissive_scale)
                elif dx > 0.0 and dy <= 0.0:
                    self.px(x, y, GEM_BRI if d_dia < 0.62 else GEM_BAS, h=0.98, m=0.86, e=0.94 * emissive_scale)
                elif dx <= 0.0 and dy > 0.0:
                    self.px(x, y, GEM_CYN if d_dia < 0.38 else GEM_BAS, h=0.96, m=0.85, e=0.92 * emissive_scale)
                else:
                    self.px(x, y, GEM_SHD if d_dia > 0.56 else GEM_BAS, h=0.92, m=0.80, e=0.80 * emissive_scale)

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
        # Magic signature pixel cleared by build_shader_pbr_assets.py when converting to 256x128 LabPBR
        out.putpixel((0, 0), (19, 77, 131, 255))
        out.save(path)


def build_iridium_dark_humanoid():
    s = DarkArmorSheet()

    # 1. TORSO TOP & SIDES
    s.forged_obsidian(80, 64, 111, 79, h=0.80, m=0.94)
    s.solar_gold(80, 64, 83, 79, h=0.96, m=0.99, vert=True)
    s.solar_gold(108, 64, 111, 79, h=0.96, m=0.99, vert=True)
    s.px(85, 67, GLD_BAS, h=0.92, m=0.98)
    s.px(86, 67, GLD_SPC, h=0.95, m=1.0)
    s.px(106, 67, GLD_BAS, h=0.92, m=0.98)
    s.px(105, 67, GLD_SPC, h=0.95, m=1.0)
    s.cutout(91, 66, 100, 76)
    s.cutout(112, 64, 143, 79)

    for sx in (64, 112):
        s.smoked_cloth(sx, 80, sx + 15, 120, base_h=0.12)
        s.forged_obsidian(sx + 1, 80, sx + 14, 99, h=0.80, m=0.94)
        s.solar_gold(sx, 99, sx + 15, 102, h=0.95, m=0.99, warm_edge=True)
        s.forged_obsidian(sx + 3, 106, sx + 12, 112, h=0.74, m=0.92)
        s.solar_gold(sx + 2, 105, sx + 13, 106, h=0.94, m=0.98)
        s.solar_gold(sx, 116, sx + 15, 120, h=0.95, m=0.99, warm_edge=True)
        s.cutout(sx, 121, sx + 15, 127)

    # 2. TORSO FRONT (x=80..111, y=80..127) — OBSIDIAN CUIRASS + ECLIPSE INTI SUN + 3 FAULD PLATES
    s.smoked_cloth(80, 80, 111, 120, base_h=0.10)
    s.cutout(80, 121, 111, 127)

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
                s.px(x, y, GLD_OUT if y > 102 else GLD_SHD, h=0.48, m=0.82)
            elif dist_edge == 1:
                s.px(x, y, GLD_BAS, h=0.93, m=0.98)
            elif dist_edge == 2:
                s.px(x, y, GLD_SPC if y < 106 else GLD_BRI, h=0.97, m=1.0)
            elif dist_edge == 3:
                s.px(x, y, OBS_OUT, h=0.34, m=0.72)
            else:
                if y <= 102:
                    if dx_c < 0.34:
                        col, hv = OBS_SPC, 0.88
                    elif dx_c < 0.60:
                        col, hv = OBS_BRI, 0.80
                    elif dx_c < 0.82:
                        col, hv = OBS_MID, 0.70
                    else:
                        col, hv = OBS_SHD, 0.56
                    if y in (101, 102) and dx_c > 0.25:
                        col, hv = (OBS_OUT if y == 102 else OBS_DEP), 0.38
                else:
                    # 3 overlapping gold-rimmed obsidian abdominal fauld plates
                    plate_phase = (y - 103) % 5
                    if plate_phase == 0:
                        col, hv = GLD_BAS if dx_c > 0.55 else OBS_SPC, 0.86
                    elif plate_phase == 4:
                        col, hv = OBS_OUT, 0.28
                    elif dx_c < 0.38:
                        col, hv = OBS_BRI, 0.78
                    elif dx_c < 0.70:
                        col, hv = OBS_MID, 0.68
                    else:
                        col, hv = OBS_SHD, 0.54
                s.px(x, y, col, h=hv, m=0.94)

    # Ornate V-collar solar gold gorget
    for dy in range(5):
        s.px(88 + dy, 80 + dy, GLD_SHD, h=0.72, m=0.92)
        s.px(89 + dy, 80 + dy, GLD_BAS, h=0.93, m=0.98)
        s.px(90 + dy, 80 + dy, GLD_SPC, h=0.98, m=1.0)
        s.px(103 - dy, 80 + dy, GLD_SHD, h=0.72, m=0.92)
        s.px(102 - dy, 80 + dy, GLD_BAS, h=0.93, m=0.98)
        s.px(101 - dy, 80 + dy, GLD_SPC, h=0.98, m=1.0)
    s.solar_gold(91, 82, 100, 84, h=0.96, m=0.99)
    s.cutout(92, 80, 99, 81)

    # Andean step-fret (greca) gold inlays + glowing violet-cyan cores
    greca_l = ["GGGG", "G..G", "GG.G"]
    for ry, row in enumerate(greca_l):
        for rx, ch in enumerate(row):
            if ch == "G":
                s.px(84 + rx, 84 + ry, GLD_SPC if ry == 0 else GLD_BAS, h=0.95, m=0.99)
                s.px(107 - rx, 84 + ry, GLD_SPC if ry == 0 else GLD_BAS, h=0.95, m=0.99)
            else:
                s.px(84 + rx, 84 + ry, OBS_DEP, h=0.38, m=0.78)
                s.px(107 - rx, 84 + ry, OBS_DEP, h=0.38, m=0.78)
    for gx in (85, 86, 105, 106):
        s.px(gx, 85, GEM_CYN if gx in (85, 106) else GEM_BRI, h=0.96, m=0.88, e=0.92)

    # Blazing Inca Eclipse-Sun golden medallion (8 rays + cardinal violet-cyan sparks)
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
        s.px(95 + dx, 93 + dy, col, h=0.96, m=0.99)
        if dx == 0:
            s.px(96, 93 + dy, col, h=0.96, m=0.99)
    for sx, sy, scol in (
        (95, 86, GEM_CYN), (96, 86, GEM_SPC),
        (95, 99, GEM_BRI), (96, 99, GEM_CYN),
        (88, 93, GEM_CYN), (103, 93, GEM_CYN),
    ):
        s.px(sx, sy, scol, h=0.98, m=0.88, e=0.96)

    # Pectoral golden wing accents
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
                    s.px(px_x, py_y, GLD_BAS, h=0.95, m=0.99)
                elif ch == "o":
                    s.px(px_x, py_y, GLD_OUT, h=0.28, m=0.55)

    # Vertical gold midline + glowing eclipse energy pips
    s.solar_gold(94, 99, 97, 116, h=0.95, m=0.99, vert=True)
    s.rect(95, 100, 96, 115, GLD_SPC, h=0.98, m=1.0)
    for my in (103, 107, 111, 114):
        s.px(95, my, GEM_CYN if my in (103, 111) else GEM_BRI, h=0.98, m=0.88, e=0.92)
        s.px(96, my, GEM_SPC if my == 103 else GEM_BRI, h=0.98, m=0.88, e=0.92)
    for i in range(4):
        s.px(93 - i, 103 + i // 2, GLD_BAS, h=0.92, m=0.98)
        s.px(98 + i, 103 + i // 2, GLD_BAS, h=0.92, m=0.98)

    s.eclipse_gem(95.5, 93.0, 3.6, 4.4, bezel=True)
    s.solar_gold(80, 117, 90, 120, h=0.95, m=0.99, warm_edge=True)
    s.solar_gold(101, 117, 111, 120, h=0.95, m=0.99, warm_edge=True)
    s.eclipse_gem(95.5, 118.5, 2.8, 2.5, bezel=True)
    s.cutout(80, 121, 90, 127)
    s.cutout(101, 121, 111, 127)

    # 3. TORSO BACK (x=128..159, y=80..127) — CONDOR ECLIPSE WINGS + DORSAL CRYSTAL
    s.smoked_cloth(128, 80, 159, 120, base_h=0.10)
    s.cutout(128, 121, 159, 127)
    s.forged_obsidian(128, 80, 159, 117, h=0.78, m=0.94, center_ridge=True)
    s.rect(133, 104, 133, 116, OBS_OUT, h=0.34, m=0.78)
    s.rect(154, 104, 154, 116, OBS_OUT, h=0.34, m=0.78)
    s.rect(134, 104, 134, 116, OBS_SPC, h=0.86, m=0.96)
    s.rect(153, 104, 153, 116, OBS_SHD, h=0.48, m=0.88)

    for i in range(11):
        s.px(133 + i, 104 + i // 2, GLD_OUT, h=0.34, m=0.60)
        s.px(133 + i, 103 + i // 2, GLD_BAS, h=0.94, m=0.98)
        s.px(133 + i, 102 + i // 2, GLD_SPC, h=0.98, m=1.0)
        s.px(154 - i, 104 + i // 2, GLD_OUT, h=0.34, m=0.60)
        s.px(154 - i, 103 + i // 2, GLD_BAS, h=0.94, m=0.98)
        s.px(154 - i, 102 + i // 2, GLD_SPC, h=0.98, m=1.0)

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
                    s.px(px_x, py_y, GLD_BRI if ry < 6 else GLD_BAS, h=0.95, m=0.99)
                elif ch == "o":
                    s.px(px_x, py_y, GLD_OUT, h=0.22, m=0.50)
    for gy, gx0, gx1 in ((85, 129, 139), (89, 131, 140), (93, 133, 140)):
        s.rect(gx0, gy, gx1, gy, GLD_SHD, h=0.30, m=0.72)
        s.rect(287 - gx1, gy, 287 - gx0, gy, GLD_SHD, h=0.30, m=0.72)
    # Glowing amethyst-cyan energy veins along both back wings
    for wx_off, wy in ((2, 83), (3, 84), (4, 86), (5, 87), (6, 88), (7, 90), (8, 91), (9, 92)):
        ecol = GEM_CYN if wy % 2 == 0 else GEM_BRI
        s.px(128 + wx_off, wy, ecol, h=0.98, m=0.88, e=0.96)
        s.px(159 - wx_off, wy, ecol, h=0.98, m=0.88, e=0.96)
    for sy in (87, 92, 97):
        s.px(139, sy, GEM_CYN if sy == 92 else GEM_BRI, h=0.98, m=0.88, e=0.98)
        s.px(148, sy, GEM_CYN if sy == 92 else GEM_BRI, h=0.98, m=0.88, e=0.98)

    s.eclipse_gem(143.5, 93.0, 3.2, 8.0, bezel=True)

    s.forged_obsidian(128, 117, 159, 120, h=0.80, m=0.94)
    s.rect(128, 117, 159, 117, GLD_BAS, h=0.92, m=0.98)
    s.rect(137, 117, 150, 120, OBS_MID, h=0.80, m=0.22)
    s.solar_gold(136, 117, 137, 120, h=0.95, m=0.99, vert=True)
    s.solar_gold(150, 117, 151, 120, h=0.95, m=0.99, vert=True)

    # 4. ARMS — 2-TIER OBSIDIAN/GOLD PAULDRONS + RIBBED SLEEVES + GLOWING GAUNTLETS
    s.forged_obsidian(176, 64, 191, 79, h=0.88, m=0.96, center_ridge=True)
    s.solar_gold(189, 64, 191, 79, h=0.96, m=0.99, vert=True)
    s.solar_gold(176, 64, 178, 79, h=0.96, m=0.99, vert=True)
    s.cutout(192, 64, 207, 79)
    s.cutout(160, 121, 223, 127)

    for ax in (160, 176, 192, 208):
        if ax == 192:
            s.forged_obsidian(ax, 80, ax + 15, 86, h=0.78, m=0.92)
            s.solar_gold(ax, 87, ax + 15, 88, h=0.92, m=0.98)
            s.smoked_cloth(ax, 89, ax + 15, 104, base_h=0.10)
        else:
            s.forged_obsidian(ax, 80, ax + 15, 85, h=0.90, m=0.96, center_ridge=(ax == 160))
            s.solar_gold(ax, 85, ax + 15, 86, h=0.96, m=0.99)
            s.forged_obsidian(ax, 87, ax + 15, 90, h=0.86, m=0.96)
            s.solar_gold(ax, 90, ax + 15, 92, h=0.96, m=0.99, warm_edge=True)
            if ax == 176:
                s.solar_gold(ax + 13, 80, ax + 15, 91, h=0.96, m=0.99, vert=True)
            elif ax == 208:
                s.solar_gold(ax, 80, ax + 2, 91, h=0.96, m=0.99, vert=True)
            elif ax == 160:
                for k in range(5):
                    s.px(ax + 3 + k, 82 + abs(k - 4), GLD_SPC if k < 2 else GLD_BAS, h=0.98, m=1.0)
                    s.px(ax + 12 - k, 82 + abs(k - 4), GLD_SPC if k < 2 else GLD_BAS, h=0.98, m=1.0)
                s.px(ax + 7, 83, GEM_CYN, h=0.98, m=0.88, e=0.98)
                s.px(ax + 8, 83, GEM_SPC, h=1.0, m=0.88, e=1.0)
                s.px(ax + 7, 84, GEM_BRI, h=0.96, m=0.86, e=0.92)
                s.px(ax + 8, 84, GEM_BRI, h=0.96, m=0.86, e=0.92)
            s.smoked_cloth(ax, 93, ax + 15, 103, base_h=0.12)
            s.solar_gold(ax, 96, ax + 15, 98, h=0.94, m=0.99, warm_edge=True)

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
            s.px(ax + ci, elbow_y + 1, GLD_BAS, h=0.96, m=0.99)
            s.px(ax + ci, elbow_y + 2, GLD_OUT, h=0.40, m=0.65)
            center_d = abs(ci - 7.5)
            for y in range(elbow_y + 3, 117):
                if y == 116:
                    col, hv = OBS_OUT, 0.34
                elif center_d < 2.2:
                    col, hv = OBS_SPC if y < 112 else OBS_BRI, 0.92
                elif center_d < 4.8:
                    col, hv = OBS_BRI if y < 111 else OBS_MID, 0.84
                elif center_d < 6.8:
                    col, hv = OBS_MID, 0.72
                else:
                    col, hv = OBS_SHD, 0.56
                s.px(ax + ci, y, col, h=hv, m=0.96)

        s.solar_gold(ax, 117, ax + 15, 120, h=0.96, m=0.99, warm_edge=True)
        if ax in (160, 176):
            for ry in (108, 110, 111, 113, 114):
                s.px(ax + 7, ry, GEM_CYN if ry in (108, 111) else GEM_BRI, h=0.96, m=0.88, e=0.94)
                s.px(ax + 8, ry, GEM_SPC if ry == 111 else GEM_BRI, h=0.96, m=0.88, e=0.94)
        if ax == 176:
            s.solar_gold(ax, 115, ax + 4, 117, h=0.98, m=1.0)
        elif ax == 208:
            s.solar_gold(ax + 11, 115, ax + 15, 117, h=0.98, m=1.0)
        elif ax == 160:
            s.solar_gold(ax + 4, 115, ax + 11, 117, h=0.98, m=1.0)

    # 5. BOOTS / SABATONS (u=0..63, y=111..127)
    s.cutout(0, 80, 63, 110)
    s.rect(32, 64, 47, 79, GLD_OUT, h=0.60, m=0.55)

    for bx in (0, 16, 32, 48):
        s.forged_obsidian(bx, 111, bx + 15, 125, h=0.86, m=0.96, center_ridge=(bx in (16, 48)))
        if bx == 16:
            s.solar_gold(bx, 117, bx + 15, 119, h=0.96, m=0.99, warm_edge=True)
            s.rect(bx + 6, 115, bx + 9, 117, GLD_SPC, h=0.98, m=1.0)
            s.px(bx + 7, 114, GLD_SPC, h=1.0, m=1.0)
            s.px(bx + 8, 114, GLD_SPC, h=1.0, m=1.0)
            s.px(bx + 7, 118, GEM_CYN, h=0.98, m=0.88, e=0.98)
            s.px(bx + 8, 118, GEM_SPC, h=1.0, m=0.88, e=1.0)
            s.forged_obsidian(bx + 1, 120, bx + 14, 123, h=0.92, m=0.96, center_ridge=True)
            s.solar_gold(bx, 124, bx + 4, 127, h=0.94, m=0.98, warm_edge=True)
            s.solar_gold(bx + 11, 124, bx + 15, 127, h=0.94, m=0.98, warm_edge=True)
            s.solar_gold(bx, 125, bx + 15, 127, h=0.90, m=0.96, warm_edge=True)
        elif bx == 48:
            s.solar_gold(bx, 117, bx + 15, 119, h=0.95, m=0.99, warm_edge=True)
            s.solar_gold(bx, 125, bx + 15, 127, h=0.90, m=0.96, warm_edge=True)
            s.eclipse_gem(bx + 12.5, 122.0, 1.8, 2.2, bezel=False)
        elif bx == 0:
            s.solar_gold(bx, 117, bx + 15, 119, h=0.95, m=0.99, warm_edge=True)
            s.solar_gold(bx, 125, bx + 15, 127, h=0.90, m=0.96, warm_edge=True)
            s.eclipse_gem(bx + 7.5, 122.0, 2.0, 2.4, bezel=False)
        else:
            s.solar_gold(bx, 117, bx + 15, 119, h=0.92, m=0.96)
            s.solar_gold(bx, 125, bx + 15, 127, h=0.88, m=0.94)

    out_path = f"{EQ_H}/iridium_dark.png"
    s.save(out_path, ACTIVE_UV_HUMANOID, "humanoid/iridium_dark.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_iridium_dark.png")


def build_iridium_dark_leggings():
    s = DarkArmorSheet()

    # 1. HIP / WAISTBAND
    for wx, ww in ((64, 16), (80, 32), (112, 16), (128, 32)):
        s.smoked_cloth(wx, 120, wx + ww - 1, 127, base_h=0.10)

    s.forged_obsidian(80, 120, 86, 127, h=0.84, m=0.94)
    s.solar_gold(86, 120, 87, 127, h=0.95, m=0.99, vert=True)
    s.forged_obsidian(105, 120, 111, 127, h=0.84, m=0.94)
    s.solar_gold(104, 120, 105, 127, h=0.95, m=0.99, vert=True)
    s.rect(90, 120, 101, 127, OBS_MID, h=0.76, m=0.14)
    s.rect(91, 120, 92, 127, OBS_SHD, h=0.72, m=0.12)
    s.rect(99, 120, 100, 127, OBS_SHD, h=0.72, m=0.12)
    s.solar_gold(94, 120, 97, 127, h=0.96, m=0.99, vert=True)
    s.solar_gold(89, 120, 90, 127, h=0.95, m=0.99, vert=True)
    s.solar_gold(101, 120, 102, 127, h=0.95, m=0.99, vert=True)

    s.forged_obsidian(128, 120, 134, 127, h=0.84, m=0.94)
    s.solar_gold(134, 120, 135, 127, h=0.95, m=0.99, vert=True)
    s.forged_obsidian(153, 120, 159, 127, h=0.84, m=0.94)
    s.solar_gold(152, 120, 153, 127, h=0.95, m=0.99, vert=True)
    s.rect(137, 120, 150, 127, OBS_MID, h=0.76, m=0.14)
    s.rect(138, 120, 141, 127, OBS_BRI, h=0.78, m=0.14)
    s.rect(146, 120, 149, 127, OBS_SHD, h=0.72, m=0.12)
    s.solar_gold(136, 120, 137, 127, h=0.95, m=0.99, vert=True)
    s.solar_gold(150, 120, 151, 127, h=0.95, m=0.99, vert=True)

    # 2. ROYAL DARK TABARDS, HIP TASSETS & WINGED KNEE-GUARDS
    s.smoked_cloth(16, 64, 31, 79, base_h=0.16)
    s.cutout(0, 114, 63, 127)

    for lx in (0, 16, 32, 48):
        s.smoked_cloth(lx, 80, lx + 15, 113, base_h=0.16)

        if lx == 16:  # FRONT LEG
            for dy in range(10):
                w_hip = max(2, 6 - dy // 2)
                for dx in range(w_hip):
                    col = OBS_SPC if dx == 0 else (OBS_BRI if dx < w_hip - 1 else OBS_MID)
                    s.px(lx + dx, 80 + dy, col, h=0.84, m=0.94)
                s.px(lx + w_hip, 80 + dy, GLD_BAS, h=0.95, m=0.99)
            s.solar_gold(lx, 89, lx + 3, 90, h=0.95, m=0.99)

            for ci in range(8):
                peak_y = 101 + abs(ci - 3)
                s.px(lx + ci, peak_y, GLD_SPC, h=0.98, m=1.0)
                s.px(lx + ci, peak_y + 1, GLD_BAS, h=0.95, m=0.99)
                s.px(lx + ci, peak_y + 2, GLD_OUT, h=0.38, m=0.65)
                for y in range(peak_y + 3, 114):
                    col = OBS_SPC if ci in (2, 3, 4) else (OBS_MID if ci in (1, 5) else OBS_SHD)
                    s.px(lx + ci, y, col, h=0.86, m=0.96)
            s.eclipse_gem(lx + 3.5, 107.0, 2.0, 2.4, bezel=False)

            for y in range(80, 114):
                inset = max(0, (y - 109) * 2)
                tx0 = lx + 8 + inset
                if tx0 <= lx + 15:
                    for tx in range(tx0, lx + 16):
                        if tx == tx0:
                            s.px(tx, y, GLD_BAS, h=0.95, m=0.99)
                        elif tx == tx0 + 1:
                            s.px(tx, y, GLD_SPC if y < 109 else GLD_BAS, h=0.97, m=1.0)
                        elif tx >= lx + 13:
                            s.px(tx, y, GLD_SPC if tx == lx + 13 else GLD_BAS, h=0.95, m=0.99)
                        else:
                            fcol = OBS_BRI if tx == lx + 11 else (OBS_MID if tx == lx + 10 else OBS_SHD)
                            s.px(tx, y, fcol, h=0.74, m=0.16)
            # Glowing Andean chakana rune near lower front tabard hem
            s.px(lx + 11, 104, GLD_BAS, h=0.94, m=0.98)
            s.px(lx + 10, 105, GLD_SPC, h=0.96, m=1.0)
            s.px(lx + 12, 105, GLD_SHD, h=0.88, m=0.94)
            s.px(lx + 11, 105, GEM_CYN, h=0.98, m=0.88, e=0.96)
            s.px(lx + 11, 106, GEM_SPC, h=1.0, m=0.88, e=1.0)
            s.px(lx + 10, 106, GEM_BRI, h=0.96, m=0.86, e=0.92)
            s.px(lx + 12, 106, GEM_BRI, h=0.96, m=0.86, e=0.92)
            s.px(lx + 11, 107, GEM_BAS, h=0.94, m=0.84, e=0.88)
            s.px(lx + 11, 108, GLD_BAS, h=0.94, m=0.98)

        elif lx == 48:  # BACK LEG
            for dy in range(10):
                w_hip = max(2, 6 - dy // 2)
                for dx in range(w_hip):
                    col = OBS_BRI if dx < w_hip - 1 else OBS_MID
                    s.px(lx + 15 - dx, 80 + dy, col, h=0.82, m=0.94)
                s.px(lx + 15 - w_hip, 80 + dy, GLD_BAS, h=0.95, m=0.99)
            s.solar_gold(lx + 12, 89, lx + 15, 90, h=0.95, m=0.99)
            s.solar_gold(lx + 8, 105, lx + 15, 107, h=0.95, m=0.99, warm_edge=True)
            s.forged_obsidian(lx + 8, 108, lx + 15, 113, h=0.86, m=0.96)

            for y in range(80, 110):
                for tx in range(lx, lx + 6):
                    fcol = OBS_BRI if tx in (lx + 1, lx + 2) else (OBS_MID if tx in (lx, lx + 3) else OBS_SHD)
                    s.px(tx, y, fcol, h=0.76, m=0.16)
            for tx in range(lx, lx + 6):
                s.px(tx, 106 if (tx - lx) % 2 == 0 else 107, GLD_BRI if (tx - lx) % 2 == 0 else GLD_SHD, h=0.92, m=0.96)
            s.px(lx + 2, 102, GEM_CYN, h=0.98, m=0.88, e=0.95)
            s.px(lx + 1, 103, GEM_BRI, h=0.96, m=0.86, e=0.90)
            s.px(lx + 2, 103, GEM_SPC, h=1.0, m=0.88, e=1.0)
            s.px(lx + 3, 103, GEM_BRI, h=0.96, m=0.86, e=0.90)
            s.px(lx + 2, 104, GEM_BAS, h=0.94, m=0.84, e=0.86)
            s.solar_gold(lx + 6, 80, lx + 7, 112, h=0.95, m=0.99, vert=True)
            s.solar_gold(lx, 110, lx + 7, 112, h=0.95, m=0.99, warm_edge=True)

        elif lx == 0:  # OUTER LEG
            s.forged_obsidian(lx, 80, lx + 15, 88, h=0.84, m=0.94)
            s.solar_gold(lx, 88, lx + 15, 90, h=0.95, m=0.99, warm_edge=True)
            s.solar_gold(lx, 104, lx + 15, 106, h=0.95, m=0.99, warm_edge=True)
            s.forged_obsidian(lx, 107, lx + 15, 113, h=0.86, m=0.96)

    out_path = f"{EQ_L}/iridium_dark.png"
    s.save(out_path, ACTIVE_UV_LEGGINGS, "humanoid_leggings/iridium_dark.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_leggings_iridium_dark.png")


def build_iridium_dark_3d_helmet():
    """Builds helm3d_iridium_dark.json (42 elements <= 45, fully closed knight greathelm, 8 glowing elements)."""
    tex = Image.new("RGBA", (64, 64), CLT_OUT)
    dat = Image.new("RGBA", (64, 64), (32, 20, 0, 255))

    def hpx(x, y, col, h=0.78, m=0.94, e=0.0):
        tex.putpixel((x, y), col)
        dat.putpixel((x, y), (clamp_int(h * 255), clamp_int(m * 255), clamp_int(e * 255), 255))

    def paint_tile(tx: int, ty: int, fn):
        fn(tx * 8, ty * 8)

    def tile_obs_main(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dy == 0 or dx == 0:
                    col, hv = OBS_SPC, 0.90
                elif dy == 7:
                    col, hv = OBS_OUT, 0.34
                elif dx == 7:
                    col, hv = OBS_DEP, 0.48
                elif dy <= 3:
                    col, hv = OBS_BRI, 0.82
                elif dy <= 5:
                    col, hv = OBS_MID, 0.72
                else:
                    col, hv = OBS_SHD, 0.56
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.95)

    def tile_obs_cheek(x0, y0):
        tile_obs_main(x0, y0)
        # Sculpted golden Andean corner trim & rivet
        for dx in range(1, 5):
            hpx(x0 + dx, y0 + 5, GLD_BAS if dx < 4 else GLD_SHD, h=0.92, m=0.98)
        hpx(x0 + 2, y0 + 6, GLD_SPC, h=0.96, m=1.0)
        hpx(x0 + 3, y0 + 6, GLD_OUT, h=0.40, m=0.68)

    def tile_obs_bevor(x0, y0):
        # Fully closed armored knight faceplate / mouthguard with vertical golden center spine & breath vents
        tile_obs_main(x0, y0)
        for dy in range(8):
            hpx(x0 + 3, y0 + dy, GLD_SPC if dy < 5 else GLD_BRI, h=0.98, m=1.0)
            hpx(x0 + 4, y0 + dy, GLD_BAS if dy < 6 else GLD_SHD, h=0.94, m=0.98)
        for vy in (2, 4, 6):
            hpx(x0 + 1, y0 + vy, CLT_OUT, h=0.14, m=0.20)
            hpx(x0 + 6, y0 + vy, CLT_OUT, h=0.14, m=0.20)

    def tile_obs_crown_cap(x0, y0):
        for dy in range(8):
            for dx in range(8):
                dist = max(abs(dx - 3.5), abs(dy - 3.5))
                if dist < 1.8:
                    col, hv = OBS_SPC, 0.92
                elif dist < 2.8:
                    col, hv = OBS_BRI, 0.84
                elif dist < 3.6:
                    col, hv = OBS_MID, 0.72
                else:
                    col, hv = OBS_SHD, 0.52
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.95)

    def tile_gold_greca(x0, y0):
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
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.99)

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
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.99)

    def tile_gold_crest(x0, y0):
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

    def tile_matte_shadow(x0, y0):
        for dy in range(8):
            for dx in range(8):
                hpx(x0 + dx, y0 + dy, CLT_OUT, h=0.04, m=0.04)

    def make_dark_wing_feather(x0, y0, mode: str, flip=False):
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
                    barb = (sx + dy) % 3 == 0
                    if barb and sx >= 4:
                        col, hv = OBS_OUT, 0.38
                    elif dy <= 2:
                        col, hv = OBS_SPC, 0.90
                    elif dy <= 5:
                        col, hv = OBS_BRI, 0.80
                    else:
                        col, hv = OBS_MID, 0.68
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
                        hpx(x0 + dx, y0 + dy, GEM_OUT, h=0.88, m=0.78, e=0.68)
                    elif dx <= 3 and dy <= 3:
                        col = GEM_SPC if dist < 1.3 else GEM_CYN
                        hpx(x0 + dx, y0 + dy, col, h=1.0, m=0.88, e=1.0)
                    elif dx >= 4 and dy >= 4:
                        hpx(x0 + dx, y0 + dy, GEM_SHD, h=0.90, m=0.80, e=0.82)
                    else:
                        col = GEM_BRI if dy < 4 else GEM_BAS
                        hpx(x0 + dx, y0 + dy, col, h=0.96, m=0.86, e=0.96)
                else:
                    hpx(x0 + dx, y0 + dy, GLD_BRI if (dx + dy < 7) else GLD_SHD, h=0.95, m=0.99)

    def tile_gem_orb(x0, y0):
        for dy in range(8):
            for dx in range(8):
                r = math.hypot(dx - 3.5, dy - 3.5)
                if r <= 2.9:
                    if r > 2.2:
                        hpx(x0 + dx, y0 + dy, GEM_OUT, h=0.86, m=0.78, e=0.64)
                    elif dx <= 3 and dy <= 3:
                        col = GEM_SPC if r < 1.1 else GEM_CYN
                        hpx(x0 + dx, y0 + dy, col, h=1.0, m=0.88, e=1.0)
                    else:
                        hpx(x0 + dx, y0 + dy, GEM_BRI if dy < 4 else GEM_BAS, h=0.96, m=0.85, e=0.95)
                else:
                    hpx(x0 + dx, y0 + dy, GLD_BAS if r < 3.6 else GLD_OUT, h=0.90, m=0.96)

    def tile_obs_side_trim(x0, y0):
        tile_obs_main(x0, y0)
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

    def tile_obs_brow(x0, y0):
        tile_obs_main(x0, y0)
        for dx in range(8):
            hpx(x0 + dx, y0 + 6, GLD_SPC if dx % 2 == 0 else GLD_BAS, h=0.96, m=0.99)
            hpx(x0 + dx, y0 + 7, GLD_OUT, h=0.40, m=0.68)

    def tile_obs_neck_guard(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dy in (2, 5):
                    col, hv = GLD_BAS if dx % 2 == 0 else GLD_SHD, 0.90
                elif dy == 7:
                    col, hv = GLD_OUT, 0.38
                elif dx in (2, 5):
                    col, hv = OBS_BRI, 0.80
                else:
                    col, hv = OBS_MID if dy < 5 else OBS_SHD, 0.68
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.95)

    def tile_eclipse_energy(x0, y0):
        for dy in range(8):
            for dx in range(8):
                if dy in (3, 4) or dx in (3, 4):
                    col, hv = (GEM_SPC if (dx + dy) % 2 == 0 else GEM_CYN), 1.0
                elif dx in (2, 5) or dy in (2, 5):
                    col, hv = GEM_BRI, 0.96
                else:
                    col, hv = GEM_BAS, 0.90
                hpx(x0 + dx, y0 + dy, col, h=hv, m=0.88, e=1.0)

    def tile_gold_back_buckle(x0, y0):
        tile_gold_greca(x0, y0)
        for dy in range(2, 6):
            for dx in range(2, 6):
                if abs(dx - 3.5) + abs(dy - 3.5) <= 1.8:
                    hpx(x0 + dx, y0 + dy, GEM_BRI if (dx + dy < 7) else GEM_SHD, h=0.96, m=0.85, e=0.94)

    # Paint all tiles cleanly on 8x8 grid
    paint_tile(0, 0, tile_obs_main)                                          # 0
    paint_tile(1, 0, tile_obs_cheek)                                         # 1
    paint_tile(2, 0, tile_obs_bevor)                                         # 2
    paint_tile(3, 0, tile_obs_crown_cap)                                     # 3
    paint_tile(4, 0, tile_gold_greca)                                        # 4
    paint_tile(5, 0, tile_gold_visor)                                        # 5
    paint_tile(6, 0, tile_gold_crest)                                        # 6
    paint_tile(7, 0, tile_matte_shadow)                                      # 7

    paint_tile(0, 1, lambda x, y: make_dark_wing_feather(x, y, "hi", False)) # 8
    paint_tile(1, 1, lambda x, y: make_dark_wing_feather(x, y, "mid", False))# 9
    paint_tile(2, 1, lambda x, y: make_dark_wing_feather(x, y, "tip", False))# 10
    paint_tile(3, 1, tile_wing_gold_spine)                                   # 11
    paint_tile(4, 1, tile_gem_diamond)                                       # 12
    paint_tile(5, 1, tile_gem_orb)                                           # 13
    paint_tile(6, 1, tile_obs_side_trim)                                     # 14
    paint_tile(7, 1, tile_gold_spine_ridge)                                  # 15

    paint_tile(0, 2, lambda x, y: make_dark_wing_feather(x, y, "hi", True))  # 16
    paint_tile(1, 2, lambda x, y: make_dark_wing_feather(x, y, "mid", True)) # 17
    paint_tile(2, 2, lambda x, y: make_dark_wing_feather(x, y, "tip", True)) # 18
    paint_tile(3, 2, tile_obs_brow)                                          # 19
    paint_tile(4, 2, tile_obs_neck_guard)                                    # 20
    paint_tile(5, 2, tile_gold_back_buckle)                                  # 21
    paint_tile(6, 2, tile_eclipse_energy)                                    # 22: eye slits & wing veins

    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x, y))
            assert a in (0, 255), "Non-binary alpha in helm3d_iridium_dark.png"
            assert not (r == 0 and g == 0 and b == 0), "Pure #000000 in helm3d_iridium_dark.png"

    tex.save(f"{COS_TEX}/helm3d_iridium_dark.png")
    tex.save(f"{ASSET_OUT}/helm3d_iridium_dark.png")
    write_labpbr_maps(tex, dat, f"{COS_TEX}/helm3d_iridium_dark_n.png", f"{COS_TEX}/helm3d_iridium_dark_s.png")
    write_labpbr_maps(tex, dat, f"{ASSET_OUT}/helm3d_iridium_dark_n.png", f"{ASSET_OUT}/helm3d_iridium_dark_s.png")

    def uv_tile(idx: int):
        tx, ty = idx % 8, idx // 8
        return [
            round(tx * 2.0 + 0.06, 3),
            round(ty * 2.0 + 0.06, 3),
            round(tx * 2.0 + 1.94, 3),
            round(ty * 2.0 + 1.94, 3),
        ]

    MATTE_TILES = {7}
    GEM_TILES = {12, 13}
    ENERGY_TILES = {22}

    def cube(name, frm, to, tile_default, face_tiles=None, shade=True, rotation=None, light_emission=None):
        ft = face_tiles or {}
        faces = {}
        for f in ("north", "south", "east", "west", "up", "down"):
            t_idx = ft.get(f, tile_default)
            face_obj = {"uv": uv_tile(t_idx), "texture": "#0"}
            if t_idx in ENERGY_TILES:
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

    # 42 Clean Non-Overlapping Closed Knight Greathelm Elements (8 glowing elements!)
    els = [
        # ---- 1. GREATHELM DOME & ARMORED SHELL (6 elements) ----
        cube("dome_crown",       [1.2, 13.4, 1.2], [14.8, 15.0, 14.8], 3, {"down": 7}),
        cube("dome_crest",       [2.6, 15.0, 2.2], [13.4, 15.8, 14.0], 0, {"down": 7}),
        cube("dome_spine_gold",  [7.2, 15.8, 1.4], [8.8, 16.4, 14.6],  15),
        cube("side_wall_L",      [1.0, 2.0, 1.8],  [2.2, 12.2, 14.2],  14, {"east": 7}),
        cube("side_wall_R",      [13.8, 2.0, 1.8], [15.0, 12.2, 14.2], 14, {"west": 7}),
        cube("front_brow_band",  [1.0, 9.2, 0.8],  [15.0, 13.4, 1.8],  19, {"south": 7}),

        # ---- 2. FULLY CLOSED KNIGHT FACEPLATE, T-VISOR & GLOWING EYE SLITS (14 elements) ----
        cube("visor_recess",     [2.2, 6.4, 1.35], [13.8, 9.2, 1.85],  7),
        cube("visor_nose_bar",   [7.3, 6.2, 0.45], [8.7, 9.2, 1.35],   5, {"south": 7}),
        cube("visor_brow_L",     [2.2, 8.6, 0.50], [7.3, 9.2, 1.35],   4, {"down": 7}),
        cube("visor_brow_R",     [8.7, 8.6, 0.50], [13.8, 9.2, 1.35],  4, {"down": 7}),
        cube("visor_eye_L",      [3.4, 7.2, 1.15], [6.6, 8.0, 1.35],   22, shade=False, light_emission=15),
        cube("visor_eye_R",      [9.4, 7.2, 1.15], [12.6, 8.0, 1.35],  22, shade=False, light_emission=15),
        cube("cheek_plate_L",    [1.0, 2.0, 0.75], [4.2, 6.4, 1.8],    1, {"south": 7}),
        cube("cheek_plate_R",    [11.8, 2.0, 0.75],[15.0, 6.4, 1.8],   1, {"south": 7}),
        cube("cheek_outer_L",    [1.0, 6.4, 0.75], [2.2, 9.2, 1.8],    1, {"south": 7}),
        cube("cheek_outer_R",    [13.8, 6.4, 0.75],[15.0, 9.2, 1.8],   1, {"south": 7}),
        cube("face_bevor_mid",   [4.2, 2.0, 0.70], [11.8, 6.2, 1.8],   2, {"south": 7}),
        cube("visor_chin_trim",  [4.2, 2.0, 0.45], [11.8, 2.65, 0.70], 4, {"south": 7}),
        cube("visor_lower_rim_L",[4.2, 6.2, 0.50], [7.3, 6.8, 0.75],   4, {"up": 7, "south": 7}),
        cube("visor_lower_rim_R",[8.7, 6.2, 0.50], [11.8, 6.8, 0.75],  4, {"up": 7, "south": 7}),

        # ---- 3. IMPERIAL ECLIPSE INCA 3-PEAK V-CROWN (5 elements) ----
        cube("crown_center",     [6.5, 12.6, 0.15], [9.5, 15.8, 0.78], 6),
        cube("crown_peak_top",   [7.3, 15.8, 0.22], [8.7, 17.5, 0.75], 6),
        cube("crown_irid_gem",   [6.9, 13.0, -0.22],[9.1, 15.3, 0.15], 12, shade=False, light_emission=15),
        cube("crown_spike_L",    [4.4, 13.4, 0.25], [6.4, 16.6, 0.76], 6,
             rotation={"origin": [5.8, 13.6, 0.5], "axis": "z", "angle": 22.5}),
        cube("crown_spike_R",    [9.6, 13.4, 0.25], [11.6, 16.6, 0.76], 6,
             rotation={"origin": [10.2, 13.6, 0.5], "axis": "z", "angle": -22.5}),

        # ---- 4. SWEEPING 3-TIER DARK CONDOR ARMORED WINGS + ORBS & ENERGY RIBS (10 elements) ----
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
        cube("wing_glow_L",      [-1.35, 13.1, 6.3],[-1.18, 16.0, 7.1], 22, shade=False, light_emission=15,
             rotation={"origin": [-0.15, 12.9, 6.5], "axis": "z", "angle": 22.5}),
        cube("wing_glow_R",      [17.18, 13.1, 6.3],[17.35, 16.0, 7.1], 22, shade=False, light_emission=15,
             rotation={"origin": [16.15, 12.9, 6.5], "axis": "z", "angle": -22.5}),
        cube("wing_L_tip",       [-2.1, 15.1, 5.9], [-0.75, 19.0, 9.5],10, {"west": 10, "east": 18, "north": 11},
             rotation={"origin": [-1.0, 15.3, 6.9], "axis": "z", "angle": 45}),
        cube("wing_R_tip",       [16.75, 15.1, 5.9],[18.1, 19.0, 9.5], 18, {"east": 18, "west": 10, "north": 11},
             rotation={"origin": [17.0, 15.3, 6.9], "axis": "z", "angle": -45}),

        # ---- 5. HALO BAND, REAR CLASP GEM & LOBSTER-TAIL NECK GUARD (7 elements) ----
        cube("halo_back_band",   [0.8, 12.2, 14.2], [15.2, 13.4, 15.15], 4, {"north": 7}),
        cube("halo_back_clasp",  [6.8, 12.0, 15.15],[9.2, 13.6, 15.6],  21),
        cube("back_clasp_gem",   [7.4, 12.3, 15.6], [8.6, 13.3, 15.85], 12, shade=False, light_emission=15),
        cube("halo_side_L",      [0.8, 12.2, 1.8],  [2.2, 13.4, 14.2],  4, {"east": 7}),
        cube("halo_side_R",      [13.8, 12.2, 1.8], [15.2, 13.4, 14.2], 4, {"west": 7}),
        cube("neck_guard_hi",    [1.4, 7.4, 14.2],  [14.6, 12.2, 15.1], 20, {"north": 7}),
        cube("neck_guard_lo",    [1.4, 2.2, 14.2],  [14.6, 7.4, 15.35], 20, {"north": 7, "up": 0},
             rotation={"origin": [8.0, 7.4, 14.6], "axis": "x", "angle": -22.5}),
    ]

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
        "credit": "Chicha tu Minecraft — Iridio Oscuro (Eclipse) v1 (Closed Knight Greathelm PBR)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/cosmetics/helm3d_iridium_dark",
            "particle": "ctm:item/cosmetics/helm3d_iridium_dark",
        },
        "elements": els,
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, 0.1, 0], "scale": [1.13, 1.13, 1.13]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.74, 0.74, 0.74]},
            "gui": {"rotation": [22, 34, 0], "translation": [0, -1.2, 0], "scale": [0.56, 0.56, 0.56]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2.0, 0], "scale": [0.45, 0.45, 0.45]},
        },
    }
    with open(f"{COS_MOD}/helm3d_iridium_dark.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    with open(f"{ASSET_OUT}/helm3d_iridium_dark.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(
        f"[QA PASS] helm3d_iridium_dark.json: {len(els)} elements (<=45), closed greathelm, "
        f"0 AA overlaps, 8 light_emission=15 elements, 64x64 albedo + LabPBR _n/_s"
    )
    return els, tex


def build_iridium_dark_icons():
    pal = {
        ".": (0, 0, 0, 0),
        "0": OBS_OUT,
        "d": OBS_DEP,
        "m": OBS_SHD,
        "b": OBS_MID,
        "p": OBS_BRI,
        "w": OBS_SPC,
        "o": GLD_OUT,
        "k": GLD_SHD,
        "g": GLD_BAS,
        "r": GLD_BRI,
        "y": GLD_SPC,
        "s": GEM_SHD,
        "i": GEM_BAS,
        "v": GEM_BRI,
        "c": GEM_CYN,
        "q": GEM_SPC,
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

    # Closed Winged Obsidian Knight Greathelm + Glowing Violet-Cyan Eye Slits
    save_grid("iridium_dark_helmet", [
        "o......oo......o",
        "yg0...0yy0...0gy",
        "wp0000yrry0000pw",
        "gb0pwgycqygwp0bg",
        "oo0pppgisgppp0oo",
        ".00pwwyggywpp00.",
        "..0pggggggggp0..",
        "..0g0cqggqc0g0..",
        "..0pg00gg00gp0..",
        "..0ppbgmmgbpp0..",
        "..0pmbg00gbmp0..",
        "..0bddg00gddb0..",
        "...000gggg000...",
        "................",
        "................",
        "................",
    ])

    # Obsidian-Iridium Winged Cuirass + Eclipse Inti Sun Medallion
    save_grid("iridium_dark_chestplate", [
        "................",
        ".0000......0000.",
        "0wppg0r..r0gppw0",
        "0pmbg0ywwy0gbmp0",
        "0ggko0ycvy0okgg0",
        "00000pgqsgp00000",
        ".0r00pmggmp00r0.",
        ".0p000bggb000p0.",
        ".0b0.0mggm0.0b0.",
        ".00..0ycvy0..00.",
        ".....0gisg0.....",
        ".....00kg00.....",
        "......0000......",
        "................",
        "................",
        "................",
    ])

    # Royal Dark Tabard + Solar Gold Trim + Glowing Chakana Hem Rune
    save_grid("iridium_dark_leggings", [
        "................",
        "...0000000000...",
        "...0gppyyppg0...",
        "..0w00grrg00w0..",
        "..0g00gbyg00g0..",
        "..0000gbyg0000..",
        "..0000gbyg0000..",
        "..0ry0gbyg0yr0..",
        "..0cv0gcyg0vc0..",
        "..0ps0gqvg0sp0..",
        "..0pm00gg00mp0..",
        "..0bd0.00.0db0..",
        "..0000....0000..",
        "................",
        "................",
        "................",
    ])

    # Forged Obsidian-Gold Sabatons + Glowing Ankle Crystals
    save_grid("iridium_dark_boots", [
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
    print("[QA PASS] 4 crisp 16x16 iridium_dark icons generated (0 pure black, 100% binary alpha)")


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
        (x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0),
        (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1),
    ]
    if "rotation" in el:
        rot = el["rotation"]
        verts = [_rotate_pt(v, rot["origin"], rot["axis"], rot["angle"]) for v in verts]
    return {
        "north": [verts[1], verts[0], verts[3], verts[2]],
        "south": [verts[4], verts[5], verts[6], verts[7]],
        "west":  [verts[0], verts[4], verts[7], verts[3]],
        "east":  [verts[5], verts[1], verts[2], verts[6]],
        "up":    [verts[3], verts[2], verts[6], verts[7]],
        "down":  [verts[0], verts[1], verts[5], verts[4]],
    }


def _avg_tile_color(helm_tex: Image.Image, uv, brighten=1.0):
    u0, v0, u1, v1 = [int(round(c * 4)) for c in uv]
    patch = helm_tex.crop((u0, v0, max(u0 + 1, u1), max(v0 + 1, v1))).convert("RGBA")
    px = list(patch.get_flattened_data())
    r = sum(c[0] for c in px) / len(px)
    g = sum(c[1] for c in px) / len(px)
    b = sum(c[2] for c in px) / len(px)
    return (clamp_int(r * brighten), clamp_int(g * brighten), clamp_int(b * brighten), 255)


def render_visual_qa_sheet(helm_els, helm_tex):
    hum = Image.open(f"{EQ_H}/iridium_dark.png")
    leg = Image.open(f"{EQ_L}/iridium_dark.png")
    alb_h = hum.crop((0, 0, 256, 128))
    dat_h = hum.crop((0, 128, 256, 256))
    alb_l = leg.crop((0, 0, 256, 128))
    dat_l = leg.crop((0, 128, 256, 256))

    bg = (24, 21, 34, 255)
    panel = (34, 30, 48, 255)
    txt = (232, 224, 248, 255)
    qa = Image.new("RGBA", (1280, 740), bg)
    dq = ImageDraw.Draw(qa)

    def render_helm_view(yaw_deg: float, pitch_deg: float, size=170):
        img = Image.new("RGBA", (size, size), panel)
        dr = ImageDraw.Draw(img)
        scale = size / 24.0
        cx, cy = size * 0.5, size * 0.58

        def proj(p):
            p1 = _rotate_pt(p, (8.0, 9.0, 8.0), "y", yaw_deg)
            p2 = _rotate_pt(p1, (8.0, 9.0, 8.0), "x", pitch_deg)
            return (cx + (p2[0] - 8.0) * scale, cy - (p2[1] - 8.0) * scale, p2[2])

        poly_list = []
        shade_mult = {"up": 1.15, "north": 1.05, "south": 0.90, "east": 0.96, "west": 0.84, "down": 0.72}
        for el in helm_els:
            quads = _element_faces_3d(el)
            is_glow = el.get("light_emission") == 15
            for fname, q in quads.items():
                pts = [proj(pt) for pt in q]
                avg_z = sum(pt[2] for pt in pts) / 4.0
                col = _avg_tile_color(helm_tex, el["faces"][fname]["uv"], 1.35 if is_glow else shade_mult[fname])
                poly_list.append((avg_z, [(pt[0], pt[1]) for pt in pts], col, (18, 14, 28, 190)))

        poly_list.sort(key=lambda item: -item[0])
        for _, pts2d, col, outline in poly_list:
            dr.polygon(pts2d, fill=col, outline=outline)
        return img

    def render_body(view: str):
        canvas = Image.new("RGBA", (84, 152), bg)
        dc = ImageDraw.Draw(canvas)
        skin = (58, 52, 68, 255)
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

        h_small = render_helm_view(0 if view == "front" else 180, 0, size=54)
        hpix = h_small.load()
        for yy in range(54):
            for xx in range(54):
                if hpix[xx, yy][:3] == panel[:3]:
                    hpix[xx, yy] = (0, 0, 0, 0)
        canvas.alpha_composite(h_small, (15, 0))
        return canvas.resize((252, 456), Image.Resampling.NEAREST)

    qa.paste(render_body("front"), (14, 34))
    qa.paste(render_body("back"), (276, 34))
    dq.text((40, 12), "IRIDIO OSCURO FRONT (CLOSED HELM)", fill=txt)
    dq.text((308, 12), "IRIDIO OSCURO BACK (ECLIPSE WINGS)", fill=txt)

    qa.paste(render_helm_view(0, 0, 170), (546, 40))
    qa.paste(render_helm_view(180, 0, 170), (726, 40))
    qa.paste(render_helm_view(90, 0, 170), (906, 40))
    qa.paste(render_helm_view(34, 18, 170), (1086, 40))
    dq.text((572, 18), "GREATHELM FRONT", fill=txt)
    dq.text((756, 18), "GREATHELM BACK", fill=txt)
    dq.text((938, 18), "GREATHELM SIDE", fill=txt)
    dq.text((1120, 18), "GREATHELM ISO", fill=txt)

    qa.paste(alb_h.resize((256, 128), Image.Resampling.NEAREST), (546, 250))
    qa.paste(dat_h.resize((256, 128), Image.Resampling.NEAREST), (826, 250))
    qa.paste(alb_l.resize((256, 128), Image.Resampling.NEAREST), (546, 412))
    qa.paste(dat_l.resize((256, 128), Image.Resampling.NEAREST), (826, 412))
    dq.text((546, 232), "HUMANOID ALBEDO (4x-HD)", fill=txt)
    dq.text((826, 232), "HUMANOID PBR (R:POM G:MET B:EMI)", fill=txt)
    dq.text((546, 394), "LEGGINGS ALBEDO (4x-HD)", fill=txt)
    dq.text((826, 394), "LEGGINGS PBR (R:POM G:MET B:EMI)", fill=txt)

    qa.paste(helm_tex.resize((128, 128), Image.Resampling.NEAREST), (1106, 250))
    dq.text((1106, 232), "HELM 64x64 ATLAS", fill=txt)

    for idx, nm in enumerate(("iridium_dark_helmet", "iridium_dark_chestplate", "iridium_dark_leggings", "iridium_dark_boots")):
        ic = Image.open(f"{ITEM_TEX}/{nm}.png").resize((64, 64), Image.Resampling.NEAREST)
        qa.paste(ic, (40 + idx * 100, 530), ic)
        dq.text((28 + idx * 100, 602), nm.replace("iridium_dark_", "dark_"), fill=txt)

    qa.save(SCRATCH_QA)
    qa.save(ASSET_QA)
    print(f"Saved visual QA preview sheets: {SCRATCH_QA} & {ASSET_QA}")


if __name__ == "__main__":
    build_iridium_dark_humanoid()
    build_iridium_dark_leggings()
    helm_els, helm_tex = build_iridium_dark_3d_helmet()
    build_iridium_dark_icons()
    render_visual_qa_sheet(helm_els, helm_tex)
    print("ALL IRIDIUM DARK (ECLIPSE) v1 ASSETS BUILT & QA-VERIFIED!")
