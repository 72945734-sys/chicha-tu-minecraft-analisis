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

# Paletas curadas / secas para ctm:weed_bud_dried (mantienen layer1 tintable)
PAL_DRIED_WITHERED = {
    "o": "#2E2620",
    "d": "#52463B",
    "m": "#706050",
    "l": "#8A7763",
    "c": "#1F1A16",
}

PAL_DRIED_COMMON = {
    "o": "#2F2A14",  # contorno oliva oscuro
    "d": "#5C5324",  # oliva tostado profundo
    "m": "#827834",  # verde-ámbar curado medio
    "l": "#ABA04B",  # ocre oliva claro
    "s": "#4A3B1E",  # tallo leñoso seco
    "r": "#B45309",  # pistilos ámbar seco
}

PAL_DRIED_SELECTA = {
    "o": "#2B2611",
    "d": "#594F1E",
    "m": "#8A7C2F",
    "l": "#B8A849",
    "s": "#47371B",
    "r": "#D97706",  # tricomas ámbar dorado
}

PAL_DRIED_PREMIUM = {
    "o": "#232515",
    "d": "#4A5226",
    "m": "#738239",
    "l": "#9DB553",
    "a": "#F59E0B",  # brillo ámbar curado
    "s": "#3E321B",
    "r": "#FDE68A",  # resina cristalizada
}

PAL_DRIED_RELIC = {
    "o": "#3B2204",
    "g": "#B45309",
    "G": "#FBBF24",  # oro curado brillante
    "p": "#D6D3D1",
    "P": "#FEF3C7",  # tricomas marfil-oro
    "d": "#4F5422",
    "m": "#7A8233",
    "l": "#B5BF50",
    "s": "#452A11",
    "r": "#F59E0B",
}

PAL_AMETHYST_BONEMEAL = {
    "o": "#3B2848",  # contorno morado-gris oscuro
    "w": "#F8FAFC",  # hueso puro brillante
    "c": "#E2E8F0",  # polvo hueso claro
    "s": "#CBD5E1",  # sombra hueso
    "d": "#6D28D9",  # amatista profunda
    "m": "#A855F7",  # amatista media
    "l": "#D8B4FE",  # brillo amatista
    "p": "#FAF5FF",  # destello cristalino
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


# ==================== COGOLLOS SECOS / CURADOS (5 DISEÑOS) ====================

BUD_DRIED_WITHERED = [
    "................",
    "................",
    ".......oo.......",
    "......odlo......",
    ".....odmco......",
    "....ocmdo..oo...",
    "...odlmco.odco..",
    "...ocmmmoocmdo..",
    "....odmmdodmdo..",
    ".....odccdddo...",
    "......odddo.....",
    ".......ocmo.....",
    "........oo......",
    ".......oo.......",
    "................",
    "................",
]

BUD_DRIED_COMMON_L0 = [
    "................",
    ".......oo.......",
    "......odro......",
    ".....odmldo.....",
    "....odmrmmdo....",
    "...odlmdmmdro...",
    "..oodmmdmmdooo..",
    "..odlmdmmmdmdo..",
    "...odrmmmmdro...",
    "...odmdddmmdo...",
    "....odddssdo....",
    ".....odssdo.....",
    "......oss.......",
    "......oss.......",
    ".......oo.......",
    "................",
]

BUD_DRIED_COMMON_L1 = [
    "................",
    ".......w........",
    "......h.........",
    "........w.......",
    ".....w..........",
    "...h.......w....",
    "..w.........t...",
    "..h....w....h...",
    "....w.....h.....",
    "...t.......w....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

BUD_DRIED_SELECTA_L0 = [
    ".......oo.......",
    "......odro......",
    ".....ormldo.....",
    "....odmrmrdo....",
    "...odlmdmmdlo...",
    "..odmrmdmmdrmo..",
    ".oodlmdmmmmdloo.",
    "..odmmdmmmdmdo..",
    "..odrmdmmdmrmo..",
    "...odmdrmdddo...",
    "....odddssdo....",
    ".....odssdo.....",
    "......oss.......",
    "......oss.......",
    "......oo........",
    "................",
]

BUD_DRIED_SELECTA_L1 = [
    ".......w........",
    "......h.w.......",
    ".....t...h......",
    "....w.....w.....",
    "...h...w...h....",
    "..w.........w...",
    "..h....h....t...",
    "...w.......w....",
    "..t...w.w...h...",
    "....h.....t.....",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

BUD_DRIED_PREMIUM_L0 = [
    "......oooo......",
    ".....oarrao.....",
    "....oamllmao....",
    "...oadmrmmdao...",
    "..oadlmmdmldao..",
    ".oaadmdmrmdmdao.",
    ".odlmmdmmmmdmao.",
    ".oadmrmdmmdmrao.",
    "..oadmmdmmdmao..",
    "...odmdrmmdao...",
    "...oaddssddao...",
    "....oodssdoo....",
    "......oss.......",
    "......oss.......",
    "......oo........",
    "................",
]

BUD_DRIED_PREMIUM_L1 = [
    "......w..w......",
    ".....h.ww.h.....",
    "....w..hh..w....",
    "...h........h...",
    "..w...w..w...w..",
    ".h...h....h...h.",
    "..w...w..w...w..",
    ".h...t....t...h.",
    "..w...h..h...w..",
    "...h..w..w..h...",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]

BUD_DRIED_RELIC_L0 = [
    "......oooo......",
    ".....oGPpGo.....",
    "....oGmrrmGo....",
    "...oGdlmmldGo...",
    "..oPGmmdmmdGPo..",
    ".oGdlmPrmPmdGGo.",
    ".oPmdmrmmrmdmPo.",
    ".oGdmPmdmdPmdGo.",
    "..oGdmmdmmdmGo..",
    "...oPGdrrmGPo...",
    "...oGddssddGo...",
    "....oGGssGGo....",
    "......oss.......",
    "......oss.......",
    "......oo........",
    "................",
]

BUD_DRIED_RELIC_L1 = [
    "......w..w......",
    ".......ww.......",
    ".....w.hh.w.....",
    "....h..ww..h....",
    "..w...w..w...w..",
    ".h...w.hh.w...h.",
    "..w...w..w...w..",
    ".h...h.ww.h...h.",
    "..w...w..w...w..",
    "...h..h..h..h...",
    "................",
    "................",
    "................",
    "................",
    "................",
    "................",
]


# ==================== POLVO DE HUESO DE AMATISTA ====================

AMETHYST_BONEMEAL = [
    "..........oo....",
    ".........oplo...",
    "....oo...omdo...",
    "...oplo..oddo...",
    "...omdo...oo..o.",
    "....oo...o...olo",
    "......oooo...omo",
    ".....owwwwwo..o.",
    "....owcwcwcwo...",
    "...owcwcscwcwo..",
    "..owwscwlcscwwo.",
    ".owwscwmpmscswwo",
    ".owssccwdwccsswo",
    "..oossccccccsso.",
    "...ooooooooooo..",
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


# ==================== ETAPA 3 DE 2 BLOQUES (LOWER + UPPER SIN COSTURA) ====================
# En todos los tipos, las columnas centrales 7-8 (índice 7 y 8) del tallo enlazan
# la fila 0 de LOWER con la fila 15 de UPPER para una continuidad perfecta.

CROP_COMMON_S3_LOWER = [
    ".....odssdo.....",
    "....odmssmdo....",
    "...odlmdmmdlo...",
    "..oodmmssmdooo..",
    ".odlmmdssdmmdlo.",
    "..odmmdssdmmdo..",
    "...oo.odssdo.oo.",
    "..oo.odssmdo.oo.",
    ".odloodssssodlo.",
    "odmmdmssssmdmmdo",
    ".odmmdssssdmmdo.",
    "..oodmmssmmmdo..",
    "...oo.osssso.o..",
    "......osssso....",
    ".......ssss.....",
    ".......ssss.....",
]

CROP_COMMON_S3_UPPER = [
    ".......oo.......",
    "......odro......",
    ".....odmldo.....",
    "....odmrmmdo....",
    "..oo.odmmdo.oo..",
    ".odloodmmdoodlo.",
    "odmmodmrmmodmmdo",
    ".odlmdmmmmmdldo.",
    "..odmmmmmmmmdo..",
    ".ooodmmddmmmdooo",
    "odlmdmmssmmmdldo",
    ".odmmdssssdmmdo.",
    "..ooodssssdooo..",
    "...odlssssldo...",
    "....odmssmdo....",
    ".....odssdo.....",
]

CROP_PREMIUM_S3_LOWER = [
    ".....odssdo.....",
    "....oadssmdao...",
    "...oalmdmmdlao..",
    "..ooodmmssmdooo.",
    ".oalmmdssdmmdlao",
    "..odmmdGPdmmdo..",
    "..ooo.odssdo.ooo",
    ".oaG.odssmdo.Gao",
    ".oaloodssssodlao",
    "admmGdssssdGmmmd",
    ".odmmdssssdmmdo.",
    "..oadmmssmmmdao.",
    "...oo.oGssGo.oo.",
    "......osssso....",
    ".......ssss.....",
    ".......ssss.....",
]

CROP_PREMIUM_S3_UPPER = [
    "......PPPP......",
    ".....oGmlGo.....",
    "....oPGmmGPo....",
    "...oadmGGmdao...",
    ".PP.oalmmdlao.PP",
    "oaloodmmmdoodlao",
    "admmGdPGPGdGmmmd",
    ".oalmdmGGmdmlao.",
    "..odmmdPPdmmmdo.",
    "oooodmmGGmmmdooo",
    "aGmmmdmssmdmmmGa",
    ".odmmdssssdmmdo.",
    ".ooodmssssmdooo.",
    "..oadlssssldao..",
    "....oGmssmdo....",
    ".....odssdo.....",
]

CROP_WITHERED_S3_LOWER = [
    "......occo......",
    "......occd......",
    ".....odccdo.....",
    "....ocmdccdo....",
    "...ocm.occo..o..",
    "..odco.occd.oco.",
    "...oo..occcodco.",
    "......odccddoo..",
    "...oo..occco....",
    "..odco.occd.oo..",
    "..ocmddcccdodco.",
    "...ooocccccddo..",
    "......occcco....",
    ".......cccc.....",
    ".......cccc.....",
    ".......cccc.....",
]

CROP_WITHERED_S3_UPPER = [
    "................",
    ".......oo.......",
    "......odco......",
    ".....ocmdo..oo..",
    "...o.ocmo..odco.",
    "..odcoocdoocmdo.",
    "..ocmd.ocmodco..",
    "...oocmddccoo...",
    "....odcmccdo....",
    "..oo.oocccoo.o..",
    ".odco.odccododco",
    ".ocmd.occcodcmo.",
    "..oo..occo..oo..",
    "......odcco.....",
    "......occd......",
    "......occo......",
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

    # 2b. Cogollos Secos / Curados (5) — listos para liar en porro
    save_dual(render_grid(BUD_DRIED_WITHERED, PAL_DRIED_WITHERED), "items", "weed_bud_dried_withered.png", TEX_ITEM_BOTANY)
    write_json(MOD_ITEM_BOTANY / "weed_bud_dried_withered.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "ctm:item/botany/weed_bud_dried_withered"},
    })

    dried_tiers = [
        ("common", BUD_DRIED_COMMON_L0, BUD_DRIED_COMMON_L1, PAL_DRIED_COMMON),
        ("selecta", BUD_DRIED_SELECTA_L0, BUD_DRIED_SELECTA_L1, PAL_DRIED_SELECTA),
        ("premium", BUD_DRIED_PREMIUM_L0, BUD_DRIED_PREMIUM_L1, PAL_DRIED_PREMIUM),
        ("pure_relic", BUD_DRIED_RELIC_L0, BUD_DRIED_RELIC_L1, PAL_DRIED_RELIC),
    ]
    for tier, g0, g1, pal in dried_tiers:
        save_dual(render_grid(g0, pal), "items", f"weed_bud_dried_{tier}_layer0.png", TEX_ITEM_BOTANY)
        save_dual(render_grid(g1, PAL_TINT_GRAY), "items", f"weed_bud_dried_{tier}_layer1.png", TEX_ITEM_BOTANY)
        write_json(MOD_ITEM_BOTANY / f"weed_bud_dried_{tier}.json", {
            "parent": "minecraft:item/generated",
            "textures": {
                "layer0": f"ctm:item/botany/weed_bud_dried_{tier}_layer0",
                "layer1": f"ctm:item/botany/weed_bud_dried_{tier}_layer1",
            },
        })

    # 2c. Polvo de Hueso de Amatista
    save_dual(render_grid(AMETHYST_BONEMEAL, PAL_AMETHYST_BONEMEAL), "items", "amethyst_bonemeal.png", TEX_ITEM_BOTANY)
    write_json(MOD_ITEM_BOTANY / "amethyst_bonemeal.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "ctm:item/botany/amethyst_bonemeal"},
    })

    # 2d. Regadera Botánica (vacía / llena)
    pal_can_empty = {
        "o": "#1F2937",
        "d": "#64748B",
        "m": "#94A3B8",
        "l": "#CBD5E1",
        "h": "#F1F5F9",
        "k": "#334155",
    }
    pal_can_filled = dict(pal_can_empty)
    pal_can_filled.update({
        "w": "#0284C7",
        "c": "#38BDF8",
        "a": "#BAE6FD",
    })
    can_empty = [
        "................",
        "......oooo......",
        ".....o....o.....",
        "....o..oo..o....",
        "....o.okko.o..oo",
        "....oolhhloo.oko",
        "....oommmmoo.o.o",
        "..oommmmmmmmo..o",
        ".olhmmmmmdmmmo..",
        ".ommmmmdddmmmo..",
        "..ommmdddddmmo..",
        "...omdddddmdo...",
        "...oooddddooo...",
        ".....oooooo.....",
        "................",
        "................",
    ]
    can_filled = [
        "................",
        "......oooo......",
        ".....o....o.....",
        "....o.acca.o....",
        "....oawccwao..oo",
        "....oolhhloo.oko",
        ".a..oommmmoo.o.o",
        "..oommmmmmmmo..o",
        ".olhmmmmmdmmmo..",
        ".ommmmmdddmmmo..",
        "c.ommmdddddmmo..",
        "...omdddddmdo...",
        ".a.oooddddooo...",
        ".....oooooo.....",
        "................",
        "................",
    ]
    save_dual(render_grid(can_empty, pal_can_empty), "items", "watering_can_empty.png", TEX_ITEM_BOTANY)
    write_json(MOD_ITEM_BOTANY / "watering_can_empty.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "ctm:item/botany/watering_can_empty"},
    })
    save_dual(render_grid(can_filled, pal_can_filled), "items", "watering_can_filled.png", TEX_ITEM_BOTANY)
    write_json(MOD_ITEM_BOTANY / "watering_can_filled.json", {
        "parent": "minecraft:item/generated",
        "textures": {"layer0": "ctm:item/botany/watering_can_filled"},
    })

    # 3. Ícono app celular
    save_dual(render_grid(APP_BOTANY_ICON, PAL_APP_ICON), "ui", "app_botany.png", TEX_ITEM_UI)

    # 4. Bloques de cultivo (12 etapas + 6 mitades de etapa 3 de 2 bloques de altura)
    pal_common_block = dict(PAL_COMMON)
    pal_common_block.update({"r": "#D97706"})  # pistilos cálidos en floración
    pal_prem_block = dict(PAL_PREMIUM)
    pal_prem_block.update({"G": "#FACC15", "P": "#F8FAFC"})
    crops = [
        ("common", [CROP_COMMON_S0, CROP_COMMON_S1, CROP_COMMON_S2, CROP_COMMON_S3], pal_common_block),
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

    tall_crops = [
        ("common", CROP_COMMON_S3_LOWER, CROP_COMMON_S3_UPPER, pal_common_block),
        ("premium", CROP_PREMIUM_S3_LOWER, CROP_PREMIUM_S3_UPPER, pal_prem_block),
        ("withered", CROP_WITHERED_S3_LOWER, CROP_WITHERED_S3_UPPER, PAL_WITHERED),
    ]
    for kind, lower_grid, upper_grid, pal in tall_crops:
        for half, grid in [("lower", lower_grid), ("upper", upper_grid)]:
            tex_name = f"weed_crop_{kind}_stage_3_{half}.png"
            save_dual(render_grid(grid, pal), "blocks", tex_name, TEX_BLOCK_BOTANY)
            write_json(MOD_BLOCK_BOTANY / f"weed_crop_{kind}_stage_3_{half}.json", {
                "parent": "minecraft:block/cross",
                "textures": {
                    "cross": f"ctm:block/botany/weed_crop_{kind}_stage_3_{half}",
                },
            })

    print("Generated 49 PNGs (src + resourcepack) and 36 JSON models.")


if __name__ == "__main__":
    main()
