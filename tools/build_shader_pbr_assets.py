#!/usr/bin/env python3
"""Chicha tu Minecraft — Complementary Shaders & LabPBR 1.3 Asset Compiler.

Performs two idempotent, lossless operations:
1. Converts the 8 existing 256x256 vertically split custom armor sheets
   (humanoid + humanoid_leggings for titanium, tungsten, cobalt, iridium)
   into standard 256x128 RGBA Albedo textures plus LabPBR 1.3 normal (_n.png)
   and specular/emissive (_s.png) maps.
   - Safe to re-run: only crops/converts when source albedo is still 256x256.
2. Generates glowing custom ore block models (assets/ctm/models/block/{ore}.json)
   using opaque flush-offset ore-vein rectangles with native Minecraft
   `light_emission: 15` and `shade: false`, plus LabPBR 1.3 _s.png and _n.png maps
   for all 5 custom ores (cobalt_ore, titanium_ore, tungsten_ore, osmium_ore,
   iridium_ore).
"""

import json
import math
from pathlib import Path
from PIL import Image

REPO_ROOT = Path(__file__).resolve().parent.parent
CTM_ASSETS = (
    REPO_ROOT
    / "server-local"
    / "plugins"
    / "CraftEngine"
    / "resources"
    / "ctm"
    / "resourcepack"
    / "assets"
    / "ctm"
)
EQ_DIR = CTM_ASSETS / "textures" / "entity" / "equipment"
BLOCK_TEX_DIR = CTM_ASSETS / "textures" / "block"
BLOCK_MODEL_DIR = CTM_ASSETS / "models" / "block"

ARMORS = ("titanium", "tungsten", "cobalt", "iridium", "iridium_dark")
LAYERS = ("humanoid", "humanoid_leggings")

# Exact chroma thresholds verified from the 16x16 ore palettes (zero rock false positives).
ORE_CHROMA_THRESHOLDS = {
    "cobalt_ore": 20,    # crystal >= 31, rock max = 8
    "titanium_ore": 10,  # titanium >= 15, rock max = 4
    "tungsten_ore": 15,  # gold + steel-tungsten >= 15, rock max = 8
    "osmium_ore": 20,    # cyan crystal >= 27, rock max = 11
    "iridium_ore": 15,   # purple + gold + white (255,253,240) >= 15, rock max = 12
}

ORE_EPS = 0.02


def clamp_int(val: float, lo: int = 0, hi: int = 255) -> int:
    return max(lo, min(hi, int(round(val))))


def convert_armors() -> None:
    for layer in LAYERS:
        layer_dir = EQ_DIR / layer
        for armor in ARMORS:
            alb_path = layer_dir / f"{armor}.png"
            n_path = layer_dir / f"{armor}_n.png"
            s_path = layer_dir / f"{armor}_s.png"

            if not alb_path.exists():
                raise FileNotFoundError(f"Missing armor texture: {alb_path}")

            im = Image.open(alb_path).convert("RGBA")
            if im.size != (256, 256):
                if im.size == (256, 128) and n_path.exists() and s_path.exists():
                    print(f"[SKIP] {layer}/{armor}: already 256x128 with LabPBR maps")
                    continue
                raise ValueError(
                    f"Unexpected armor texture dimensions for {alb_path}: {im.size}"
                )

            w, h_half = 256, 128
            alb = im.crop((0, 0, w, h_half)).copy()
            dat = im.crop((0, h_half, w, 256)).copy()

            # Clear the old armor_3d.glsl magic signature pixel.
            alb.putpixel((0, 0), (0, 0, 0, 0))

            alb_px = alb.load()
            dat_px = dat.load()

            norm_img = Image.new("RGBA", (w, h_half), (128, 128, 255, 255))
            spec_img = Image.new("RGBA", (w, h_half), (0, 0, 0, 255))
            norm_px = norm_img.load()
            spec_px = spec_img.load()

            for y in range(h_half):
                for x in range(w):
                    ar, ag, ab, aa = alb_px[x, y]
                    if aa == 0:
                        norm_px[x, y] = (128, 128, 255, 255)
                        spec_px[x, y] = (0, 0, 0, 255)
                        continue

                    dh, dm, de, _ = dat_px[x, y]

                    def sample_h(sx: int, sy: int) -> float:
                        if 0 <= sx < w and 0 <= sy < h_half and alb_px[sx, sy][3] > 0:
                            return dat_px[sx, sy][0] / 255.0
                        return dh / 255.0

                    h_l = sample_h(x - 1, y)
                    h_r = sample_h(x + 1, y)
                    h_u = sample_h(x, y - 1)
                    h_d = sample_h(x, y + 1)

                    dx = (h_l - h_r) * 2.2
                    dy = (h_u - h_d) * 2.2
                    dz = 1.0
                    inv_len = 1.0 / math.sqrt(dx * dx + dy * dy + dz * dz)
                    nx = dx * inv_len
                    ny = dy * inv_len

                    nr = clamp_int((nx * 0.5 + 0.5) * 255.0)
                    ng = clamp_int((ny * 0.5 + 0.5) * 255.0)
                    nb = clamp_int(190.0 + (dh / 255.0) * 65.0)  # AO
                    na = max(1, dh)  # height
                    norm_px[x, y] = (nr, ng, nb, na)

                    # LabPBR 1.3 specular/F0/porosity/emissive (tuned for Complementary Reimagined & Unbound)
                    if de > 20:
                        # Emissive crystal / arcane energy conduit: glossy gem + SSS + full LabPBR Bloom range (1..254)
                        smoothness = clamp_int(215.0 + (de / 255.0) * 30.0, 215, 245)
                        f0 = 195  # Amethyst-iridium crystal reflectance
                        porosity = 85  # LabPBR 1.3 crystalline subsurface scattering
                        emissive = clamp_int((de / 255.0) * 254.0, 1, 254)
                    else:
                        smoothness = clamp_int(45.0 + (dm / 255.0) * 195.0, 0, 245)
                        if dm >= 115:
                            if ar > ab + 35 and ag > ab + 15:
                                f0 = 231  # Gold
                            elif armor == "iridium":
                                f0 = 236  # Platinum
                            elif armor == "titanium":
                                f0 = 233  # Chrome / Titanium
                            else:
                                f0 = 230  # Iron
                        else:
                            f0 = clamp_int(10.0 + (dm / 255.0) * 60.0, 0, 229)
                        porosity = 0
                        emissive = 255  # LabPBR 1.3: 255 = NO emission

                    spec_px[x, y] = (smoothness, f0, porosity, emissive)

            alb.save(alb_path)
            norm_img.save(n_path)
            spec_img.save(s_path)
            print(f"[OK] {layer}/{armor}: saved 256x128 albedo + _n.png + _s.png")


def greedy_merge_rectangles(mask: list[list[bool]]) -> list[tuple[int, int, int, int]]:
    """Merge a 16x16 boolean mask into maximal disjoint (u0, v0, u1, v1) rectangles."""
    h = len(mask)
    w = len(mask[0])
    used = [[False] * w for _ in range(h)]
    rects: list[tuple[int, int, int, int]] = []

    for y in range(h):
        for x in range(w):
            if not mask[y][x] or used[y][x]:
                continue
            # Expand horizontally as far as possible.
            x1 = x
            while x1 < w and mask[y][x1] and not used[y][x1]:
                x1 += 1
            # Expand vertically while the full row span matches and is unused.
            y1 = y + 1
            while y1 < h:
                ok = True
                for cx in range(x, x1):
                    if not mask[y1][cx] or used[y1][cx]:
                        ok = False
                        break
                if not ok:
                    break
                y1 += 1
            for cy in range(y, y1):
                for cx in range(x, x1):
                    used[cy][cx] = True
            rects.append((x, y, x1, y1))
    return rects


def face_overlay_element(
    face: str, u0: int, v0: int, u1: int, v1: int, eps: float = ORE_EPS
) -> dict:
    """Emit an opaque flush-offset element aligned 1:1 with Minecraft FaceBakery UVs."""
    if face == "north":
        frm = [16 - u1, 16 - v1, -eps]
        to = [16 - u0, 16 - v0, -eps]
    elif face == "south":
        frm = [u0, 16 - v1, 16 + eps]
        to = [u1, 16 - v0, 16 + eps]
    elif face == "west":
        frm = [-eps, 16 - v1, u0]
        to = [-eps, 16 - v0, u1]
    elif face == "east":
        frm = [16 + eps, 16 - v1, 16 - u1]
        to = [16 + eps, 16 - v0, 16 - u0]
    elif face == "up":
        frm = [u0, 16 + eps, v0]
        to = [u1, 16 + eps, v1]
    elif face == "down":
        frm = [u0, -eps, 16 - v1]
        to = [u1, -eps, 16 - v0]
    else:
        raise ValueError(f"Unknown face: {face}")

    return {
        "from": frm,
        "to": to,
        "shade": False,
        "light_emission": 15,
        "faces": {
            face: {
                "uv": [u0, v0, u1, v1],
                "texture": "#all",
                "cullface": face,
            }
        },
    }


def classify_ore_pixel(ore: str, r: int, g: int, b: int) -> bool:
    chroma = max(r, g, b) - min(r, g, b)
    return chroma >= ORE_CHROMA_THRESHOLDS[ore]


def ore_specular_values(ore: str, r: int, g: int, b: int) -> tuple[int, int, int, int]:
    brightness = max(r, g, b) / 255.0
    smoothness = clamp_int(165.0 + brightness * 70.0, 165, 235)

    if ore == "titanium_ore":
        f0 = 233  # Titanium / Chrome
        sss = 0
    elif ore == "tungsten_ore":
        if r > b + 35 and g > b + 15:
            f0 = 231  # Gold-tinted tungsten vein
        else:
            f0 = 230  # Steel-tungsten vein
        sss = 0
    elif ore == "iridium_ore":
        if r > b + 35 and g > b + 15:
            f0 = 231  # Gold highlight
            sss = 0
        elif max(r, g, b) - min(r, g, b) < 25 and max(r, g, b) >= 235:
            f0 = 236  # Platinum / white highlight
            sss = 0
        else:
            f0 = 195  # Amethyst-iridium crystal
            sss = 75
    else:
        # cobalt_ore, osmium_ore crystals
        f0 = 195
        sss = 75

    emissive = clamp_int(115.0 + brightness * 125.0, 115, 240)
    return (smoothness, f0, sss, emissive)


def build_ores() -> None:
    BLOCK_MODEL_DIR.mkdir(parents=True, exist_ok=True)
    faces = ("north", "south", "west", "east", "up", "down")

    for ore in ORE_CHROMA_THRESHOLDS:
        tex_path = BLOCK_TEX_DIR / f"{ore}.png"
        n_path = BLOCK_TEX_DIR / f"{ore}_n.png"
        s_path = BLOCK_TEX_DIR / f"{ore}_s.png"
        model_path = BLOCK_MODEL_DIR / f"{ore}.json"

        if not tex_path.exists():
            raise FileNotFoundError(f"Missing ore texture: {tex_path}")

        im = Image.open(tex_path).convert("RGBA")
        if im.size != (16, 16):
            raise ValueError(f"Expected 16x16 ore texture for {tex_path}, got {im.size}")
        px = im.load()

        mask = [[False] * 16 for _ in range(16)]
        heights = [[0] * 16 for _ in range(16)]
        spec_img = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
        norm_img = Image.new("RGBA", (16, 16), (128, 128, 255, 255))
        spec_px = spec_img.load()
        norm_px = norm_img.load()

        for y in range(16):
            for x in range(16):
                r, g, b, _ = px[x, y]
                is_vein = classify_ore_pixel(ore, r, g, b)
                mask[y][x] = is_vein
                lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
                if is_vein:
                    heights[y][x] = clamp_int(245.0 + lum * 10.0, 245, 255)
                    spec_px[x, y] = ore_specular_values(ore, r, g, b)
                else:
                    heights[y][x] = clamp_int(205.0 + lum * 15.0, 205, 220)
                    # Rock: matte, dielectric, slight porosity, 0% emission (A=255)
                    spec_px[x, y] = (28, 10, 35, 255)

        # Wrap-around central-difference normals for tiling block textures
        for y in range(16):
            for x in range(16):
                h_l = heights[y][(x - 1) % 16] / 255.0
                h_r = heights[y][(x + 1) % 16] / 255.0
                h_u = heights[(y - 1) % 16][x] / 255.0
                h_d = heights[(y + 1) % 16][x] / 255.0
                dx = (h_l - h_r) * 3.0
                dy = (h_u - h_d) * 3.0
                dz = 1.0
                inv_len = 1.0 / math.sqrt(dx * dx + dy * dy + dz * dz)
                nr = clamp_int((dx * inv_len * 0.5 + 0.5) * 255.0)
                ng = clamp_int((dy * inv_len * 0.5 + 0.5) * 255.0)
                hc = heights[y][x]
                ao = clamp_int(215.0 + ((hc - 205) / 50.0) * 40.0, 215, 255)
                norm_px[x, y] = (nr, ng, ao, hc)

        norm_img.save(n_path)
        spec_img.save(s_path)

        # Build greedy-merged opaque emissive overlay block model
        rects = greedy_merge_rectangles(mask)
        elements: list[dict] = [
            {
                "from": [0, 0, 0],
                "to": [16, 16, 16],
                "faces": {
                    face: {
                        "uv": [0, 0, 16, 16],
                        "texture": "#all",
                        "cullface": face,
                    }
                    for face in faces
                },
            }
        ]
        for u0, v0, u1, v1 in rects:
            for face in faces:
                elements.append(face_overlay_element(face, u0, v0, u1, v1))

        model = {
            "parent": "minecraft:block/block",
            "textures": {
                "all": f"ctm:block/{ore}",
                "particle": f"ctm:block/{ore}",
            },
            "elements": elements,
        }
        model_path.write_text(json.dumps(model, indent=2) + "\n", encoding="utf-8")

        vein_count = sum(1 for row in mask for v in row if v)
        print(
            f"[OK] {ore}: vein_px={vein_count}, rects={len(rects)}, "
            f"elements={len(elements)}, saved model + _n.png + _s.png"
        )


def main() -> None:
    convert_armors()
    build_ores()


if __name__ == "__main__":
    main()
