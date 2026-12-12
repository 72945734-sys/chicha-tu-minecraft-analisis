#!/usr/bin/env python3
"""Chicha tu Minecraft — Original 3D Armor PBR/POM Compiler & 3D Helmet Crest / Cosmetic Sculptor.

Produces:
1. 8 shader-driven 256x256 RGBA 4x-HD armor textures (humanoid + humanoid_leggings for
   titanium, tungsten, cobalt, iridium):
     - Pixel (0, 0) = (19, 77, 131, 255) magic signature for assets/minecraft/shaders/include/ctm/armor_3d.glsl
     - Top half    (y=0..127)   : 4x-HD Albedo RGBA (exact 64x32 Minecraft armor UV scaled 4x)
     - Bottom half (y=128..255) : 4x-HD Surface Data (R=Height 3D relief, G=Metallic, B=Emissive, A=255)
2. 4 real 3D Blockbench-style Helmet Crests (ctm:crest_titanium/tungsten/cobalt/iridium)
3. 5 real 3D Peruvian RPG Cosmetic Hats (ctm:hat_chullo/pedro/corona_inti/mascara_muki/lentes_chicha)

Also supports compiling external CC0/MIT .geo.json color/height overrides cleanly in the future.
"""
import os
import json
import shutil
from PIL import Image, ImageDraw

CE_BASE = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/server-local/plugins/CraftEngine/resources/ctm"
CE_RP = f"{CE_BASE}/resourcepack/assets/ctm"
EQ_H = f"{CE_RP}/textures/entity/equipment/humanoid"
EQ_L = f"{CE_RP}/textures/entity/equipment/humanoid_leggings"
BACKUP_ARMORS = str(__import__("pathlib").Path(__file__).resolve().parent.parent) + "/server-local/backups/armors-v1-2d"

os.makedirs(BACKUP_ARMORS, exist_ok=True)
os.makedirs(f"{CE_RP}/textures/item/cosmetics", exist_ok=True)
os.makedirs(f"{CE_RP}/models/item/cosmetics", exist_ok=True)

# Back up original 2D armor textures first (non-destructive)
for sub, folder in [("humanoid", EQ_H), ("humanoid_leggings", EQ_L)]:
    os.makedirs(f"{BACKUP_ARMORS}/{sub}", exist_ok=True)
    for name in ["titanium", "tungsten", "cobalt", "iridium"]:
        src = f"{folder}/{name}.png"
        dst = f"{BACKUP_ARMORS}/{sub}/{name}.png"
        if os.path.exists(src) and not os.path.exists(dst):
            shutil.copy2(src, dst)

# ---------------------------------------------------------------------------
# 1. 4x-HD 256x256 PBR/POM 3D ARMOR SCULPTOR (Albedo + Height/Metallic/Emissive)
#    All coordinates below are in standard 64x32 armor UV units, multiplied by 4!
#    Standard Minecraft 64x32 Armor UV regions:
#      Helmet : Top(8..16,0..8) Bot(16..24,0..8) Right(0..8,8..16) Front(8..16,8..16) Left(16..24,8..16) Back(24..32,8..16)
#      Chest  : Top(20..28,16..20) Bot(28..36,16..20) Right(16..20,20..32) Front(20..28,20..32) Left(28..32,20..32) Back(32..40,20..32)
#      Arms   : Top(44..48,16..20) Bot(48..52,16..20) Outer(40..44,20..32) Front(44..48,20..32) Inner(48..52,20..32) Back(52..56,20..32)
#      Legs/Bt: Top(4..8,16..20) Bot(8..12,16..20) Outer(0..4,20..32) Front(4..8,20..32) Inner(8..12,20..32) Back(12..16,20..32)
# ---------------------------------------------------------------------------
class ArmorCanvas:
    def __init__(self):
        self.alb = Image.new("RGBA", (256, 128), (0, 0, 0, 0))
        self.dat = Image.new("RGBA", (256, 128), (0, 0, 0, 255))
        self.da = ImageDraw.Draw(self.alb)
        self.dd = ImageDraw.Draw(self.dat)

    def box(self, x0, y0, x1, y1, color, height=0.55, metallic=0.5, emissive=0.0, bevel=True):
        """Draw a sculpted 3D armor plate in 4x-HD pixel coordinates (0..255, 0..127)."""
        ix0, iy0, ix1, iy1 = int(x0), int(y0), int(x1), int(y1)
        if ix1 < ix0 or iy1 < iy0:
            return
        h_val = max(0, min(255, int(height * 255)))
        m_val = max(0, min(255, int(metallic * 255)))
        e_val = max(0, min(255, int(emissive * 255)))

        self.da.rectangle([ix0, iy0, ix1, iy1], fill=color)
        self.dd.rectangle([ix0, iy0, ix1, iy1], fill=(h_val, m_val, e_val, 255))

        if bevel and (ix1 - ix0) >= 3 and (iy1 - iy0) >= 3:
            # Raised 3D chamfer border (stepped height gradient so the shader computes crisp 3D bevel normals!)
            hi_col = tuple(min(255, int(color[i] * 1.18 + 14)) for i in range(3)) + (color[3],)
            lo_col = tuple(max(0, int(color[i] * 0.72)) for i in range(3)) + (color[3],)
            h_edge = max(0, h_val - 48)
            self.da.line([(ix0, iy0), (ix1, iy0)], fill=hi_col)
            self.da.line([(ix0, iy0), (ix0, iy1)], fill=hi_col)
            self.da.line([(ix0, iy1), (ix1, iy1)], fill=lo_col)
            self.da.line([(ix1, iy0), (ix1, iy1)], fill=lo_col)
            self.dd.rectangle([ix0, iy0, ix1, iy1], outline=(h_edge, m_val, e_val, 255))

    def cutout(self, x0, y0, x1, y1):
        self.da.rectangle([int(x0), int(y0), int(x1), int(y1)], fill=(0, 0, 0, 0))
        self.dd.rectangle([int(x0), int(y0), int(x1), int(y1)], fill=(0, 0, 0, 255))

    def rivet(self, cx, cy, color, height=0.98, metallic=0.95, emissive=0.0):
        self.box(cx - 1, cy - 1, cx + 1, cy + 1, color, height=height, metallic=metallic, emissive=emissive, bevel=False)

    def save_shader_sheet(self, path: str):
        out = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
        out.paste(self.alb, (0, 0))
        out.paste(self.dat, (0, 128))
        # Magic CTM 3D Armor Shader signature at unused corner pixel (0, 0)
        out.putpixel((0, 0), (19, 77, 131, 255))
        out.save(path)


THEMES = {
    "titanium": {
        "base":     (54, 68, 86, 255),
        "plate":    (138, 162, 186, 255),
        "dark":     (26, 34, 46, 255),
        "trim":     (186, 214, 236, 255),
        "glow":     (56, 189, 248, 255),   # Cyan aerodynamic visor/vents
        "accent":   (125, 211, 252, 255),
        "metal":    0.85,
        "style":    "light",
    },
    "tungsten": {
        "base":     (34, 32, 38, 255),
        "plate":    (74, 70, 82, 255),
        "dark":     (18, 17, 22, 255),
        "trim":     (234, 179, 8, 255),    # Andean gold thick trim
        "glow":     (251, 146, 60, 255),   # Molten forge core
        "accent":   (250, 204, 21, 255),
        "metal":    0.95,
        "style":    "heavy",
    },
    "cobalt": {
        "base":     (22, 30, 68, 255),
        "plate":    (46, 68, 146, 255),
        "dark":     (14, 18, 42, 255),
        "trim":     (148, 186, 248, 255),
        "glow":     (96, 165, 250, 255),   # Emissive Chakana arcane runes
        "accent":   (191, 219, 254, 255),
        "metal":    0.65,
        "style":    "magic",
    },
    "iridium": {
        "base":     (42, 24, 58, 255),
        "plate":    (226, 174, 34, 255),   # Imperial Andean Gold
        "dark":     (24, 14, 38, 255),
        "trim":     (254, 240, 138, 255),
        "glow":     (192, 132, 252, 255),  # Iridescent amethyst-solar heart
        "accent":   (56, 189, 248, 255),
        "metal":    1.00,
        "style":    "relic",
    },
}


def build_humanoid_layer(name: str, cfg: dict):
    c = ArmorCanvas()
    base, plate, dark, trim, glow, accent = cfg["base"], cfg["plate"], cfg["dark"], cfg["trim"], cfg["glow"], cfg["accent"]
    m = cfg["metal"]
    st = cfg["style"]

    # ---- 1. HELMET (u=0..127, v=0..63 in 4x-HD) ----
    # Top of helmet: x=32..63, y=0..31
    c.box(32, 0, 63, 31, plate, height=0.68, metallic=m)
    c.box(36, 4, 59, 27, trim, height=0.84, metallic=min(1.0, m + 0.1))
    c.box(40, 8, 55, 23, plate, height=0.72, metallic=m)
    # Center ridge crest running front-to-back across top
    c.box(45, 0, 50, 31, trim, height=0.96, metallic=1.0)
    c.box(47, 4, 48, 27, glow, height=1.0, metallic=0.5, emissive=0.95, bevel=False)

    # Bottom of helmet: x=64..95, y=0..31 (open neck underside)
    c.cutout(64, 0, 95, 31)

    # Right(0..31,32..63), Front(32..63,32..63), Left(64..95,32..63), Back(96..127,32..63)
    for fx in [0, 32, 64, 96]:
        c.box(fx, 32, fx + 31, 63, base, height=0.48, metallic=m * 0.8)
        # Upper crown plate band
        c.box(fx, 32, fx + 31, 45, plate, height=0.78, metallic=m)
        c.box(fx, 32, fx + 31, 36, trim, height=0.92, metallic=1.0)
        # Side/back ear-guards & neck guard
        c.box(fx + 2, 46, fx + 29, 61, plate, height=0.68, metallic=m)
        c.box(fx, 59, fx + 31, 63, trim, height=0.82, metallic=m)

    # Helmet FRONT face (x=32..63, y=32..63): sculpted face opening + glowing visor / brow crest!
    if st == "light":
        # Sleek open chin + glowing cyan tactical visor strip
        c.cutout(36, 46, 59, 63)
        c.box(35, 42, 60, 47, dark, height=0.62, metallic=0.4)
        c.box(37, 43, 58, 46, glow, height=0.95, metallic=0.8, emissive=1.0, bevel=False)
        c.box(45, 33, 50, 42, trim, height=0.98, metallic=1.0)
    elif st == "heavy":
        # Fortified T-visor knight/guardian helm with horned gold brow
        c.box(32, 32, 63, 63, plate, height=0.78, metallic=m)
        c.box(32, 32, 63, 39, trim, height=0.96, metallic=1.0)
        c.cutout(37, 45, 58, 51)  # Eye slit cutout
        c.cutout(45, 51, 50, 61)  # T-breath slit
        # Glowing molten forge eyes inside visor corners
        c.box(38, 46, 43, 49, glow, height=0.88, metallic=0.5, emissive=1.0, bevel=False)
        c.box(52, 46, 57, 49, glow, height=0.88, metallic=0.5, emissive=1.0, bevel=False)
        c.box(35, 52, 43, 61, dark, height=0.84, metallic=m)
        c.box(52, 52, 60, 61, dark, height=0.84, metallic=m)
    elif st == "magic":
        # Open arcane hood with glowing forehead Chakana crystal
        c.cutout(37, 44, 58, 63)
        c.box(32, 32, 63, 43, plate, height=0.76, metallic=m)
        c.box(34, 40, 61, 44, trim, height=0.92, metallic=0.9)
        c.box(45, 34, 50, 41, glow, height=1.0, metallic=0.9, emissive=1.0)
    else:  # relic (iridium)
        # Imperial open-face Sun-Crown helm with radiant forehead gem + cheek wings
        c.cutout(38, 45, 57, 63)
        c.box(32, 32, 63, 44, plate, height=0.86, metallic=1.0)
        c.box(32, 32, 63, 36, trim, height=0.98, metallic=1.0)
        c.box(44, 35, 51, 43, glow, height=1.0, metallic=1.0, emissive=1.0)
        c.box(46, 37, 49, 41, accent, height=1.0, metallic=1.0, emissive=1.0, bevel=False)
        c.box(33, 45, 38, 59, trim, height=0.90, metallic=1.0)
        c.box(57, 45, 62, 59, trim, height=0.90, metallic=1.0)

    # Helmet SIDE glowing stripes (Right x=0..31, Left x=64..95)
    for sx in [0, 64]:
        c.box(sx + 4, 42, sx + 27, 46, glow, height=0.92, metallic=0.7, emissive=0.95, bevel=False)
        c.rivet(sx + 8, 52, trim)
        c.rivet(sx + 23, 52, trim)

    # ---- 2. CHESTPLATE TORSO (u=64..159, v=64..127 in 4x-HD) ----
    # Top shoulders (x=80..111, y=64..79) & Bottom (x=112..143, y=64..79)
    c.box(80, 64, 111, 79, plate, height=0.72, metallic=m)
    c.box(82, 66, 109, 77, trim, height=0.86, metallic=1.0)
    c.cutout(88, 67, 103, 76)  # Sculpted collar neck opening
    c.box(112, 64, 143, 79, dark, height=0.40, metallic=0.3)

    # Right side (64..79, 80..127) & Left side (112..127, 80..127)
    for sx in [64, 112]:
        c.box(sx, 80, sx + 15, 127, dark, height=0.42, metallic=m * 0.7)
        for ry in [84, 96, 108]:
            c.box(sx + 1, ry, sx + 14, ry + 8, plate, height=0.74, metallic=m)
        c.box(sx, 118, sx + 15, 125, trim, height=0.88, metallic=1.0)

    # FRONT CHEST (x=80..111, y=80..127) — Hero centerpiece!
    c.box(80, 80, 111, 127, base, height=0.42, metallic=m * 0.75)
    # Sculpted V-collar notch
    c.cutout(91, 80, 100, 83)
    # Upper pectoral beveled armor plates (left + right sculpted slabs)
    c.box(81, 82, 94, 101, plate, height=0.86, metallic=m)
    c.box(97, 82, 110, 101, plate, height=0.86, metallic=m)
    # Center sternum core emblem (raised 1.0 + emissive crystal/Chakana!)
    c.box(91, 86, 100, 99, trim, height=0.96, metallic=1.0)
    c.box(93, 88, 98, 97, glow, height=1.0, metallic=0.8, emissive=1.0, bevel=False)
    if st in ("magic", "relic"):
        # Radiant Chakana cross arms
        c.box(88, 91, 103, 94, glow, height=0.98, metallic=0.9, emissive=1.0, bevel=False)
    # Abdominal layered segmented rib plates
    c.box(83, 103, 108, 109, plate, height=0.76, metallic=m)
    c.box(84, 111, 107, 116, plate, height=0.72, metallic=m)
    # Sculpted 3D Hero Belt + Gold Buckle
    c.box(80, 118, 111, 126, dark, height=0.78, metallic=0.6)
    c.box(80, 119, 111, 125, trim, height=0.88, metallic=1.0)
    c.box(91, 117, 100, 127, trim, height=0.98, metallic=1.0)
    c.box(93, 119, 98, 125, glow, height=1.0, metallic=0.9, emissive=0.95, bevel=False)

    # BACK CHEST (x=128..159, y=80..127) — Spine plates + glowing energy conduit
    c.box(128, 80, 159, 127, base, height=0.45, metallic=m * 0.75)
    c.box(130, 82, 141, 104, plate, height=0.82, metallic=m)
    c.box(146, 82, 157, 104, plate, height=0.82, metallic=m)
    # Sculpted spinal armor column
    for sy in [83, 92, 101, 110]:
        c.box(141, sy, 146, sy + 6, trim, height=0.94, metallic=1.0)
        c.box(143, sy + 1, 144, sy + 5, glow, height=1.0, metallic=0.8, emissive=0.95, bevel=False)
    c.box(128, 118, 159, 126, trim, height=0.88, metallic=1.0)

    # ---- 3. ARMS & SCULPTED 3D PAULDRONS (u=160..223, v=64..127 in 4x-HD) ----
    # Shoulder top (176..191, 64..79)
    c.box(176, 64, 191, 79, plate, height=0.88, metallic=m)
    c.box(178, 66, 189, 77, trim, height=0.98, metallic=1.0)
    c.box(181, 69, 186, 74, glow, height=1.0, metallic=0.9, emissive=0.9, bevel=False)

    # 4 sides of Arm: Outer(160..175), Front(176..191), Inner(192..207), Back(208..223), y=80..127
    for ax in [160, 176, 192, 208]:
        c.box(ax, 80, ax + 15, 127, base, height=0.38, metallic=m * 0.7)
        # MASSIVE 3D Layered Shoulder Pauldron (y=80..99)
        c.box(ax, 80, ax + 15, 92, plate, height=0.94, metallic=m)
        c.box(ax, 80, ax + 15, 84, trim, height=1.0, metallic=1.0)
        c.box(ax + 1, 93, ax + 14, 100, trim, height=0.86, metallic=1.0)
        # Glowing rune/vent stripe on outer pauldron
        if ax == 160:
            c.box(ax + 4, 85, ax + 11, 90, glow, height=1.0, metallic=0.9, emissive=1.0, bevel=False)
        # Forearm Bracer / Gauntlet (y=106..125)
        c.box(ax + 1, 106, ax + 14, 124, plate, height=0.82, metallic=m)
        c.box(ax, 105, ax + 15, 108, trim, height=0.92, metallic=1.0)
        c.box(ax, 122, ax + 15, 126, trim, height=0.90, metallic=1.0)
        if ax in (160, 176):
            c.box(ax + 6, 111, ax + 9, 119, glow, height=0.96, metallic=0.8, emissive=0.95, bevel=False)

    # ---- 4. BOOTS (u=0..63, v=64..127 in 4x-HD, lower leg y=102..127) ----
    # Cut out upper leg area so boots have a clean sculpted top cuff!
    c.cutout(0, 64, 63, 101)
    # Sole bottom (32..47, 64..79)
    c.box(32, 64, 47, 79, dark, height=0.70, metallic=0.6)
    for bx in [0, 16, 32, 48]:
        # Sculpted upper cuff + armored greave boot + heavy toe cap
        c.box(bx, 102, bx + 15, 127, plate, height=0.82, metallic=m)
        c.box(bx, 102, bx + 15, 106, trim, height=0.96, metallic=1.0)
        c.box(bx, 120, bx + 15, 127, dark, height=0.90, metallic=m)
        c.box(bx + 1, 121, bx + 14, 125, trim, height=0.94, metallic=1.0)
        if bx in (0, 16):  # Outer & Front glowing boot accent
            c.box(bx + 5, 109, bx + 10, 116, glow, height=0.98, metallic=0.85, emissive=0.95, bevel=False)

    c.save_shader_sheet(f"{EQ_H}/{name}.png")
    print(f"Compiled 3D Shader Sheet: humanoid/{name}.png (256x256)")


def build_leggings_layer(name: str, cfg: dict):
    c = ArmorCanvas()
    base, plate, dark, trim, glow, accent = cfg["base"], cfg["plate"], cfg["dark"], cfg["trim"], cfg["glow"], cfg["accent"]
    m = cfg["metal"]

    # Waist / Hip Skirt on Chest UV (x=64..159, y=104..127)
    for wx in [64, 80, 112, 128]:
        ww = 16 if wx in (64, 112) else 32
        c.box(wx, 108, wx + ww - 1, 127, dark, height=0.58, metallic=m * 0.7)
        c.box(wx, 108, wx + ww - 1, 114, trim, height=0.88, metallic=1.0)
        c.box(wx + 2, 116, wx + ww - 3, 126, plate, height=0.76, metallic=m)
    # Front waist centerpiece emblem
    c.box(92, 112, 99, 124, trim, height=0.96, metallic=1.0)
    c.box(94, 114, 97, 122, glow, height=1.0, metallic=0.9, emissive=0.95, bevel=False)

    # Thigh & Sculpted 3D Knee Guards (u=0..63, v=80..127)
    c.box(16, 64, 31, 79, base, height=0.45, metallic=0.5)
    for lx in [0, 16, 32, 48]:
        c.box(lx, 80, lx + 15, 118, base, height=0.46, metallic=m * 0.7)
        # Upper armored cuisse (thigh plate)
        c.box(lx + 1, 82, lx + 14, 96, plate, height=0.80, metallic=m)
        c.box(lx, 81, lx + 15, 84, trim, height=0.90, metallic=1.0)
        # Sculpted 3D Knee Guard (y=97..109) — raised high for dramatic silhouette!
        c.box(lx, 97, lx + 15, 108, plate, height=0.95, metallic=m)
        c.box(lx + 1, 98, lx + 14, 107, trim, height=0.98, metallic=1.0)
        if lx in (0, 16):  # Outer & Front knee gem/stripe
            c.box(lx + 5, 100, lx + 10, 105, glow, height=1.0, metallic=0.9, emissive=0.95, bevel=False)
        # Lower greave connector
        c.box(lx + 1, 110, lx + 14, 117, plate, height=0.72, metallic=m)

    c.save_shader_sheet(f"{EQ_L}/{name}.png")
    print(f"Compiled 3D Shader Sheet: humanoid_leggings/{name}.png (256x256)")


for set_name, set_cfg in THEMES.items():
    build_humanoid_layer(set_name, set_cfg)
    build_leggings_layer(set_name, set_cfg)

# ---------------------------------------------------------------------------
# 2. FULL 3D SCULPTED RPG HELMETS (4) + PERUVIAN COSMETIC HATS (5)
#    Calibrated to EXACT Minecraft 26.3 CustomHeadLayer (display.head scale=1.0):
#      - Player's 8x8x8 skin head cube = [1.6 .. 14.4] in X, Y, Z
#      - Eyes = y=8.0, Face Front = z=1.6 (north), Back = z=14.4 (south), Top = y=14.4
#      - Rendered DIRECTLY inside HumanoidModel.head bone -> 0.000 ms lag & 0% 1st-person blocking!
# ---------------------------------------------------------------------------
def save_palette_tex(name: str, swatches: list[tuple[int, int, int, int]]):
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    d = ImageDraw.Draw(im)
    for i, col in enumerate(swatches[:16]):
        cx = (i % 4) * 4
        cy = (i // 4) * 4
        d.rectangle([cx, cy, cx + 3, cy + 3], fill=col)
        hi = tuple(min(255, int(col[k] * 1.15 + 10)) for k in range(3)) + (col[3],)
        lo = tuple(max(0, int(col[k] * 0.78)) for k in range(3)) + (col[3],)
        d.line([(cx, cy), (cx + 3, cy)], fill=hi)
        d.line([(cx, cy + 3), (cx + 3, cy + 3)], fill=lo)
    im.save(f"{CE_RP}/textures/item/cosmetics/{name}.png")

def uv_for(idx: int):
    cx = (idx % 4) * 4
    cy = (idx // 4) * 4
    return [cx + 0.25, cy + 0.25, cx + 3.75, cy + 3.75]

def cube(frm, to, swatch_idx, rot=None, shade=True):
    uv = uv_for(swatch_idx)
    el = {
        "from": frm,
        "to": to,
        "shade": shade,
        "faces": {f: {"uv": uv, "texture": "#0"} for f in ["north", "south", "east", "west", "up", "down"]}
    }
    if rot:
        el["rotation"] = rot
    return el

def helmet_shell(main_sw: int, trim_sw: int, dark_sw: int, open_face: bool = True):
    """Hollow sculpted 3D helmet shell wrapping cleanly around player head [1.6..14.4]."""
    els = [
        cube([0.8, 13.6, 0.8], [15.2, 15.6, 15.2], main_sw),
        cube([1.6, 15.2, 1.6], [14.4, 16.0, 14.4], trim_sw),
        cube([0.8, 2.2, 13.8], [15.2, 14.0, 15.4], main_sw),
        cube([1.2, 1.8, 14.4], [14.8, 3.6, 15.6], trim_sw),
        cube([0.6, 3.0, 1.8], [2.1, 14.0, 14.2], main_sw),
        cube([13.9, 3.0, 1.8], [15.4, 14.0, 14.2], main_sw),
        cube([0.8, 11.4, 0.6], [15.2, 14.0, 2.2], main_sw),
        cube([0.6, 11.0, 0.4], [15.4, 12.2, 2.0], trim_sw),
    ]
    if open_face:
        els.append(cube([0.8, 2.6, 0.8], [3.6, 7.6, 2.4], dark_sw))
        els.append(cube([12.4, 2.6, 0.8], [15.2, 7.6, 2.4], dark_sw))
    return els

def write_3d_model(name: str, elements: list[dict], gui_scale=0.62):
    model = {
        "credit": f"Chicha tu Minecraft 3D Head Model — {name}",
        "texture_size": [16, 16],
        "textures": {
            "0": f"ctm:item/cosmetics/{name}",
            "particle": f"ctm:item/cosmetics/{name}"
        },
        "elements": elements,
        "display": {
            "head": {"rotation": [0, 0, 0], "translation": [0, 1.0, 0], "scale": [1.18, 1.18, 1.18]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.75, 0.75, 0.75]},
            "gui": {"rotation": [24, 35, 0], "translation": [0, -1.5, 0], "scale": [gui_scale, gui_scale, gui_scale]},
        }
    }
    with open(f"{CE_RP}/models/item/cosmetics/{name}.json", "w", encoding="utf-8") as f:
        json.dump(model, f, indent=2)
    print(f"Built 3D model: cosmetics/{name}.json ({len(elements)} elements)")

# 2a. helm3d_titanium
save_palette_tex("helm3d_titanium", [
    (152, 178, 204, 255), (42, 54, 72, 255), (56, 189, 248, 255), (216, 238, 254, 255),
])
write_3d_model("helm3d_titanium", helmet_shell(0, 3, 1, open_face=True) + [
    cube([1.6, 7.8, 0.2], [14.4, 10.6, 1.6], 2, shade=False),
    cube([6.8, 10.8, 0.0], [9.2, 14.6, 1.8], 3),
    cube([-0.6, 9.5, 4.0], [0.8, 13.0, 14.0], 0, {"angle": 22.5, "axis": "x", "origin": [0, 10.5, 7]}),
    cube([-1.0, 11.8, 6.2], [0.5, 14.8, 16.5], 2, {"angle": 22.5, "axis": "x", "origin": [0, 10.5, 7]}, shade=False),
    cube([15.2, 9.5, 4.0], [16.6, 13.0, 14.0], 0, {"angle": 22.5, "axis": "x", "origin": [16, 10.5, 7]}),
    cube([15.5, 11.8, 6.2], [17.0, 14.8, 16.5], 2, {"angle": 22.5, "axis": "x", "origin": [16, 10.5, 7]}, shade=False),
    cube([7.0, 15.2, 2.5], [9.0, 18.2, 14.8], 1),
    cube([7.3, 17.0, 4.0], [8.7, 19.0, 16.2], 2, shade=False),
])

# 2b. helm3d_tungsten
save_palette_tex("helm3d_tungsten", [
    (44, 40, 52, 255), (234, 179, 8, 255), (254, 240, 138, 255), (251, 146, 60, 255), (22, 20, 28, 255),
])
write_3d_model("helm3d_tungsten", helmet_shell(0, 1, 4, open_face=False) + [
    cube([1.0, 2.2, 0.4], [6.2, 7.6, 2.0], 0),
    cube([9.8, 2.2, 0.4], [15.0, 7.6, 2.0], 0),
    cube([1.2, 1.8, 0.2], [14.8, 3.2, 1.8], 1),
    cube([2.4, 8.0, 0.5], [6.2, 10.2, 1.6], 3, shade=False),
    cube([9.8, 8.0, 0.5], [13.6, 10.2, 1.6], 3, shade=False),
    cube([6.6, 10.8, 0.0], [9.4, 15.2, 2.2], 2),
    cube([7.2, 11.8, -0.3], [8.8, 13.8, 0.8], 3, shade=False),
    cube([-2.0, 11.4, 5.0], [1.0, 14.2, 8.4], 0),
    cube([-4.4, 13.0, 4.2], [-1.2, 16.2, 7.2], 1, {"angle": 22.5, "axis": "z", "origin": [-1.8, 13.5, 6]}),
    cube([-6.0, 15.6, 3.4], [-3.4, 19.6, 5.8], 2, {"angle": 22.5, "axis": "z", "origin": [-4.2, 16.0, 5]}),
    cube([15.0, 11.4, 5.0], [18.0, 14.2, 8.4], 0),
    cube([17.2, 13.0, 4.2], [20.4, 16.2, 7.2], 1, {"angle": -22.5, "axis": "z", "origin": [17.8, 13.5, 6]}),
    cube([19.4, 15.6, 3.4], [22.0, 19.6, 5.8], 2, {"angle": -22.5, "axis": "z", "origin": [20.2, 16.0, 5]}),
])

# 2c. helm3d_cobalt
save_palette_tex("helm3d_cobalt", [
    (36, 56, 132, 255), (158, 196, 250, 255), (96, 165, 250, 255), (224, 242, 254, 255), (20, 28, 68, 255),
])
write_3d_model("helm3d_cobalt", helmet_shell(0, 1, 4, open_face=True) + [
    cube([2.2, 14.8, 4.0], [13.8, 17.2, 16.6], 0),
    cube([4.4, 15.6, 11.0], [11.6, 18.0, 18.2], 4),
    cube([6.4, 15.8, -0.4], [9.6, 19.4, 2.8], 2, {"angle": 45, "axis": "z", "origin": [8, 17.6, 1.2]}, shade=False),
    cube([7.2, 16.6, -0.8], [8.8, 18.6, 3.2], 3, {"angle": 45, "axis": "z", "origin": [8, 17.6, 1.2]}, shade=False),
    cube([-1.4, 14.8, 6.2], [0.4, 17.2, 8.0], 2, {"angle": 45, "axis": "x", "origin": [-0.5, 16.0, 7.1]}, shade=False),
    cube([15.6, 14.8, 6.2], [17.4, 17.2, 8.0], 2, {"angle": 45, "axis": "x", "origin": [16.5, 16.0, 7.1]}, shade=False),
])

# 2d. helm3d_iridium
save_palette_tex("helm3d_iridium", [
    (234, 179, 8, 255), (254, 240, 138, 255), (192, 132, 252, 255), (56, 189, 248, 255), (44, 20, 64, 255),
])
write_3d_model("helm3d_iridium", helmet_shell(0, 1, 4, open_face=True) + [
    cube([0.2, 4.4, 0.2], [2.4, 11.2, 3.2], 1),
    cube([13.6, 4.4, 0.2], [15.8, 11.2, 3.2], 1),
    cube([6.8, 15.2, 0.0], [9.2, 21.8, 1.6], 1),
    cube([3.8, 14.8, 0.4], [5.8, 19.8, 1.8], 0, {"angle": 22.5, "axis": "z", "origin": [4.8, 15.0, 1.1]}),
    cube([10.2, 14.8, 0.4], [12.2, 19.8, 1.8], 0, {"angle": -22.5, "axis": "z", "origin": [11.2, 15.0, 1.1]}),
    cube([0.8, 14.0, 1.2], [2.6, 18.2, 2.8], 1, {"angle": 45, "axis": "z", "origin": [1.7, 14.4, 2.0]}),
    cube([13.4, 14.0, 1.2], [15.2, 18.2, 2.8], 1, {"angle": -45, "axis": "z", "origin": [14.3, 14.4, 2.0]}),
    cube([6.2, 12.6, -0.5], [9.8, 16.4, 1.4], 2, shade=False),
    cube([7.0, 13.4, -0.9], [9.0, 15.6, 0.8], 3, shade=False),
])

# 3a. hat_chullo
save_palette_tex("hat_chullo", [
    (204, 34, 52, 255), (250, 204, 21, 255), (20, 184, 166, 255), (248, 250, 252, 255), (126, 34, 206, 255),
])
write_3d_model("hat_chullo", [
    cube([1.0, 11.4, 1.0], [15.0, 14.0, 15.0], 0),
    cube([1.3, 14.0, 1.3], [14.7, 15.6, 14.7], 1),
    cube([1.8, 15.6, 1.8], [14.2, 17.0, 14.2], 2),
    cube([3.2, 17.0, 3.2], [12.8, 18.4, 12.8], 4),
    cube([6.2, 18.4, 6.2], [9.8, 21.2, 9.8], 3),
    cube([0.2, 6.4, 4.8], [1.6, 11.8, 11.2], 0),
    cube([0.3, 4.6, 5.8], [1.5, 6.6, 10.2], 1),
    cube([0.5, 2.8, 6.6], [1.4, 4.8, 9.4], 3),
    cube([14.4, 6.4, 4.8], [15.8, 11.8, 11.2], 0),
    cube([14.5, 4.6, 5.8], [15.7, 6.6, 10.2], 1),
    cube([14.6, 2.8, 6.6], [15.5, 4.8, 9.4], 3),
])

# 3b. hat_pedro (EXTRA-WIDE & SHORTER Cajamarquino Straw Hat!)
save_palette_tex("hat_pedro", [
    (246, 240, 224, 255), (222, 212, 188, 255), (28, 32, 40, 255), (234, 179, 8, 255),
])
write_3d_model("hat_pedro", [
    cube([-6.0, 13.8, -6.0], [22.0, 14.5, 22.0], 1),
    cube([-5.0, 13.6, -5.0], [21.0, 14.7, 21.0], 0),
    cube([1.2, 14.7, 1.2], [14.8, 16.0, 14.8], 2),
    cube([1.6, 16.0, 1.6], [14.4, 19.2, 14.4], 0),
    cube([2.4, 19.2, 2.4], [13.6, 19.8, 13.6], 1),
    cube([7.0, 14.9, 0.9], [9.0, 15.8, 1.5], 3),
], gui_scale=0.46)

# 3c. hat_corona_inti
save_palette_tex("hat_corona_inti", [
    (250, 204, 21, 255), (202, 138, 4, 255), (239, 68, 68, 255), (56, 189, 248, 255),
])
write_3d_model("hat_corona_inti", [
    cube([0.8, 13.0, 0.8], [15.2, 15.2, 15.2], 0),
    cube([1.4, 12.8, 1.4], [14.6, 13.4, 14.6], 1),
    cube([6.6, 15.2, 0.6], [9.4, 19.8, 2.2], 0),
    cube([2.0, 15.2, 0.6], [4.2, 18.0, 2.2], 1),
    cube([11.8, 15.2, 0.6], [14.0, 18.0, 2.2], 1),
    cube([0.6, 15.2, 6.6], [2.2, 18.4, 9.4], 0),
    cube([13.8, 15.2, 6.6], [15.4, 18.4, 9.4], 0),
    cube([6.6, 15.2, 13.8], [9.4, 18.6, 15.4], 0),
    cube([6.9, 13.8, 0.2], [9.1, 16.2, 1.4], 2, shade=False),
    cube([2.4, 13.6, 0.3], [3.8, 14.8, 1.3], 3, shade=False),
    cube([12.2, 13.6, 0.3], [13.6, 14.8, 1.3], 3, shade=False),
])

# 3d. hat_mascara_muki
save_palette_tex("hat_mascara_muki", [
    (180, 124, 24, 255), (46, 38, 34, 255), (74, 222, 128, 255), (250, 204, 21, 255),
])
write_3d_model("hat_mascara_muki", [
    cube([1.0, 2.2, 0.4], [15.0, 14.6, 2.2], 0),
    cube([1.8, 3.0, 0.1], [14.2, 13.8, 1.0], 1),
    cube([2.8, 7.8, -0.3], [6.0, 10.2, 0.8], 2, shade=False),
    cube([10.0, 7.8, -0.3], [13.2, 10.2, 0.8], 2, shade=False),
    cube([4.8, 4.0, -0.3], [11.2, 6.0, 0.8], 3),
    cube([-1.2, 12.6, 0.8], [1.8, 17.6, 3.2], 3, {"angle": 22.5, "axis": "z", "origin": [1.0, 13.4, 2.0]}),
    cube([14.2, 12.6, 0.8], [17.2, 17.6, 3.2], 3, {"angle": -22.5, "axis": "z", "origin": [15.0, 13.4, 2.0]}),
])

# 3e. hat_lentes_chicha
save_palette_tex("hat_lentes_chicha", [
    (18, 20, 28, 255), (244, 114, 182, 255), (56, 189, 248, 255), (250, 204, 21, 255),
])
write_3d_model("hat_lentes_chicha", [
    cube([1.2, 7.4, 0.3], [7.0, 10.6, 1.5], 0),
    cube([1.8, 8.0, 0.0], [6.4, 10.0, 0.9], 1, shade=False),
    cube([9.0, 7.4, 0.3], [14.8, 10.6, 1.5], 0),
    cube([9.6, 8.0, 0.0], [14.2, 10.0, 0.9], 2, shade=False),
    cube([7.0, 8.8, 0.4], [9.0, 9.8, 1.4], 3, shade=False),
    cube([0.6, 8.8, 1.4], [1.6, 9.8, 12.2], 1),
    cube([14.4, 8.8, 1.4], [15.4, 9.8, 12.2], 2),
])

print("ALL 4 full 3D helmets + 5 CustomHeadLayer cosmetic hats compiled!")
