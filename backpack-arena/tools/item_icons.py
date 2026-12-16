# -*- coding: utf-8 -*-
"""Иконки предметов, клетки сумок и ценники для ресурс-пака: python tools/item_icons.py resourcepack [лист.png]

Для каждого предмета из items.yml (модели — tools/item_models.py, рендер — tools/item_render.py):

  textures/item/<id>.png           иконка 64x64 (слот 16 px интерфейса): магазин, хранилище, хотбар;
  textures/item/big/<id>_r<n>.png  картинка во всю форму предмета в рюкзаке, n — поворот (по часовой);
                                   72 px на клетку 18 px, с мягкой тенью; у предмета в одну клетку — одна;
  models/item/big/<id>_r<n>.json   плоская модель: картинка от правой нижней клетки вверх-влево
                                   (клиент рисует слоты по порядку — остальные клетки уже нарисованы);
  models/item/big/<id>_c<n>.json   та же картинка на курсоре: под мышью левая верхняя клетка формы;
  items/<id>.json                  составная модель: части клетки сумки + картинка по custom_model_data
                                   (strings[1]: r<n>, c<n>, none), без данных — обычная иконка.

Клетка сумки (plugin/gui/CellLook.java): кожа strings[0] = «цвет_узор», кант flags[0..3] (сверху, справа,
снизу, слева), заклёпки во внешних углах, звезда flags[4], подсветка strings[2] (ok, bad, star). Те же части
у items/bag_slot.json — клетки без предмета. Ценники магазина price_<редкость>[_sale|_lock] — монеты,
число (цену) клиент пишет поверх монеты.
"""
import json
import sys
import time
from pathlib import Path

import numpy as np
import yaml

sys.path.insert(0, str(Path(__file__).parent))
import gui_art  # noqa: E402
import item_models  # noqa: E402
import item_render as ir  # noqa: E402

NS = 'backpackarena'
ICON = 64                   # иконка: 16 px интерфейса × 4
CELL = 72                   # клетка рюкзака: 18 px интерфейса × 4
UNIT = 4                    # px текстуры на px интерфейса
BIG_MARGIN = 2.0            # поле картинки в рюкзаке от края формы, px интерфейса
ICON_MARGIN = 0.7
EMPTY = {'type': 'minecraft:empty'}

# кожа сумок по цвету мешочка (CellLook.leather): WHITE_BUNDLE → white, BUNDLE → leather
LEATHERS = {'white': '#a89a80', 'orange': '#a8602a', 'leather': '#7b4a2a', 'light_gray': '#68707a',
            'green': '#3f6b3a', 'brown': '#5e3c22', 'red': '#8e3a2e', 'yellow': '#a8862a'}
PATTERNS = 4                # CellLook.PATTERNS
RARITY = {'common': '#d7dbe0', 'rare': '#5aa9ff', 'epic': '#c07bff', 'legendary': '#ffb43a',
          'mythic': '#ff6b6b', 'unique': '#ffe45c'}


def ref(key):
    return {'type': 'minecraft:model', 'model': NS + ':item/' + key}


def cmd_select(index, cases, fallback):
    return {'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': index,
            'cases': [{'when': w, 'model': m} for w, m in cases], 'fallback': fallback}


def cmd_flag(index, on_true):
    return {'type': 'minecraft:condition', 'property': 'minecraft:custom_model_data', 'index': index,
            'on_true': on_true, 'on_false': EMPTY}


def bag_parts():
    """Части клетки сумки по custom_model_data (порядок = порядок рисования, глубина растёт)."""
    parts = [cmd_select(0, [('%s_%d' % (c, v), ref('bag/leather_%s_%d' % (c, v)))
                            for c in LEATHERS for v in range(PATTERNS)], EMPTY)]
    for i, side in enumerate(('top', 'right', 'bottom', 'left')):
        parts.append(cmd_flag(i, ref('bag/rim_' + side)))
    for corner, (a, b) in (('tl', (0, 3)), ('tr', (0, 1)), ('br', (2, 1)), ('bl', (2, 3))):
        parts.append(cmd_flag(a, cmd_flag(b, ref('bag/rivet_' + corner))))
    parts.append(cmd_flag(4, ref('bag/star')))
    parts.append(cmd_select(2, [(h, ref('bag/hint_' + h)) for h in ('ok', 'bad', 'star')], EMPTY))
    return parts


# ---------------------------------------------------------------- модели

def flat(texture, z, scale, translation=(0, 0, 0), half=(8, 8)):
    """Плоский квадрат с текстурой в плоскости z (единицы модели), без теней, свет «спереди»."""
    hx, hy = half
    return {
        'textures': {'t': NS + ':item/' + texture, 'particle': NS + ':item/' + texture},
        'elements': [{'from': [8 - hx, 8 - hy, z], 'to': [8 + hx, 8 + hy, z], 'shade': False,
                      'faces': {'south': {'uv': [0, 0, 16, 16], 'texture': '#t'}}}],
        'gui_light': 'front',
        'display': {'gui': {'rotation': [0, 0, 0], 'translation': list(translation), 'scale': [scale] * 3}},
    }


def generated(texture, scale=1.0, translation=(0, 0, 0)):
    model = {'parent': 'minecraft:item/generated', 'textures': {'layer0': NS + ':item/' + texture}}
    if scale != 1.0 or any(translation):
        model['display'] = {'gui': {'rotation': [0, 0, 0], 'translation': list(translation), 'scale': [scale] * 3}}
    return model


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=1, ensure_ascii=False) + '\n', encoding='utf-8')


def write_png(path, img):
    path.parent.mkdir(parents=True, exist_ok=True)
    gui_art.write_png(path, img if img.dtype == np.uint8 else ir.to_rgba8(img))


# ---------------------------------------------------------------- картинки предметов

def footprint(rows):
    """Ширина и высота формы в клетках (звёзды * не занимают клеток)."""
    cells = [(x, y) for y, row in enumerate(rows) for x, ch in enumerate(row) if ch in 'Xx']
    xs, ys = [c[0] for c in cells], [c[1] for c in cells]
    return max(xs) - min(xs) + 1, max(ys) - min(ys) + 1


def best_roll(mesh, w, h, rolls):
    """Наклон, при котором модель крупнее в рамке w × h; прямой (первый) — если выигрыш меньше 12 %."""
    scores = [(ir.fit(mesh, r, w, h), r) for r in rolls]
    base = scores[0]
    best = max(scores)
    return best[1] if best[0] > base[0] * 1.12 else base[1]


def item_art(item_id, rows, bag, tilt):
    """Иконка и картинки для рюкзака: {'icon': img, 'big': {r: (img, (W, H))}}. tilt — можно класть
    по диагонали (оружие): так длинный предмет крупнее в квадратном слоте."""
    mesh = ir.Mesh(item_models.ITEMS[item_id]())
    rolls = (0, -45) if tilt else (0,)
    out = {'icon': ir.render(mesh, ICON, ICON, UNIT, best_roll(mesh, 1, 1, rolls), ICON_MARGIN), 'big': {}}
    if bag:
        return out
    w, h = footprint(rows)
    inner_w, inner_h = 18 * w - 2 * BIG_MARGIN, 18 * h - 2 * BIG_MARGIN
    roll0 = best_roll(mesh, inner_w, inner_h, (0, -45, -90, 45) if tilt else (0,))
    for r in range(1 if (w, h) == (1, 1) else 4):
        fw, fh = (w, h) if r % 2 == 0 else (h, w)
        img = ir.render(mesh, CELL * fw, CELL * fh, UNIT, roll0 - 90 * r, BIG_MARGIN, shadow=True)
        out['big'][r] = (img, (fw, fh))
    return out


def write_item(pack, item_id, art):
    write_png(pack / 'textures/item' / (item_id + '.png'), art['icon'])
    # Иконка в меню занимает 14 px внутри клетки шириной 18 px.
    write_json(pack / 'models/item' / (item_id + '.json'), generated(item_id, 14 / 16))
    if not art['big']:
        write_json(pack / 'items' / (item_id + '.json'), {'model': ref(item_id)})
        return
    cases = [('none', EMPTY)]
    for r, (img, (fw, fh)) in art['big'].items():
        key = 'big/%s_r%d' % (item_id, r)
        write_png(pack / 'textures/item' / (key + '.png'), img)
        half = (4.5 * fw, 4.5 * fh)           # при масштабе 2: 9 px интерфейса на половину клетки
        write_json(pack / 'models/item' / (key + '.json'),
                   flat(key, 8.25, 2.0, (-9 * (fw - 1), 9 * (fh - 1), 0), half))
        write_json(pack / 'models/item' / ('big/%s_c%d.json' % (item_id, r)),
                   flat(key, 8.25, 2.0, (9 * (fw - 1), -9 * (fh - 1), 0), half))
        cases.append(('r%d' % r, ref(key)))
        cases.append(('c%d' % r, ref('big/%s_c%d' % (item_id, r))))
    write_json(pack / 'items' / (item_id + '.json'),
               {'model': {'type': 'minecraft:composite', 'models': bag_parts() + [cmd_select(1, cases, ref(item_id))]}})


# ---------------------------------------------------------------- клетки сумок

def leather_cell(color, variant):
    """Кожа клетки 72x72: пятна и зерно, тёмный шов по краю, прострочка квадратом."""
    rng = np.random.default_rng(1000 + variant * 17 + sum(map(ord, color)))
    base = gui_art.hexc(color)
    t = gui_art.leather(CELL, CELL, rng, base, mottle=0.32, grain=0.12)
    t[0, :] *= 0.8
    t[:, 0] *= 0.8
    t[-1, :] *= 0.85
    t[:, -1] *= 0.85
    thread = np.clip(base * 1.9 + 0.25, 0, 1)
    ins, per, dash = 9, 6, 4
    for i in range(ins, CELL - ins):
        on = (i - ins) % per < dash
        for yy, xx in ((ins, i), (CELL - ins - 1, i), (i, ins), (i, CELL - ins - 1)):
            if on:
                t[yy, xx] = thread
                t[min(CELL - 1, yy + 1), xx] *= 0.6
            else:
                t[yy, xx] *= 0.72
    return np.concatenate([np.clip(t, 0, 1), np.ones((CELL, CELL, 1))], -1)


def rim(side):
    """Кант внешнего края: тёмная полоса 4 px и светлая черта за ней (нижний и правый темнее)."""
    img = np.zeros((CELL, CELL, 4))
    for i, k in enumerate((0.45, 0.55, 0.65, 0.75)):
        dark = 1 - k * (0.9 if side in ('bottom', 'right') else 1)
        line = {'top': (slice(i, i + 1), slice(None)), 'bottom': (slice(CELL - 1 - i, CELL - i), slice(None)),
                'left': (slice(None), slice(i, i + 1)), 'right': (slice(None), slice(CELL - 1 - i, CELL - i))}[side]
        img[line] = (0, 0, 0, dark)
    i = 4
    line = {'top': (slice(i, i + 1), slice(4, CELL - 4)), 'bottom': (slice(CELL - 1 - i, CELL - i), slice(4, CELL - 4)),
            'left': (slice(4, CELL - 4), slice(i, i + 1)), 'right': (slice(4, CELL - 4), slice(CELL - 1 - i, CELL - i))}[side]
    img[line] = (1, 0.95, 0.85, 0.16)
    return img


def rivet(corner):
    """Латунная заклёпка во внешнем углу."""
    img = np.zeros((CELL, CELL, 4))
    cx = 9.0 if corner[1] == 'l' else CELL - 9.0
    cy = 9.0 if corner[0] == 't' else CELL - 9.0
    rad = 4.5
    light, base, dark = gui_art.hexc('#fff0b0'), gui_art.hexc('#c9a24a'), gui_art.hexc('#5a3f15')
    ys, xs = np.mgrid[0:CELL, 0:CELL]
    dx, dy = xs + 0.5 - cx, ys + 0.5 - cy
    d = np.sqrt(dx * dx + dy * dy)
    sd = np.sqrt((dx - 0.8) ** 2 + (dy - 1.3) ** 2)
    shadow = np.clip(rad + 1.2 - sd, 0, 1) * 0.55
    img[..., 3] = shadow
    lit = np.clip((-dx * 0.55 - dy * 0.65) / rad * 0.5 + 0.55, 0, 1)
    col = dark[None, None, :] + (light - dark)[None, None, :] * lit[..., None]
    col = np.where((d > rad - 1)[..., None], col * 0.7, col)
    a = np.clip(rad + 0.5 - d, 0, 1)
    img[..., :3] = col * a[..., None]
    img[..., 3] = a + shadow * (1 - a)
    img[..., :3] = np.where(img[..., 3:4] > 0, img[..., :3] / np.maximum(img[..., 3:4], 1e-9), 0)
    return img


def star_shape(cx, cy, ro, ri, size=CELL, ss=4):
    """Покрытие пятиконечной звезды (0..1) на сетке size x size."""
    n = size * ss
    ys, xs = (np.mgrid[0:n, 0:n] + 0.5) / ss
    pts = []
    for i in range(10):
        ang = -np.pi / 2 + i * np.pi / 5
        rr = ro if i % 2 == 0 else ri
        pts.append((cx + rr * np.cos(ang), cy + rr * np.sin(ang)))
    inside = ir.polygon(np.array(pts), xs, ys).astype(float)
    return inside.reshape(size, ss, size, ss).mean((1, 3))


def star_overlay():
    """Золотая звезда с тёмной обводкой посреди клетки."""
    img = np.zeros((CELL, CELL, 4))
    outer = star_shape(36, 37, 22, 10)
    inner = star_shape(36, 37, 19, 8.3)
    ys = np.arange(CELL)[:, None] / CELL
    gold = gui_art.hexc('#ffd84a')
    shade = np.clip(1.18 - ys * 0.55, 0.6, 1.2)
    img[..., :3] = (0.12, 0.08, 0.02)
    img[..., 3] = outer * 0.75
    col = np.clip(gold[None, None, :] * shade[..., None], 0, 1)
    img[..., :3] = img[..., :3] * (1 - inner[..., None]) + col * inner[..., None]
    img[..., 3] = img[..., 3] * (1 - inner) + inner
    return img


def hint(kind):
    """Подсветка клетки следа формы: зелёная — свободно, красная — мешает, жёлтая — звезда."""
    color = {'ok': '#62e062', 'bad': '#f04848', 'star': '#ffd84a'}[kind]
    img = np.zeros((CELL, CELL, 4))
    img[..., :3] = gui_art.hexc(color)
    img[2:-2, 2:-2, 3] = 0.34
    for i in range(2, 6):
        img[i, 2:-2, 3] = img[-1 - i, 2:-2, 3] = img[2:-2, i, 3] = img[2:-2, -1 - i, 3] = 0.8
    return img


def write_bag(pack):
    z = {'leather': 8.0, 'rim': 8.0 + 0.1 / 1.125, 'rivet': 8.0 + 0.2 / 1.125, 'star': 8.0 + 0.3 / 1.125,
         'hint': 8.0 + 0.4 / 1.125}
    parts = []
    for color, hexcol in LEATHERS.items():
        for v in range(PATTERNS):
            parts.append(('bag/leather_%s_%d' % (color, v), leather_cell(hexcol, v), z['leather']))
    for side in ('top', 'right', 'bottom', 'left'):
        parts.append(('bag/rim_' + side, rim(side), z['rim']))
    for corner in ('tl', 'tr', 'br', 'bl'):
        parts.append(('bag/rivet_' + corner, rivet(corner), z['rivet']))
    parts.append(('bag/star', star_overlay(), z['star']))
    for kind in ('ok', 'bad', 'star'):
        parts.append(('bag/hint_' + kind, hint(kind), z['hint']))
    for key, img, depth in parts:
        write_png(pack / 'textures/item' / (key + '.png'), img)
        write_json(pack / 'models/item' / (key + '.json'), flat(key, depth, 1.125))
    write_json(pack / 'items/bag_slot.json', {'model': {'type': 'minecraft:composite', 'models': bag_parts()}})
    return {key: img for key, img, _ in parts}


# ---------------------------------------------------------------- ценники

def coin(rarity, mark):
    """Монета-ценник 80x80 (20 px интерфейса от левого верха слота): число цены клиент пишет справа
    внизу — монета под ним. Без мягкой тени: полупрозрачное у предметов смешивается не с фоном меню."""
    s, ss = 80, 4
    n = s * ss
    ys, xs = (np.mgrid[0:n, 0:n] + 0.5) / ss
    cx, cy, r = 45.0, 50.0, 26.4
    dx, dy = xs - cx, ys - cy
    d = np.sqrt(dx * dx + dy * dy)
    ring = gui_art.hexc(RARITY[rarity])
    light, base, dark = gui_art.hexc('#fff3b8'), gui_art.hexc('#e0b040'), gui_art.hexc('#7a5212')
    lit = np.clip((-dx * 0.5 - dy * 0.7) / r * 0.5 + 0.55, 0, 1)[..., None]
    col = dark + (light - dark) * lit
    col = np.where((d < r - 6.5)[..., None], base * (0.85 + 0.25 * lit), col)
    col = np.where(((d >= r - 6.5) & (d < r - 5))[..., None], dark * 1.1, col)
    col = np.where((d >= r - 3.2)[..., None], ring * (0.7 + 0.5 * lit), col)
    col = np.where((d >= r - 1.2)[..., None], np.array([0.1, 0.07, 0.03]), col)
    a = (d <= r).astype(float)
    if mark == 'lock':
        body = (np.abs(xs - 15) <= 8) & (ys >= 15) & (ys <= 29)
        shackle = (np.abs(np.sqrt((xs - 15) ** 2 + (ys - 15) ** 2) - 5.5) <= 1.7) & (ys <= 15)
        hole = (np.abs(xs - 15) <= 1.5) & (ys >= 19) & (ys <= 25)
        col, a = outlined(col, a, body | shackle, np.where(shackle[..., None], gui_art.hexc('#d8dee6'),
                                                           gui_art.hexc('#f2c14e')))
        col = np.where(hole[..., None], np.array([0.1, 0.06, 0.03]), col)
    elif mark == 'sale':
        arrow = ((ys >= 10) & (ys <= 27) & (np.abs(xs - 15) <= (27 - ys) * 0.6)) |                 ((np.abs(xs - 15) <= 3.2) & (ys >= 2) & (ys <= 11))
        col, a = outlined(col, a, arrow, gui_art.hexc('#ff4d4d'))
    img = np.concatenate([col * a[..., None], a[..., None]], -1).reshape(s, ss, s, ss, 4).mean((1, 3))
    out = np.zeros_like(img)
    out[..., 3] = img[..., 3]
    out[..., :3] = np.where(img[..., 3:4] > 0, img[..., :3] / np.maximum(img[..., 3:4], 1e-9), 0)
    return out


def outlined(col, a, mask, color):
    """Значок поверх монеты с тёмной обводкой (маска на сетке ×4)."""
    grow = mask.copy()
    for k in range(1, 6):
        grow |= np.roll(mask, k, 0) | np.roll(mask, -k, 0) | np.roll(mask, k, 1) | np.roll(mask, -k, 1)
    col = np.where(grow[..., None], np.array([0.1, 0.06, 0.03]), col)
    col = np.where(mask[..., None], color, col)
    return col, np.maximum(a, grow.astype(float))


def write_prices(pack):
    coins = {}
    for rarity in RARITY:
        for mark in ('', 'sale', 'lock'):
            key = 'price_' + rarity + ('_' + mark if mark else '')
            img = coin(rarity, mark)
            coins[key] = img
            write_png(pack / 'textures/item' / (key + '.png'), img)
            write_json(pack / 'models/item' / (key + '.json'), generated(key, 1.25, (2, -2, 0)))
            write_json(pack / 'items' / (key + '.json'), {'model': ref(key)})
            for old in ('_l', '_w2', '_l_w2', '_c'):
                for folder, ext in (('items', '.json'), ('models/item', '.json'), ('textures/item', '.png')):
                    (pack / folder / (key + old + ext)).unlink(missing_ok=True)
    return coins


def remove_old_cells(pack):
    """Клетки сумок прежнего вида (cell_bag_<i>, cell_star_<i>) больше не используются."""
    for prefix in ('cell_bag_', 'cell_star_'):
        for folder in ('items', 'models/item', 'textures/item'):
            for f in (pack / folder).glob(prefix + '*'):
                f.unlink()


# ---------------------------------------------------------------- лист на проверку

def over(dst, src, x, y):
    """src (h, w, 4) поверх dst (H, W, 3) в точке (x, y)."""
    h, w = src.shape[:2]
    sub = dst[y:y + h, x:x + w]
    a = src[..., 3:4]
    sub[...] = sub * (1 - a) + src[..., :3] * a


def backpack_example(parts, arts):
    """Кусок рюкзака 9x4 клеток, собранный из настоящих текстур так, как его рисует клиент."""
    s = CELL
    img = np.zeros((4 * s, 9 * s, 3))
    img[...] = gui_art.hexc('#5a4630')
    bags = [('red', [(c, r) for c in range(3) for r in range(3)]),
            ('brown', [(c, r) for c in range(3, 6) for r in range(2)]),
            ('leather', [(c, r) for c in range(6, 8) for r in range(2)]),
            ('yellow', [(c, 2) for c in range(3, 6)]),
            ('light_gray', [(c, 3) for c in range(0, 4)]),
            ('green', [(8, 0), (8, 1), (8, 2), (7, 2)])]
    stars = {(5, 2), (6, 2)}
    for color, cells in bags:
        cellset = set(cells)
        for c, r in cells:
            x, y = c * s, r * s
            over(img, parts['bag/leather_%s_%d' % (color, (c + 2 * r) % PATTERNS)], x, y)
            edges = [(c, r - 1) not in cellset, (c + 1, r) not in cellset, (c, r + 1) not in cellset,
                     (c - 1, r) not in cellset]
            for i, side in enumerate(('top', 'right', 'bottom', 'left')):
                if edges[i]:
                    over(img, parts['bag/rim_' + side], x, y)
            for corner, (a, b) in (('tl', (0, 3)), ('tr', (0, 1)), ('br', (2, 1)), ('bl', (2, 3))):
                if edges[a] and edges[b]:
                    over(img, parts['bag/rivet_' + corner], x, y)
            if (c, r) in stars:
                over(img, parts['bag/star'], x, y)
    items = [('iron_sword', 0, 0, 0), ('shield', 1, 0, 0), ('apple', 1, 2, 0), ('healing_potion', 2, 2, 0),
             ('crossbow', 3, 0, 0), ('bee', 5, 0, 0), ('gold_ingot', 4, 1, 0), ('wooden_sword', 6, 0, 0),
             ('diamond', 7, 0, 0), ('frost_crystal', 4, 2, 0), ('bow', 7, 1, 0), ('stone_axe', 8, 0, 0),
             ('iron_glaive', 0, 3, 1), ('cooked_rabbit', 3, 3, 0)]
    for item_id, c, r, rot in items:
        if item_id in arts and arts[item_id]['big']:
            pic, _ = arts[item_id]['big'][rot if rot in arts[item_id]['big'] else 0]
            over(img, pic, c * s, r * s)
    over(img, parts['bag/hint_bad'], 5 * s, 2 * s)
    return img


def sheet(path, items, arts, names, parts, coins):
    """Все иконки на одном листе (иконка вдвое крупнее, под ней название), ниже — кусок рюкзака и ценники."""
    cols, tile_w, tile_h = 10, 150, 184
    rows_n = (len(items) + cols - 1) // cols
    example = backpack_example(parts, arts)
    width = cols * tile_w + 20
    height = rows_n * tile_h + 40 + example.shape[0] + 40
    canvas = gui_art.Canvas(width, height, 1)
    canvas.img[...] = gui_art.hexc('#2b1d12')
    img = canvas.img
    cream = gui_art.hexc('#f6e7c4')
    for i, item_id in enumerate(items):
        x0, y0 = 10 + (i % cols) * tile_w, 15 + (i // cols) * tile_h
        img[y0:y0 + 140, x0 + 5:x0 + 145] = gui_art.hexc('#3d2a1a')
        icon = arts[item_id]['icon']
        over(img, np.repeat(np.repeat(icon, 2, 0), 2, 1), x0 + 11, y0 + 6)
        name = names[item_id]
        words = name.replace('-', '- ').split(' ')
        lines = [name]
        if gui_art.text_width(name) * 2 > 144 and len(words) > 1:
            cut = min(range(1, len(words)), key=lambda k: max(gui_art.text_width(' '.join(words[:k])),
                                                             gui_art.text_width(' '.join(words[k:]))))
            lines = [' '.join(words[:cut]).replace('- ', '-'), ' '.join(words[cut:]).replace('- ', '-')]
        scale = 2 if all(gui_art.text_width(line) * 2 <= 144 for line in lines) else 1
        for k, line in enumerate(lines):
            canvas.text(x0 + 75, y0 + 145 + k * (8 * scale + 2), line, cream, center=True, scale=scale)
    y0 = rows_n * tile_h + 40
    img[y0:y0 + example.shape[0], 10:10 + example.shape[1]] = example
    x = 10 + example.shape[1] + 30
    for k, (key, coin_img) in enumerate(coins.items()):
        cx, cy = x + (k % 6) * 92, y0 + (k // 6) * 96
        img[cy:cy + 88, cx:cx + 88] = gui_art.hexc('#7a5230')
        over(img, coin_img, cx + 4, cy + 4)
        canvas.text(cx + 4 + 68 - gui_art.text_width('12') * 4, cy + 4 + 36, '12', (1, 1, 1),
                    shadow=(0.25, 0.25, 0.25), scale=4)
    write_png(path, np.concatenate([np.clip(img, 0, 1), np.ones(img.shape[:2] + (1,))], -1))


def main():
    root = Path(sys.argv[1])
    pack = root / 'assets' / NS
    sheet_path = Path(sys.argv[2]) if len(sys.argv) > 2 else None
    content = yaml.safe_load((Path(__file__).parent.parent / 'src/main/resources/items.yml').read_text(encoding='utf-8'))
    items = content['items']
    only = set(sys.argv[3].split(',')) if len(sys.argv) > 3 else None
    t0 = time.time()
    remove_old_cells(pack)
    parts = write_bag(pack)
    coins = write_prices(pack)
    arts = {}
    for n, (item_id, spec) in enumerate(items.items()):
        if only and item_id not in only:
            continue
        tilt = spec.get('category') == 'WEAPON' or item_id in item_models.TILTED
        art = item_art(item_id, spec.get('shape') or ['X'], spec.get('category') == 'BAG', tilt)
        write_item(pack, item_id, art)
        arts[item_id] = art
        if n % 20 == 19:
            print('  %d/%d, %.0f с' % (n + 1, len(items), time.time() - t0), flush=True)
    if sheet_path:
        sheet(sheet_path, list(arts), arts, {k: v['name'] for k, v in items.items()}, parts, coins)
    print('предметов: %d, %.0f с' % (len(arts), time.time() - t0))


if __name__ == '__main__':
    main()
