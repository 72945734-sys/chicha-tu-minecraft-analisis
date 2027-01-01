#!/usr/bin/env python3
"""
Deterministic Vanilla+ Asset & 3D Model Generator for Chicha tu Minecraft Expansion:
  - Cuy (.bbmodel Generic Model, 128x128, idle/walk/eat/death)
  - Chamo Skeleton (.bbmodel with orange Rappi backpack + pistol)
  - Montura Llama & Montura Condor (.bbmodel with 'mount' bone for BetterModel 3.8.0)
  - 16x16 Vanilla+ PNG icons (binary alpha {0, 255}, NO pure #000000)
  - Fierro 3D Java Block/Item .json
"""
import base64
import io
import json
import os
import uuid
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "assets-source"
BM_MODELS = ROOT / "server-local/plugins/BetterModel/models"
CE_BASE = ROOT / "server-local/plugins/CraftEngine/resources/ctm"
CE_TEX = CE_BASE / "resourcepack/assets/ctm/textures/item"
CE_MOD = CE_BASE / "resourcepack/assets/ctm/models/item"
CE_CFG = CE_BASE / "configuration"


def png_to_data_uri(img: Image.Image) -> str:
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")


def make_cube(name, frm, to, origin=None, uv_offset=(0, 0)):
    cid = str(uuid.uuid4())
    u, v = uv_offset
    return {
        "name": name,
        "box_uv": True,
        "rescale": False,
        "locked": False,
        "from": frm,
        "to": to,
        "autouv": 0,
        "color": 0,
        "origin": origin or [0, 0, 0],
        "uv_offset": [u, v],
        "faces": {
            "north": {"uv": [u, v, u + 8, v + 8], "texture": 0},
            "east": {"uv": [u, v, u + 8, v + 8], "texture": 0},
            "south": {"uv": [u, v, u + 8, v + 8], "texture": 0},
            "west": {"uv": [u, v, u + 8, v + 8], "texture": 0},
            "up": {"uv": [u, v, u + 8, v + 8], "texture": 0},
            "down": {"uv": [u, v, u + 8, v + 8], "texture": 0},
        },
        "type": "cube",
        "uuid": cid,
    }


def make_group(name, origin, children):
    return {
        "name": name,
        "origin": origin,
        "color": 0,
        "uuid": str(uuid.uuid4()),
        "export": True,
        "mirror_uv": False,
        "isOpen": True,
        "locked": False,
        "visibility": True,
        "autouv": 0,
        "children": children,
    }


def make_bbmodel(model_name, tex_img, elements, outliner, animations):
    return {
        "meta": {
            "format_version": "5.0",
            "model_format": "free",
            "box_uv": True,
        },
        "name": model_name,
        "model_identifier": model_name,
        "visible_box": [1, 1, 0],
        "variable_placeholders": "",
        "variable_placeholder_buttons": [],
        "timeline_setups": [],
        "unhandled_root_fields": {},
        "resolution": {"width": 128, "height": 128},
        "elements": elements,
        "outliner": outliner,
        "textures": [
            {
                "path": f"{model_name}.png",
                "name": f"{model_name}.png",
                "folder": "",
                "namespace": "ctm",
                "id": "0",
                "width": 128,
                "height": 128,
                "uv_width": 128,
                "uv_height": 128,
                "particle": True,
                "use_as_default": True,
                "layers_enabled": False,
                "sync_to_project": "",
                "render_mode": "default",
                "render_sides": "auto",
                "frame_time": 1,
                "frame_order_type": "loop",
                "frame_order": "",
                "frame_interpolate": False,
                "visible": True,
                "internal": True,
                "saved": True,
                "uuid": str(uuid.uuid4()),
                "source": png_to_data_uri(tex_img),
            }
        ],
        "animations": animations,
    }


def make_simple_anim(name, length, loop_mode, bone_name, channel, kf_list):
    animators = {}
    if bone_name:
        animators[str(uuid.uuid4())] = {
            "name": bone_name,
            "type": "bone",
            "keyframes": [
                {
                    "channel": channel,
                    "data_points": [{"x": str(x), "y": str(y), "z": str(z)}],
                    "uuid": str(uuid.uuid4()),
                    "time": t,
                    "color": -1,
                    "interpolation": "linear",
                }
                for (t, x, y, z) in kf_list
            ],
        }
    return {
        "uuid": str(uuid.uuid4()),
        "name": name,
        "loop": loop_mode,
        "override": False,
        "length": length,
        "snapping": 24,
        "selected": False,
        "anim_time_update": "",
        "blend_weight": "",
        "start_delay": "",
        "loop_delay": "",
        "animators": animators,
    }


def make_palette_tex(primary, secondary, accent):
    img = Image.new("RGBA", (128, 128), primary + (255,))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 32, 127, 63], fill=secondary + (255,))
    d.rectangle([0, 64, 127, 95], fill=accent + (255,))
    d.rectangle([0, 96, 127, 127], fill=(28, 26, 30, 255))  # dark non-black eyes/details
    return img


def save_bbmodel(rel_source_dir, name, data):
    src_dir = ASSETS / rel_source_dir
    src_dir.mkdir(parents=True, exist_ok=True)
    src_path = src_dir / f"{name}.bbmodel"
    src_path.write_text(json.dumps(data, indent=2), encoding="utf-8")
    BM_MODELS.mkdir(parents=True, exist_ok=True)
    (BM_MODELS / f"{name}.bbmodel").write_text(json.dumps(data, indent=2), encoding="utf-8")
    print(f"OK bbmodel: {src_path}")


def build_cuy():
    tex = make_palette_tex((168, 114, 72), (235, 220, 198), (214, 152, 134))
    body = make_cube("torso", [-3.5, 1.5, -5.0], [3.5, 7.0, 5.0], [0, 4, 0], (0, 0))
    head = make_cube("head", [-3.0, 2.5, -9.5], [3.0, 7.5, -4.5], [0, 5, -5], (0, 32))
    ear_l = make_cube("ear_l", [2.5, 6.0, -7.5], [3.8, 7.8, -5.5], [3, 6.5, -6.5], (0, 64))
    ear_r = make_cube("ear_r", [-3.8, 6.0, -7.5], [-2.5, 7.8, -5.5], [-3, 6.5, -6.5], (0, 64))
    nose = make_cube("nose", [-1.0, 3.2, -10.2], [1.0, 4.6, -9.4], [0, 4, -9.5], (0, 64))
    leg_fl = make_cube("leg_fl", [1.5, 0.0, -4.0], [3.0, 2.0, -2.0], [2.2, 2, -3], (0, 32))
    leg_fr = make_cube("leg_fr", [-3.0, 0.0, -4.0], [-1.5, 2.0, -2.0], [-2.2, 2, -3], (0, 32))
    leg_bl = make_cube("leg_bl", [1.5, 0.0, 2.0], [3.0, 2.0, 4.0], [2.2, 2, 3], (0, 32))
    leg_br = make_cube("leg_br", [-3.0, 0.0, 2.0], [-1.5, 2.0, 4.0], [-2.2, 2, 3], (0, 32))
    elements = [body, head, ear_l, ear_r, nose, leg_fl, leg_fr, leg_bl, leg_br]
    outliner = [
        make_group("body", [0, 4, 0], [
            body["uuid"],
            make_group("head", [0, 5, -5], [head["uuid"], ear_l["uuid"], ear_r["uuid"], nose["uuid"]]),
            make_group("legs", [0, 2, 0], [leg_fl["uuid"], leg_fr["uuid"], leg_bl["uuid"], leg_br["uuid"]]),
        ])
    ]
    anims = [
        make_simple_anim("idle", 1.5, "loop", "head", "rotation", [(0, 0, 0, 0), (0.75, 4, 0, 0), (1.5, 0, 0, 0)]),
        make_simple_anim("walk", 0.6, "loop", "body", "position", [(0, 0, 0, 0), (0.3, 0, 0.5, 0), (0.6, 0, 0, 0)]),
        make_simple_anim("eat", 0.8, "loop", "head", "rotation", [(0, 15, 0, 0), (0.4, 28, 0, 0), (0.8, 15, 0, 0)]),
        make_simple_anim("death", 0.6, "hold", "body", "rotation", [(0, 0, 0, 0), (0.6, 0, 0, 90)]),
    ]
    save_bbmodel("08_JEFES_Y_MOBS/cuy", "cuy", make_bbmodel("cuy", tex, elements, outliner, anims))


def build_chamo_skeleton():
    tex = make_palette_tex((216, 212, 200), (242, 92, 26), (52, 58, 68))  # Bone + Rappi Orange + Gunmetal
    head = make_cube("head", [-4, 24, -4], [4, 32, 4], [0, 24, 0], (0, 0))
    cap = make_cube("cap", [-4.3, 30.5, -5.5], [4.3, 32.5, 4.3], [0, 31, 0], (0, 32))
    torso = make_cube("torso", [-4, 12, -2], [4, 24, 2], [0, 24, 0], (0, 0))
    rappi_bag = make_cube("rappi_backpack", [-5.5, 13, 2.2], [5.5, 25, 10.2], [0, 19, 6], (0, 32))
    arm_r = make_cube("arm_r", [-6, 12, -1], [-4, 24, 1], [-5, 22, 0], (0, 0))
    fierro = make_cube("fierro_gun", [-5.8, 13, -7], [-4.2, 16, -1], [-5, 14.5, -3], (0, 64))
    arm_l = make_cube("arm_l", [4, 12, -1], [6, 24, 1], [5, 22, 0], (0, 0))
    leg_r = make_cube("leg_r", [-3, 0, -1], [-1, 12, 1], [-2, 12, 0], (0, 0))
    leg_l = make_cube("leg_l", [1, 0, -1], [3, 12, 1], [2, 12, 0], (0, 0))
    elements = [head, cap, torso, rappi_bag, arm_r, fierro, arm_l, leg_r, leg_l]
    outliner = [
        make_group("body", [0, 12, 0], [
            torso["uuid"], rappi_bag["uuid"],
            make_group("head", [0, 24, 0], [head["uuid"], cap["uuid"]]),
            make_group("arm_r", [-5, 22, 0], [arm_r["uuid"], fierro["uuid"]]),
            make_group("arm_l", [5, 22, 0], [arm_l["uuid"]]),
            make_group("leg_r", [-2, 12, 0], [leg_r["uuid"]]),
            make_group("leg_l", [2, 12, 0], [leg_l["uuid"]]),
        ])
    ]
    anims = [
        make_simple_anim("idle", 1.5, "loop", "arm_r", "rotation", [(0, -75, 0, 0), (0.75, -72, 0, 0), (1.5, -75, 0, 0)]),
        make_simple_anim("walk", 0.8, "loop", "leg_r", "rotation", [(0, 20, 0, 0), (0.4, -20, 0, 0), (0.8, 20, 0, 0)]),
        make_simple_anim("attack", 0.4, "once", "arm_r", "rotation", [(0, -85, 0, 0), (0.2, -98, 0, 0), (0.4, -85, 0, 0)]),
        make_simple_anim("death", 0.6, "hold", "body", "rotation", [(0, 0, 0, 0), (0.6, 0, 0, 90)]),
    ]
    save_bbmodel("08_JEFES_Y_MOBS/chamo_skeleton", "chamo_skeleton", make_bbmodel("chamo_skeleton", tex, elements, outliner, anims))


def build_mounts():
    # 1. Montura Llama de Guerra (with 'mount' bone for BetterModel)
    tex_l = make_palette_tex((224, 208, 184), (186, 44, 54), (230, 184, 58))
    l_body = make_cube("torso", [-6, 12, -9], [6, 22, 9], [0, 17, 0], (0, 0))
    l_blanket = make_cube("aguayo_saddle", [-6.4, 15, -6], [6.4, 22.6, 6], [0, 19, 0], (0, 32))
    l_neck = make_cube("neck", [-3, 20, -11], [3, 34, -5], [0, 22, -8], (0, 0))
    l_head = make_cube("head", [-3.5, 31, -15], [3.5, 37, -7], [0, 34, -10], (0, 0))
    l_legs = [
        make_cube("leg_fl", [2, 0, -8], [5.5, 13, -4.5], [3.7, 13, -6], (0, 0)),
        make_cube("leg_fr", [-5.5, 0, -8], [-2, 13, -4.5], [-3.7, 13, -6], (0, 0)),
        make_cube("leg_bl", [2, 0, 4.5], [5.5, 13, 8], [3.7, 13, 6], (0, 0)),
        make_cube("leg_br", [-5.5, 0, 4.5], [-2, 13, 8], [-3.7, 13, 6], (0, 0)),
    ]
    outliner_l = [
        make_group("body", [0, 17, 0], [
            l_body["uuid"], l_blanket["uuid"],
            make_group("mount", [0, 23, 0], []),
            make_group("head", [0, 22, -8], [l_neck["uuid"], l_head["uuid"]]),
            make_group("legs", [0, 13, 0], [c["uuid"] for c in l_legs]),
        ])
    ]
    anims_l = [
        make_simple_anim("idle", 1.5, "loop", "head", "rotation", [(0, 0, 0, 0), (0.75, 4, 0, 0), (1.5, 0, 0, 0)]),
        make_simple_anim("walk", 0.7, "loop", "body", "position", [(0, 0, 0, 0), (0.35, 0, 1, 0), (0.7, 0, 0, 0)]),
    ]
    save_bbmodel("08_JEFES_Y_MOBS/montura_llama", "montura_llama", make_bbmodel("montura_llama", tex_l, [l_body, l_blanket, l_neck, l_head] + l_legs, outliner_l, anims_l))

    # 2. Montura Condor Andino (with 'mount' bone)
    tex_c = make_palette_tex((38, 40, 46), (235, 235, 240), (206, 152, 62))
    c_body = make_cube("torso", [-5, 14, -9], [5, 22, 9], [0, 18, 0], (0, 0))
    c_collar = make_cube("collar", [-5.4, 16, -11], [5.4, 22.4, -6], [0, 19, -8], (0, 32))
    c_head = make_cube("head", [-3, 18, -17], [3, 24, -10], [0, 21, -11], (0, 64))
    c_wing_l = make_cube("wing_l", [5, 19, -7], [26, 21, 7], [5, 20, 0], (0, 0))
    c_wing_r = make_cube("wing_r", [-26, 19, -7], [-5, 21, 7], [-5, 20, 0], (0, 0))
    c_tail = make_cube("tail", [-4, 16, 9], [4, 18, 17], [0, 17, 9], (0, 0))
    outliner_c = [
        make_group("body", [0, 18, 0], [
            c_body["uuid"], c_collar["uuid"], c_tail["uuid"],
            make_group("mount", [0, 23, 0], []),
            make_group("head", [0, 21, -11], [c_head["uuid"]]),
            make_group("wing_l", [5, 20, 0], [c_wing_l["uuid"]]),
            make_group("wing_r", [-5, 20, 0], [c_wing_r["uuid"]]),
        ])
    ]
    anims_c = [
        make_simple_anim("idle", 1.6, "loop", "wing_l", "rotation", [(0, 0, 0, -10), (0.8, 0, 0, -25), (1.6, 0, 0, -10)]),
        make_simple_anim("walk", 0.8, "loop", "wing_l", "rotation", [(0, 0, 0, 18), (0.4, 0, 0, -28), (0.8, 0, 0, 18)]),
    ]
    save_bbmodel("08_JEFES_Y_MOBS/montura_condor", "montura_condor", make_bbmodel("montura_condor", tex_c, [c_body, c_collar, c_head, c_wing_l, c_wing_r, c_tail], outliner_c, anims_c))


def save_icon(name, draw_fn):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    draw_fn(d)
    CE_TEX.mkdir(parents=True, exist_ok=True)
    img.save(CE_TEX / f"{name}.png")
    print(f"OK icon: {CE_TEX / (name + '.png')}")


def build_icons_and_config():
    # Penicilina (jeringa celeste/verde)
    save_icon("penicilina", lambda d: (
        d.rectangle([3, 11, 5, 13], fill=(148, 163, 184, 255)),
        d.rectangle([5, 6, 10, 11], fill=(226, 232, 240, 255)),
        d.rectangle([6, 7, 9, 10], fill=(74, 222, 128, 255)),
        d.line([(10, 6), (13, 3)], fill=(148, 163, 184, 255), width=1),
    ))
    # Proteccion Cucardas (sobre dorado/celeste)
    save_icon("proteccion_cucardas", lambda d: (
        d.rectangle([3, 3, 12, 12], fill=(56, 189, 248, 255)),
        d.rectangle([4, 4, 11, 11], fill=(248, 250, 252, 255)),
        d.ellipse([5, 5, 10, 10], fill=(250, 204, 21, 255)),
    ))
    # Cuy crudo
    save_icon("cuy_crudo", lambda d: (
        d.ellipse([3, 5, 12, 11], fill=(224, 138, 132, 255)),
        d.ellipse([4, 6, 11, 10], fill=(242, 174, 168, 255)),
    ))
    # Cuy chactado (dorado crujiente)
    save_icon("cuy_chactado", lambda d: (
        d.ellipse([2, 4, 13, 12], fill=(168, 92, 34, 255)),
        d.ellipse([3, 5, 12, 11], fill=(214, 132, 52, 255)),
        d.rectangle([5, 7, 10, 9], fill=(238, 178, 84, 255)),
    ))
    # Fierro (pistola)
    save_icon("fierro", lambda d: (
        d.rectangle([3, 5, 13, 8], fill=(64, 70, 82, 255)),
        d.rectangle([4, 6, 12, 7], fill=(108, 118, 134, 255)),
        d.rectangle([4, 8, 7, 13], fill=(48, 52, 60, 255)),
    ))

    # CraftEngine YAML for the new items
    CE_CFG.mkdir(parents=True, exist_ok=True)
    yml = """items:
  ctm:penicilina:
    material: potion
    data:
      item-name: "<!i><#4ADE80>Inyección de Penicilina"
      lore:
        - "<!i><#CBD5E1>Clic derecho para curar al instante"
        - "<!i><#84CC16>la Enfermedad Venérea de Las Cucardas."
    model:
      type: minecraft:model
      path: ctm:item/penicilina
      generation:
        parent: minecraft:item/generated
        textures:
          layer0: ctm:item/penicilina

  ctm:proteccion_cucardas:
    material: paper
    data:
      item-name: "<!i><#38BDF8>Protección Premium"
      lore:
        - "<!i><#CBD5E1>Se consume automáticamente en Las Cucardas"
        - "<!i><#4ADE80>para reducir el contagio al 0%."
    model:
      type: minecraft:model
      path: ctm:item/proteccion_cucardas
      generation:
        parent: minecraft:item/generated
        textures:
          layer0: ctm:item/proteccion_cucardas

  ctm:cuy_crudo:
    material: rabbit
    data:
      item-name: "<!i><#F4A29A>Cuy Crudo"
      lore:
        - "<!i><#94A3B8>Cocínalo en horno o ahumador para"
        - "<!i><#FACC15>preparar Cuy Chactado."
    model:
      type: minecraft:model
      path: ctm:item/cuy_crudo
      generation:
        parent: minecraft:item/generated
        textures:
          layer0: ctm:item/cuy_crudo

  ctm:cuy_chactado:
    material: cooked_rabbit
    data:
      item-name: "<!i><#FACC15>Cuy Chactado"
      lore:
        - "<!i><#CBD5E1>Plato tradicional andino de alto valor."
        - "<!i><#4ADE80>+Saturación y Regeneración breve."
    model:
      type: minecraft:model
      path: ctm:item/cuy_chactado
      generation:
        parent: minecraft:item/generated
        textures:
          layer0: ctm:item/cuy_chactado

  ctm:fierro:
    material: bow
    data:
      item-name: "<!i><#94A3B8>Fierro"
      lore:
        - "<!i><#CBD5E1>Aspecto urbano coleccionable de Esqueleto Chamo."
    model:
      type: minecraft:model
      path: ctm:item/fierro
      generation:
        parent: minecraft:item/handheld
        textures:
          layer0: ctm:item/fierro
"""
    (CE_CFG / "expansion_items.yml").write_text(yml, encoding="utf-8")
    print(f"OK CraftEngine config: {CE_CFG / 'expansion_items.yml'}")


if __name__ == "__main__":
    build_cuy()
    build_chamo_skeleton()
    build_mounts()
    build_icons_and_config()
    print("ALL EXPANSION ASSETS GENERATED.")
