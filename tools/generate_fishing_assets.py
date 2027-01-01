#!/usr/bin/env python3
"""
Generador determinista de assets Pixel Art para la Expansión de Pesca (Chicha tu Minecraft):
  - 36 peces custom 16x16 (12 Overworld · 12 Nether · 12 La Rinconada) con siluetas variadas.
  - 6 peces Legendarios con sprite animado vertical 16x64 (4 frames) + .png.mcmeta de brillitos.
  - 2 sprites 16x16 de Caña de Pescar de Netherite (reposo y lanzada).
  - Actualiza gui_tienda.png (256x256 RGBA) agregando marco cian en Slot 7 (Pescadería Chicha).

Fuentes: assets-source/15_PESCA/
Destinos: server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures/
"""

from __future__ import annotations

import json
import shutil
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC_DIR = ROOT / "assets-source" / "15_PESCA"
RP_TEX = (
    ROOT / "server-local" / "plugins" / "CraftEngine" / "resources"
    / "ctm" / "resourcepack" / "assets" / "ctm" / "textures"
)
FISH_RP_DIR = RP_TEX / "item" / "fish"
ITEM_RP_DIR = RP_TEX / "item"
GUI_TIENDA_PATH = RP_TEX / "font" / "gui" / "gui_tienda.png"

# Siluetas base 16x16 (O=outline, B=body, L=light belly, F=fin, A=accent/stripe, E=eye, G=glow/gem)
TEMPLATES: dict[str, list[str]] = {
    "slim": [
        "................",
        "................",
        "................",
        "................",
        "......OOOO......",
        "..OO.OBBBBOO....",
        ".OFOBBBBBABBOO..",
        ".OFOBBLBLBBEBO..",
        ".OFOBBBLBBBOBO..",
        "..OO.OBBBBOO....",
        "......OFFO......",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "trout": [
        "................",
        "................",
        "................",
        ".......OOO......",
        "......OFFFO.....",
        ".OO..OBBBBBOO...",
        "OFFOOBBABBBABOO.",
        "OFOBBBABBLBBEBO.",
        "OFFOOBBBLBBGBBO.",
        ".OO..OBLLBBOOO..",
        "......OFOOO.....",
        ".......OO.......",
        "................",
        "................",
        "................",
        "................",
    ],
    "round": [
        "................",
        "................",
        "......OOOO......",
        "....OOFFFFOO....",
        "...OBBBBBBBBO...",
        ".OOBBBABBABBBO..",
        "OFOBBBBBBBBBEBO.",
        "OFOBBLBLBLBGGGO.",
        "OFOBBBLBLLBBBO..",
        ".OOBBBLBLLBBBO..",
        "...OOBBBBBBOO...",
        "....OOFFFFOO....",
        "......OOOO......",
        "................",
        "................",
        "................",
    ],
    "eel": [
        "................",
        "................",
        "..........OOOO..",
        ".........OBBEBO.",
        "......OOOBBABOO.",
        "....OOBBBBBBBO..",
        "...OBBABBBBOO...",
        "...OBBBLBBO.....",
        "..OBBGBBBO......",
        ".OBBABBBBO......",
        ".OBBBBBBO.......",
        "OFFOOBOO........",
        "OFO.OO..........",
        ".OO.............",
        "................",
        "................",
    ],
    "ray": [
        "................",
        "................",
        ".......OO.......",
        "......OBBO......",
        ".....OBBBBO.....",
        "....OBBABBBO....",
        "...OBBBBBBBBO...",
        "..OBBBGGBBBEBO..",
        ".OBBBLLGGLBGGGO.",
        ".OFFBBLLLLBBO...",
        "..OOBBBABBBBO...",
        "...OOBBBBBBO....",
        "....OOBFFBO.....",
        ".....O.OO.O.....",
        "................",
        "................",
    ],
    "giant": [
        "................",
        "......OOOO......",
        ".....OFFFFOO....",
        "....OBBBBBBOO...",
        ".OOOBBABBABBBOO.",
        "OFFOBBBBBBBBEBO.",
        "OFOBBBLGBLBBGGO.",
        "OFFOBBBLBLBBBOO.",
        ".OOOBBABBBBBBOO.",
        "...OOBLLBLLBBO..",
        "....OOFFFFFBO...",
        ".....OFO.OFO....",
        "......O...O.....",
        "................",
        "................",
        "................",
    ],
    "koi": [
        "................",
        "......OOOO......",
        ".....OGGGGO.....",
        "...OOBBBBBBOO...",
        "..OBBBAGGAABBO..",
        "OOOBBBABBBBEBO..",
        "OFOBBLGGGGGBGGO.",
        "OFOOBBBLGBBBBO..",
        "OOOBBBABBBBBBO..",
        "..OOBLLBLLBBOO..",
        "...OOFFOOFFOO...",
        "....OFO..OFO....",
        "................",
        "................",
        "................",
        "................",
    ],
    "crown": [
        ".........O.O.O..",
        "........OGOGOGO.",
        "......OOOGGGGGO.",
        "....OOFFFFOBBOO.",
        "...OBBBBBBBBEBO.",
        ".OOBBBAGGAABGGO.",
        "OFOBBBLGGGLBBOO.",
        "OFOBBBLGBGLBBO..",
        "OFOBBBAGGAABBO..",
        ".OOBLLBBBBLLBO..",
        "...OOFFFFFFOO...",
        "....OFO..OFO....",
        "................",
        "................",
        "................",
        "................",
    ],
}

# (slug, template, outline, body, belly, fin, accent, eye, glow, legendary)
FISH_SPECS = [
    # ==================== OVERWORLD (12) ====================
    ("pejerrey_costero", "slim", "#1e293b", "#94a3b8", "#f1f5f9", "#64748b", "#cbd5e1", "#0f172a", "#e2e8f0", False),
    ("anchoveta_peruana", "slim", "#172554", "#3b82f6", "#e0f2fe", "#60a5fa", "#93c5fd", "#020617", "#bae6fd", False),
    ("lisa_rio", "trout", "#14532d", "#4ade80", "#dcfce7", "#22c55e", "#86efac", "#052e16", "#bbf7d0", False),
    ("bagre_amazonico", "trout", "#292524", "#78716c", "#e7e5e4", "#57534e", "#a8a29e", "#0c0a09", "#d6d3d1", False),

    ("trucha_andina", "trout", "#1e3a5f", "#38bdf8", "#fdf2f8", "#f472b6", "#f9a8d4", "#0f172a", "#fde047", False),
    ("corvina_plateada", "round", "#1e293b", "#cbd5e1", "#f8fafc", "#38bdf8", "#7dd3fc", "#020617", "#bae6fd", False),
    ("doncella_ucayali", "eel", "#1c1917", "#78350f", "#fef3c7", "#d97706", "#f59e0b", "#0c0a09", "#fde68a", False),
    ("pirana_roja", "round", "#450a0a", "#ef4444", "#fee2e2", "#dc2626", "#991b1b", "#fef08a", "#fca5a5", False),

    ("paiche_amazonico", "giant", "#064e3b", "#10b981", "#ecfdf5", "#ef4444", "#f97316", "#fef08a", "#fde047", False),
    ("lenguado_real", "ray", "#1e3a8a", "#3b82f6", "#fef9c3", "#facc15", "#60a5fa", "#0f172a", "#fef08a", False),

    ("dorado_titicaca", "koi", "#78350f", "#f59e0b", "#fef9c3", "#fde047", "#facc15", "#451a03", "#ffffff", True),
    ("carpa_chicha_imperial", "crown", "#581c87", "#ec4899", "#fef08a", "#22d3ee", "#a855f7", "#0f172a", "#ffffff", True),

    # ==================== NETHER (12) ====================
    ("sardina_magma", "slim", "#431407", "#ea580c", "#fed7aa", "#c2410c", "#fb923c", "#fef08a", "#fdba74", False),
    ("pez_ceniza", "slim", "#18181b", "#52525b", "#a1a1aa", "#ea580c", "#f97316", "#fef08a", "#fb923c", False),
    ("anguila_basalto", "eel", "#0f172a", "#334155", "#64748b", "#f97316", "#ea580c", "#fde047", "#fb923c", False),
    ("carpa_netherrack", "trout", "#450a0a", "#991b1b", "#fca5a5", "#dc2626", "#b91c1c", "#fef08a", "#f87171", False),

    ("pirana_blaze", "round", "#451a03", "#f97316", "#fef08a", "#dc2626", "#facc15", "#ffffff", "#fef08a", False),
    ("cuerno_cuarzo", "trout", "#44403c", "#f5f5f4", "#e7e5e4", "#f97316", "#d6d3d1", "#7f1d1d", "#ffffff", False),
    ("raya_alma_azul", "ray", "#083344", "#06b6d4", "#cffafe", "#22d3ee", "#38bdf8", "#fef08a", "#a5f3fc", False),
    ("pargo_carmesi", "round", "#4c0519", "#e11d48", "#ffe4e6", "#fb7185", "#be123c", "#fef08a", "#fda4af", False),

    ("anguila_obsidiana", "eel", "#1e1b4b", "#312e81", "#a855f7", "#c084fc", "#7c3aed", "#f0abfc", "#e879f9", False),
    ("tiburon_magma", "giant", "#270a0a", "#7f1d1d", "#fb923c", "#f97316", "#facc15", "#fef08a", "#fde047", False),

    ("koi_netherite", "koi", "#0f0d15", "#3f3b4d", "#f97316", "#facc15", "#71717a", "#fde047", "#ffffff", True),
    ("leviatan_brasas", "crown", "#431407", "#dc2626", "#fde047", "#f97316", "#facc15", "#ffffff", "#ffffff", True),

    # ==================== LA RINCONADA (12) ====================
    ("carachi_helado", "slim", "#0c4a6e", "#7dd3fc", "#f0f9ff", "#38bdf8", "#bae6fd", "#082f49", "#e0f2fe", False),
    ("pejerrey_glaciar", "slim", "#164e63", "#a5f3fc", "#ecfeff", "#67e8f9", "#cffafe", "#083344", "#ffffff", False),
    ("bagre_escarcha", "trout", "#1e293b", "#64748b", "#e0f2fe", "#38bdf8", "#94a3b8", "#0f172a", "#bae6fd", False),
    ("minnow_pizarra", "slim", "#0f172a", "#475569", "#cbd5e1", "#64748b", "#94a3b8", "#38bdf8", "#e2e8f0", False),

    ("trucha_cobalto", "trout", "#172554", "#2563eb", "#dbeafe", "#38bdf8", "#60a5fa", "#fef08a", "#93c5fd", False),
    ("salmon_titanio", "trout", "#1e293b", "#94a3b8", "#e2e8f0", "#06b6d4", "#cbd5e1", "#0f172a", "#67e8f9", False),
    ("cristal_andino", "round", "#083344", "#22d3ee", "#ecfeff", "#a5f3fc", "#38bdf8", "#0c4a6e", "#ffffff", False),
    ("raya_tundra", "ray", "#1e3a5f", "#60a5fa", "#f8fafc", "#bae6fd", "#38bdf8", "#0f172a", "#e0f2fe", False),

    ("salmon_osmio", "giant", "#064e3b", "#14b8a6", "#ccfbf1", "#2dd4bf", "#38bdf8", "#fef08a", "#99f6e4", False),
    ("esturion_tungsteno", "giant", "#18181b", "#52525b", "#d4d4d8", "#f59e0b", "#71717a", "#fde047", "#fef08a", False),

    ("trucha_iridio", "koi", "#3b0764", "#9333ea", "#f3e8ff", "#38bdf8", "#c084fc", "#ffffff", "#ffffff", True),
    ("corona_muki", "crown", "#0c4a6e", "#06b6d4", "#fef08a", "#a855f7", "#facc15", "#ffffff", "#ffffff", True),
]

SPARKLE_FRAMES = [
    [(2, 2, (255, 255, 255, 255)), (13, 3, (255, 240, 150, 230)), (11, 13, (255, 255, 255, 200))],
    [(1, 3, (255, 240, 150, 240)), (14, 2, (255, 255, 255, 255)), (3, 12, (200, 250, 255, 230)), (12, 12, (255, 255, 180, 240))],
    [(3, 1, (255, 255, 255, 255)), (13, 4, (200, 250, 255, 240)), (2, 13, (255, 240, 150, 210)), (14, 11, (255, 255, 255, 230))],
    [(2, 2, (200, 250, 255, 180)), (12, 1, (255, 240, 150, 255)), (4, 13, (255, 255, 255, 240))],
]

ROD_IDLE = [
    "..............OO",
    ".............OBO",
    "............OBO.",
    "...........OBO.L",
    "..........OGO..L",
    ".........OGO...L",
    "........OGO....L",
    ".......OBO.....L",
    "......OGO......L",
    ".....OBO.......L",
    "....OGO........F",
    "...OBO........FF",
    "..ODO..........F",
    ".ODO............",
    "ODO.............",
    "OO..............",
]

ROD_CAST = [
    "..............OO",
    ".............OBO",
    "............OBO.",
    "...........OBO..",
    "..........OGO...",
    ".........OGO....",
    "........OGO.....",
    ".......OBO......",
    "......OGO.......",
    ".....OBO........",
    "....OGO.........",
    "...OBO..........",
    "..ODO...........",
    ".ODO............",
    "ODO.............",
    "OO..............",
]


def hex_rgba(h: str) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


def render_grid(rows: list[str], palette: dict[str, tuple[int, int, int, int]]) -> Image.Image:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != "." and ch in palette:
                px[x, y] = palette[ch]
    return img


def save_dual_bytes(src_rel: str, rp_path: Path, src_path: Path) -> None:
    rp_path.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src_path, rp_path)


def generate_fish() -> None:
    assert len(FISH_SPECS) == 36, f"Expected 36 fish specs, got {len(FISH_SPECS)}"
    src_fish = SRC_DIR / "fish"
    src_fish.mkdir(parents=True, exist_ok=True)
    FISH_RP_DIR.mkdir(parents=True, exist_ok=True)

    for slug, tmpl, outline, body, belly, fin, accent, eye, glow, legendary in FISH_SPECS:
        palette = {
            "O": hex_rgba(outline),
            "B": hex_rgba(body),
            "L": hex_rgba(belly),
            "F": hex_rgba(fin),
            "A": hex_rgba(accent),
            "E": hex_rgba(eye),
            "G": hex_rgba(glow),
        }
        base = render_grid(TEMPLATES[tmpl], palette)
        filename = f"{slug}.png"
        src_png = src_fish / filename
        rp_png = FISH_RP_DIR / filename

        if legendary:
            strip = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
            for f_idx, sparkles in enumerate(SPARKLE_FRAMES):
                frame = base.copy()
                fpx = frame.load()
                for sx, sy, col in sparkles:
                    fpx[sx, sy] = col
                    # Cross glint halo on brighter sparkles
                    if col[3] >= 245:
                        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                            nx, ny = sx + dx, sy + dy
                            if 0 <= nx < 16 and 0 <= ny < 16 and fpx[nx, ny][3] == 0:
                                fpx[nx, ny] = (col[0], col[1], col[2], 140)
                strip.paste(frame, (0, f_idx * 16))
            strip.save(src_png, format="PNG")
            shutil.copy2(src_png, rp_png)

            mcmeta = {"animation": {"frametime": 4, "interpolate": False}}
            mcmeta_src = src_fish / f"{filename}.mcmeta"
            mcmeta_rp = FISH_RP_DIR / f"{filename}.mcmeta"
            mcmeta_src.write_text(json.dumps(mcmeta, indent=2) + "\n", encoding="utf-8")
            shutil.copy2(mcmeta_src, mcmeta_rp)
        else:
            base.save(src_png, format="PNG")
            shutil.copy2(src_png, rp_png)


def generate_netherite_rod() -> None:
    palette = {
        "O": hex_rgba("#18151d"),
        "B": hex_rgba("#433f4e"),
        "G": hex_rgba("#f97316"),
        "D": hex_rgba("#71717a"),
        "L": hex_rgba("#fde68a"),
        "F": hex_rgba("#ef4444"),
    }
    src_items = SRC_DIR / "items"
    src_items.mkdir(parents=True, exist_ok=True)
    for name, grid in (("netherite_fishing_rod.png", ROD_IDLE), ("netherite_fishing_rod_cast.png", ROD_CAST)):
        img = render_grid(grid, palette)
        s = src_items / name
        img.save(s, format="PNG")
        shutil.copy2(s, ITEM_RP_DIR / name)


def update_gui_tienda() -> None:
    im = Image.open(GUI_TIENDA_PATH).convert("RGBA")
    assert im.size == (256, 256), f"Unexpected gui_tienda size: {im.size}"
    px = im.load()

    # Slot 7 frame exact coords matching slots 1 (65..82) and 3 (101..118)
    x0, x1 = 173, 190
    y0, y1 = 29, 46
    top_left = (6, 182, 212, 255)      # #06b6d4
    bot_right = (103, 232, 249, 255)   # #67e8f9
    corner_tl = (14, 116, 144, 255)    # #0e7490
    corner_br = (165, 243, 252, 255)   # #a5f3fc
    fill = (20, 40, 50, 255)

    for y in range(y0 + 1, y1):
        for x in range(x0 + 1, x1):
            px[x, y] = fill
    for x in range(x0, x1 + 1):
        px[x, y0] = top_left
        px[x, y1] = bot_right
    for y in range(y0, y1 + 1):
        px[x0, y] = top_left
        px[x1, y] = bot_right
    px[x0, y0] = corner_tl
    px[x1, y1] = corner_br

    src_gui = SRC_DIR / "gui_tienda.png"
    src_gui.parent.mkdir(parents=True, exist_ok=True)
    im.save(src_gui, format="PNG")
    im.save(GUI_TIENDA_PATH, format="PNG")


def main() -> None:
    generate_fish()
    generate_netherite_rod()
    update_gui_tienda()
    print(f"Generated {len(FISH_SPECS)} fish sprites (6 animated .mcmeta), 2 netherite rod sprites, and updated gui_tienda.png")


if __name__ == "__main__":
    main()
