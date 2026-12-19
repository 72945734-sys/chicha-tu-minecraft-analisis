#!/usr/bin/env python3
"""
Chicha tu Minecraft — Reusable BetterModel 3.8.0 / Blockbench 5.0 (.bbmodel) Engine

Generates native Blockbench 5.0 Generic Model (`free`) .bbmodel files with:
  - Dual 128x128 textures:
      id "0" (<name>.png, render_mode="default")  -> Vanilla+ pixel art (0 #000000, binary alpha)
      id "1" (<name>_e.png, render_mode="emissive") -> BetterModel 3.8.0 native light_emission:15!
  - Exact Blockbench 5.0 groups[] + outliner[] hierarchy with BetterModel BoneTags (h_head, tag_name)
  - Smooth keyframe animations (catmullrom / linear) aligned to BossCombatManager.java triggers
  - Automatic QA audit + dual save to assets-source/08_JEFES_Y_MOBS/ and BetterModel/models/
"""

import base64
import io
import json
import os
import uuid
from typing import Dict, List, Optional, Tuple
from PIL import Image, ImageDraw

ROOT = str(__import__("pathlib").Path(__file__).resolve().parent.parent)
BM_MODELS = f"{ROOT}/server-local/plugins/BetterModel/models"
SRC_MOBS = f"{ROOT}/assets-source/08_JEFES_Y_MOBS"


def hx(s: str) -> Tuple[int, int, int, int]:
    s = s.lstrip("#")
    r, g, b = int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16)
    assert not (r == 0 and g == 0 and b == 0), f"Pure #000000 strictly forbidden!"
    return (r, g, b, 255)


def det_uuid(seed: str) -> str:
    return str(uuid.uuid5(uuid.NAMESPACE_DNS, f"ctm.bbmodel.{seed}"))


class PackedAtlas128:
    """Shelf-packed 128x128 RGBA pixel-art atlas with strict Vanilla+ audit."""

    def __init__(self, name: str, bg_hex: str = "#1A1718", emissive: bool = False):
        self.name = name
        self.emissive = emissive
        self.img = Image.new("RGBA", (128, 128), (0, 0, 0, 0) if emissive else hx(bg_hex))
        self.d = ImageDraw.Draw(self.img)
        self.regions: Dict[str, Tuple[int, int, int, int]] = {}  # key -> (x, y, w, h)
        self._cx = 0
        self._cy = 0
        self._row_h = 0

    def alloc(self, key: str, w: int, h: int, paint_fn=None) -> Tuple[int, int, int, int]:
        if self._cx + w > 128:
            self._cx = 0
            self._cy += self._row_h
            self._row_h = 0
        assert self._cy + h <= 128, f"Atlas {self.name} overflow allocating {key} ({w}x{h}) at y={self._cy}!"
        x0, y0 = self._cx, self._cy
        self._cx += w
        self._row_h = max(self._row_h, h)
        if paint_fn is not None:
            paint_fn(self.d, x0, y0, w, h)
        self.regions[key] = (x0, y0, w, h)
        return (x0, y0, w, h)

    def uv(self, key: str, flip_x: bool = False, flip_y: bool = False) -> List[float]:
        x, y, w, h = self.regions[key]
        # Tiny 0.1px inset keeps crisp nearest-neighbor borders without edge bleed
        u0, v0, u1, v1 = x + 0.1, y + 0.1, x + w - 0.1, y + h - 0.1
        if flip_x:
            u0, u1 = u1, u0
        if flip_y:
            v0, v1 = v1, v0
        return [round(u0, 2), round(v0, 2), round(u1, 2), round(v1, 2)]

    def audit(self):
        px = self.img.load()
        for y in range(128):
            for x in range(128):
                r, g, b, a = px[x, y]
                assert a in (0, 255), f"Non-binary alpha {a} in {self.name} at ({x},{y})"
                assert not (a == 255 and r == 0 and g == 0 and b == 0), f"Pure #000000 in {self.name} at ({x},{y})"

    def to_data_url(self) -> str:
        self.audit()
        buf = io.BytesIO()
        self.img.save(buf, format="PNG")
        return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")


# ---- Reusable Crisp Vanilla+ Tile Painters (Zero #000000, Zero Noise!) ----
def tile_plate(c_out, c_shd, c_bas, c_lit, c_spc, rivets=False, trim_bot=None, trim_top=None):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_lit)
        if h > 3:
            d.line([(x0 + 1, y0 + 1), (x0 + w - 2, y0 + 1)], fill=c_spc)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        if h > 3:
            d.line([(x0 + 1, y0 + h - 2), (x0 + w - 2, y0 + h - 2)], fill=c_shd)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_shd)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        if trim_top:
            d.rectangle([x0, y0, x0 + w - 1, y0 + 1], fill=trim_top)
        if trim_bot:
            d.rectangle([x0, y0 + h - 2, x0 + w - 1, y0 + h - 1], fill=trim_bot)
        if rivets and w >= 6 and h >= 6:
            for rx in (x0 + 2, x0 + w - 3):
                for ry in (y0 + 2, y0 + h - 3):
                    d.point((rx, ry), fill=c_spc)
    return fn


def tile_crystal(c_out, c_shd, c_bas, c_lit, c_spc, c_hot):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_shd)
        if w >= 4 and h >= 4:
            d.rectangle([x0 + 1, y0 + 1, x0 + w - 2, y0 + h - 2], fill=c_bas)
        if w >= 6 and h >= 6:
            d.rectangle([x0 + 1, y0 + 1, x0 + w - 3, y0 + h - 3], fill=c_lit)
            d.rectangle([x0 + 2, y0 + 2, x0 + max(2, w // 2), y0 + max(2, h // 2)], fill=c_spc)
            d.point((x0 + 2, y0 + 2), fill=c_hot)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
    return fn


def tile_cloth(c_out, c_shd, c_bas, c_lit, border_col=None, greek_key=False):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        for dx in range(w):
            if dx % 4 == 0:
                d.line([(x0 + dx, y0), (x0 + dx, y0 + h - 1)], fill=c_shd)
            elif dx % 4 == 2:
                d.line([(x0 + dx, y0), (x0 + dx, y0 + h - 1)], fill=c_lit)
        d.line([(x0, y0), (x0, y0 + h - 1)], fill=c_out)
        d.line([(x0 + w - 1, y0), (x0 + w - 1, y0 + h - 1)], fill=c_out)
        if border_col and h >= 6:
            d.rectangle([x0, y0 + h - 3, x0 + w - 1, y0 + h - 2], fill=border_col)
            d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
            if greek_key and w >= 8:
                for gx in range(x0 + 1, x0 + w - 2, 4):
                    d.rectangle([gx, y0 + h - 5, gx + 2, y0 + h - 4], fill=border_col)
                    d.point((gx + 1, y0 + h - 4), fill=c_shd)
    return fn


def tile_scales(c_out, c_shd, c_bas, c_lit, c_spc):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_bas)
        for dy in range(0, h, 3):
            off = (dy // 3) % 2
            for dx in range(0, w, 3):
                sx = x0 + ((dx + off) % w)
                sy = y0 + dy
                d.point((sx, sy), fill=c_lit)
                if sx + 1 < x0 + w and sy + 1 < y0 + h:
                    d.point((sx + 1, sy + 1), fill=c_shd)
        d.line([(x0, y0), (x0 + w - 1, y0)], fill=c_spc)
        d.line([(x0, y0 + h - 1), (x0 + w - 1, y0 + h - 1)], fill=c_out)
    return fn


def tile_wood(c_out, c_dark, c_mid, c_hi):
    def fn(d: ImageDraw.ImageDraw, x0: int, y0: int, w: int, h: int):
        d.rectangle([x0, y0, x0 + w - 1, y0 + h - 1], fill=c_mid)
        for dx in range(w):
            c = c_out if dx in (0, w - 1) else (c_hi if dx % 3 == 1 else (c_dark if dx % 3 == 0 else c_mid))
            d.line([(x0 + dx, y0), (x0 + dx, y0 + h - 1)], fill=c)
    return fn


class BoneNode:
    def __init__(self, name: str, origin: Tuple[float, float, float], rotation: Tuple[float, float, float], seed: str):
        self.name = name
        self.uuid = det_uuid(seed)
        self.origin = [round(origin[0], 3), round(origin[1], 3), round(origin[2], 3)]
        self.rotation = [round(rotation[0], 3), round(rotation[1], 3), round(rotation[2], 3)]
        self.cubes: List[str] = []
        self.children: List["BoneNode"] = []


class AnimBuilder:
    def __init__(self, model: "BBModelBuilder", name: str, length: float, loop: str = "loop"):
        self.model = model
        self.name = name
        self.uuid = det_uuid(f"{model.model_id}.anim.{name}")
        self.length = round(float(length), 3)
        self.loop = loop  # "loop", "once", "hold"
        self.animators: Dict[str, dict] = {}
        self._kf_idx = 0

    def _add_kf(self, bone_name: str, channel: str, t: float, vec: Tuple[float, float, float], interp: str = "catmullrom"):
        b = self.model.bones[bone_name]
        if b.uuid not in self.animators:
            self.animators[b.uuid] = {
                "name": b.name,
                "type": "bone",
                "rotation_global": False,
                "quaternion_interpolation": False,
                "keyframes": [],
            }
        self._kf_idx += 1
        self.animators[b.uuid]["keyframes"].append({
            "channel": channel,
            "data_points": [{"x": str(round(vec[0], 3)), "y": str(round(vec[1], 3)), "z": str(round(vec[2], 3))}],
            "uuid": det_uuid(f"{self.model.model_id}.{self.name}.{bone_name}.{channel}.{self._kf_idx}"),
            "time": round(float(t), 3),
            "color": -1,
            "interpolation": interp,
        })

    def rot(self, bone: str, t: float, r: Tuple[float, float, float], interp: str = "catmullrom"):
        self._add_kf(bone, "rotation", t, r, interp)

    def pos(self, bone: str, t: float, p: Tuple[float, float, float], interp: str = "catmullrom"):
        self._add_kf(bone, "position", t, p, interp)

    def scale(self, bone: str, t: float, s: Tuple[float, float, float], interp: str = "catmullrom"):
        self._add_kf(bone, "scale", t, s, interp)

    def to_dict(self) -> dict:
        return {
            "uuid": self.uuid,
            "name": self.name,
            "loop": self.loop,
            "override": False,
            "selected": False,
            "length": self.length,
            "snapping": 24,
            "anim_time_update": "",
            "blend_weight": "",
            "start_delay": "",
            "loop_delay": "",
            "animators": self.animators,
        }


class BBModelBuilder:
    """Blockbench 5.0 + BetterModel 3.8.0 model builder (Front = -Z north, Right = +X, Up = +Y)."""

    def __init__(self, model_id: str, src_folder: str, bg_hex: str = "#1A1718"):
        self.model_id = model_id
        self.src_folder = src_folder
        self.atlas = PackedAtlas128(f"{model_id}.png", bg_hex=bg_hex, emissive=False)
        self.atlas_e = PackedAtlas128(f"{model_id}_e.png", bg_hex=bg_hex, emissive=True)
        self.bones: Dict[str, BoneNode] = {}
        self.root_bones: List[BoneNode] = []
        self.elements: List[dict] = []
        self.animations: List[AnimBuilder] = []
        self._cube_count = 0

    def bone(
        self,
        name: str,
        origin: Tuple[float, float, float],
        parent: Optional[str] = None,
        rotation: Tuple[float, float, float] = (0.0, 0.0, 0.0),
    ) -> str:
        assert name not in self.bones, f"Duplicate bone '{name}' in {self.model_id}"
        node = BoneNode(name, origin, rotation, f"{self.model_id}.bone.{name}")
        self.bones[name] = node
        if parent is None:
            self.root_bones.append(node)
        else:
            self.bones[parent].children.append(node)
        return name

    def cube(
        self,
        bone: str,
        name: str,
        p0: Tuple[float, float, float],
        p1: Tuple[float, float, float],
        tile: str,
        emissive: bool = False,
        face_tiles: Optional[Dict[str, Tuple[str, bool]]] = None,  # face -> (tile_key, is_emissive)
        rot: Optional[Tuple[float, float, float]] = None,
        origin: Optional[Tuple[float, float, float]] = None,
        inflate: float = 0.0,
    ):
        assert p0[0] < p1[0] and p0[1] < p1[1] and p0[2] < p1[2], f"Degenerate cube {name}: {p0}..{p1}"
        b = self.bones[bone]
        self._cube_count += 1
        uid = det_uuid(f"{self.model_id}.cube.{bone}.{name}.{self._cube_count}")
        faces = {}
        for fname in ("north", "east", "south", "west", "up", "down"):
            if face_tiles and fname in face_tiles:
                tkey, is_e = face_tiles[fname]
            else:
                tkey, is_e = tile, emissive
            at = self.atlas_e if is_e else self.atlas
            faces[fname] = {"uv": at.uv(tkey), "texture": 1 if is_e else 0}
        orig = origin if origin is not None else tuple(b.origin)
        el = {
            "name": name,
            "box_uv": False,
            "render_order": "default",
            "locked": False,
            "export": True,
            "allow_mirror_modeling": True,
            "from": [round(p0[0], 3), round(p0[1], 3), round(p0[2], 3)],
            "to": [round(p1[0], 3), round(p1[1], 3), round(p1[2], 3)],
            "autouv": 0,
            "color": 0,
            "origin": [round(orig[0], 3), round(orig[1], 3), round(orig[2], 3)],
            "faces": faces,
            "type": "cube",
            "uuid": uid,
        }
        if rot is not None and any(abs(a) > 1e-4 for a in rot):
            el["rotation"] = [round(rot[0], 3), round(rot[1], 3), round(rot[2], 3)]
        if abs(inflate) > 1e-4:
            el["inflate"] = round(inflate, 3)
        self.elements.append(el)
        b.cubes.append(uid)

    def anim(self, name: str, length: float, loop: str = "loop") -> AnimBuilder:
        ab = AnimBuilder(self, name, length, loop)
        self.animations.append(ab)
        return ab

    def _build_groups_and_outliner(self):
        groups = []
        def build_node(bn: BoneNode) -> dict:
            groups.append({
                "name": bn.name,
                "uuid": bn.uuid,
                "export": True,
                "locked": False,
                "scope": 0,
                "selected": False,
                "visibility": True,
                "origin": bn.origin,
                "rotation": bn.rotation,
                "color": 0,
                "children": [],
                "reset": False,
                "shade": True,
                "mirror_uv": False,
                "autouv": 0,
                "isOpen": True,
                "primary_selected": False,
            })
            ch: list = list(bn.cubes)
            for child_b in bn.children:
                ch.append(build_node(child_b))
            return {"uuid": bn.uuid, "isOpen": True, "children": ch}
        outliner = [build_node(rb) for rb in self.root_bones]
        return groups, outliner

    def export(self, required_anims: List[str]) -> Tuple[str, str]:
        have_anims = [a.name for a in self.animations]
        for req in required_anims:
            assert req in have_anims, f"{self.model_id}: missing required animation '{req}'!"

        groups, outliner = self._build_groups_and_outliner()
        textures = [
            {
                "path": "",
                "name": f"{self.model_id}.png",
                "folder": "",
                "namespace": "",
                "id": "0",
                "group": "",
                "scope": 0,
                "width": 128,
                "height": 128,
                "uv_width": 128,
                "uv_height": 128,
                "particle": True,
                "use_as_default": True,
                "layers_enabled": False,
                "file_format": "png",
                "render_mode": "default",
                "render_sides": "auto",
                "wrap_mode": "limited",
                "pbr_channel": "color",
                "visible": True,
                "internal": True,
                "saved": False,
                "uuid": det_uuid(f"{self.model_id}.tex.0"),
                "source": self.atlas.to_data_url(),
            },
            {
                "path": "",
                "name": f"{self.model_id}_e.png",
                "folder": "",
                "namespace": "",
                "id": "1",
                "group": "",
                "scope": 0,
                "width": 128,
                "height": 128,
                "uv_width": 128,
                "uv_height": 128,
                "particle": False,
                "use_as_default": False,
                "layers_enabled": False,
                "file_format": "png",
                "render_mode": "emissive",
                "render_sides": "auto",
                "wrap_mode": "limited",
                "pbr_channel": "color",
                "visible": True,
                "internal": True,
                "saved": False,
                "uuid": det_uuid(f"{self.model_id}.tex.1"),
                "source": self.atlas_e.to_data_url(),
            },
        ]

        bb = {
            "meta": {"format_version": "5.0", "model_format": "free", "box_uv": False},
            "name": self.model_id,
            "model_identifier": self.model_id,
            "visible_box": [3, 4, 0],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "timeline_setups": [],
            "unhandled_root_fields": {},
            "resolution": {"width": 128, "height": 128},
            "elements": self.elements,
            "groups": groups,
            "outliner": outliner,
            "textures": textures,
            "animations": [a.to_dict() for a in self.animations],
        }

        src_path = f"{SRC_MOBS}/{self.src_folder}/{self.model_id}.bbmodel"
        dep_path = f"{BM_MODELS}/{self.model_id}.bbmodel"
        os.makedirs(os.path.dirname(src_path), exist_ok=True)
        os.makedirs(os.path.dirname(dep_path), exist_ok=True)
        for p in (src_path, dep_path):
            with open(p, "w", encoding="utf-8") as f:
                json.dump(bb, f, separators=(",", ":"))
        emissive_cubes = sum(
            1 for e in self.elements if any(fd["texture"] == 1 for fd in e["faces"].values())
        )
        print(
            f"[BBMODEL QA PASS] {self.model_id:18s} | cubes={len(self.elements):3d} "
            f"(emissive={emissive_cubes:2d}) | bones={len(groups):2d} | anims={have_anims}"
        )
        return src_path, dep_path
