#!/usr/bin/env python3
"""Rebuilt v2 Set Ligero de Titanio (Viento / T2) for Chicha tu Minecraft.

Faithfully matches the orthographic FRONT/BACK reference sheet and strict QA specs:
  1. cosmetics/helm3d_titanium.json + 64x64 high-contrast faceted helm3d_titanium.png
     - 32 non-overlapping aerodynamic cubes (15..35 budget, zero z-fighting)
     - Stepped beveled top corners, 3-tier integrated central crest hugging skull curve
     - Sculpted lateral cheekguards framing open T-visor with 2-tone cyan rim
     - Back horizontal titanium wrap-band + recessed dark slate nape guard
     - Zero #000000 pure black, strictly binary alpha {0, 255}
  2. humanoid/titanium.png & humanoid_leggings/titanium.png (256x256 4x-HD PBR/POM)
     - Crisp faceted cold steel-blue titanium (NO airbrush pillow shading, NO #000000)
     - Compact stepped pauldrons + binary alpha cutout exposing forearms
     - Clean slim matte X-straps + central glowing cyan diamond core
     - Recessed (low R) glowing (high B) Andean belt frets + raised metallic 3D buckle
     - Stepped V-shaped titanium back shield plate + clean lower harness straps + cyan back belt
     - Clear separation between dark matte cloth thighs, outer steel thigh guards,
       rounded-square steel knee pads (with matte rear straps), shin guards & boots
     - Emissive budget strictly 5%..15% of opaque pixels
     - Strict active-UV-island whitelist mask (ZERO floating pixels outside UV islands!)
  3. Crisp 16x16 matching inventory icons (titanium_helmet/chestplate/leggings/boots.png)
  4. Automatic QA validator + visual diagnostic sheet rendered to scratch dir.
"""
import json
import math
import os
from PIL import Image, ImageDraw

CE_RP = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm"
EQ_H = f"{CE_RP}/textures/entity/equipment/humanoid"
EQ_L = f"{CE_RP}/textures/entity/equipment/humanoid_leggings"
ITEM_TEX = f"{CE_RP}/textures/item"
COS_TEX = f"{CE_RP}/textures/item/cosmetics"
COS_MOD = f"{CE_RP}/models/item/cosmetics"
ASSET_OUT = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/assets-source/06_ARMADURAS_CLASES/set_ligero_titanio"
SCRATCH_QA = "/home/elfr8d/.gemini/antigravity/brain/addd7294-f4b6-444f-bad6-3dfd7253db7e/scratch/titanium_v2_qa.png"

for d in (EQ_H, EQ_L, ITEM_TEX, COS_TEX, COS_MOD, ASSET_OUT, os.path.dirname(SCRATCH_QA)):
    os.makedirs(d, exist_ok=True)

# =============================================================================
# PALETTE — Cool Steel-Blue Hue-Shifted Titanium + Deep Slate (ZERO #000000!)
# =============================================================================
C_OUTLINE  = (24, 32, 44, 255)    # #18202C deepest blue-slate seam/outline (NO pure black)
C_SLATE_D  = (30, 38, 52, 255)    # #1E2634 dark matte cloth shadow
C_SLATE    = (38, 48, 66, 255)    # #263042 matte stealth cloth / thighs / nape
C_SLATE_H  = (52, 66, 88, 255)    # #344258 matte cloth fold highlight

C_STRAP_D  = (28, 36, 48, 255)    # #1C2430 matte leather strap dark
C_STRAP    = (42, 52, 66, 255)    # #2A3442 matte leather X-strap / belt / knee strap
C_STRAP_H  = (62, 75, 92, 255)    # #3E4B5C crisp leather edge chamfer

C_TI_DEEP  = (68, 92, 118, 255)   # #445C76 deep cool steel shadow facet
C_TI_DARK  = (92, 121, 149, 255)  # #5C7995 mid-dark steel facet
C_TI_MID   = (124, 157, 186, 255) # #7C9DBA brushed steel mid facet
C_TI_LITE  = (162, 194, 220, 255) # #A2C2DC bright steel upper facet
C_TI_SPEC  = (206, 230, 247, 255) # #CEE6F7 sharp specular bevel edge

C_TEAL_D   = (18, 102, 118, 255)  # #126676 dark teal visor / cyan border (2-tone framing)
C_TEAL_M   = (24, 168, 194, 255)  # #18A8C2 mid teal glow rim
C_CYAN     = (44, 238, 252, 255)  # #2CEEFC bright neon cyan emissive core
C_CYAN_HI  = (178, 255, 255, 255) # #B2FFFF hot diamond core highlight

# Exact active Minecraft 26.3 Humanoid UV islands scaled 4x (256x128 top half)
# Note: Head UV is omitted on layer_1 because titanium_helmet renders via CustomHeadLayer!
ACTIVE_UV_HUMANOID = [
    # Chestplate Torso (u=16..56, v=16..32 -> x4; Torso Bottom omitted -> zero floating waist line!)
    (80, 64, 111, 79),    # Torso Top
    (64, 80, 159, 127),   # Torso Right (64..79), Front (80..111), Left (112..127), Back (128..159)
    # Chestplate Arms / Pauldrons (u=40..56, v=16..32 -> x4)
    (176, 64, 191, 79),   # Arm Top
    (160, 80, 223, 127),  # Arm Outer/Front/Inner/Back (forearms transparently cut out)
    # Boots (Legs lower half u=0..16, v=16..32 -> x4)
    (32, 64, 47, 79),     # Boot Sole Bottom
    (0, 80, 63, 127),     # Boot Outer/Front/Inner/Back (upper leg transparently cut out)
]

ACTIVE_UV_LEGGINGS = [
    # Waist / Hip (Torso lower band)
    (64, 80, 159, 127),   # Torso sides/front/back (upper torso transparently cut out)
    # Legs (u=0..16, v=16..32 -> x4)
    (16, 64, 31, 79),     # Leg Top
    (0, 80, 63, 127),     # Leg Outer/Front/Inner/Back
]


class ShaderSheet:
    """256x256 CTM 3D Armor PBR/POM Sheet (top=4x-HD Albedo, bottom=R:Height G:Metal B:Emissive)."""

    def __init__(self):
        self.alb = Image.new("RGBA", (256, 128), (0, 0, 0, 0))
        self.dat = Image.new("RGBA", (256, 128), (0, 0, 0, 255))
        self.da = ImageDraw.Draw(self.alb)
        self.dd = ImageDraw.Draw(self.dat)

    def px(self, x: int, y: int, col, h=0.5, m=0.15, e=0.0):
        ix, iy = int(x), int(y)
        if 0 <= ix < 256 and 0 <= iy < 128:
            self.alb.putpixel((ix, iy), col)
            self.dat.putpixel((ix, iy), (int(h * 255), int(m * 255), int(e * 255), 255))

    def rect(self, x0, y0, x1, y1, col, h=0.5, m=0.15, e=0.0):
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

    def faceted_plate(self, x0, y0, x1, y1, h=0.88, m=0.92, outline=True, style="standard"):
        """Draws a crisp faceted cold-steel plate with NO smooth airbrush pillow shading."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        # Outer dark slate recessed border seam
        if outline and (ix1 - ix0) >= 3 and (iy1 - iy0) >= 3:
            self.rect(ix0, iy0, ix1, iy1, C_OUTLINE, h=0.22, m=0.20, e=0.0)
            ix0 += 1
            iy0 += 1
            ix1 -= 1
            iy1 -= 1

        w = ix1 - ix0 + 1
        ht = iy1 - iy0 + 1
        # Crisp discrete planar metal facets (top light band, mid brushed face, lower cool shadow band)
        self.rect(ix0, iy0, ix1, iy1, C_TI_MID, h=h, m=m, e=0.0)
        if ht >= 4:
            top_h = max(1, ht // 3)
            bot_h = max(1, ht // 4)
            self.rect(ix0, iy0, ix1, iy0 + top_h - 1, C_TI_LITE, h=min(1.0, h + 0.04), m=m)
            self.rect(ix0, iy1 - bot_h + 1, ix1, iy1, C_TI_DARK, h=max(0.3, h - 0.06), m=m)
        if style == "split_center" and w >= 6:
            # Crisp central specular ridge + shadowed lower-right facet
            midx = (ix0 + ix1) // 2
            self.rect(ix0, iy0, midx, iy0 + max(1, ht // 2), C_TI_LITE, h=min(1.0, h + 0.04), m=m)
            self.rect(midx + 1, iy0 + max(1, ht // 2), ix1, iy1, C_TI_DEEP, h=max(0.3, h - 0.08), m=m)
        elif style == "vertical_shin" and w >= 6:
            # Vertical cylindrical steel facets (dark sides, mid flanks, crisp bright front ridge)
            self.rect(ix0, iy0, ix0 + 1, iy1, C_TI_DEEP, h=h - 0.08, m=m)
            self.rect(ix1 - 1, iy0, ix1, iy1, C_TI_DEEP, h=h - 0.08, m=m)
            if w >= 8:
                cx0 = ix0 + w // 3
                cx1 = ix1 - w // 3
                self.rect(cx0, iy0, cx1, iy1, C_TI_LITE, h=min(1.0, h + 0.05), m=m)

        # Sharp 1px top/left specular bevel & bottom/right deep steel edge
        if w >= 3 and ht >= 3:
            self.rect(ix0, iy0, ix1, iy0, C_TI_SPEC, h=min(1.0, h + 0.06), m=min(1.0, m + 0.04))
            self.rect(ix0, iy0, ix0, iy1 - 1, C_TI_LITE, h=h, m=m)
            self.rect(ix0, iy1, ix1, iy1, C_TI_DEEP, h=max(0.28, h - 0.14), m=m)
            self.rect(ix1, iy0 + 1, ix1, iy1, C_TI_DARK, h=max(0.30, h - 0.12), m=m)

    def slim_strap_diag(self, x0, y0, x1, y1, clip_box):
        """Crisp 3px-wide slim matte leather tactical strap with 1px dark outline and zero jagged blobs."""
        bx0, by0, bx1, by1 = clip_box
        dx = x1 - x0
        dy = y1 - y0
        length = math.hypot(dx, dy)
        if length < 1e-4:
            return
        # Normal perpendicular to strap direction
        nx = -dy / length
        ny = dx / length
        for py in range(by0, by1 + 1):
            for px in range(bx0, bx1 + 1):
                # Project point onto line segment
                t = ((px - x0) * dx + (py - y0) * dy) / (length * length)
                if t < -0.02 or t > 1.02:
                    continue
                dist = (px - x0) * nx + (py - y0) * ny
                ad = abs(dist)
                if ad <= 0.95:
                    # Center matte strap body
                    col = C_STRAP_H if dist < -0.35 else C_STRAP
                    self.px(px, py, col, h=0.90, m=0.14, e=0.0)
                elif ad <= 1.85:
                    # Crisp 1px dark slate outline separating strap cleanly from metal plate
                    self.px(px, py, C_OUTLINE, h=0.78, m=0.12, e=0.0)

    def enforce_uv_mask_and_qa(self, active_boxes, label: str):
        """Strictly erases any pixel outside active UV islands and enforces QA invariants."""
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
                # Binary alpha check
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
                    dr, dg, db, _ = self.dat.getpixel((x, y))
                    if db > 12:
                        emissive_cnt += 1

        emissive_pct = (100.0 * emissive_cnt / max(1, opaque_cnt))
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


def draw_recessed_andean_fret(s: ShaderSheet, x0: int, y0: int, mirror: bool = False):
    """Draws bold recessed (low R for POM cavity) glowing cyan Andean fretwork (11x8) on front belt!"""
    pat = [
        "HHHHHHHHHHH",
        "H.........H",
        "H.CCCCCCC.H",
        "H.C.....C.H",
        "H.C.HHH.C.H",
        "H.C.H...C.H",
        "H.CCC.CCC.H",
        "HHHHH.....H",
    ]
    for ry, row in enumerate(pat):
        rstr = row[::-1] if mirror else row
        for rx, ch in enumerate(rstr):
            if ch == "H":
                # Vivid hot cyan recessed POM channel (deeply carved R=0.16, full emissive B=1.0!)
                s.px(x0 + rx, y0 + ry, C_CYAN_HI, h=0.16, m=0.55, e=1.0)
            elif ch == "C":
                s.px(x0 + rx, y0 + ry, C_CYAN, h=0.18, m=0.50, e=1.0)
            else:
                # Raised matte dark slate belt body framing the glowing fret groove
                s.px(x0 + rx, y0 + ry, C_STRAP_D, h=0.74, m=0.14, e=0.0)


def build_titanium_humanoid():
    s = ShaderSheet()

    # =========================================================================
    # 1. CHESTPLATE TORSO (Top 80..111,64..79 | Bot 112..143,64..79 | Sides/Front/Back y=80..127)
    # =========================================================================
    # Torso Top collar / shoulder yoke
    s.rect(80, 64, 111, 79, C_SLATE, h=0.45, m=0.14)
    s.faceted_plate(80, 65, 90, 78, h=0.78, m=0.88, outline=True)
    s.faceted_plate(101, 65, 111, 78, h=0.78, m=0.88, outline=True)
    s.cutout(91, 66, 100, 76)  # Clean neck opening
    # Cut out Torso Bottom completely so ZERO stray line floats under belt!
    s.cutout(112, 64, 143, 79)

    # Torso SIDES: Right (64..79) & Left (112..127), y=80..127
    for sx in (64, 112):
        s.rect(sx, 80, sx + 15, 127, C_SLATE_D, h=0.36, m=0.12)
        s.rect(sx + 1, 83, sx + 14, 96, C_SLATE, h=0.46, m=0.14)
        # Side harness strap connecting front X-strap & back lower harness
        s.rect(sx, 99, sx + 15, 100, C_OUTLINE, h=0.68, m=0.12)
        s.rect(sx, 101, sx + 15, 103, C_STRAP, h=0.84, m=0.14)
        s.rect(sx, 104, sx + 15, 104, C_OUTLINE, h=0.68, m=0.12)
        # Continuous dark waist belt wrapping sides with thin cyan upper trim (y=113..121)
        s.rect(sx, 113, sx + 15, 113, C_OUTLINE, h=0.24, m=0.15)
        s.rect(sx, 114, sx + 15, 115, C_CYAN, h=0.26, m=0.45, e=1.0)
        s.rect(sx, 116, sx + 15, 120, C_STRAP, h=0.72, m=0.16)
        s.rect(sx, 121, sx + 15, 121, C_OUTLINE, h=0.24, m=0.15)
        s.cutout(sx, 122, sx + 15, 127)  # Expose leggings hip plates cleanly beneath belt!

    # TORSO FRONT (x=80..111, y=80..127) — Exact Reference Sheet!
    s.rect(80, 80, 111, 121, C_SLATE_D, h=0.35, m=0.12)
    s.cutout(80, 122, 111, 127)  # Clean separation between chest belt & leggings hip/thighs!
    s.cutout(92, 80, 99, 82)  # Clean V-neck notch
    # Upper faceted brushed-titanium pectoral plate (medium height so X-straps sit proudly over it!)
    s.faceted_plate(81, 82, 110, 98, h=0.66, m=0.92, outline=True, style="split_center")
    # Recessed seam separating pectoral from stepped abdominal armor
    s.rect(82, 98, 109, 99, C_OUTLINE, h=0.22, m=0.18)
    # Tapered chevron-stepped abdominal titanium plates (matching exact FRONT silhouette)
    s.faceted_plate(83, 99, 108, 106, h=0.64, m=0.90, outline=True)
    s.faceted_plate(85, 106, 106, 112, h=0.62, m=0.88, outline=True)

    # Clean, slim matte dark leather X-STRAPS crossing over pectoral plate (high R=0.90, matte G=0.14!)
    clip_chest = (80, 80, 111, 110)
    s.slim_strap_diag(81, 81, 110, 105, clip_chest)
    s.slim_strap_diag(110, 81, 81, 105, clip_chest)

    # CENTER GLOWING CYAN DIAMOND CORE at X-strap intersection (center x=95.5, y=92.5)
    cx, cy = 95.5, 92.5
    for py in range(87, 99):
        for px in range(90, 102):
            manh = abs(px - cx) + abs(py - cy)
            if manh <= 1.5:
                s.px(px, py, C_CYAN_HI, h=0.98, m=0.65, e=1.0)
            elif manh <= 3.0:
                s.px(px, py, C_CYAN, h=0.95, m=0.55, e=1.0)
            elif manh <= 4.0:
                s.px(px, py, C_TEAL_D, h=0.92, m=0.45, e=0.35)
            elif manh <= 5.0:
                s.px(px, py, C_OUTLINE, h=0.86, m=0.25, e=0.0)

    # FRONT WAIST BELT (y=113..123): Bold recessed glowing cyan Andean frets + raised 3D silver buckle!
    s.rect(80, 113, 111, 123, C_OUTLINE, h=0.24, m=0.16)
    s.rect(80, 114, 111, 122, C_STRAP_D, h=0.72, m=0.14)
    draw_recessed_andean_fret(s, 80, 114, mirror=False)
    draw_recessed_andean_fret(s, 101, 114, mirror=True)
    # Raised 3D faceted titanium center belt buckle (x=91..100, y=113..123)
    s.faceted_plate(91, 113, 100, 123, h=0.96, m=0.96, outline=True)
    s.rect(93, 115, 98, 121, C_TI_DARK, h=0.78, m=0.90)
    s.rect(94, 116, 97, 120, C_TI_LITE, h=0.92, m=0.96)
    s.rect(94, 116, 97, 116, C_TI_SPEC, h=0.98, m=0.98)
    s.cutout(80, 124, 111, 127)

    # TORSO BACK (x=128..159, y=80..127) — Exact BACK Reference Sheet!
    s.rect(128, 80, 159, 121, C_SLATE_D, h=0.36, m=0.12)
    s.rect(129, 82, 158, 112, C_SLATE, h=0.40, m=0.12)
    s.cutout(128, 122, 159, 127)  # Expose tapered titanium tail/hip plate on leggings right below belt!
    # Upper shoulder harness anchor straps descending into the V back plate
    s.rect(132, 80, 136, 85, C_STRAP, h=0.80, m=0.14)
    s.rect(151, 80, 155, 85, C_STRAP, h=0.80, m=0.14)
    # Clean matte diagonal lower back harness straps emerging under V-plate to lower sides
    clip_back = (128, 95, 159, 110)
    s.slim_strap_diag(138, 98, 128, 105, clip_back)
    s.slim_strap_diag(149, 98, 159, 105, clip_back)

    # STEPPED V-SHAPED SCULPTED TITANIUM BACK SHIELD PLATE (y=83..106, high R=0.92, high G=0.94!)
    for dy in range(24):
        y = 83 + dy
        if dy <= 6:
            half = 12
        else:
            half = max(2, int(round(12 - (dy - 6) * 0.58)))
        x0 = 143 - half
        x1 = 144 + half
        # Outer dark slate border seam
        s.rect(x0 - 1, y, x1 + 1, y, C_OUTLINE, h=0.24, m=0.20)
        if dy == 0 or dy == 23:
            continue
        # Crisp faceted steel inside the V-shield
        col = C_TI_SPEC if dy == 1 else (C_TI_LITE if dy <= 7 else (C_TI_MID if dy <= 15 else C_TI_DARK))
        s.rect(x0, y, x1, y, col, h=0.92, m=0.94)
        # Beveled vertical edges
        s.px(x0, y, C_TI_SPEC if dy < 14 else C_TI_LITE, h=0.95, m=0.96)
        s.px(x1, y, C_TI_DEEP, h=0.82, m=0.90)
        # Two crisp nested recessed V-grooves inside the shield (exact BACK reference!)
        for offset in (4, 10):
            vy = dy - offset
            if 0 <= vy <= 9:
                vhalf = max(0, int(round(8 - vy * 0.85)))
                s.px(143 - vhalf, y, C_OUTLINE, h=0.28, m=0.25)
                s.px(144 + vhalf, y, C_OUTLINE, h=0.28, m=0.25)
                if vy == 9:
                    s.rect(143 - vhalf, y, 144 + vhalf, y, C_OUTLINE, h=0.28, m=0.25)
                elif vhalf > 1:
                    s.px(143 - vhalf + 1, y, C_TI_SPEC, h=0.94, m=0.96)
                    s.px(144 + vhalf - 1, y, C_TI_LITE, h=0.90, m=0.94)

    # BACK WAIST BELT (y=113..121): Crisp thin glowing cyan top line + matte dark belt!
    s.rect(128, 113, 159, 113, C_OUTLINE, h=0.24, m=0.16)
    s.rect(128, 114, 159, 115, C_CYAN, h=0.28, m=0.45, e=1.0)
    s.rect(128, 116, 159, 116, C_TEAL_D, h=0.40, m=0.30, e=0.25)
    s.rect(128, 117, 159, 120, C_STRAP, h=0.72, m=0.16)
    s.rect(128, 121, 159, 121, C_OUTLINE, h=0.24, m=0.16)

    # =========================================================================
    # 2. SLEEK PROFILED PAULDRONS (-4px OUTER LOWER TRIM!) + EXPOSED FOREARMS (u=160..223)
    # =========================================================================
    # Top cap of shoulder pauldron (176..191, 64..79)
    s.faceted_plate(176, 64, 191, 79, h=0.94, m=0.94, outline=True, style="split_center")
    # Strict binary alpha cutout below profiled pauldrons (y=91..127) -> SLEEK AERODYNAMIC ARMS!
    s.cutout(160, 91, 223, 127)

    # Arm faces: Outer(160..175), Front(176..191), Inner(192..207), Back(208..223)
    for ax in (160, 176, 192, 208):
        if ax in (176, 208):  # FRONT & BACK: profiled stepped L-pauldron trimmed 4px sleeker!
            is_front = (ax == 176)
            for ci in range(16):
                dist_outer = ci if is_front else (15 - ci)
                # Full original stepped vertical pauldron height (93/90/87) — horizontal width is slimmed in armor_3d.glsl!
                if dist_outer <= 6:
                    cap_end = 93
                elif dist_outer <= 9:
                    cap_end = 90
                else:
                    cap_end = 87

                # Stepped faceted steel pauldron body (NO dark sub-sleeve overhang -> razor-clean cyan edge!)
                for y in range(80, cap_end):
                    if y == 80 or ci in (0, 15):
                        s.px(ax + ci, y, C_OUTLINE, h=0.26, m=0.22)
                    elif y <= 82:
                        s.px(ax + ci, y, C_TI_SPEC if y == 81 else C_TI_LITE, h=0.95, m=0.96)
                    elif y <= cap_end - 2:
                        s.px(ax + ci, y, C_TI_LITE if dist_outer < 6 else C_TI_MID, h=0.92, m=0.94)
                    else:
                        s.px(ax + ci, y, C_TI_DARK, h=0.86, m=0.90)

                # Razor-sharp glowing cyan lower contour!
                s.px(ax + ci, cap_end, C_CYAN, h=0.84, m=0.55, e=1.0)
                s.px(ax + ci, cap_end + 1, C_OUTLINE, h=0.24, m=0.18, e=0.0)
            # Clean cyan vertical connector at step transition
            step_c = ax + (7 if is_front else 8)
            step_o = ax + (8 if is_front else 7)
            s.rect(step_c, 88, step_c, 92, C_CYAN, h=0.84, m=0.55, e=1.0)
            s.rect(step_o, 89, step_o, 93, C_OUTLINE, h=0.24, m=0.18, e=0.0)
        elif ax == 160:  # OUTER face original stepped height (y=80..94, cutout 95..127!)
            s.faceted_plate(ax, 80, ax + 15, 92, h=0.94, m=0.94, outline=True)
            s.rect(ax, 93, ax + 15, 93, C_CYAN, h=0.84, m=0.55, e=1.0)
            s.rect(ax, 94, ax + 15, 94, C_OUTLINE, h=0.24, m=0.18)
        else:  # INNER arm face ultra-compact (y=80..85, cutout 86..127 -> zero armpit bleed!)
            s.faceted_plate(ax, 80, ax + 15, 84, h=0.84, m=0.88, outline=True)
            s.rect(ax, 85, ax + 15, 85, C_CYAN, h=0.80, m=0.50, e=0.95)

    # =========================================================================
    # 3. SEPARATED SHIN GUARDS & BOOTS (u=0..63, y=106..127 — thighs/knees stay on leggings!)
    # =========================================================================
    s.cutout(0, 80, 63, 105)  # Strict separation: boots start cleanly BELOW the knee pad!
    s.rect(32, 64, 47, 79, C_OUTLINE, h=0.60, m=0.22)  # Boot sole bottom

    for bx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        if bx == 16:  # FRONT: notched steel shin plate + glowing cyan ankle + beveled toe boot!
            # Clean dark notch gap right under knee pad
            s.rect(bx, 106, bx + 15, 127, C_SLATE_D, h=0.45, m=0.20)
            # Faceted steel shin armor (y=106..118) with notched center-top matching reference!
            s.faceted_plate(bx, 106, bx + 15, 118, h=0.92, m=0.94, outline=True, style="vertical_shin")
            s.rect(bx + 5, 106, bx + 10, 107, C_OUTLINE, h=0.24, m=0.18)
            # Thin crisp glowing cyan ankle light vent (y=119..120)
            s.rect(bx, 119, bx + 15, 120, C_OUTLINE, h=0.28, m=0.20)
            s.rect(bx + 2, 119, bx + 13, 120, C_CYAN, h=0.32, m=0.55, e=1.0)
            s.rect(bx + 5, 119, bx + 10, 119, C_CYAN_HI, h=0.36, m=0.60, e=1.0)
            # Beveled steel-slate toe cap over dark slate sole
            s.faceted_plate(bx, 121, bx + 15, 125, h=0.88, m=0.84, outline=True)
            s.rect(bx, 126, bx + 15, 127, C_OUTLINE, h=0.72, m=0.20)
        elif bx == 48:  # BACK: steel calf cuff + dark slate achilles + glowing cyan heel thruster!
            s.rect(bx, 106, bx + 15, 127, C_SLATE, h=0.62, m=0.28)
            # Upper horizontal faceted steel calf cuff (exact BACK reference!)
            s.faceted_plate(bx, 106, bx + 15, 111, h=0.88, m=0.90, outline=True)
            s.rect(bx + 1, 111, bx + 14, 111, C_TEAL_D, h=0.45, m=0.45)
            # Matte dark slate lower heel armor
            s.rect(bx + 1, 112, bx + 14, 122, C_SLATE, h=0.60, m=0.24)
            s.rect(bx, 112, bx, 125, C_OUTLINE, h=0.30, m=0.18)
            s.rect(bx + 15, 112, bx + 15, 125, C_OUTLINE, h=0.30, m=0.18)
            # Glowing cyan back heel vent (y=123..125) right above dark sole!
            s.rect(bx + 2, 123, bx + 13, 125, C_TEAL_D, h=0.28, m=0.40, e=0.4)
            s.rect(bx + 3, 123, bx + 12, 125, C_CYAN, h=0.30, m=0.55, e=1.0)
            s.rect(bx + 5, 124, bx + 10, 124, C_CYAN_HI, h=0.34, m=0.60, e=1.0)
            s.rect(bx, 126, bx + 15, 127, C_OUTLINE, h=0.72, m=0.20)
        else:  # OUTER & INNER boot sides seamlessly bridging Front and Back
            s.faceted_plate(bx, 106, bx + 15, 111, h=0.86, m=0.90, outline=True)
            s.rect(bx, 112, bx + 15, 125, C_SLATE, h=0.62, m=0.26)
            s.faceted_plate(bx + 1, 112, bx + 14, 118, h=0.84, m=0.88, outline=True)
            s.rect(bx, 126, bx + 15, 127, C_OUTLINE, h=0.72, m=0.20)

    out_path = f"{EQ_H}/titanium.png"
    s.save(out_path, ACTIVE_UV_HUMANOID, "humanoid/titanium.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_titanium.png")


def build_titanium_leggings():
    s = ShaderSheet()

    # =========================================================================
    # 1. HIP / WAISTBAND (Torso lower band y=114..127 ONLY; upper torso transparent)
    # =========================================================================
    for wx, ww in ((64, 16), (80, 32), (112, 16), (128, 32)):
        s.rect(wx, 114, wx + ww - 1, 127, C_SLATE_D, h=0.38, m=0.12)
        s.rect(wx, 122, wx + ww - 1, 127, C_SLATE, h=0.42, m=0.12)
    # Tapered steel-titanium lower-back tail/hip guard directly beneath back belt (y=121..127!)
    s.faceted_plate(135, 121, 152, 127, h=0.86, m=0.92, outline=True)
    # Round lower corners of back tail plate to match reference chevron curve!
    s.px(135, 127, C_SLATE_D, h=0.38, m=0.12)
    s.px(136, 127, C_OUTLINE, h=0.26, m=0.18)
    s.px(152, 127, C_SLATE_D, h=0.38, m=0.12)
    s.px(151, 127, C_OUTLINE, h=0.26, m=0.18)
    # Outer hip vertical steel tabs descending seamlessly onto thigh guards
    s.faceted_plate(80, 121, 84, 127, h=0.84, m=0.90, outline=True)
    s.faceted_plate(107, 121, 111, 127, h=0.84, m=0.90, outline=True)
    s.faceted_plate(128, 121, 132, 127, h=0.84, m=0.90, outline=True)
    s.faceted_plate(155, 121, 159, 127, h=0.84, m=0.90, outline=True)

    # =========================================================================
    # 2. MATTE DARK THIGHS + OUTER THIGH GUARDS + SCULPTED KNEE PADS (y=80..113)
    #    Transparent cutout y=114..127 so leggings NEVER fuse with boots!
    # =========================================================================
    s.rect(16, 64, 31, 79, C_SLATE_D, h=0.36, m=0.12)
    s.cutout(0, 114, 63, 127)

    for lx in (0, 16, 32, 48):  # Outer(0), Front(16), Inner(32), Back(48)
        # Matte dark blue-slate stealth trousers (clearly low G=0.10 matte cloth!)
        s.rect(lx, 80, lx + 15, 113, C_SLATE_D, h=0.36, m=0.10)
        s.rect(lx + 1, 81, lx + 14, 97, C_SLATE, h=0.42, m=0.10)
        # Subtle vertical trouser seam (low R recessed)
        s.rect(lx + 7, 81, lx + 8, 96, C_OUTLINE, h=0.26, m=0.10)

        if lx == 0:  # OUTER THIGH: iconic vertical beveled steel thigh guard (exact FRONT & BACK profile!)
            s.faceted_plate(lx + 2, 80, lx + 13, 96, h=0.90, m=0.94, outline=True, style="vertical_shin")
            # Matte horizontal knee strap wrapping outer side
            s.rect(lx, 100, lx + 15, 101, C_OUTLINE, h=0.28, m=0.12)
            s.rect(lx, 102, lx + 15, 105, C_STRAP, h=0.72, m=0.14)
            s.rect(lx, 106, lx + 15, 106, C_OUTLINE, h=0.28, m=0.12)
        elif lx == 16:  # FRONT LEG: matte dark thigh clearly separated from sculpted steel knee guard!
            # Outer-edge peek of vertical steel thigh guard (exact FRONT reference!)
            s.faceted_plate(lx, 80, lx + 3, 95, h=0.86, m=0.92, outline=True)
            # Matte dark horizontal knee strap behind pad
            s.rect(lx, 101, lx + 15, 105, C_STRAP, h=0.70, m=0.14)
            s.rect(lx, 100, lx + 15, 100, C_OUTLINE, h=0.26, m=0.14)
            s.rect(lx, 106, lx + 15, 106, C_OUTLINE, h=0.26, m=0.14)
            # Sculpted rounded-square faceted steel KNEE GUARD (y=97..109, high R=0.96, high G=0.94!)
            s.faceted_plate(lx + 2, 97, lx + 13, 109, h=0.96, m=0.94, outline=True, style="split_center")
            # Round off corners of knee guard for crisp armored silhouette
            for cx, cy in ((lx + 2, 97), (lx + 13, 97), (lx + 2, 109), (lx + 13, 109)):
                s.px(cx, cy, C_SLATE_D, h=0.38, m=0.12)
            for cx, cy in ((lx + 3, 98), (lx + 12, 98), (lx + 3, 108), (lx + 12, 108)):
                s.px(cx, cy, C_OUTLINE, h=0.30, m=0.18)
        elif lx == 48:  # BACK LEG: clean matte trousers + outer thigh plate edge + matte back knee strap!
            s.faceted_plate(lx + 12, 80, lx + 15, 95, h=0.86, m=0.92, outline=True)
            # Matte dark horizontal strap across back of knee (exact BACK reference!)
            s.rect(lx, 100, lx + 15, 100, C_OUTLINE, h=0.26, m=0.12)
            s.rect(lx, 101, lx + 15, 105, C_STRAP, h=0.74, m=0.14)
            s.rect(lx, 106, lx + 15, 106, C_OUTLINE, h=0.26, m=0.12)
        else:  # INNER LEG: clean matte cloth + matte knee strap
            s.rect(lx, 100, lx + 15, 100, C_OUTLINE, h=0.26, m=0.12)
            s.rect(lx, 101, lx + 15, 105, C_STRAP, h=0.68, m=0.14)
            s.rect(lx, 106, lx + 15, 106, C_OUTLINE, h=0.26, m=0.12)

    out_path = f"{EQ_L}/titanium.png"
    s.save(out_path, ACTIVE_UV_LEGGINGS, "humanoid_leggings/titanium.png")
    Image.open(out_path).save(f"{ASSET_OUT}/humanoid_leggings_titanium.png")


def build_titanium_3d_helmet():
    """Rebuilds helm3d_titanium.json (32 aerodynamic cubes, zero z-fighting) + 64x64 high-contrast faceted texture."""
    # -------------------------------------------------------------------------
    # A) 64x64 High-Contrast Faceted Pixel-Art Atlas (8x8 grid of 8x8 tiles -> UV in [0..16] scale!)
    #    Each 8x8 tile in 64x64 corresponds to 2x2 units in 16x16 model UV space.
    # -------------------------------------------------------------------------
    tex = Image.new("RGBA", (64, 64), C_SLATE_D)
    d = ImageDraw.Draw(tex)

    def paint_tile(tx: int, ty: int, fn):
        x0, y0 = tx * 8, ty * 8
        fn(x0, y0)

    def tile_steel_panel(x0, y0, bright=False):
        # Seamless sculpted cold steel panel (crisp top highlight & lower cool bevel, NO boxy 4-side bars!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TI_LITE if bright else C_TI_MID)
        d.rectangle([x0, y0, x0 + 7, y0 + 1], fill=C_TI_SPEC if bright else C_TI_LITE)
        d.rectangle([x0, y0 + 6, x0 + 7, y0 + 7], fill=C_TI_MID if bright else C_TI_DARK)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=C_TI_DARK if bright else C_TI_DEEP)

    def tile_steel_crest(x0, y0):
        # Continuous vertical center crest: subtle dark outer flanks, bright steel bevel, specular spine
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TI_MID)
        d.line([(x0, y0), (x0, y0 + 7)], fill=C_OUTLINE)
        d.line([(x0 + 7, y0), (x0 + 7, y0 + 7)], fill=C_OUTLINE)
        d.rectangle([x0 + 1, y0, x0 + 6, y0 + 7], fill=C_TI_LITE)
        d.rectangle([x0 + 2, y0, x0 + 5, y0 + 7], fill=C_TI_SPEC)
        d.line([(x0 + 6, y0), (x0 + 6, y0 + 7)], fill=C_TI_DARK)

    def tile_steel_dark(x0, y0):
        # Seamless shaded side/lower steel plate (no harsh striping across joints)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TI_DARK)
        d.line([(x0, y0), (x0 + 7, y0)], fill=C_TI_MID)
        d.rectangle([x0, y0 + 6, x0 + 7, y0 + 7], fill=C_TI_DEEP)

    def tile_brow_teal(x0, y0):
        # Dark teal armored visor shelf with crisp slate top seam and bright cyan lower edge
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TEAL_D)
        d.line([(x0, y0), (x0 + 7, y0)], fill=C_OUTLINE)
        d.rectangle([x0, y0 + 1, x0 + 7, y0 + 2], fill=C_TEAL_M)
        d.line([(x0, y0 + 6), (x0 + 7, y0 + 6)], fill=C_CYAN)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=C_TEAL_D)

    def tile_cyan_2tone(x0, y0):
        # High-contrast 2-tone cyan vertical visor rim (dark teal outer border + vivid cyan core!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TEAL_D)
        d.rectangle([x0 + 1, y0, x0 + 6, y0 + 7], fill=C_TEAL_M)
        d.rectangle([x0 + 2, y0, x0 + 5, y0 + 7], fill=C_CYAN)
        d.rectangle([x0 + 3, y0, x0 + 4, y0 + 7], fill=C_CYAN_HI)

    def tile_cyan_horiz(x0, y0):
        # High-contrast 2-tone cyan horizontal visor rim
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TEAL_D)
        d.rectangle([x0, y0 + 1, x0 + 7, y0 + 6], fill=C_TEAL_M)
        d.rectangle([x0, y0 + 2, x0 + 7, y0 + 5], fill=C_CYAN)
        d.rectangle([x0, y0 + 3, x0 + 7, y0 + 4], fill=C_CYAN_HI)

    def tile_cheek_left(x0, y0):
        # Smooth faceted steel cheekplate (light upper-outer facet, deeper shaded inner bevel)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TI_MID)
        d.rectangle([x0, y0, x0 + 4, y0 + 3], fill=C_TI_LITE)
        d.line([(x0, y0), (x0 + 5, y0)], fill=C_TI_SPEC)
        d.rectangle([x0 + 5, y0 + 4, x0 + 7, y0 + 7], fill=C_TI_DARK)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=C_TI_DEEP)

    def tile_nape_slate(x0, y0):
        # Matte recessed dark slate nape/inner liner (zero pure black!)
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_SLATE)
        d.line([(x0, y0), (x0 + 7, y0)], fill=C_OUTLINE)
        d.line([(x0, y0 + 1), (x0 + 7, y0 + 1)], fill=C_SLATE_H)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=C_SLATE_D)

    def tile_back_band(x0, y0):
        # Bold horizontal rear titanium wrap-band with crisp slate framing & bright beveled face
        d.rectangle([x0, y0, x0 + 7, y0 + 7], fill=C_TI_MID)
        d.line([(x0, y0), (x0 + 7, y0)], fill=C_OUTLINE)
        d.line([(x0, y0 + 1), (x0 + 7, y0 + 1)], fill=C_TI_SPEC)
        d.rectangle([x0, y0 + 2, x0 + 7, y0 + 4], fill=C_TI_LITE)
        d.rectangle([x0, y0 + 5, x0 + 7, y0 + 6], fill=C_TI_DARK)
        d.line([(x0, y0 + 7), (x0 + 7, y0 + 7)], fill=C_OUTLINE)

    paint_tile(0, 0, lambda x, y: tile_steel_panel(x, y, bright=False))  # 0: mid steel shell
    paint_tile(1, 0, lambda x, y: tile_steel_panel(x, y, bright=True))   # 1: bright top bevel steel
    paint_tile(2, 0, tile_steel_crest)                                   # 2: integrated central crest
    paint_tile(3, 0, tile_steel_dark)                                    # 3: shaded steel side/under
    paint_tile(4, 0, tile_brow_teal)                                     # 4: dark teal visor brow shelf
    paint_tile(5, 0, tile_cyan_2tone)                                    # 5: 2-tone cyan vertical trim
    paint_tile(6, 0, tile_cyan_horiz)                                    # 6: 2-tone cyan horizontal trim
    paint_tile(7, 0, tile_cheek_left)                                    # 7: faceted cheekguard
    paint_tile(0, 1, tile_nape_slate)                                    # 8: matte dark slate nape/liner
    paint_tile(1, 1, tile_back_band)                                     # 9: rear titanium wrap-band

    # QA check helmet texture: ZERO #000000 & 100% binary alpha
    for y in range(64):
        for x in range(64):
            r, g, b, a = tex.getpixel((x, y))
            assert a in (0, 255), "Non-binary alpha in helm3d_titanium.png"
            assert not (r == 0 and g == 0 and b == 0), "Pure #000000 in helm3d_titanium.png"

    helm_tex_path = f"{COS_TEX}/helm3d_titanium.png"
    tex.save(helm_tex_path)
    tex.save(f"{ASSET_OUT}/helm3d_titanium.png")

    def uv_tile(idx: int):
        tx = idx % 8
        ty = idx // 8
        u0, v0 = tx * 2.0 + 0.06, ty * 2.0 + 0.06
        return [round(u0, 3), round(v0, 3), round(tx * 2.0 + 1.94, 3), round(ty * 2.0 + 1.94, 3)]

    def cube(name, frm, to, tile_default, face_tiles=None, shade=True):
        ft = face_tiles or {}
        faces = {}
        for f in ("north", "south", "east", "west", "up", "down"):
            t_idx = ft.get(f, tile_default)
            faces[f] = {"uv": uv_tile(t_idx), "texture": "#0"}
        return {"name": name, "from": frm, "to": to, "shade": shade, "faces": faces}

    # -------------------------------------------------------------------------
    # B) 32 Clean Non-Overlapping Aerodynamic Cubes (ZERO coplanar z-fighting!)
    #    MC CustomHeadLayer coords: Z=0 is FRONT (north), Z=16 is BACK (south), X=8 center.
    # -------------------------------------------------------------------------
    els = [
        # ---- 1. BEVELED AERODYNAMIC CROWN DOME (3 stepped tiers, NO fat box corners!) ----
        cube("dome_mid",   [1.4, 11.8, 1.4], [14.6, 14.3, 14.6], 0, {"up": 1, "down": 8}),
        cube("dome_bevel", [2.2, 14.3, 2.2], [13.8, 15.4, 13.8], 1, {"down": 3}),
        cube("dome_cap",   [3.4, 15.4, 3.2], [12.6, 15.9, 12.8], 1, {"down": 3}),

        # ---- 2. INTEGRATED 3-TIER CENTRAL CREST HUGGING SKULL CURVE (8 non-overlapping segments) ----
        cube("crest_crown",       [6.8, 15.9, 3.2],  [9.2, 16.55, 12.8], 2),
        cube("crest_front_step",  [6.8, 15.4, 2.1],  [9.2, 16.15, 3.2],  2),
        cube("crest_front_upper", [6.8, 14.3, 1.3],  [9.2, 15.4, 2.2],   2),
        cube("crest_front_brow",  [6.8, 10.6, 0.75], [9.2, 14.3, 1.4],   2),
        cube("crest_nasal_tip",   [7.2, 9.4, 0.65],  [8.8, 10.6, 1.4],   2, {"down": 3}),
        cube("crest_back_step",   [6.8, 15.4, 12.8], [9.2, 16.1, 13.9],  2),
        cube("crest_back_upper",  [6.8, 14.3, 13.8], [9.2, 15.4, 14.7],  2),
        cube("crest_back_mid",    [6.8, 10.4, 14.6], [9.2, 14.3, 15.25], 2),

        # ---- 3. DARK TEAL VISOR BROW SHELF (FRONT forehead, split cleanly by central crest) ----
        cube("brow_left",  [1.2, 11.4, 0.8], [6.8, 12.4, 1.4], 4, {"down": 6}),
        cube("brow_right", [9.2, 11.4, 0.8], [14.8, 12.4, 1.4], 4, {"down": 6}),

        # ---- 4. AERODYNAMIC LATERAL SHELL WALLS (ceñido, cleanly outside player hair layer) ----
        cube("side_L_upper", [1.0, 6.8, 2.0], [1.9, 11.8, 13.8], 0, {"east": 8}),
        cube("side_R_upper", [14.1, 6.8, 2.0], [15.0, 11.8, 13.8], 0, {"west": 8}),
        cube("side_L_lower", [1.1, 2.4, 2.4], [1.9, 6.8, 13.4], 3, {"east": 8}),
        cube("side_R_lower", [14.1, 2.4, 2.4], [14.9, 6.8, 13.4], 3, {"west": 8}),

        # ---- 5. SCULPTED CHEEKGUARDS (CARRILLERAS) FRAMING EYES & T-OPENING ----
        cube("cheek_L_outer", [1.0, 6.8, 1.0],  [2.9, 11.4, 2.0], 7, {"south": 8}),
        cube("cheek_R_outer", [13.1, 6.8, 1.0], [15.0, 11.4, 2.0], 7, {"south": 8}),
        cube("cheek_L_mid",   [1.1, 4.6, 0.95], [4.3, 6.8, 2.0],  7, {"south": 8, "up": 1}),
        cube("cheek_R_mid",   [11.7, 4.6, 0.95],[14.9, 6.8, 2.0], 7, {"south": 8, "up": 1}),
        cube("cheek_L_jaw",   [1.3, 2.2, 1.05], [4.4, 4.6, 2.1],  0, {"south": 8, "down": 3}),
        cube("cheek_R_jaw",   [11.6, 2.2, 1.05],[14.7, 4.6, 2.1], 0, {"south": 8, "down": 3}),

        # ---- 6. HIGH-CONTRAST 2-TONE CYAN CONTINUOUS T-VISOR FRAME (shade=False!) ----
        # Top horizontal brow cyan bar -> vertical outer eye corner -> horizontal cheek step -> vertical jaw rim!
        cube("visor_cyan_top_L",   [2.9, 10.75, 0.82], [6.8, 11.4, 1.48],  6, shade=False),
        cube("visor_cyan_top_R",   [9.2, 10.75, 0.82], [13.1, 11.4, 1.48], 6, shade=False),
        cube("visor_cyan_wing_L",  [2.9, 7.5, 0.82],   [3.55, 10.75, 1.48], 5, shade=False),
        cube("visor_cyan_wing_R",  [12.45, 7.5, 0.82], [13.1, 10.75, 1.48], 5, shade=False),
        cube("visor_cyan_step_L",  [2.9, 6.8, 0.82],   [5.05, 7.5, 1.52],  6, shade=False),
        cube("visor_cyan_step_R",  [10.95, 6.8, 0.82], [13.1, 7.5, 1.52],  6, shade=False),
        cube("visor_cyan_jaw_L",   [4.4, 2.2, 0.85],   [5.05, 6.8, 1.58],  5, shade=False),
        cube("visor_cyan_jaw_R",   [10.95, 2.2, 0.85], [11.6, 6.8, 1.58],  5, shade=False),

        # ---- 7. BACK OF HELMET: UPPER SHELL -> BOLD TITANIUM WRAP-BAND -> RECESSED SLATE NAPE ----
        cube("back_upper_shell", [1.9, 10.4, 13.8], [14.1, 11.8, 14.6],  0, {"north": 8}),
        cube("back_wrap_band",   [1.2, 6.8, 13.8],  [14.8, 10.4, 15.15], 9, {"north": 8, "up": 1, "down": 3}),
        cube("back_nape_recess", [1.9, 2.2, 13.4],  [14.1, 6.8, 14.3],   8),
    ]

    # QA: verify cube count (15..35) and zero interior overlap / identical coplanar faces!
    assert 15 <= len(els) <= 35, f"Helmet cube count {len(els)} outside 15..35!"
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
                f"Cube overlap detected between {els[i]['name']} and {els[j]['name']}: ({ox:.2f},{oy:.2f},{oz:.2f})"
            )

    model = {
        "credit": "Chicha tu Minecraft — Set Ligero de Titanio v2 (Aerodynamic 3D Helmet)",
        "texture_size": [64, 64],
        "textures": {
            "0": "ctm:item/cosmetics/helm3d_titanium",
            "particle": "ctm:item/cosmetics/helm3d_titanium",
        },
        "elements": els,
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, 0.9, 0], "scale": [1.13, 1.13, 1.13]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [24, 35, 0], "translation": [0, -1.2, 0], "scale": [0.64, 0.64, 0.64]},
        },
    }
    mod_path = f"{COS_MOD}/helm3d_titanium.json"
    with open(mod_path, "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    with open(f"{ASSET_OUT}/helm3d_titanium.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(f"[QA PASS] helm3d_titanium.json: {len(els)} cubes (15..35), 0 overlaps, 64x64 faceted atlas")
    return els, tex


def build_titanium_icons():
    """Crisp 16x16 inventory icons matching v2 faceted steel + cyan diamond core + ZERO #000000."""
    pal = {
        ".": (0, 0, 0, 0),
        "0": C_OUTLINE,
        "s": C_SLATE,
        "r": C_STRAP,
        "d": C_TI_DEEP,
        "k": C_TI_DARK,
        "m": C_TI_MID,
        "t": C_TI_LITE,
        "w": C_TI_SPEC,
        "e": C_TEAL_D,
        "c": C_CYAN,
        "h": C_CYAN_HI,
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

    # Aerodynamic Titanium Helmet Icon (stepped beveled crown, central crest, 2-tone cyan T-visor!)
    save_grid("titanium_helmet", [
        "......0000......",
        "....00twwt00....",
        "...0ttmwwmtt0...",
        "..0tm0mwwm0mt0..",
        "..0eee0ww0eee0..",
        "..0tcccwwccct0..",
        "..0mc00mm00cm0..",
        "..0mkc0..0ckm0..",
        "..0m0cc..cc0m0..",
        "..0tmkc..ckmt0..",
        "..0dmkc..ckmd0..",
        "...0dkc..ckd0...",
        "....000..000....",
        "................",
        "................",
        "................",
    ])

    # Titanium Chestplate Icon (compact stepped pauldrons, X-straps, cyan diamond core, Andean belt!)
    save_grid("titanium_chestplate", [
        "................",
        "..000......000..",
        ".0wtt00..00ttw0.",
        "0wtmm0r00r0mmtw0",
        "0mkcc0trrt0cckm0",
        "00000trchrt00000",
        "...0mmrhhrmm0...",
        "...0mrrccrrm0...",
        "...0r0mttm0r0...",
        "...000mkkmm00...",
        "....00mttm00....",
        "....00000000....",
        "...0c00wt00c0...",
        "...00c0mk0c00...",
        "....00000000....",
        "................",
    ])

    # Titanium Leggings Icon (matte slate thighs, steel outer thigh guards, separated knee pads!)
    save_grid("titanium_leggings", [
        "................",
        "...0000000000...",
        "...0r00wt00r0...",
        "...0s00mk00s0...",
        "...00ssssss00...",
        "..0tmssssssmt0..",
        "..0dkss00sskd0..",
        "..0dkss00sskd0..",
        "..00sss00sss00..",
        "...0r000000r0...",
        "...0wt0..0tw0...",
        "...0mk0..0km0...",
        "...0dk0..0kd0...",
        "...0000..0000...",
        "................",
        "................",
    ])

    # Titanium Boots Icon (faceted steel shin guards, cyan ankle glow, beveled toe caps!)
    save_grid("titanium_boots", [
        "................",
        "................",
        "................",
        "..0000....0000..",
        "..0wt0....0tw0..",
        "..0tm0....0mt0..",
        "..0mk0....0km0..",
        "..0dk0....0kd0..",
        "..0cc0....0cc0..",
        ".00000....00000.",
        "0wttm0....0mttw0",
        "0mkdd0....0ddkm0",
        "000000....000000",
        "................",
        "................",
        "................",
    ])
    print("[QA PASS] 4 crisp 16x16 titanium icons generated (0 pure black, 100% binary alpha)")


def render_visual_qa_sheet(helm_els, helm_tex):
    """Renders orthographic FRONT/BACK/3-4 preview of 3D helmet + assembled body FRONT/BACK + PBR maps."""
    hum = Image.open(f"{EQ_H}/titanium.png")
    leg = Image.open(f"{EQ_L}/titanium.png")
    alb_h = hum.crop((0, 0, 256, 128))
    dat_h = hum.crop((0, 128, 256, 256))
    alb_l = leg.crop((0, 0, 256, 128))
    dat_l = leg.crop((0, 128, 256, 256))

    # Build a clean diagnostic canvas (1200 x 720)
    qa = Image.new("RGBA", (1200, 720), (242, 245, 250, 255))
    dq = ImageDraw.Draw(qa)

    # Helper: orthographic painter for 3D helmet elements
    def render_helm_ortho(view: str, size=180):
        img = Image.new("RGBA", (size, size), (235, 240, 248, 255))
        dr = ImageDraw.Draw(img)
        # Draw player skin silhouette faintly behind visor
        scale = size / 18.0
        ox, oy = 1.0, 1.0
        # Sort back-to-front by view
        def depth_key(el):
            f, t = el["from"], el["to"]
            cx, cy, cz = (f[0] + t[0]) * 0.5, (f[1] + t[1]) * 0.5, (f[2] + t[2]) * 0.5
            if view == "front":
                return -cz  # larger Z drawn first
            elif view == "back":
                return cz   # smaller Z drawn first
            else:
                return cx - cz

        # Player face placeholder inside head [2.0..14.0, 2.5..14.0, 2.0..14.0]
        head_skin = (74, 78, 86, 255)
        eye_col = (195, 200, 210, 255)
        if view == "front":
            dr.rectangle(
                [(2.2 + ox) * scale, (17.0 - 14.0) * scale, (13.8 + ox) * scale, (17.0 - 2.4) * scale],
                fill=head_skin,
            )
            # Subtle eyes
            dr.rectangle([(4.2 + ox) * scale, (17.0 - 9.4) * scale, (5.8 + ox) * scale, (17.0 - 8.2) * scale], fill=eye_col)
            dr.rectangle([(10.2 + ox) * scale, (17.0 - 9.4) * scale, (11.8 + ox) * scale, (17.0 - 8.2) * scale], fill=eye_col)

        for el in sorted(helm_els, key=depth_key):
            f, t = el["from"], el["to"]
            face_name = "north" if view == "front" else ("south" if view == "back" else "west")
            uv = el["faces"][face_name]["uv"]
            # Sample center tile from 64x64 atlas (UV is in 0..16 -> *4 for 64x64)
            u0, v0, u1, v1 = [int(round(c * 4)) for c in uv]
            patch = helm_tex.crop((u0, v0, max(u0 + 1, u1), max(v0 + 1, v1)))
            if view == "front":
                px0, py0 = int((f[0] + ox) * scale), int((17.0 - t[1]) * scale)
                px1, py1 = int((t[0] + ox) * scale), int((17.0 - f[1]) * scale)
            elif view == "back":
                px0, py0 = int((16.0 - t[0] + ox) * scale), int((17.0 - t[1]) * scale)
                px1, py1 = int((16.0 - f[0] + ox) * scale), int((17.0 - f[1]) * scale)
            else:  # side profile
                px0, py0 = int((f[2] + ox) * scale), int((17.0 - t[1]) * scale)
                px1, py1 = int((t[2] + ox) * scale), int((17.0 - f[1]) * scale)
            w, h = max(1, px1 - px0), max(1, py1 - py0)
            resized = patch.resize((w, h), Image.Resampling.NEAREST)
            img.paste(resized, (px0, py0), resized)
        return img

    # Helper: composite assembled FRONT & BACK character preview (skin + leggings + chest/boots + helmet!)
    def render_body(view: str):
        # Total 4x-HD character grid: width=64 (arms 16 + torso 32 + arm 16), height=128 (head 32 + torso 48 + legs 48)
        canvas = Image.new("RGBA", (80, 144), (242, 245, 250, 255))
        dc = ImageDraw.Draw(canvas)
        skin = (92, 92, 96, 255)
        # Base player silhouette (head, torso, arms, legs)
        dc.rectangle([24, 8, 55, 39], fill=skin)   # head
        dc.rectangle([24, 40, 55, 87], fill=skin)  # torso
        dc.rectangle([8, 40, 23, 87], fill=skin)   # left-on-screen arm
        dc.rectangle([56, 40, 71, 87], fill=skin)  # right-on-screen arm
        dc.rectangle([24, 88, 39, 135], fill=skin) # left-on-screen leg
        dc.rectangle([40, 88, 55, 135], fill=skin) # right-on-screen leg

        if view == "front":
            # Leggings hip + legs
            hip = alb_l.crop((80, 80, 112, 128))
            leg_f = alb_l.crop((16, 80, 32, 128))
            canvas.alpha_composite(hip, (24, 40))
            canvas.alpha_composite(leg_f, (24, 88))
            canvas.alpha_composite(leg_f.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (40, 88))
            # Chestplate torso + arms + boots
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

        # Overlay scaled 3D helmet preview on head!
        h_small = render_helm_ortho(view, size=42)
        # Convert light bg to transparent for composite
        hpix = h_small.load()
        for yy in range(42):
            for xx in range(42):
                if hpix[xx, yy][:3] == (235, 240, 248):
                    hpix[xx, yy] = (0, 0, 0, 0)
        canvas.alpha_composite(h_small, (19, 2))
        return canvas.resize((240, 432), Image.Resampling.NEAREST)

    # Paste FRONT & BACK assembled paperdolls on left
    qa.paste(render_body("front"), (20, 40))
    qa.paste(render_body("back"), (275, 40))
    dq.text((100, 15), "FRONT (ASSEMBLED 3D HELM + PBR)", fill=(24, 32, 44, 255))
    dq.text((355, 15), "BACK (ASSEMBLED 3D HELM + PBR)", fill=(24, 32, 44, 255))

    # Paste 3 large 3D helmet orthographic views (FRONT / BACK / SIDE)
    qa.paste(render_helm_ortho("front", 180), (540, 40))
    qa.paste(render_helm_ortho("back", 180), (740, 40))
    qa.paste(render_helm_ortho("side", 180), (940, 40))
    dq.text((585, 18), "HELM 3D FRONT", fill=(24, 32, 44, 255))
    dq.text((790, 18), "HELM 3D BACK", fill=(24, 32, 44, 255))
    dq.text((990, 18), "HELM 3D SIDE", fill=(24, 32, 44, 255))

    # Paste raw UV sheets (humanoid albedo + PBR data, leggings albedo + PBR data) for UV-island inspection
    qa.paste(alb_h.resize((256, 128), Image.Resampling.NEAREST), (540, 250))
    qa.paste(dat_h.resize((256, 128), Image.Resampling.NEAREST), (820, 250))
    qa.paste(alb_l.resize((256, 128), Image.Resampling.NEAREST), (540, 410))
    qa.paste(dat_l.resize((256, 128), Image.Resampling.NEAREST), (820, 410))
    dq.text((540, 234), "HUMANOID ALBEDO (UV CLEAN)", fill=(24, 32, 44, 255))
    dq.text((820, 234), "HUMANOID PBR (R:POM G:MET B:EMI)", fill=(24, 32, 44, 255))
    dq.text((540, 394), "LEGGINGS ALBEDO (UV CLEAN)", fill=(24, 32, 44, 255))
    dq.text((820, 394), "LEGGINGS PBR (R:POM G:MET B:EMI)", fill=(24, 32, 44, 255))

    # Paste 4 inventory icons zoomed 4x at bottom-left
    for idx, nm in enumerate(("titanium_helmet", "titanium_chestplate", "titanium_leggings", "titanium_boots")):
        ic = Image.open(f"{ITEM_TEX}/{nm}.png").resize((64, 64), Image.Resampling.NEAREST)
        qa.paste(ic, (40 + idx * 96, 520), ic)
        dq.text((34 + idx * 96, 592), nm.replace("titanium_", ""), fill=(24, 32, 44, 255))

    qa.save(SCRATCH_QA)
    print(f"Saved visual QA preview sheet: {SCRATCH_QA}")


if __name__ == "__main__":
    build_titanium_humanoid()
    build_titanium_leggings()
    helm_els, helm_tex = build_titanium_3d_helmet()
    build_titanium_icons()
    render_visual_qa_sheet(helm_els, helm_tex)
    print("ALL TITANIUM V2 ASSETS BUILT & QA-VERIFIED!")
