#!/usr/bin/env python3
"""
Generador de texturas pixel art Vanilla+ y modelos JSON para CraftEngine 26.11:
- Compostador de Amatista (ctm:amethyst_composter, niveles 0..4)
- Mesa de Laboratorio Genético (ctm:genetics_table)
- Estación de Forja del Herrero (ctm:blacksmith_station)
- Cirión · Vela Peruana 3D (ctm:cirion_peruano)
"""

from __future__ import annotations

import json
import shutil
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
SRC_DIR = ROOT / "assets-source" / "14_BOTANICA" / "stations"
RP_DIR = ROOT / "server-local" / "plugins" / "CraftEngine" / "resources" / "ctm" / "resourcepack" / "assets" / "ctm"

TEX_BLOCK = RP_DIR / "textures" / "block" / "botany"
TEX_FURN = RP_DIR / "textures" / "item" / "furniture"
MOD_BLOCK = RP_DIR / "models" / "block" / "botany"
MOD_ITEM = RP_DIR / "models" / "item" / "botany"
MOD_FURN = RP_DIR / "models" / "item" / "furniture"


def parse_hex(h: str) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def render_grid(rows: list[str], palette: dict[str, str]) -> Image.Image:
    assert len(rows) == 16, f"Expected 16 rows, got {len(rows)}"
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        assert len(row) == 16, f"Row {y} length {len(row)} != 16: {row!r}"
        for x, ch in enumerate(row):
            px[x, y] = parse_hex(palette[ch])
    return img


def save_dual(img: Image.Image, filename: str, rp_dir: Path) -> None:
    SRC_DIR.mkdir(parents=True, exist_ok=True)
    src_path = SRC_DIR / filename
    img.save(src_path, format="PNG")
    rp_dir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src_path, rp_dir / filename)


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


# ==================== COMPOSTADOR DE AMATISTA ====================

PAL_COMP = {
    "o": "#221629",  # borde oscuro ciruela
    "d": "#3B2846",  # madera oscura morada
    "m": "#523861",  # madera media
    "l": "#6E4C80",  # madera clara
    "a": "#7E22CE",  # amatista profunda
    "b": "#A855F7",  # amatista media
    "c": "#E9D5FF",  # brillo amatista
    "g": "#15803D",  # compost verde oscuro
    "h": "#4ADE80",  # brote/resina verde
    "e": "#1A121F",  # interior vacío
    "r": "#2E2036",  # fondo interno
}

COMP_SIDE = [
    "oooooommmooooooo",
    "oaaabbbbccbbbaao",
    "odmlmdmldmlmdmld",
    "odmlmdmldmlmdmld",
    "odmabdmldmlbdmld",
    "odmbcdmldmlcbmld",
    "oooooommmooooooo",
    "obbbbaaooaabbbbo",
    "odmlmdmldmlmdmld",
    "odmlmdabmlmdmldd",
    "odmlmdbcmlmdmldd",
    "odmlmdmldmlmdmld",
    "oooooommmooooooo",
    "oaaabbbbccbbbaao",
    "odmlmdmldmlmdmld",
    "oooooooooooooooo",
]

COMP_BOTTOM = [
    "oooooooooooooooo",
    "oddddddddddddddo",
    "odmmmmmmmmmmmmdo",
    "odmlmlmlmlmlmmdo",
    "odmmmmabbbmmmmdd",
    "odmlmlmcbmllmmdd",
    "odmmmmmmmmmmmmdo",
    "odmmmmmmmmmmmmdo",
    "odmlmlmlmlmlmmdo",
    "odmmmmmmmmmmmmdo",
    "odmmlmbcmmmlmmdo",
    "odmmllabmmllmmdo",
    "odmmmmmmmmmmmmdo",
    "odmmmmmmmmmmmmdo",
    "oddddddddddddddo",
    "oooooooooooooooo",
]


def make_composter_top(level: int) -> Image.Image:
    rows = []
    for y in range(16):
        line = []
        for x in range(16):
            if x in (0, 15) or y in (0, 15):
                line.append("o")
            elif x in (1, 14) or y in (1, 14):
                line.append("c" if (x + y) % 5 == 0 else ("b" if (x + y) % 2 == 0 else "a"))
            elif x in (2, 13) or y in (2, 13):
                line.append("m")
            else:
                # Interior 10x10 (x,y in 3..12) según nivel 0..4
                if level == 0:
                    line.append("r" if (x + y) % 3 == 0 else "e")
                elif level == 1:
                    line.append("g" if (x * 3 + y * 5) % 4 == 0 else ("a" if (x + y) % 7 == 0 else "r"))
                elif level == 2:
                    line.append("h" if (x + y) % 6 == 0 else ("b" if (x * y) % 9 == 0 else "g"))
                elif level == 3:
                    line.append("c" if (x + y) % 7 == 0 else ("b" if (x + 2 * y) % 4 == 0 else ("h" if (x + y) % 3 == 0 else "g")))
                else:
                    line.append("c" if (x + y) % 4 == 0 else ("b" if (x * 2 + y) % 3 == 0 else "h"))
        rows.append("".join(line))
    return render_grid(rows, PAL_COMP)


# ==================== MESA DE LABORATORIO GENÉTICO ====================

PAL_LAB = {
    "o": "#1E293B",  # borde pizarra oscura
    "w": "#6B4423",  # madera nogal sombra
    "m": "#8B5A2B",  # madera nogal media
    "l": "#B07D4F",  # madera nogal clara
    "t": "#E2E8F0",  # cubierta porcelana blanca
    "s": "#CBD5E1",  # cubierta gris claro
    "k": "#475569",  # rejilla/hierro
    "c": "#38BDF8",  # líquido cian
    "i": "#BAE6FD",  # brillo vidrio
    "g": "#4ADE80",  # hoja/planta genética
    "d": "#15803D",  # hoja oscura
    "a": "#A855F7",  # amatista
    "y": "#FACC15",  # latón/oro
}

LAB_TOP = [
    "oooooooooooooooo",
    "otttttttttttttto",
    "otssttttttttssto",
    "otttttiiitttttto",
    "ottgtticittaatyo",
    "ottgdtiicttaatto",
    "otddgttctttsssto",
    "otttttttttttttto",
    "otsssttkkktsssto",
    "otttttkggkttttto",
    "ottcctkdgkttiyto",
    "ottcitkkkktccito",
    "otttttttttttttto",
    "otssttttttttssto",
    "otttttttttttttto",
    "oooooooooooooooo",
]

LAB_FRONT = [
    "oooooooooooooooo",
    "otttttttttttttto",
    "osssttttttttssso",
    "owmmmmmmmmmmmmwo",
    "omlkkkkkkkkkklmo",
    "omlkciigkcaaklmo",
    "omlkcggkccagklmo",
    "omlkkkkkkkkkklmo",
    "owmmmmmyymmmmmwo",
    "owmlmlmllmllmlwo",
    "owmlmkyyyykmlmwo",
    "owmlmlmllmllmlwo",
    "owwwwwwwwwwwwwwo",
    "oddkwwwwwwwwkddo",
    "owwoooooooooowwo",
    "oooooooooooooooo",
]

LAB_SIDE = [
    "oooooooooooooooo",
    "otttttttttttttto",
    "osssttttttttssso",
    "owmmmmmmmmmmmmwo",
    "omlmlmllmllmlmwo",
    "omlmlmgdgmllmowo",
    "omlmlmdggmllmowo",
    "omlmlmllmllmlmwo",
    "owmmmmmmmmmmmmwo",
    "owmlmllggllmllwo",
    "owmlmllaallmllwo",
    "owmlmllmllmlmlwo",
    "owwwwwwwwwwwwwwo",
    "owwkwwwwwwwwkwwO".replace("O", "o"),
    "owwoooooooooowwo",
    "oooooooooooooooo",
]

LAB_BOTTOM = [
    "oooooooooooooooo",
    "owwwwwwwwwwwwwwo",
    "owmmmmmmmmmmmmwo",
    "owmllmmllmllmmwo",
    "owmmmmmmmmmmmmwo",
    "owmllmmllmllmmwo",
    "owmmmmmmmmmmmmwo",
    "owmmmmmmmmmmmmwo",
    "owmllmmllmllmmwo",
    "owmmmmmmmmmmmmwo",
    "owmllmmllmllmmwo",
    "owmmmmmmmmmmmmwo",
    "owmllmmllmllmmwo",
    "owmmmmmmmmmmmmwo",
    "owwwwwwwwwwwwwwo",
    "oooooooooooooooo",
]


# ==================== ESTACIÓN DE FORJA DEL HERRERO ====================

PAL_SMITH = {
    "o": "#111827",  # negro contorno
    "d": "#334155",  # acero oscuro
    "m": "#475569",  # acero medio
    "l": "#94A3B8",  # hierro claro
    "h": "#CBD5E1",  # filo brillante
    "w": "#5C3A21",  # madera carbón
    "b": "#7C4D2B",  # madera clara
    "f": "#EA580C",  # brasa naranja
    "y": "#FACC15",  # llama amarilla
    "r": "#991B1B",  # brasa oscura
    "c": "#1F2937",  # carbón
}

SMITH_TOP = [
    "oooooooooooooooo",
    "odlllllllllllldo",
    "olmddddddddddmlo",
    "olmdhhhhhhhhdmlo",
    "olmdhmmmmmmhdmlo",
    "olmdhmlmmlmhdmlo",
    "olmdhmlwwlmhdmlo",
    "olmdhmlwwlmhdmlo",
    "olmdhmlyylmhdmlo",
    "olmdhmmmmmmhdmlo",
    "olmdhhhhhhhhdmlo",
    "olmddddffddddmlo",
    "olmdddfyyfdddmlo",
    "olmddddddddddmlo",
    "odlllllllllllldo",
    "oooooooooooooooo",
]

SMITH_FRONT = [
    "oooooooooooooooo",
    "odmmmmmmmmmmmmdo",
    "olhhhhhhhhhhhhlo",
    "owbmmmmmmmmmmbwo",
    "owbmdddccdddmbwo",
    "owbmdcrffcddmbwo",
    "owbmdcfyyfcdmbwo",
    "owbmdcrffcddmbwo",
    "owbmdccccccdmbwo",
    "owbmmmmmmmmmmbwo",
    "owbmllhmmlhmlbwo",
    "owbmdddmmdmdmbwo",
    "owwwwwwwwwwwwwwo",
    "odmowwwwwwwwomdo",
    "odmooooooooooMdo".replace("M", "m"),
    "oooooooooooooooo",
]

SMITH_SIDE = [
    "oooooooooooooooo",
    "odmmmmmmmmmmmmdo",
    "olhhhhhhhhhhhhlo",
    "owbmmmmmmmmmmbwo",
    "owbmlhhhhhhlmbwo",
    "owbmlmdmmdmlmbwo",
    "owbmlmdmmdmlmbwo",
    "owbmlhhhhhhlmbwo",
    "owbmmmmmmmmmmbwo",
    "owbmbbwbbwbbmbwo",
    "owbmbbwbbwbbmbwo",
    "owbmbbwbbwbbmbwo",
    "owwwwwwwwwwwwwwo",
    "odmowwwwwwwwomdo",
    "odmooooooooooMdo".replace("M", "m"),
    "oooooooooooooooo",
]

SMITH_BOTTOM = [
    "oooooooooooooooo",
    "oddddddddddddddo",
    "odmmmmmmmmmmmmdd",
    "odmllmmllmllmmdd",
    "odmmmmmmmmmmmmdd",
    "odmllmmllmllmmdd",
    "odmmmmmmmmmmmmdd",
    "odmmmmmmmmmmmmdd",
    "odmllmmllmllmmdd",
    "odmmmmmmmmmmmmdd",
    "odmllmmllmllmmdd",
    "odmmmmmmmmmmmmdd",
    "odmllmmllmllmmdd",
    "odmmmmmmmmmmmmdd",
    "oddddddddddddddo",
    "oooooooooooooooo",
]


# ==================== CIRIÓN · VELA PERUANA 3D ====================

def make_cirion_texture() -> Image.Image:
    # Atlas 32x32 dividido en 4 cuadrantes 16x16:
    # (0,0)-(15,15): cera crema con chorreados cálidos
    # (16,0)-(31,15): banda morada procesional con bordado dorado
    # (0,16)-(15,31): bronce / oro escalonado del pedestal
    # (16,16)-(31,31): llama dorada-blanca radiante
    img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)

    # Cera crema (0..15, 0..15)
    draw.rectangle([0, 0, 15, 15], fill="#F5EBD6")
    for x in range(0, 16, 4):
        draw.rectangle([x, 0, x + 1, 15], fill="#EDE0C2")
    draw.rectangle([0, 0, 15, 2], fill="#FFF9EB")
    draw.rectangle([2, 2, 4, 7], fill="#FFFDF5")
    draw.rectangle([10, 2, 12, 9], fill="#E7D3AD")

    # Banda morada Señor de los Milagros + filigrana dorada (16..31, 0..15)
    draw.rectangle([16, 0, 31, 15], fill="#581C87")
    draw.rectangle([16, 0, 31, 1], fill="#FACC15")
    draw.rectangle([16, 14, 31, 15], fill="#FACC15")
    draw.rectangle([16, 5, 31, 10], fill="#7E22CE")
    for x in range(18, 30, 4):
        draw.rectangle([x, 7, x + 1, 8], fill="#FEF08A")
        draw.point((x, 4), fill="#F59E0B")
        draw.point((x + 1, 11), fill="#F59E0B")

    # Pedestal bronce / oro (0..15, 16..31)
    draw.rectangle([0, 16, 15, 31], fill="#B45309")
    draw.rectangle([0, 16, 15, 19], fill="#D97706")
    draw.rectangle([0, 20, 15, 23], fill="#F59E0B")
    draw.rectangle([2, 20, 13, 21], fill="#FDE68A")
    draw.rectangle([0, 28, 15, 31], fill="#78350F")

    # Llama viva (16..31, 16..31)
    draw.rectangle([16, 16, 31, 31], fill="#F97316")
    draw.rectangle([18, 18, 29, 29], fill="#FACC15")
    draw.rectangle([20, 20, 27, 27], fill="#FEF9C3")
    draw.rectangle([22, 22, 25, 25], fill="#FFFFFF")

    return img


def cube_uv(u0: float, v0: float, u1: float, v1: float) -> dict:
    face = {"uv": [u0, v0, u1, v1], "texture": "#0"}
    return {k: dict(face) for k in ("north", "east", "south", "west", "up", "down")}


def make_cirion_model() -> dict:
    elements = [
        # Base amplia bronce/oro
        {"from": [3, 0, 3], "to": [13, 2, 13], "faces": cube_uv(0, 8, 8, 16)},
        # Escalón dorado del candelabro
        {"from": [4.5, 2, 4.5], "to": [11.5, 4, 11.5], "faces": cube_uv(0, 8, 8, 16)},
        # Plato recolector de cera
        {"from": [3.5, 4, 3.5], "to": [12.5, 5, 12.5], "faces": cube_uv(0, 8, 8, 16)},
        # Cuerpo principal de cera (alto y elegante)
        {"from": [5.5, 5, 5.5], "to": [10.5, 21, 10.5], "faces": cube_uv(0, 0, 8, 8)},
        # Banda morada inferior con filo dorado
        {"from": [5.25, 7, 5.25], "to": [10.75, 10, 10.75], "faces": cube_uv(8, 0, 16, 8)},
        # Banda morada superior con filo dorado
        {"from": [5.25, 15, 5.25], "to": [10.75, 18.5, 10.75], "faces": cube_uv(8, 0, 16, 8)},
        # Gota de cera escurrida frontal
        {"from": [6.5, 18.5, 5.0], "to": [7.5, 21, 5.5], "faces": cube_uv(0, 0, 8, 8)},
        # Mecha oscura
        {"from": [7.7, 21, 7.7], "to": [8.3, 22.2, 8.3], "faces": cube_uv(0, 12, 4, 16)},
        # Llama exterior radiante
        {"from": [6.6, 22.2, 6.6], "to": [9.4, 25.4, 9.4], "shade": False, "light_emission": 15, "faces": cube_uv(8, 8, 16, 16)},
        # Núcleo blanco de la llama
        {"from": [7.2, 23.0, 7.2], "to": [8.8, 26.8, 8.8], "shade": False, "light_emission": 15, "faces": cube_uv(10, 10, 14, 14)},
    ]
    return {
        "credit": "Chicha tu Minecraft — Cirión Vela Peruana (16x16)",
        "texture_size": [32, 32],
        "textures": {
            "0": "ctm:item/furniture/cirion_peruano",
            "particle": "ctm:item/furniture/cirion_peruano",
        },
        "elements": elements,
        "display": {
            "thirdperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 1, 0], "scale": [0.42, 0.42, 0.42]},
            "firstperson_righthand": {"rotation": [0, 0, 0], "translation": [0, 1.5, 0], "scale": [0.45, 0.45, 0.45]},
            "ground": {"rotation": [0, 0, 0], "translation": [0, 2, 0], "scale": [0.38, 0.38, 0.38]},
            "gui": {"rotation": [22, 135, 0], "translation": [0, -3.2, 0], "scale": [0.58, 0.58, 0.58]},
            "fixed": {"rotation": [0, 0, 0], "translation": [0, -4, 0], "scale": [0.85, 0.85, 0.85]},
        },
    }


def main() -> None:
    # 1. Compostador de Amatista (0..4)
    save_dual(render_grid(COMP_SIDE, PAL_COMP), "amethyst_composter_side.png", TEX_BLOCK)
    save_dual(render_grid(COMP_BOTTOM, PAL_COMP), "amethyst_composter_bottom.png", TEX_BLOCK)
    for lvl in range(5):
        save_dual(make_composter_top(lvl), f"amethyst_composter_top_{lvl}.png", TEX_BLOCK)
        write_json(MOD_BLOCK / f"amethyst_composter_level_{lvl}.json", {
            "parent": "minecraft:block/cube_bottom_top",
            "textures": {
                "top": f"ctm:block/botany/amethyst_composter_top_{lvl}",
                "bottom": "ctm:block/botany/amethyst_composter_bottom",
                "side": "ctm:block/botany/amethyst_composter_side",
            },
        })
    write_json(MOD_ITEM / "amethyst_composter.json", {
        "parent": "ctm:block/botany/amethyst_composter_level_0",
    })

    # 2 & 3. Mesa de Alquimia Botánica + Yunque Mágico del Herrero (3D esculpido Fase 2)
    from generate_stations_and_pedestal_assets import (
        build_blacksmith_station,
        build_genetics_table,
    )
    build_genetics_table()
    build_blacksmith_station()

    # 4. Cirión · Vela Peruana 3D
    save_dual(make_cirion_texture(), "cirion_peruano.png", TEX_FURN)
    write_json(MOD_FURN / "cirion_peruano.json", make_cirion_model())

    print("Generated 16 PNGs (src + resourcepack) and 11 JSON models.")


if __name__ == "__main__":
    main()
