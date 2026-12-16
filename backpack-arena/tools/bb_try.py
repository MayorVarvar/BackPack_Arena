# -*- coding: utf-8 -*-
"""Проба Blockbench + Vulkan: python tools/bb_try.py [id,id] [--install]

Для каждой модели tools/bb_models.py пишет design/blockbench/<id>.bbmodel, Java-модель и текстуру в
build/bb-preview/pack/ (как лягут в ресурс-пак) и сравнение build/bb-preview/compare.png: нынешняя иконка,
значок из кубиков через Vulkan, вид 3D-модели в слоте (приближение) и сама текстура.

--install кладёт предметы в resourcepack/: в одной клетке (магазин, хранилище, коллекция, подсказки) —
настоящая 3D-модель models/item/bb/<id>.json, которую рисует сам Minecraft; значок textures/item/<id>.png и
большие картинки для рюкзака — Vulkan-рендер той же модели. Вернуть прежние объёмные иконки:
python tools/item_icons.py resourcepack build/item_sheet.png wooden_sword,shield
"""
import json
import shutil
import sys
from pathlib import Path

import cv2
import numpy as np
import yaml

sys.path.insert(0, str(Path(__file__).parent))
import bb_models as bb  # noqa: E402
import bb_render  # noqa: E402
import item_icons as ii  # noqa: E402
import item_render as ir  # noqa: E402

ROOT = Path(__file__).parent.parent
PACK = ROOT / 'resourcepack/assets' / bb.NS
ITEM = PACK / 'textures/item'
OUT = ROOT / 'build/bb-preview'
CELL = 192                                # клетка сравнения, px
BG = np.array([30, 46, 66], np.float64)   # BGR: тёмная кожа экранов


def on_bg(rgba):
    big = cv2.resize(rgba, (CELL, CELL), interpolation=cv2.INTER_NEAREST).astype(np.float64)
    a = big[..., 3:4] / 255
    return (BG * (1 - a) + big[..., 2::-1] * a).astype(np.uint8)


def install(item_id, spec, cubes, img):
    """Значок и картинки рюкзака — Vulkan-рендер; одна клетка — 3D-модель (fallback в items/<id>.json)."""
    art = {'icon': bb_render.picture(cubes, img, item_id, ii.ICON, ii.ICON, ii.UNIT, margin=ii.ICON_MARGIN),
           'big': {}}
    w, h = ii.footprint(spec.get('shape') or ['X'])
    tilt = spec.get('category') == 'WEAPON'
    inner_w, inner_h = 18 * w - 2 * ii.BIG_MARGIN, 18 * h - 2 * ii.BIG_MARGIN
    roll0 = bb_render.best_roll(cubes, img, item_id, inner_w, inner_h, (0, -45, -90, 45) if tilt else (0,))
    for r in range(1 if (w, h) == (1, 1) else 4):
        fw, fh = (w, h) if r % 2 == 0 else (h, w)
        pic = bb_render.picture(cubes, img, item_id, ii.CELL * fw, ii.CELL * fh, ii.UNIT, roll0 - 90 * r,
                                ii.BIG_MARGIN)
        art['big'][r] = (ir._shadow(pic, ii.UNIT), (fw, fh))
    ii.write_item(PACK, item_id, art)
    src = OUT / 'pack/assets' / bb.NS
    for sub, ext in (('models/item/bb', 'json'), ('textures/item/bb', 'png')):
        (PACK / sub).mkdir(parents=True, exist_ok=True)
        shutil.copy(src / sub / f'{item_id}.{ext}', PACK / sub / f'{item_id}.{ext}')
    path = PACK / 'items' / f'{item_id}.json'
    data = json.loads(path.read_text(encoding='utf-8'))
    data['model']['models'][-1]['fallback'] = ii.ref(f'bb/{item_id}')
    ii.write_json(path, data)
    return art


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    ids = args[0].split(',') if args else list(bb.MODELS)
    items = yaml.safe_load((ROOT / 'src/main/resources/items.yml').read_text(encoding='utf-8'))['items']
    rows = []
    for item_id in ids:
        cubes, img = bb.write(item_id, ROOT / 'design/blockbench', OUT)
        now = cv2.cvtColor(cv2.imread(str(ITEM / f'{item_id}.png'), cv2.IMREAD_UNCHANGED), cv2.COLOR_BGRA2RGBA)
        icon = bb_render.icon(cubes, img, item_id)
        slot = bb_render.slot(cubes, img, item_id)
        cv2.imwrite(str(OUT / f'{item_id}_icon.png'), cv2.cvtColor(icon, cv2.COLOR_RGBA2BGRA))
        cv2.imwrite(str(OUT / f'{item_id}_slot.png'), cv2.cvtColor(slot, cv2.COLOR_RGBA2BGRA))
        sep = np.full((CELL, 10, 3), 24, np.uint8)
        row = [on_bg(now), sep, on_bg(icon), sep, on_bg(slot), sep, on_bg(img)]
        if '--install' in sys.argv:
            art = install(item_id, items[item_id], cubes, img)
            r0 = bb_render.to_rgba8(art['big'][0][0])
            side = cv2.resize(r0, (r0.shape[1] * CELL // r0.shape[0], CELL), interpolation=cv2.INTER_AREA)
            a = side[..., 3:4] / 255
            row += [sep, (BG * (1 - a) + side[..., 2::-1] * a).astype(np.uint8)]
        rows.append(np.hstack(row))
        print(item_id, 'кубиков', len(cubes))
    width = max(r.shape[1] for r in rows)
    rows = [np.hstack([r, np.full((r.shape[0], width - r.shape[1], 3), 24, np.uint8)]) for r in rows]
    sheet = np.vstack([np.vstack([r, np.full((10, width, 3), 24, np.uint8)]) for r in rows])
    cv2.imwrite(str(OUT / 'compare.png'), sheet)


if __name__ == '__main__':
    main()
