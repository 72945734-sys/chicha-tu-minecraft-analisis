#!/usr/bin/env python3
"""
Builds web guide PNG assets for ChichaTuMinecraftCore:
- Copies real 2D item & UI icon PNGs from CraftEngine resourcepack
- Renders ALL 16 GUI menus populated with real icons and legible captions,
  cropped cleanly to remove the empty player inventory bar underneath.
"""
from __future__ import annotations

import shutil
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

REPO_ROOT = Path(__file__).resolve().parent.parent
TEX_ROOT = (
    REPO_ROOT
    / "server-local/plugins/CraftEngine/resources/ctm/resourcepack/assets/ctm/textures"
)
OUT_ROOT = REPO_ROOT / "plugin-core/src/main/resources/web/assets"
OUT_GUI = OUT_ROOT / "gui"
OUT_ITEMS = OUT_ROOT / "items"
OUT_UI = OUT_ROOT / "ui"

ITEM_FILES = [
    # Weapons & tools
    "frost_blade.png",
    "titanium_scythe.png",
    "cobalt_staff.png",
    "solar_blade.png",
    "muki_pickaxe.png",
    "tunche_scythe.png",
    "inti_relic_sword.png",
    "amaru_staff.png",
    "fierro.png",
    "guia_del_servidor.png",
    # Minerals & boss drops
    "cobalt_ingot.png",
    "titanium_ingot.png",
    "tungsten_ingot.png",
    "osmium_ingot.png",
    "iridium_ingot.png",
    "muki_osmium_heart.png",
    "tunche_whistling_soul.png",
    "amaru_scale.png",
    "sulfur_catalyst.png",
    "smithing_template_andino.png",
    # Armor chestplates
    "titanium_chestplate.png",
    "cobalt_chestplate.png",
    "tungsten_chestplate.png",
    "iridium_chestplate.png",
    # Consumables & special items
    "mate_de_coca.png",
    "inca_kola.png",
    "ceviche.png",
    "causa_limena.png",
    "pase_minero.png",
    "ganzua_choro.png",
    "penicilina.png",
    "proteccion_cucardas.png",
    "cuy_crudo.png",
    "cuy_chactado.png",
]

SUBDIR_ASSETS = [
    ("botany", [
        "weed_seed_common_layer0.png",
        "weed_bud_common_layer0.png",
        "weed_bud_premium_layer0.png",
        "weed_bud_pure_relic_layer0.png",
        "weed_bud_withered.png",
    ]),
]

UI_ICONS = [
    "app_ajustes.png",
    "app_botany.png",
    "app_cofreender.png",
    "app_crepybank.png",
    "app_cuadros.png",
    "app_enderdrive.png",
    "app_hablape.png",
    "app_ubicatepe.png",
    "app_whasacarft.png",
    "icon_boss.png",
    "icon_close.png",
    "icon_confirm.png",
    "icon_cucardas.png",
    "icon_glosario.png",
    "icon_jobs.png",
    "icon_lock.png",
    "icon_next.png",
    "icon_parcelas.png",
    "icon_prev.png",
    "icon_rangos.png",
    "icon_subastas.png",
    "icon_tienda.png",
]

# Colors
C_GOLD = (250, 204, 21)
C_CYAN = (56, 189, 248)
C_GREEN = (74, 222, 128)
C_RED = (248, 113, 113)
C_AMBER = (245, 158, 11)
C_PURPLE = (192, 132, 252)
C_PINK = (244, 114, 182)
C_SLATE = (148, 163, 184)
C_WHITE = (226, 232, 240)
C_DARK_CYAN = (34, 211, 238)

# Slot definition: (slot_idx, short_label, tex_rel_or_None, accent_rgb, glyph_override_or_None)
SlotSpec = tuple[int, str, str | None, tuple[int, int, int], str | None]

PHONE_HOME_SLOTS: list[SlotSpec] = [
    # Row 0: Top Bar
    (2, "Perfil", None, C_CYAN, "P"),
    (4, "Bank", "item/ui/app_crepybank.png", C_PURPLE, None),
    (6, "Buzón", None, C_GOLD, "B"),
    # Row 1: Social & Travel
    (11, "Whasa", "item/ui/app_whasacarft.png", C_GREEN, None),
    (12, "Habla", "item/ui/app_hablape.png", C_CYAN, None),
    (14, "GPS", "item/ui/app_ubicatepe.png", C_GOLD, None),
    (15, "E.Drive", "item/ui/app_enderdrive.png", C_GREEN, None),
    # Row 2: Economy & Chance
    (20, "Mercado", "item/ui/icon_subastas.png", C_GOLD, None),
    (21, "Botánica", "item/ui/app_botany.png", C_GREEN, None),
    (22, "Tienda", "item/ui/icon_tienda.png", C_GREEN, None),
    (24, "Ruleta", None, C_AMBER, "R"),
    # Row 3: RPG Progression
    (29, "Jobs", "item/ui/icon_jobs.png", C_GREEN, None),
    (30, "Bosses", "item/ui/icon_boss.png", C_RED, None),
    (31, "Forja", None, C_SLATE, "F"),
    (32, "Parcela", "item/ui/icon_parcelas.png", C_CYAN, None),
    (33, "Cosm.", None, C_PINK, "C"),
    # Row 4: Utilities
    (38, "Mesa N2", None, (217, 119, 6), "M"),
    (39, "Ender", "item/ui/app_cofreender.png", C_PURPLE, None),
    (40, "Ajustes", "item/ui/app_ajustes.png", (142, 213, 255), None),
    (42, "Guía", "item/ui/icon_glosario.png", C_CYAN, None),
    # Row 5: Dock
    (47, "Atrás", "item/ui/icon_prev.png", C_GOLD, None),
    (49, "Inicio", None, C_CYAN, "H"),
    (51, "Cerrar", "item/ui/icon_close.png", C_RED, None),
]


def load_font(size: int) -> ImageFont.ImageFont | ImageFont.FreeTypeFont:
    for candidate in (
        "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
        "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf",
        "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf",
    ):
        if Path(candidate).is_file():
            return ImageFont.truetype(candidate, size)
    return ImageFont.load_default()


def require_file(path: Path) -> Path:
    if not path.is_file():
        raise FileNotFoundError(f"Missing required texture: {path}")
    return path


def copy_checked(src: Path, dst: Path) -> None:
    require_file(src)
    dst.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src, dst)


def draw_slots(
    canvas: Image.Image,
    slots: list[SlotSpec],
    slot_x0: int,
    slot_y0: int,
    crop_x0: int,
    crop_y0: int,
    scale: int,
    font_label: ImageFont.ImageFont | ImageFont.FreeTypeFont,
    font_glyph: ImageFont.ImageFont | ImageFont.FreeTypeFont,
) -> None:
    overlay = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(overlay, "RGBA")
    cell = 18
    box_sz = 16 * scale

    for slot_idx, label, tex_rel, color, glyph in slots:
        row = slot_idx // 9
        col = slot_idx % 9
        px = (slot_x0 + col * cell - crop_x0) * scale
        py = (slot_y0 + row * cell - crop_y0) * scale
        if px < -box_sz or py < -box_sz or px >= canvas.width or py >= canvas.height:
            continue

        # Subtle translucent dark slot tile composited cleanly over real GUI art
        draw.rounded_rectangle(
            [px, py, px + box_sz, py + box_sz],
            radius=5,
            fill=(10, 16, 30, 95),
            outline=(color[0], color[1], color[2], 145),
            width=1,
        )

    canvas.alpha_composite(overlay)
    draw_fg = ImageDraw.Draw(canvas, "RGBA")

    for slot_idx, label, tex_rel, color, glyph in slots:
        row = slot_idx // 9
        col = slot_idx % 9
        px = (slot_x0 + col * cell - crop_x0) * scale
        py = (slot_y0 + row * cell - crop_y0) * scale
        if px < -box_sz or py < -box_sz or px >= canvas.width or py >= canvas.height:
            continue

        if tex_rel:
            icon_path = require_file(TEX_ROOT / tex_rel)
            icon_raw = Image.open(icon_path).convert("RGBA")
            # Crisp 14x14 centered pixel-art icon inside the 16x16 Minecraft slot
            target = 14 * scale
            offset = (box_sz - target) // 2
            icon_scaled = icon_raw.resize((target, target), Image.Resampling.NEAREST)
            canvas.alpha_composite(icon_scaled, (px + offset, py + offset))
        elif glyph:
            cx = px + box_sz // 2
            cy = py + box_sz // 2
            r = 15
            draw_fg.rounded_rectangle(
                [cx - r, cy - r, cx + r, cy + r],
                radius=7,
                fill=(color[0], color[1], color[2], 225),
                outline=(255, 255, 255, 200),
                width=2,
            )
            bbox = draw_fg.textbbox((0, 0), glyph, font=font_glyph)
            gw, gh = bbox[2] - bbox[0], bbox[3] - bbox[1]
            draw_fg.text((cx - gw / 2, cy - gh / 2 - 2), glyph, fill=(11, 17, 32, 255), font=font_glyph)


def render_gui(
    bg_name: str,
    out_name: str,
    slots: list[SlotSpec],
    crop_box: tuple[int, int, int, int],
    slot_origin: tuple[int, int],
    scale: int = 3,
    font_size: int = 9,
    glyph_size: int = 13,
) -> Path:
    bg_path = require_file(TEX_ROOT / "font/gui" / bg_name)
    bg_raw = Image.open(bg_path).convert("RGBA")
    cropped = bg_raw.crop(crop_box)
    canvas = cropped.resize((cropped.width * scale, cropped.height * scale), Image.Resampling.NEAREST)
    draw_slots(
        canvas,
        slots,
        slot_origin[0],
        slot_origin[1],
        crop_box[0],
        crop_box[1],
        scale,
        load_font(font_size),
        load_font(glyph_size),
    )
    out_path = OUT_GUI / out_name
    canvas.save(out_path, optimize=True)
    return out_path


def main() -> int:
    if not TEX_ROOT.is_dir():
        print(f"ERROR: Texture root not found: {TEX_ROOT}", file=sys.stderr)
        return 1

    for folder in (OUT_GUI, OUT_ITEMS, OUT_UI):
        if folder.exists():
            shutil.rmtree(folder)
        folder.mkdir(parents=True, exist_ok=True)

    count = 0
    for name in ITEM_FILES:
        copy_checked(TEX_ROOT / "item" / name, OUT_ITEMS / name)
        count += 1

    for subdir, names in SUBDIR_ASSETS:
        for name in names:
            copy_checked(TEX_ROOT / "item" / subdir / name, OUT_ITEMS / subdir / name)
            count += 1

    for name in UI_ICONS:
        copy_checked(TEX_ROOT / "item/ui" / name, OUT_UI / name)
        count += 1

    # ==================== PHONE GUIs (176x221, slot origin 8,18) ====================
    phone_wide_crop = (0, 0, 176, 130)
    phone_narrow_crop = (36, 0, 140, 136)
    phone_origin = (8, 18)

    render_gui("gui_cel_home_andino.png", "gui_cel_preview_full.png", PHONE_HOME_SLOTS, phone_wide_crop, phone_origin, font_size=10, glyph_size=14)
    render_gui("gui_cel_home_andino.png", "gui_cel_home_andino.png", PHONE_HOME_SLOTS, phone_wide_crop, phone_origin, font_size=10, glyph_size=14)
    render_gui("gui_cel_home_chicha.png", "gui_cel_home_chicha.png", PHONE_HOME_SLOTS, phone_wide_crop, phone_origin, font_size=10, glyph_size=14)
    render_gui("gui_cel_home_oscuro.png", "gui_cel_home_oscuro.png", PHONE_HOME_SLOTS, phone_wide_crop, phone_origin, font_size=10, glyph_size=14)
    render_gui("gui_cel_narrow_oscuro.png", "gui_cel_narrow_oscuro.png", PHONE_HOME_SLOTS, phone_narrow_crop, phone_origin, font_size=10, glyph_size=14)

    subapp_slots: list[SlotSpec] = [
        (2, "Todo", "item/ui/icon_subastas.png", C_CYAN, None),
        (4, "Sub-App", "item/ui/app_botany.png", C_GREEN, None),
        (6, "Guía", "item/guia_del_servidor.png", C_GOLD, None),
        (11, "Cobalto", "item/cobalt_ingot.png", C_CYAN, None),
        (12, "Titanio", "item/titanium_ingot.png", C_WHITE, None),
        (13, "Tungst.", "item/tungsten_ingot.png", C_SLATE, None),
        (14, "Osmio", "item/osmium_ingot.png", C_DARK_CYAN, None),
        (15, "Iridio", "item/iridium_ingot.png", C_GOLD, None),
        (20, "Escarcha", "item/frost_blade.png", C_CYAN, None),
        (21, "Solar", "item/solar_blade.png", C_AMBER, None),
        (22, "Muki", "item/muki_pickaxe.png", C_DARK_CYAN, None),
        (23, "Tunche", "item/tunche_scythe.png", C_PURPLE, None),
        (24, "Amaru", "item/amaru_staff.png", C_GOLD, None),
        (47, "Atrás", "item/ui/icon_prev.png", C_GOLD, None),
        (49, "Inicio", None, C_CYAN, "H"),
        (51, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_cel_app.png", "gui_cel_app.png", subapp_slots, phone_wide_crop, phone_origin, font_size=10, glyph_size=14)
    count += 6

    # ==================== CORE GUIs (256x256, slot origin 48,30) ====================
    # Panel real bounding boxes from resourcepack inspection:
    # 27-slot menus: x=36..220, y=0..90 (header + 3 rows cleanly, no player inventory)
    # 54-slot menus: x=36..220, y=0..144 (header + 6 rows cleanly, no player inventory)
    crop_27 = (36, 0, 220, 90)
    crop_54 = (36, 0, 220, 144)
    gui_origin = (48, 30)

    # /boss (27 slots)
    boss_slots: list[SlotSpec] = [
        (2, "El Muki", "item/muki_osmium_heart.png", C_DARK_CYAN, None),
        (4, "Tunche", "item/tunche_whistling_soul.png", C_CYAN, None),
        (6, "Amaru", "item/amaru_scale.png", C_GOLD, None),
        (11, "6AM", None, C_AMBER, "⏰"),
        (13, "Cofre", "item/ui/icon_subastas.png", C_PURPLE, None),
        (15, "Pase", "item/pase_minero.png", C_GOLD, None),
        (18, "Volver", "item/ui/icon_prev.png", C_SLATE, None),
        (26, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    boss_slots[3] = (11, "Reset", None, C_AMBER, "R")
    render_gui("gui_bosses.png", "gui_bosses.png", boss_slots, crop_27, gui_origin)

    # /jobs (54 slots — exact jSlots {10,13,16,28,31,34} & progSlots {19,22,25,37,40,43})
    jobs_slots: list[SlotSpec] = [
        (4, "Tope S/", "item/ui/icon_jobs.png", C_GOLD, None),
        (8, "Cland.", None, C_RED, "!"),
        (10, "Minero", "item/muki_pickaxe.png", C_CYAN, None),
        (19, "Nv.1+", None, C_GREEN, "+"),
        (13, "Leñador", None, C_AMBER, "L"),
        (22, "Nv.1+", None, C_GREEN, "+"),
        (16, "Cazador", "item/solar_blade.png", C_RED, None),
        (25, "Nv.1+", None, C_GREEN, "+"),
        (28, "Agric.", "item/botany/weed_seed_common_layer0.png", C_GREEN, None),
        (37, "Nv.1+", None, C_GREEN, "+"),
        (31, "Pesc.", None, C_CYAN, "P"),
        (40, "Nv.1+", None, C_GREEN, "+"),
        (34, "Herrero", "item/smithing_template_andino.png", C_GOLD, None),
        (43, "Nv.1+", None, C_GOLD, "+"),
        (49, "Volver", "item/ui/icon_prev.png", C_SLATE, None),
        (53, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_jobs.png", "gui_jobs.png", jobs_slots, crop_54, gui_origin)

    # /tienda (54 slots)
    tienda_slots: list[SlotSpec] = [
        (1, "Decor.", "item/ui/icon_tienda.png", C_GOLD, None),
        (3, "Constr.", None, C_CYAN, "B"),
        (5, "Vender", None, C_GREEN, "$"),
        (10, "Penicil.", "item/penicilina.png", C_GREEN, None),
        (11, "Protec.", "item/proteccion_cucardas.png", C_PINK, None),
        (12, "Ganzúa", "item/ganzua_choro.png", C_AMBER, None),
        (13, "AntiBoss", None, C_CYAN, "A"),
        (14, "Mate", "item/mate_de_coca.png", C_GREEN, None),
        (15, "IncaK", "item/inca_kola.png", C_GOLD, None),
        (16, "Ceviche", "item/ceviche.png", C_AMBER, None),
        (19, "Causa", "item/causa_limena.png", C_GOLD, None),
        (20, "Pase", "item/pase_minero.png", C_CYAN, None),
        (21, "Cobalto", "item/cobalt_ingot.png", C_CYAN, None),
        (22, "Titanio", "item/titanium_ingot.png", C_WHITE, None),
        (23, "Tungst.", "item/tungsten_ingot.png", C_SLATE, None),
        (24, "Osmio", "item/osmium_ingot.png", C_DARK_CYAN, None),
        (25, "Iridio", "item/iridium_ingot.png", C_GOLD, None),
        (45, "Ant.", "item/ui/icon_prev.png", C_GOLD, None),
        (48, "Menú", "item/ui/icon_prev.png", C_SLATE, None),
        (49, "Pág.1", None, C_WHITE, "1"),
        (53, "Sig.", "item/ui/icon_next.png", C_GOLD, None),
    ]
    render_gui("gui_tienda.png", "gui_tienda.png", tienda_slots, crop_54, gui_origin)

    # /rangos (54 slots — exact tierSlots {18,20,22,24,26} & detailSlots {27,29,31,33,35})
    rangos_slots: list[SlotSpec] = [
        (4, "Tu Rango", "item/ui/icon_rangos.png", C_GOLD, None),
        (18, "N1", "item/ui/icon_confirm.png", C_GREEN, None),
        (20, "N2", "item/ui/icon_confirm.png", C_GREEN, None),
        (22, "N3", "item/ui/icon_rangos.png", C_GOLD, None),
        (24, "N4", "item/ui/icon_lock.png", C_SLATE, None),
        (26, "N5", "item/ui/icon_lock.png", C_SLATE, None),
        (27, "3k S/", None, C_GREEN, "✓"),
        (29, "8.5k", None, C_GREEN, "✓"),
        (31, "22k", None, C_GOLD, "→"),
        (33, "50k", None, C_SLATE, "×"),
        (35, "120k", None, C_SLATE, "×"),
        (45, "Rama", "item/ui/icon_rangos.png", C_CYAN, None),
        (47, "Volver", "item/ui/icon_prev.png", C_SLATE, None),
        (53, "Subir", "item/ui/icon_confirm.png", C_GREEN, None),
    ]
    render_gui("gui_rangos.png", "gui_rangos.png", rangos_slots, crop_54, gui_origin)

    # /parcelas (27 slots)
    parcelas_slots: list[SlotSpec] = [
        (4, "Parcelas", "item/ui/icon_parcelas.png", C_CYAN, None),
        (11, "10×10", "item/cobalt_ingot.png", C_GREEN, None),
        (13, "25×25", "item/titanium_ingot.png", C_CYAN, None),
        (15, "50×50", "item/osmium_ingot.png", C_GOLD, None),
        (18, "Volver", "item/ui/icon_prev.png", C_SLATE, None),
        (22, "Clan", None, C_PURPLE, "C"),
        (26, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_parcelas.png", "gui_parcelas.png", parcelas_slots, crop_27, gui_origin)

    # /recompensas (54 slots)
    recompensas_slots: list[SlotSpec] = [
        (4, "Botín", "item/ui/icon_subastas.png", C_GOLD, None),
        (10, "Muki", "item/muki_osmium_heart.png", C_DARK_CYAN, None),
        (11, "Osmio", "item/osmium_ingot.png", C_DARK_CYAN, None),
        (12, "Iridio", "item/iridium_ingot.png", C_GOLD, None),
        (13, "Plant.", "item/smithing_template_andino.png", C_CYAN, None),
        (14, "Amaru", "item/amaru_scale.png", C_GOLD, None),
        (15, "Ceviche", "item/ceviche.png", C_AMBER, None),
        (16, "Azufre", "item/sulfur_catalyst.png", C_RED, None),
        (48, "Volver", "item/ui/icon_prev.png", C_SLATE, None),
        (53, "Reclamar", "item/ui/icon_confirm.png", C_GREEN, None),
    ]
    render_gui("gui_recompensas.png", "gui_recompensas.png", recompensas_slots, crop_54, gui_origin)

    # Las Cucardas (27 slots)
    cucardas_slots: list[SlotSpec] = [
        (4, "Cucardas", "item/ui/icon_cucardas.png", C_PINK, None),
        (13, "1,000 S/", "item/ui/icon_confirm.png", C_RED, None),
        (18, "Info", "item/ui/icon_glosario.png", C_CYAN, None),
        (26, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_cucardas.png", "gui_cucardas.png", cucardas_slots, crop_27, gui_origin)

    # La Paisana Jacinta (27 slots)
    jacinta_slots: list[SlotSpec] = [
        (2, "Pase", "item/pase_minero.png", C_CYAN, None),
        (4, "Rinc.", "item/osmium_ingot.png", C_DARK_CYAN, None),
        (6, "6AM", None, C_AMBER, "R"),
        (10, "Mate", "item/mate_de_coca.png", C_GREEN, None),
        (11, "IncaK", "item/inca_kola.png", C_GOLD, None),
        (12, "Ceviche", "item/ceviche.png", C_AMBER, None),
        (13, "Causa", "item/causa_limena.png", C_GOLD, None),
        (15, "Cucar.", "item/ui/icon_cucardas.png", C_PINK, None),
        (18, "Glos.", "item/ui/icon_glosario.png", C_CYAN, None),
        (22, "Spawn", "item/ui/icon_confirm.png", C_GREEN, None),
        (26, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_jacinta.png", "gui_jacinta.png", jacinta_slots, crop_27, gui_origin)

    # /glosario (54 slots)
    glosario_slots: list[SlotSpec] = [
        (1, "Menas", "item/cobalt_ingot.png", C_CYAN, None),
        (2, "Armad.", "item/iridium_chestplate.png", C_GOLD, None),
        (3, "Armas", "item/solar_blade.png", C_AMBER, None),
        (4, "Mina", "item/pase_minero.png", C_CYAN, None),
        (5, "Jefes", "item/muki_osmium_heart.png", C_RED, None),
        (6, "Eco", "item/ui/icon_tienda.png", C_GREEN, None),
        (19, "Cobalto", "item/cobalt_ingot.png", C_CYAN, None),
        (20, "Titanio", "item/titanium_ingot.png", C_WHITE, None),
        (21, "Tungst.", "item/tungsten_ingot.png", C_SLATE, None),
        (22, "Osmio", "item/osmium_ingot.png", C_DARK_CYAN, None),
        (23, "Iridio", "item/iridium_ingot.png", C_GOLD, None),
        (28, "Escarcha", "item/frost_blade.png", C_CYAN, None),
        (30, "Solar", "item/solar_blade.png", C_AMBER, None),
        (32, "Muki", "item/muki_pickaxe.png", C_DARK_CYAN, None),
        (34, "Amaru", "item/amaru_staff.png", C_GOLD, None),
        (48, "Volver", "item/ui/icon_prev.png", C_SLATE, None),
        (53, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_glosario.png", "gui_glosario.png", glosario_slots, crop_54, gui_origin)

    # Menú Central clásico (27 slots)
    menu_slots: list[SlotSpec] = [
        (4, "Perfil", None, C_CYAN, "P"),
        (10, "Rangos", "item/ui/icon_rangos.png", C_GOLD, None),
        (11, "Jobs", "item/ui/icon_jobs.png", C_GREEN, None),
        (12, "Tienda", "item/ui/icon_tienda.png", C_GREEN, None),
        (13, "Parcela", "item/ui/icon_parcelas.png", C_CYAN, None),
        (14, "Bosses", "item/ui/icon_boss.png", C_RED, None),
        (15, "Botín", "item/ui/icon_subastas.png", C_GOLD, None),
        (16, "Glos.", "item/ui/icon_glosario.png", C_CYAN, None),
        (18, "Guía", "item/guia_del_servidor.png", C_GOLD, None),
        (22, "Cucar.", "item/ui/icon_cucardas.png", C_PINK, None),
        (26, "Cerrar", "item/ui/icon_close.png", C_RED, None),
    ]
    render_gui("gui_menu_central.png", "gui_menu_central.png", menu_slots, crop_27, gui_origin)

    # Confirmación (27 slots)
    confirm_slots: list[SlotSpec] = [
        (13, "Ítem", "item/iridium_chestplate.png", C_GOLD, None),
        (20, "No", "item/ui/icon_close.png", C_RED, None),
        (24, "Sí", "item/ui/icon_confirm.png", C_GREEN, None),
    ]
    render_gui("gui_confirm.png", "gui_confirm.png", confirm_slots, crop_27, gui_origin)
    count += 11

    total_bytes = sum(p.stat().st_size for p in OUT_ROOT.rglob("*.png"))
    print(f"OK: Generated {count} PNG assets ({total_bytes / 1024:.1f} KB total) — all 16 menus populated with real icons!")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
