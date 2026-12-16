# -*- coding: utf-8 -*-
"""Объёмные значки реликвий: python tools/relic_icons.py resourcepack [лист.png] [id,id,...]

Для каждой реликвии из relics.yml (модели — tools/relic_models.py, рендер — tools/item_render.py) пишет,
как у предметов (tools/item_icons.py): textures/item/relic_<id>.png 64x64, models/item/relic_<id>.json и
items/relic_<id>.json. Плагин сам ставит значок реликвии, у которой в паке есть текстура relic_<id>.
Лист — все значки сеткой на тёмной коже, в 2 раза крупнее, по порядку relics.yml.
"""
import sys
import time
from pathlib import Path

import cv2
import numpy as np
import yaml

sys.path.insert(0, str(Path(__file__).parent))
import item_icons as ii  # noqa: E402
import item_render as ir  # noqa: E402
import relic_models  # noqa: E402

COLUMNS = 6
SHEET_SCALE = 2
SHEET_BG = (34, 52, 74)                     # BGR: тёмная кожа экранов матча


def render(relic_id):
    mesh = ir.Mesh(relic_models.RELICS[relic_id]())
    rolls = (0, -45) if relic_id in relic_models.TILTED else (0,)
    return ir.render(mesh, ii.ICON, ii.ICON, ii.UNIT, ii.best_roll(mesh, 1, 1, rolls), ii.ICON_MARGIN)


def sheet(path, icons):
    n = ii.ICON * SHEET_SCALE
    pad = 8
    rows = (len(icons) + COLUMNS - 1) // COLUMNS
    out = np.zeros((rows * (n + pad) + pad, COLUMNS * (n + pad) + pad, 3), np.float32)
    out[:] = (24, 24, 24)
    for i, img in enumerate(icons):
        x, y = pad + (i % COLUMNS) * (n + pad), pad + (i // COLUMNS) * (n + pad)
        big = cv2.resize(ir.to_rgba8(img), (n, n), interpolation=cv2.INTER_NEAREST).astype(np.float32)
        a = big[..., 3:4] / 255
        rgb = big[..., 2::-1]                                   # RGBA → BGR
        out[y:y + n, x:x + n] = np.array(SHEET_BG, np.float32) * (1 - a) + rgb * a
    path.parent.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(path), out.astype(np.uint8))


def main():
    pack = Path(sys.argv[1]) / 'assets' / ii.NS
    sheet_path = Path(sys.argv[2]) if len(sys.argv) > 2 and sys.argv[2] else None
    only = set(sys.argv[3].split(',')) if len(sys.argv) > 3 else None
    relics = yaml.safe_load((Path(__file__).parent.parent / 'src/main/resources/relics.yml')
                            .read_text(encoding='utf-8'))['relics']
    missing = [r for r in relics if r not in relic_models.RELICS]
    if missing:
        raise SystemExit('нет модели у реликвий: ' + ', '.join(missing))
    t0 = time.time()
    icons = []
    for relic_id in relics:
        if only and relic_id not in only:
            continue
        img = render(relic_id)
        ii.write_item(pack, 'relic_' + relic_id, {'icon': img, 'big': {}})
        icons.append(img)
    if sheet_path:
        sheet(sheet_path, icons)
    print('реликвий: %d, %.0f с' % (len(icons), time.time() - t0))


if __name__ == '__main__':
    main()
