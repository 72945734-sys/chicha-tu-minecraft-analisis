#!/usr/bin/env python3
"""
Generador de sprites Pixel Art 16x16 (2 capas tintables + 12 etapas de cultivo + icono de app)
y modelos JSON para CraftEngine 26.11 (Bloque B5 — Genética Botánica).

Copia fuentes en:
  assets-source/14_BOTANICA/{items,blocks,ui}/
Y destinos finales en:
  server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/{textures,models}/
"""

from __future__ import annotations

import json
import shutil
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC_DIR = ROOT / "assets-source" / "14_BOTANICA"
RP_DIR = ROOT / "server-local" / "plugins" / "CraftEngine" / "resources" / "ctm" / "resourcepack" / "assets" / "ctm"

TEX_ITEM_BOTANY = RP_DIR / "textures" / "item" / "botany"
TEX_ITEM_UI = RP_DIR / "textures" / "item" / "ui"
TEX_BLOCK_BOTANY = RP_DIR / "textures" / "block" / "botany"

MOD_ITEM_BOTANY = RP_DIR / "models" / "item" / "botany"
MOD_BLOCK_BOTANY = RP_DIR / "models" / "block" / "botany"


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
            if ch == ".":
                continue
            if ch not in palette:
                raise KeyError(f"Unknown palette symbol {ch!r} at ({x}, {y})")
            px[x, y] = parse_hex(palette[ch])
    return img


def save_dual(img: Image.Image, src_subdir: str, filename: str, rp_dir: Path) -> None:
    src_path = SRC_DIR / src_subdir / filename
    src_path.parent.mkdir(parents=True, exist_ok=True)
    img.save(src_path, format="PNG")

    rp_dir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src_path, rp_dir / filename)


def write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")


# ==================== PALETAS VANILLA+ ====================

PAL_WITHERED = {
    "o": "#3F3A36",  # contorno oscuro
    "d": "#6B635B",  # sombra marrón-gris
    "m": "#8C8278",  # medio seco
    "l": "#ABA197",  # claro seco
    "c": "#292524",  # grieta
}

PAL_COMMON = {
    "o": "#1A3319",
    "d": "#2E5E2B",
    "m": "#468940",
    "l": "#65AD58",
    "s": "#244721",  # tallo
}

PAL_SELECTA = {
    "o": "#123020",
    "d": "#1E633D",
    "m": "#2F965B",
    "l": "#4ED182",
    "s": "#184A2F",
}

PAL_PREMIUM = {
    "o": "#0F2F33",
    "d": "#146152",
    "m": "#1E9E75",
    "l": "#4ADE80",
    "a": "#2DD4BF",  # aura/borde brillante
    "s": "#11473E",
}

PAL_PURE_RELIC = {
    "o": "#3B2606",  # contorno bronce oscuro
    "g": "#CA8A04",  # oro sombra
    "G": "#FACC15",  # oro brillante
    "p": "#CBD5E1",  # platino sombra
    "P": "#F8FAFC",  # platino brillante
    "d": "#155E4B",  # esmeralda profunda
    "m": "#22A87C",  # esmeralda media
    "l": "#4ADE80",  # esmeralda clara
    "s": "#11473E",  # tallo
}

PAL_TINT_GRAY = {
    "w": "#FFFFFF",  # 100% tinte
    "h": "#E2E2E2",  # 89% tinte
    "t": "#BFBFBF",  # 75% tinte
}

PAL_APP_ICON = {
    "o": "#111827",  # contorno oscuro
    "b": "#0284C7",  # matraz azul profundo
    "c": "#38BDF8",  # líquido cian
    "i": "#BAE6FD",  # brillo vidrio
    "w": "#F8FAFC",  # cuello vidrio
    "d": "#15803D",  # hoja sombra
    "g": "#4ADE80",  # hoja brillante
    "y": "#FACC15",  # destello oro
    "Y": "#FEF08A",  # destello luz
}


# ==================== SEMILLAS (5 DISEÑOS) ====================

SEED_WITHERED = [
    "................",
    "................",
    "................",
    ".......oo.......",
    "......oddo......",
    ".....odmco......",
    "....odmmco......",
    "....ocmdo.......",
    ".....ocmo.......",
    "....odmldo......",
    "....odmddo......",
    ".....oddo.......",
    "......oo........",
    "................",
    "................",
    "................",
]

SEED_COMMON_L0 = [
    "................",
    "................",
    "................",
    ".......oo.......",
    "......oddo......",
    ".....odmldo.....",
    "....odmmldo.....",
    "....odmmmdo.....",
    "....odmmmdo.....",
    "....odddmdo.....",
    ".....odddo......",
    "......oddo......",
    ".......oo.......",
    "................",
    "................",
    "................",
]

SEED_COMMON_L1 = [
    "................",
    "................",
    "................",
    "................",
    ".......h........",
    "......w.........",
    "........t.......",
    "......h.........",
    ".......t........",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

SEED_SELECTA_L0 = [
    "................",
    "................",
    ".......oo.......",
    "......odlo......",
    ".....odmldo.....",
    "....odmmldo.....",
    "...odmmmmdo.....",
    "...odmmmmdo.....",
    "...oddddmdo.....",
    "....odddmdo.....",
    ".....odddo......",
    "......oddo......",
    ".......oo.......",
    "................",
    "................",
    "................",
]

SEED_SELECTA_L1 = [
    "................",
    "................",
    "................",
    ".......w........",
    "......h.t.......",
    ".....w..h.......",
    ".......t........",
    ".....h..w.......",
    "......t.........",
    ".......h........",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

SEED_PREMIUM_L0 = [
    "................",
    ".......oo.......",
    "......oalo......",
    ".....oadlao.....",
    "....odmmldao....",
    "...oadmmldao....",
    "...odmmmmdao....",
    "...odmmmmdao....",
    "...oddddmdo.....",
    "....oadddo......",
    ".....oado.......",
    "......oo........",
    "................",
    "................",
    "................",
    "................",
]

SEED_PREMIUM_L1 = [
    "................",
    "................",
    ".......w........",
    ".....w.h.w......",
    "......w.t.......",
    "....w..h..w.....",
    ".....h.w.t......",
    "......w.h.......",
    "....t..w........",
    ".......h........",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

SEED_RELIC_L0 = [
    ".......PP.......",
    "......oGGo......",
    ".....oGmlGo.....",
    "....oGdmlGpo....",
    "...oGddmldGpo...",
    "...oGmmmmddGo...",
    "...PgdmmmddGP...",
    "...oGddddmdGo...",
    "....oGdddGpo....",
    ".....oGgGGo.....",
    "......oGGo......",
    ".......PP.......",
    "................",
    "................",
    "................",
    "................",
]

SEED_RELIC_L1 = [
    ".......w........",
    "................",
    ".......h........",
    ".....w...w......",
    "......w.h.......",
    "....w..w..w.....",
    ".....h...h......",
    "......w.w.......",
    ".......h........",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]


# ==================== COGOLLOS / HOJAS (5 DISEÑOS) ====================

BUD_WITHERED = [
    "................",
    ".......oo.......",
    "......odlo......",
    ".....odmco......",
    "...o.ocmdo......",
    "..odlodmco..oo..",
    "..ocmdmmdo.odco.",
    "...odcmmmoocmdo.",
    "....odmmmodmdo..",
    ".....odccdddo...",
    "......odddo.....",
    ".......ocmo.....",
    "........oo......",
    ".......oo.......",
    "......oo........",
    "................",
]

BUD_COMMON_L0 = [
    ".......oo.......",
    "......odlo......",
    ".....odmldo.....",
    ".....odmmdo.....",
    "..oo.odmmdo.oo..",
    ".odloodmmdoodlo.",
    ".odmmodmmdodmmo.",
    "..odmmdmmdmdmo..",
    "...odmmmmmmmo...",
    "....odddddmo....",
    "..oooddddmoooo..",
    ".odmmdsssdmmmdo.",
    "..oo..oso...oo..",
    "......oso.......",
    "......oo........",
    "................",
]

BUD_COMMON_L1 = [
    ".......w........",
    ".......h........",
    "................",
    "................",
    "..w.........w...",
    ".h...........h..",
    "................",
    "................",
    "................",
    "................",
    "..t..........t..",
    ".h............h.",
    "................",
    "................",
    "................",
    "................",
]

BUD_SELECTA_L0 = [
    ".......oo.......",
    "......odlo......",
    ".....odmldo.....",
    ".oo..odmmdo..oo.",
    "odlo.odmldo.odlo",
    "odmloodmmdoodmlo",
    ".odmmodmmdodmmo.",
    "..odmmmmmmmmdo..",
    "..oodmmmmmmmdoo.",
    ".odmmoddddodmmdo",
    ".odddosssoodddo.",
    "..oo..oso...oo..",
    "......oso.......",
    "......oso.......",
    ".......o........",
    "................",
]

BUD_SELECTA_L1 = [
    ".......w........",
    "......w.h.......",
    "................",
    ".w............w.",
    "h.t..........t.h",
    "................",
    ".......h........",
    "......t.t.......",
    "................",
    ".w............w.",
    ".t............t.",
    "................",
    "................",
    "................",
    "................",
    "................",
]

BUD_PREMIUM_L0 = [
    "......oooo......",
    ".....oadlao.....",
    "....oadmmlao....",
    "oo..odmmldo...oo",
    "alo.odmmldo..ola",
    "admlodmmmdoodmla",
    ".odmmdmmmmdodmo.",
    "..odmmmmmmmmdo..",
    "oooodmmmmmmmdooo",
    "admmmoddddommmda",
    ".odddosssoodddo.",
    "..oo..oso...oo..",
    "......oso.......",
    ".....ooso.......",
    "......oo........",
    "................",
]

BUD_PREMIUM_L1 = [
    "......w..w......",
    ".......wh.......",
    ".....w....w.....",
    "w..............w",
    "wh....w..w....hw",
    "......h..h......",
    "..w..........w..",
    ".....w....w.....",
    "w......hh......w",
    "wh............hw",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

BUD_RELIC_L0 = [
    "......PPPP......",
    ".....oGmlGo.....",
    "....oGdmmlGo....",
    "PP..oGdmldGo..PP",
    "Gpo.oGdmldGo.opG",
    "GdmloGdmmmdGoGdo",
    ".oGmmGmmmmGoGmo.",
    "..oGmmmmmmmGGo..",
    "PPoGGdmmmmmdGGPP",
    "GdmmmoGssGoGmmmd",
    ".oGddoGssGoGddo.",
    "..PP..oGo...PP..",
    "......oGo.......",
    ".....oGGo.......",
    "......oo........",
    "................",
]

BUD_RELIC_L1 = [
    "......w..w......",
    ".......ww.......",
    ".....w.hh.w.....",
    "w..............w",
    "ww....w..w....ww",
    "..h...h..h...h..",
    "..w....ww....w..",
    ".....w.hh.w.....",
    "w.....w..w.....w",
    "ww............ww",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]


# ==================== ÍCONO APP CELULAR ====================

APP_BOTANY_ICON = [
    "..........ooo...",
    ".........odggo..",
    "........odggdo..",
    "...ooo..odgdo...",
    "..oYYo.oogdo....",
    "...oo.odggo..oY.",
    "....oowwwo..oyY.",
    ".....owcwo...oo.",
    "....owccwwo.....",
    "...owccccwwo....",
    "..owicccccwwo...",
    "..owbcccbccwo...",
    "..owbbbbbbbwo...",
    "...owwwwwwwo....",
    "....ooooooo.....",
    "................",
]


# ==================== BLOQUES DE CULTIVO (12 TEXTURAS) ====================

CROP_COMMON_S0 = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....oo..oo.....",
    "....odlooldo....",
    ".....oossso.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_COMMON_S1 = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......oo.......",
    "......odlo......",
    "....ooodmoo.....",
    "...odlmmdldo....",
    "....ooodmoo.....",
    ".....odmdo......",
    ".....odssdo.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_COMMON_S2 = [
    "................",
    "................",
    "................",
    ".......oo.......",
    "......odlo......",
    ".....odmldo.....",
    "..oo.odmmdo.oo..",
    ".odloodmmdoodlo.",
    "..odmmmmmmmmdo..",
    "...odmmddmmmdo..",
    "..ooodmssmdooo..",
    ".odmmdssssdmmdo.",
    "..oo.odssdo.oo..",
    "......ossso.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_COMMON_S3 = [
    ".......oo.......",
    "......odlo......",
    ".....odmldo.....",
    "..oo.odmmdo.oo..",
    ".odloodmmdoodlo.",
    ".odmmodmmdodmmo.",
    "..odmmmmmmmmdo..",
    ".ooodmmddmmmdooo",
    "odlmdmmssmmmdldo",
    ".odmmdssssdmmdo.",
    "..ooodssssdooo..",
    ".odlmdssssdmldo.",
    "..oo..ossso.oo..",
    "......ossso.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_PREMIUM_S0 = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".....oo..oo.....",
    "....oalooldo....",
    "....odmlmldo....",
    ".....oossso.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_PREMIUM_S1 = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    ".......oo.......",
    "......oalo......",
    ".....odmldo.....",
    "...ooodmmdooo...",
    "..oalmmddmmdao..",
    "...ooodmmdooo...",
    ".....odssdo.....",
    "....odmssmdo....",
    ".......ss.......",
    ".......ss.......",
]

CROP_PREMIUM_S2 = [
    "................",
    "......oooo......",
    ".....oaGlao.....",
    "....oadmmldo....",
    "..oo.odmldo.oo..",
    ".oaloodmmdoodao.",
    ".odmmdmGmdodmmo.",
    "..odmmmmmmmmdo..",
    ".ooodmmddmmmdooo",
    "oalmmdmssmmdmmao",
    "..oo.odssdo.oo..",
    "...oadmssmdao...",
    "....ooosssoo....",
    "......ossso.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_PREMIUM_S3 = [
    "......PPPP......",
    ".....oGmlGo.....",
    "....oadmmlao....",
    ".PP.oadmldao.PP.",
    "oaloodmmldoodlao",
    "admmGdmmmdodmmda",
    ".odmmdmGPmodmmo.",
    "oooodmmmmmmmdooo",
    "aGmmmdmssmdmmmGa",
    ".odmmdssssdmmdo.",
    ".ooodmssssmdooo.",
    "oadmmdssssdmmdao",
    ".oo..oGssGo..oo.",
    "......ossso.....",
    ".......ss.......",
    ".......ss.......",
]

CROP_WITHERED_S0 = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "......oo........",
    ".....odco.oo....",
    "......ocmodco...",
    ".......cc..o....",
    ".......cc.......",
]

CROP_WITHERED_S1 = [
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
    "........oo......",
    ".......odco.....",
    ".....oocmdo.....",
    "....odcoocmo....",
    ".....oo.ocdo....",
    "........cc......",
    ".......odcc.....",
    ".......cc.......",
    ".......cc.......",
]

CROP_WITHERED_S2 = [
    "................",
    "................",
    "................",
    "................",
    ".......oo.......",
    "......odco......",
    ".....ocmdo..oo..",
    "...o.ocmo..odco.",
    "..odcooo..ocmdo.",
    "..ocmddco.ocdo..",
    "...ooocmodcoo...",
    ".....odccddo....",
    "......occco.....",
    ".......cc.......",
    ".......cc.......",
    ".......cc.......",
]

CROP_WITHERED_S3 = [
    "................",
    "......oo........",
    ".....odco.......",
    "....ocmdo...oo..",
    "..o.ocmco..odco.",
    ".odcoocdo.ocmdo.",
    ".ocmd.ocmoocmo..",
    "..oocmddccdoo...",
    "...odcmccmdo....",
    "....oocccdo.....",
    "..ooodccmdooo...",
    ".odcooccccodco..",
    "..oo..occo..oo..",
    ".......cc.......",
    ".......cc.......",
    ".......cc.......",
]


def main() -> None:
    # 1. Semillas (5)
    save_dual(render_grid(SEED_WITHERED, PAL_WITHERED), "items", "weed_seed_withered.png", TEX_ITEM_BOTANY)
    write_json(MOD_ITEM_BOTANY / "weed_seed_withered.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "ctm:item/botany/weed_seed_withered"},
    })

    seed_tiers = [
        ("common", SEED_COMMON_L0, SEED_COMMON_L1, PAL_COMMON),
        ("selecta", SEED_SELECTA_L0, SEED_SELECTA_L1, PAL_SELECTA),
        ("premium", SEED_PREMIUM_L0, SEED_PREMIUM_L1, PAL_PREMIUM),
        ("pure_relic", SEED_RELIC_L0, SEED_RELIC_L1, PAL_PURE_RELIC),
    ]
    for tier, g0, g1, pal in seed_tiers:
        save_dual(render_grid(g0, pal), "items", f"weed_seed_{tier}_layer0.png", TEX_ITEM_BOTANY)
        save_dual(render_grid(g1, PAL_TINT_GRAY), "items", f"weed_seed_{tier}_layer1.png", TEX_ITEM_BOTANY)
        write_json(MOD_ITEM_BOTANY / f"weed_seed_{tier}.json", {
            "parent": "minecraft:item/generated",
            "textures": {
                "layer0": f"ctm:item/botany/weed_seed_{tier}_layer0",
                "layer1": f"ctm:item/botany/weed_seed_{tier}_layer1",
            },
        })

    # 2. Cogollos / Hojas (5)
    save_dual(render_grid(BUD_WITHERED, PAL_WITHERED), "items", "weed_bud_withered.png", TEX_ITEM_BOTANY)
    write_json(MOD_ITEM_BOTANY / "weed_bud_withered.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "ctm:item/botany/weed_bud_withered"},
    })

    bud_tiers = [
        ("common", BUD_COMMON_L0, BUD_COMMON_L1, PAL_COMMON),
        ("selecta", BUD_SELECTA_L0, BUD_SELECTA_L1, PAL_SELECTA),
        ("premium", BUD_PREMIUM_L0, BUD_PREMIUM_L1, PAL_PREMIUM),
        ("pure_relic", BUD_RELIC_L0, BUD_RELIC_L1, PAL_PURE_RELIC),
    ]
    for tier, g0, g1, pal in bud_tiers:
        save_dual(render_grid(g0, pal), "items", f"weed_bud_{tier}_layer0.png", TEX_ITEM_BOTANY)
        save_dual(render_grid(g1, PAL_TINT_GRAY), "items", f"weed_bud_{tier}_layer1.png", TEX_ITEM_BOTANY)
        write_json(MOD_ITEM_BOTANY / f"weed_bud_{tier}.json", {
            "parent": "minecraft:item/generated",
            "textures": {
                "layer0": f"ctm:item/botany/weed_bud_{tier}_layer0",
                "layer1": f"ctm:item/botany/weed_bud_{tier}_layer1",
            },
        })

    # 3. Ícono app celular
    save_dual(render_grid(APP_BOTANY_ICON, PAL_APP_ICON), "ui", "app_botany.png", TEX_ITEM_UI)

    # 4. Bloques de cultivo (12 etapas)
    pal_prem_block = dict(PAL_PREMIUM)
    pal_prem_block.update({"G": "#FACC15", "P": "#F8FAFC"})
    crops = [
        ("common", [CROP_COMMON_S0, CROP_COMMON_S1, CROP_COMMON_S2, CROP_COMMON_S3], PAL_COMMON),
        ("premium", [CROP_PREMIUM_S0, CROP_PREMIUM_S1, CROP_PREMIUM_S2, CROP_PREMIUM_S3], pal_prem_block),
        ("withered", [CROP_WITHERED_S0, CROP_WITHERED_S1, CROP_WITHERED_S2, CROP_WITHERED_S3], PAL_WITHERED),
    ]
    for kind, stages, pal in crops:
        for idx, grid in enumerate(stages):
            tex_name = f"weed_crop_{kind}_stage_{idx}.png"
            save_dual(render_grid(grid, pal), "blocks", tex_name, TEX_BLOCK_BOTANY)
            write_json(MOD_BLOCK_BOTANY / f"weed_crop_{kind}_stage_{idx}.json", {
                "parent": "minecraft:block/cross",
                "textures": {
                    "cross": f"ctm:block/botany/weed_crop_{kind}_stage_{idx}",
                },
            })

    print("Generated 31 PNGs (src + resourcepack) and 22 JSON models.")


if __name__ == "__main__":
    main()
