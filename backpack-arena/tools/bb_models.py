# -*- coding: utf-8 -*-
"""Предметы в стиле Blockbench: кубики и пиксельная текстура, как у моделей Minecraft.

Модель — список Cube в координатах модели Minecraft (единица = 1/16 блока, блок 0..16). Текстура
рисуется по материалам граней в мировых координатах (доски и полосы идут через соседние кубики без шва)
и раскладывается в квадратный атлас (32, 64 или 128 px), PX текселей на единицу. Из одной модели получаются:

  <id>.bbmodel  проект Blockbench (формат java_block): открыть, покрутить, поправить мышью;
  <id>.json     Java-модель предмета (elements) — то же, что экспорт Blockbench «Java Block/Item»;
  <id>.png      текстура-атлас;
  faces()       грани для tools/bb_render.py (Vulkan).

Направления граней и раскладка UV — как у Minecraft: south смотрит на +z (к зрителю в интерфейсе),
у боковых граней верх текстуры — верх грани, у up верх текстуры — north, у down — south.
"""
import base64
import hashlib
import json
import math
import uuid
from dataclasses import dataclass, field
from pathlib import Path

import cv2
import numpy as np

PX = 2                       # текселей на единицу модели
ATLAS_SIZES = (32, 64, 128)  # сторона атласа, px: наименьшая, куда влезут все грани
NS = 'backpackarena'
DIRS = ('north', 'east', 'south', 'west', 'up', 'down')
# поворот интерфейса: сверху и справа, как у объёмных иконок (tools/item_render.py: YAW -24, PITCH 20)
GUI_ROTATION = [20, -25, 0]
# меч по диагонали: почти анфас, иначе клинок уходит от зрителя и торцы острия и навершия смотрят в камеру
GUI_ROTATIONS = {'wooden_sword': [12, -12, 0]}


@dataclass(frozen=True)
class Rotation:
    angle: float             # Minecraft допускает -45, -22.5, 0, 22.5, 45
    axis: str                # x, y или z
    origin: tuple


@dataclass
class Cube:
    name: str
    frm: tuple
    to: tuple
    material: object         # имя материала или {направление: имя}
    rotation: Rotation = None
    uv: dict = field(default_factory=dict)       # направление → (x, y, w, h) в px атласа, ставит pack()

    def material_of(self, d):
        return self.material.get(d, self.material.get('*')) if isinstance(self.material, dict) else self.material


# ---------------------------------------------------------------- материалы

def hexc(s):
    return np.array([int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16)], np.float64)


def jitter(*key, amount=0.06):
    """Детерминированный шум ±amount по ключу (координатам текселя)."""
    h = hashlib.blake2b(repr(key).encode(), digest_size=2).digest()
    return 1 + amount * (int.from_bytes(h, 'little') / 65535 * 2 - 1)


@dataclass(frozen=True)
class Texel:
    x: float                 # центр текселя в координатах модели
    y: float
    z: float
    d: str                   # направление грани
    u: float                 # от левого верхнего угла грани, единицы
    v: float
    fw: float                # размер грани, единицы
    fh: float


def wood_blade(t):
    light, mid, dark = '#d8aa6e', '#b88a52', '#7a5230'
    side = t.d in ('north', 'south')
    if side and t.u < 0.5:
        c = light
    elif side and t.u > t.fw - 0.5:
        c = dark
    elif side and abs(t.u - t.fw / 2) < 0.26 and t.v > 0.5:
        c = '#9a6e3e'                                         # дол посередине клинка
    else:
        c = mid
    return hexc(c) * jitter(round(t.x * PX), round(t.z * PX), t.d, amount=0.05) \
        * (1 + 0.05 * math.sin(t.y * 3.1 + t.x * 7))         # волокна вдоль клинка


def wood_tip(t):
    """Острие: светлее сверху и слева, без дола и кромок."""
    c = '#d8aa6e' if t.d in ('up', 'west') or (t.d == 'south' and t.u < t.fw / 2) else '#b88a52'
    return hexc(c) * jitter(round(t.x * PX), round(t.y * PX), t.d, amount=0.04)


def pommel(t):
    return hexc('#9a6e3e' if t.d == 'up' else '#7a5230') * jitter(round(t.x * PX), round(t.z * PX), t.d, amount=0.04)


def wood_dark(t):
    c = hexc('#7a5230')
    if t.v < 0.5 and t.d not in ('up', 'down'):
        c = hexc('#9a6e3e')
    return c * jitter(round(t.x * PX), round(t.y * PX), round(t.z * PX), t.d)


def grip(t):
    wrap = int(round((t.y + t.u) * PX)) % 3 == 0
    return hexc('#7a5232' if wrap else '#5a3a22') * jitter(round(t.y * PX), t.d, amount=0.04)


def planks(t, dark=0.0):
    k = (t.x - 2) / 3
    plank = int(math.floor(k))
    if k - plank < 1 / 6:
        c = hexc('#5a3a1e')                                   # шов между досками
    else:
        c = hexc('#c08848' if plank % 2 else '#a87038')
        c = c * (1 + 0.06 * math.sin(t.y * 2.3 + plank * 1.7))
        if (plank, round(t.y)) in ((0, 13), (3, 13), (1, 5), (2, 5)) and abs(t.y - round(t.y)) < 0.25 \
                and abs(k - plank - 0.6) < 0.09:
            c = hexc('#c8d0d8')                               # шляпка гвоздя
    return c * (1 - dark) * jitter(round(t.x * PX), round(t.y * PX), t.d, amount=0.04)


def planks_back(t):
    return planks(t, 0.28)


def wood_edge(t):
    return hexc('#8a5a30') * jitter(round(t.x * PX), round(t.y * PX), round(t.z * PX), t.d)


def iron(t):
    c = hexc('#b8c2cc')
    if t.d not in ('up', 'down'):
        if t.v < 0.5:
            c = hexc('#e8eef4')
        elif t.v > t.fh - 0.5:
            c = hexc('#7c8894')
    if t.d == 'south' and t.fw > 4 and abs((t.u % 3) - 1.5) < 0.26 and abs(t.v - t.fh / 2) < 0.26:
        c = hexc('#f4f8fb')                                   # заклёпки
    return c * jitter(round(t.x * PX), round(t.y * PX), round(t.z * PX), t.d, amount=0.03)


def iron_boss(t):
    r = math.hypot(t.u - t.fw / 2, t.v - t.fh / 2) / max(t.fw, t.fh)
    c = hexc('#f0f4f8') if r < 0.18 and t.d == 'south' else hexc('#c8d0d8') if t.d != 'south' else hexc('#dfe6ec')
    if t.d == 'south' and t.u + t.v < 0.8:
        c = hexc('#ffffff')
    return c


MATERIALS = {'wood_blade': wood_blade, 'wood_tip': wood_tip, 'pommel': pommel, 'wood_dark': wood_dark, 'grip': grip, 'planks': planks,
             'planks_back': planks_back, 'wood_edge': wood_edge, 'iron': iron, 'iron_boss': iron_boss}


# ---------------------------------------------------------------- модели

def wooden_sword():
    rot = Rotation(-45, 'z', (8, 8, 8))                    # остриём вправо вверх, как нынешний значок
    return [
        Cube('pommel', (7, 0, 7), (9, 1.5, 9), 'pommel', rot),
        Cube('grip', (7.5, 1.5, 7.5), (8.5, 5, 8.5), 'grip', rot),
        Cube('guard', (5, 5, 7), (11, 6.5, 9), 'wood_dark', rot),
        Cube('blade', (7, 6.5, 7.25), (9, 15.5, 8.75), 'wood_blade', rot),
        Cube('tip', (7.25, 15.5, 7.4), (8.75, 16.5, 8.6), 'wood_tip', rot),
        Cube('point', (7.6, 16.5, 7.6), (8.4, 17.25, 8.4), 'wood_tip', rot),
    ]


def shield():
    board = {'south': 'planks', 'north': 'planks_back', '*': 'wood_edge'}
    return [
        Cube('board', (2, 4, 7), (14, 15, 8.5), board),
        Cube('board_low', (3, 2, 7), (13, 4, 8.5), board),
        Cube('board_tip', (5, 0.5, 7), (11, 2, 8.5), board),
        Cube('rim_top', (1.5, 14.5, 6.75), (14.5, 15.5, 8.9), 'iron'),
        Cube('rim_left', (1.5, 4, 6.75), (2.5, 14.5, 8.9), 'iron'),
        Cube('rim_right', (13.5, 4, 6.75), (14.5, 14.5, 8.9), 'iron'),
        Cube('band_top', (2.5, 11, 8.5), (13.5, 12, 8.9), 'iron'),
        Cube('band_low', (3, 3, 8.5), (13, 4, 8.9), 'iron'),
        Cube('boss', (6, 6, 8.5), (10, 10, 9.5), 'iron_boss'),
        Cube('boss_top', (6.75, 6.75, 9.5), (9.25, 9.25, 10.25), 'iron_boss'),
    ]


MODELS = {'wooden_sword': wooden_sword, 'shield': shield}
# масштаб в слоте (display.gui): длинный меч по диагонали можно крупнее
GUI_SCALE = {'wooden_sword': 1.0, 'shield': 0.85}


# ---------------------------------------------------------------- грани, атлас, текстура

def face_size(c, d):
    (x0, y0, z0), (x1, y1, z1) = c.frm, c.to
    return {'north': (x1 - x0, y1 - y0), 'south': (x1 - x0, y1 - y0), 'east': (z1 - z0, y1 - y0),
            'west': (z1 - z0, y1 - y0), 'up': (x1 - x0, z1 - z0), 'down': (x1 - x0, z1 - z0)}[d]


def face_point(c, d, u, v):
    """Точка грани по смещению u, v (единицы от левого верхнего угла текстуры грани)."""
    (x0, y0, z0), (x1, y1, z1) = c.frm, c.to
    return {'south': (x0 + u, y1 - v, z1), 'north': (x1 - u, y1 - v, z0), 'east': (x1, y1 - v, z1 - u),
            'west': (x0, y1 - v, z0 + u), 'up': (x0 + u, y1, z0 + v), 'down': (x0 + u, y0, z1 - v)}[d]


def pack(cubes):
    """Раскладывает грани полками (сначала высокие) в наименьший атлас; ставит cube.uv, возвращает сторону."""
    for size in ATLAS_SIZES:
        if _pack(cubes, size):
            return size
    raise ValueError('грани не влезли в атлас %d' % ATLAS_SIZES[-1])


def _pack(cubes, size):
    faces = []
    for c in cubes:
        for d in DIRS:
            fw, fh = face_size(c, d)
            faces.append((max(1, math.ceil(fh * PX - 1e-6)), max(1, math.ceil(fw * PX - 1e-6)), c, d))
    faces.sort(key=lambda f: (-f[0], -f[1]))
    x = y = shelf = 0
    for h, w, c, d in faces:
        if x + w > size:
            x, y, shelf = 0, y + shelf, 0
        if y + h > size:
            return False
        c.uv[d] = (x, y, w, h)
        x += w
        shelf = max(shelf, h)
    return True


def paint(cubes, size):
    """Атлас RGBA uint8: каждый тексель грани — цвет материала в его точке модели."""
    img = np.zeros((size, size, 4), np.uint8)
    for c in cubes:
        for d in DIRS:
            x, y, w, h = c.uv[d]
            fw, fh = face_size(c, d)
            fn = MATERIALS[c.material_of(d)]
            for j in range(h):
                for i in range(w):
                    u, v = (i + 0.5) / w * fw, (j + 0.5) / h * fh
                    col = fn(Texel(*face_point(c, d, u, v), d, u, v, fw, fh))
                    img[y + j, x + i, :3] = np.clip(col, 0, 255)
                    img[y + j, x + i, 3] = 255
    return img


def build(item_id):
    cubes = MODELS[item_id]()
    return cubes, paint(cubes, pack(cubes))


def png_bytes(img):
    ok, buf = cv2.imencode('.png', cv2.cvtColor(img, cv2.COLOR_RGBA2BGRA))
    assert ok
    return buf.tobytes()


# ---------------------------------------------------------------- экспорт

def gui_rotation(item_id):
    return GUI_ROTATIONS.get(item_id, GUI_ROTATION)


def display(item_id):
    k = GUI_SCALE.get(item_id, 0.8)
    return {'gui': {'rotation': gui_rotation(item_id), 'translation': [0, 0, 0], 'scale': [k, k, k]},
            'ground': {'rotation': [0, 0, 0], 'translation': [0, 2, 0], 'scale': [0.5, 0.5, 0.5]},
            'fixed': {'rotation': [0, 0, 0], 'translation': [0, 0, 0], 'scale': [0.8, 0.8, 0.8]},
            'thirdperson_righthand': {'rotation': [0, -90, 55], 'translation': [0, 4, 0.5],
                                      'scale': [0.85, 0.85, 0.85]},
            'firstperson_righthand': {'rotation': [0, -90, 25], 'translation': [1.13, 3.2, 1.13],
                                      'scale': [0.68, 0.68, 0.68]}}


def java_model(item_id, cubes, size):
    """Java-модель предмета: то же, что Blockbench пишет экспортом «Java Block/Item»."""
    k = 16 / size
    elements = []
    for c in cubes:
        e = {'name': c.name, 'from': list(c.frm), 'to': list(c.to), 'faces': {}}
        if c.rotation:
            e['rotation'] = {'angle': c.rotation.angle, 'axis': c.rotation.axis, 'origin': list(c.rotation.origin)}
        for d in DIRS:
            x, y, w, h = c.uv[d]
            e['faces'][d] = {'uv': [x * k, y * k, (x + w) * k, (y + h) * k], 'texture': '#0'}
        elements.append(e)
    tex = f'{NS}:item/bb/{item_id}'
    return {'credit': 'Backpack Arena, tools/bb_models.py', 'texture_size': [size, size],
            'textures': {'0': tex, 'particle': tex}, 'gui_light': 'side', 'elements': elements,
            'display': display(item_id)}


def bbmodel(item_id, cubes, img):
    """Проект Blockbench (java_block): кубики, UV в px атласа, текстура внутри файла."""
    size = img.shape[0]
    ids = {}
    elements = []
    for i, c in enumerate(cubes):
        uid = str(uuid.uuid5(uuid.NAMESPACE_URL, f'{item_id}/{c.name}'))
        ids[c.name] = uid
        center = [(a + b) / 2 for a, b in zip(c.frm, c.to)]
        e = {'name': c.name, 'box_uv': False, 'rescale': False, 'locked': False, 'render_order': 'default',
             'allow_mirror_modeling': True, 'from': list(c.frm), 'to': list(c.to), 'autouv': 0, 'color': i % 8,
             'origin': list(c.rotation.origin) if c.rotation else center, 'faces': {}, 'type': 'cube',
             'uuid': uid}
        if c.rotation:
            e['rotation'] = [c.rotation.angle if c.rotation.axis == a else 0 for a in 'xyz']
        for d in DIRS:
            x, y, w, h = c.uv[d]
            e['faces'][d] = {'uv': [x, y, x + w, y + h], 'texture': 0}
        elements.append(e)
    source = 'data:image/png;base64,' + base64.b64encode(png_bytes(img)).decode()
    texture = {'path': '', 'name': f'{item_id}.png', 'folder': 'item/bb', 'namespace': NS, 'id': '0',
               'width': size, 'height': size, 'uv_width': size, 'uv_height': size, 'particle': False,
               'use_as_default': False, 'layers_enabled': False, 'sync_to_project': '', 'render_mode': 'default',
               'render_sides': 'auto', 'frame_time': 1, 'frame_order_type': 'loop', 'frame_order': '',
               'frame_interpolate': False, 'visible': True, 'internal': True, 'saved': True,
               'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, f'{item_id}/texture')), 'relative_path': '',
               'source': source}
    group = {'name': item_id, 'origin': [8, 8, 8], 'color': 0, 'export': True, 'mirror_uv': False,
             'isOpen': True, 'locked': False, 'visibility': True, 'autouv': 0,
             'uuid': str(uuid.uuid5(uuid.NAMESPACE_URL, f'{item_id}/group')), 'children': list(ids.values())}
    return {'meta': {'format_version': '4.10', 'model_format': 'java_block', 'box_uv': False},
            'name': item_id, 'parent': '', 'ambientocclusion': True, 'front_gui_light': False,
            'visible_box': [1, 1, 0], 'variable_placeholders': '', 'variable_placeholder_buttons': [],
            'timeline_setups': [], 'unhandled_root_fields': {},
            'resolution': {'width': size, 'height': size}, 'elements': elements, 'outliner': [group],
            'textures': [texture], 'display': display(item_id)}


def write(item_id, design_dir, out_dir):
    """Пишет .bbmodel в design_dir, Java-модель и текстуру — в out_dir/pack (как лягут в ресурс-пак)."""
    cubes, img = build(item_id)
    design_dir.mkdir(parents=True, exist_ok=True)
    (design_dir / f'{item_id}.bbmodel').write_text(json.dumps(bbmodel(item_id, cubes, img), ensure_ascii=False,
                                                              indent=1), encoding='utf-8')
    pack_dir = out_dir / 'pack' / 'assets' / NS
    (pack_dir / 'models/item/bb').mkdir(parents=True, exist_ok=True)
    (pack_dir / 'textures/item/bb').mkdir(parents=True, exist_ok=True)
    (pack_dir / 'models/item/bb' / f'{item_id}.json').write_text(json.dumps(java_model(item_id, cubes, img.shape[0]), indent=1),
                                                                  encoding='utf-8')
    (pack_dir / 'textures/item/bb' / f'{item_id}.png').write_bytes(png_bytes(img))
    return cubes, img
