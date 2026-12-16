"""Экран рюкзака по картинке-примеру: фон, шрифты живых данных и раскладка для плагина.

Фон (build/reference_screen/backpack_bg_r4*.png из compose_bg.py) режется на глифы шрифта
backpackarena:screen_backpack. Атлас шрифта клиента — 256x256, поэтому плитки не больше:
  * полоса неба — холст y 0..82 при 3 текселях на px GUI (плитки 192x246, height 82);
  * основные ряды — y 47..360 по 60 px GUI при 4 текселях (плитки 256x240, последний ряд 13 px).
Глиф поднимается над строкой заголовка не выше чем на height − 7 (ascent ≤ height), поэтому
верх экрана (75 px над заголовком) закрывает высокая полоса неба, а чёткие ряды ложатся поверх.

Живые данные — растровые шрифты из Play (SIL OFL, tools/fonts/play): лист букв рисует
FontSheets.java, у каждой строки экрана свой шрифт с нужным ascent. Ширины букв считаются так же,
как в клиенте: до последнего непрозрачного столбца, (int)(0.5 + ширина * масштаб) + 1.

Полоса кнопок сверху (вкладки и действия) — отдельные глифы: её видят только игроки с клиентским
модом (backpack-arena-client), у которых эти кнопки кликаются. Им же плагин закрывает ряд кнопок
хотбара внизу окна картинкой того же места без клеток (backpack_bar_cover_r4.png из compose_bg.py).

Всё, что нужно плагину (символы фона, шрифты строк, ширины, полоски, значки реликвий, кнопки), пишется в
src/main/resources/screen/backpack.json.
"""
import hashlib
import json
import subprocess
import sys
from pathlib import Path

import cv2
import numpy as np

import materials as M

ROOT = Path(__file__).resolve().parents[2]
BUILD = ROOT / 'build/reference_screen'
ASSETS = ROOT / 'resourcepack/assets/backpackarena'
TEX = ASSETS / 'textures/screen/backpack'
FONTS = ASSETS / 'font'
ITEM_TEX = ASSETS / 'textures/item'
LAYOUT = ROOT / 'src/main/resources/screen/backpack.json'
PLAY = ROOT / 'tools/fonts/play'
NS = 'backpackarena'

R = 4                          # текселей фона и букв на 1 px GUI
CW, CH = 640, 360              # холст, px GUI
TITLE_X, TITLE_Y = 240, 75     # заголовок окна (окно 232, 69 + отступ 8, 6)
TOP = TITLE_Y + 7              # верх глифа = TOP − ascent
SKY_H, SKY_R = 82, 3
ROWS = [(47, 60), (107, 60), (167, 60), (227, 60), (287, 60), (347, 13)]
TILE_W = 64

# ------------------------------------------------------------------ пробелы
SPACE_FONT = NS + ':screen_space'
SPACES = {}
for i in range(10):
    SPACES[-(1 << i)] = chr(0xE801 + i)
    SPACES[1 << i] = chr(0xE811 + i)


def space(dx):
    """Сдвиг курсора на dx px GUI набором символов-пробелов (двоичное разложение)."""
    out, sign, v = [], (1 if dx > 0 else -1), abs(int(dx))
    for i in range(9, -1, -1):
        while v >= (1 << i):
            out.append(SPACES[sign * (1 << i)])
            v -= 1 << i
    return ''.join(out)


def space_provider():
    return {'type': 'space', 'advances': {c: a for a, c in SPACES.items()}}


def write_font(name, providers):
    FONTS.mkdir(parents=True, exist_ok=True)
    (FONTS / (name + '.json')).write_text(json.dumps({'providers': providers}, ensure_ascii=False, indent=1),
                                          encoding='utf-8')


def advance(img, height):
    """Сдвиг курсора после глифа, как в клиенте: до последнего непрозрачного столбца, +1."""
    cols = np.nonzero(img[..., 3].max(axis=0))[0] if img.shape[2] == 4 else [img.shape[1] - 1]
    actual = int(cols[-1]) + 1 if len(cols) else 0
    return int(0.5 + actual * height / img.shape[0]) + 1


def save_png(path, img):
    path.parent.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(path), img, [cv2.IMWRITE_PNG_COMPRESSION, 9])


# ------------------------------------------------------------------ фон
# варианты фона: рюкзак и магазин (compose_bg.py --shop), с портретом героя и без
VARIANTS = {'bastion': 'backpack_bg_r4.png', 'none': 'backpack_bg_r4_nohero.png',
            'shop:bastion': 'shop_bg_r4.png', 'shop:none': 'shop_bg_r4_nohero.png',
            'recipes:bastion': 'recipes_bg_r4.png', 'recipes:none': 'recipes_bg_r4_nohero.png',
            'builds:bastion': 'builds_bg_r4.png', 'builds:none': 'builds_bg_r4_nohero.png',
            'build:bastion': 'build_bg_r4.png', 'build:none': 'build_bg_r4_nohero.png',
            'relic:bastion': 'relic_bg_r4.png', 'relic:none': 'relic_bg_r4_nohero.png'}


def background():
    imgs = {v: cv2.imread(str(BUILD / f), cv2.IMREAD_COLOR) for v, f in VARIANTS.items()}
    for v, im in imgs.items():
        assert im is not None and im.shape[:2] == (CH * R, CW * R), (v, None if im is None else im.shape)
    for old in TEX.glob('*.png'):
        old.unlink()
    providers = [space_provider()]
    code = [0xE000]
    strings = {v: space(-TITLE_X) for v in imgs}

    def glyph(file, ascent, height):
        c = chr(code[0])
        code[0] += 1
        providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': ascent,
                          'height': height, 'chars': [c]})
        return c

    def row(name, y0, h, r, tiles):
        """tiles[v] — список плиток (BGR) варианта v; одинаковые плитки разных вариантов — один глиф."""
        n = len(tiles['bastion'])
        for i in range(n):
            seen = {}
            for v in imgs:
                tile = np.ascontiguousarray(tiles[v][i])
                key = hashlib.sha1(tile.tobytes()).hexdigest()
                if key not in seen:
                    file = f'{name}_{i}.png' if not seen else f'{name}_{i}_{len(seen)}.png'
                    save_png(TEX / file, cv2.cvtColor(tile, cv2.COLOR_BGR2BGRA))
                    seen[key] = glyph(file, TOP - y0, h) + SPACES[-1]
                strings[v] += seen[key]
        for v in imgs:
            strings[v] += space(-CW)

    # небо: y 0..82 при 3 текселях
    sky = {v: cv2.resize(im[:SKY_H * R], (CW * SKY_R, SKY_H * SKY_R), interpolation=cv2.INTER_AREA)
           for v, im in imgs.items()}
    row('sky', 0, SKY_H, SKY_R, {v: [s[:, i * TILE_W * SKY_R:(i + 1) * TILE_W * SKY_R] for i in range(CW // TILE_W)]
                                  for v, s in sky.items()})
    for j, (y0, h) in enumerate(ROWS):
        band = {v: im[y0 * R:(y0 + h) * R] for v, im in imgs.items()}
        row(f'row{j}', y0, h, R, {v: [b[:, i * TILE_W * R:(i + 1) * TILE_W * R] for i in range(CW // TILE_W)]
                                  for v, b in band.items()})
    for v in imgs:
        strings[v] += space(TITLE_X)
    write_font('screen_backpack', providers)
    return {'font': NS + ':screen_backpack', 'variants': strings}


# ------------------------------------------------------------------ шрифты строк
DIGITS = '0123456789.,/%+-:×'
CYR = 'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя'
LAT = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz'
FULL = DIGITS + CYR + LAT + '!?()«»"\'•·_*#№&<>=—…'
# размер: (файл шрифта, высота заглавной в текселях, верх заглавной в клетке px GUI, пробел px GUI).
# Высоты сняты с картинки-примера: значения и имена ~9,5 px, счётчики ~6,5, рецепты ~6, плашка ~5,5.
SIZES = {'L': ('Play-Regular.ttf', 38, 4, 3), 'M': ('Play-Regular.ttf', 26, 3, 2),
         'S': ('Play-Regular.ttf', 24, 3, 2), 'XS': ('Play-Regular.ttf', 22, 3, 2)}
# клиент ставит 1 px после каждой буквы; символ-пробел −1 px между буквами сжимает строку до плотности примера
KERN_CHAR, KERN = '', -1

# строки экрана: имя → (размер, набор, x, верх заглавной y, выравнивание, макс. ширина)
SLOTS = {
    'stat_damage': ('L', 'digits', 104, 106, 'left', 50),
    'stat_defense': ('L', 'digits', 171, 106, 'left', 50),
    'stat_block': ('L', 'digits', 104, 142, 'left', 50),
    'stat_heal': ('L', 'digits', 171, 142, 'left', 50),
    'stat_stamina': ('L', 'digits', 104, 176, 'left', 50),
    'stat_crit': ('L', 'digits', 171, 176, 'left', 50),
    'relic_count': ('M', 'digits', 211, 203, 'center', 22),
    'recipe_0': ('S', 'full', 92, 242, 'left', 100),
    'recipe_1': ('S', 'full', 92, 256, 'left', 100),
    'recipe_2': ('S', 'full', 92, 270, 'left', 100),
    'recipe_count_0': ('S', 'digits', 218, 242, 'right', 20),
    'recipe_count_1': ('S', 'digits', 218, 256, 'right', 20),
    'recipe_count_2': ('S', 'digits', 218, 270, 'right', 20),
    'bag_count': ('M', 'digits', 384.5, 74, 'center', 31),
    'level': ('L', 'digits', 432.5, 87, 'center', 25),
    'hero_name': ('L', 'full', 454, 77, 'left', 95),
    'hero_title': ('XS', 'full', 477.5, 92, 'center', 45),
    'xp_percent': ('M', 'digits', 551, 93, 'right', 40),
    'opponent_name': ('L', 'full', 441, 255, 'left', 75),
    'opponent_level': ('M', 'full', 546, 258, 'right', 30),
    'opponent_line': ('M', 'full', 441, 269, 'left', 108),
    'chip_wins': ('M', 'digits', 355, 52, 'left', 30),
    'chip_lives': ('M', 'digits', 406, 52, 'left', 12),
    'chip_gold': ('M', 'digits', 441.5, 52, 'left', 28),
    'hint': ('S', 'full', 320, 298, 'center', 464),
    # подписи кнопок полосы сверху (центр кнопки, макс. ширина — кнопка без полей)
    'tab_backpack': ('M', 'full', 112, 52, 'center', 52),
    'tab_shop': ('M', 'full', 175.5, 52, 'center', 53),
    'tab_recipes': ('M', 'full', 240, 52, 'center', 54),
    'tab_builds': ('M', 'full', 304, 52, 'center', 52),
    'tab_fight': ('M', 'full', 500, 52, 'center', 38),
    # магазин: раунд в шапке окна, строка шансов под витриной, плашки «название цена» правее значка
    'shop_round': ('M', 'full', 379.5, 74, 'center', 39),
    'shop_odds': ('S', 'full', 320, 146, 'center', 166),
    'shop_reroll': ('S', 'full', 259, 164, 'left', 51),
    'shop_hammer': ('S', 'full', 349, 164, 'left', 51),
    'shop_banish': ('S', 'full', 259, 182, 'left', 51),
    'shop_buyback': ('S', 'full', 349, 182, 'left', 51),
    # рецепты: страница в шапке окна, в строке рецепта правее результата — название и состояние,
    # внизу подписи плашек «‹ Назад», «Дальше ›» и счётчик готовых между ними
    'recipes_page': ('M', 'full', 379.5, 74, 'center', 39),
    **{f'recipes_name_{r}': ('S', 'full', 313, 88 + 18 * r, 'left', 86) for r in range(5)},
    **{f'recipes_state_{r}': ('XS', 'full', 313, 97 + 18 * r, 'left', 86) for r in range(5)},
    'recipes_prev': ('S', 'full', 266, 182, 'center', 50),
    'recipes_ready': ('S', 'full', 320, 182, 'center', 50),
    'recipes_next': ('S', 'full', 374, 182, 'center', 50),
    # сборки: число в шапке; строка разбора выбранной — название, состояние справа, ниже дата и состав;
    # подписи трёх кнопок и широкой «Сохранить текущую»
    'builds_count': ('M', 'full', 379.5, 74, 'center', 39),
    'builds_name': ('S', 'full', 241, 124, 'left', 90),
    'builds_state': ('S', 'full', 399, 124, 'right', 66),
    'builds_meta': ('XS', 'full', 241, 133, 'left', 158),
    'builds_apply': ('S', 'full', 265, 164, 'center', 50),
    'builds_view': ('S', 'full', 320, 164, 'center', 50),
    'builds_delete': ('S', 'full', 375, 164, 'center', 50),
    'builds_save': ('S', 'full', 320, 182, 'center', 150),
    # выбор реликвии (compose_bg.py --relic): название под значком карточки в одну строку (m) или в две (0, 1),
    # разбор выбранной (название, справа редкость и метка, описание в две строки), «Взять»
    'relic_round': ('M', 'full', 379.5, 74, 'center', 39),
    **{f'relic_card_{i}_{line}': ('XS', 'full', 266 + 54 * i, y, 'center', 53)
       for i in range(3) for line, y in (('0', 106), ('1', 114), ('m', 110))},
    'relic_name': ('S', 'full', 242, 128, 'left', 156),
    'relic_tag': ('XS', 'full', 398, 129, 'right', 90),
    'relic_desc_0': ('XS', 'full', 242, 138, 'left', 156),
    'relic_desc_1': ('XS', 'full', 242, 146, 'left', 156),
    'relic_take': ('S', 'full', 320, 182, 'center', 150),
    # надпись на табличке свёрнутого хранилища (крышка — storage() ниже)
    'storage_count': ('S', 'full', 320, 231, 'center', 90),
}


def natural_cell(size):
    _, cap, cap_top, _ = SIZES[size]
    h = cap_top * R + cap + int(cap * 0.42) + 4
    return (h + R - 1) // R


def sheets_and_fonts():
    """Листы букв: размер × набор × высота клетки (у строк над заголовком клетка выше)."""
    need = {}
    for name, (size, charset, x, y, align, maxw) in SLOTS.items():
        cell_h = natural_cell(size)
        asc = TOP - (y - SIZES[size][2])
        cell_h = max(cell_h, asc)
        key = f'{size.lower()}_{charset}_{cell_h}'
        need.setdefault(key, (size, charset, cell_h))
    spec = []
    for key, (size, charset, cell_h) in need.items():
        file, cap, cap_top, _ = SIZES[size]
        chars = DIGITS if charset == 'digits' else FULL
        cell_w = int(cap * 1.5) + 8
        spec.append(f'{key}|{PLAY / file}|{cap}|{cell_w}|{cell_h * R}|{cap_top * R}|{chars}')
    out = BUILD / 'sheets'
    out.mkdir(parents=True, exist_ok=True)
    (BUILD / 'sheets.txt').write_text('\n'.join(spec), encoding='utf-8')
    subprocess.run(['java', '-Dfile.encoding=UTF-8', str(Path(__file__).with_name('FontSheets.java')),
                    str(BUILD / 'sheets.txt'), str(out)], check=True)
    widths = {}
    for line in (out / 'metrics.tsv').read_text(encoding='utf-8').splitlines():
        key, cp, w = line.split('\t')
        widths.setdefault(key, {})[chr(int(cp))] = int(0.5 + int(w) / R) + 1
    for key in need:
        img = cv2.imread(str(out / f'{key}.png'), cv2.IMREAD_UNCHANGED)
        save_png(TEX / f'text_{key}.png', img)

    sheets = {}
    for key, (size, charset, cell_h) in need.items():
        sheets[key] = {'space': SIZES[size][3], 'widths': widths[key], 'kern': KERN, 'kernChar': KERN_CHAR}
    fonts = {}
    slots = {}
    for name, (size, charset, x, y, align, maxw) in SLOTS.items():
        cell_h = max(natural_cell(size), TOP - (y - SIZES[size][2]))
        key = f'{size.lower()}_{charset}_{cell_h}'
        asc = TOP - (y - SIZES[size][2])
        font = f'sb_{key}_{y}'
        if font not in fonts:
            chars = DIGITS if charset == 'digits' else FULL
            rows = [chars[i:i + 16].ljust(16, '\0') for i in range(0, len(chars), 16)]
            write_font(font, [{'type': 'space', 'advances': {' ': SIZES[size][3], KERN_CHAR: KERN}},
                              {'type': 'bitmap', 'file': f'{NS}:screen/backpack/text_{key}.png',
                               'ascent': asc, 'height': cell_h, 'chars': rows}])
            fonts[font] = key
        slots[name] = {'font': f'{NS}:{font}', 'sheet': key, 'x': x, 'align': align, 'maxWidth': maxw}
    return sheets, slots


# ------------------------------------------------------------------ полоски
GOLD_HI, GOLD, GOLD_LO = (119, 217, 255), (67, 180, 233), (40, 120, 190)
TRACK, TRACK_EDGE = (14, 22, 34), (8, 12, 20)          # BGR: тёмная кожа под полоской рецепта
BARS = {'xp': (420, 106, 130, False), 'recipe_0': (92, 251, 106, True), 'recipe_1': (92, 265, 106, True),
        'recipe_2': (92, 279, 106, True)}


RB = 2                         # текселей полоски на 1 px GUI: 128 px = 256 текселей, предел страницы шрифта


def bars():
    out = {}
    for name, (x, y, width, track) in BARS.items():
        providers = []
        chars = {}
        adv = {}
        for i in range(8):
            w = 1 << i
            if w > width:
                break
            img = np.zeros((3 * RB, w * RB, 4), np.uint8)
            img[1, :] = (*GOLD_HI, 255)
            img[2:4, :] = (*GOLD, 255)
            img[4, :] = (*GOLD_LO, 255)
            file = f'bar_{name}_{w}.png'
            save_png(TEX / file, img)
            c = chr(0xE901 + i)
            providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': TOP - y,
                              'height': 3, 'chars': [c]})
            chars[str(w)] = c
            adv[c] = advance(img, 3)
        entry = {'x': x, 'width': width, 'chars': chars}
        if track:
            img = np.zeros((3 * RB, width * RB, 4), np.uint8)
            img[:, :] = (*TRACK_EDGE, 255)
            img[1:5, 1:-1] = (*TRACK, 255)
            file = f'bar_{name}_track.png'
            save_png(TEX / file, img)
            providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': TOP - y,
                              'height': 3, 'chars': ['']})
            entry['track'] = ''
            adv[''] = advance(img, 3)
        write_font(f'sb_bar_{name}', providers)
        entry['font'] = f'{NS}:sb_bar_{name}'
        entry['advances'] = adv
        out[name] = entry
    return out


# ------------------------------------------------------------------ реликвии
RELIC_Y = 218
RELIC_X = [107 + 20 * i for i in range(5)]


def relics():
    ids = []
    for line in (ROOT / 'src/main/resources/relics.yml').read_text(encoding='utf-8').splitlines():
        if line.startswith('  ') and not line.startswith('   ') and line.rstrip().endswith(':'):
            ids.append(line.strip()[:-1])
    providers = [{'type': 'bitmap', 'file': f'{NS}:item/menu_relics.png', 'ascent': TOP - RELIC_Y, 'height': 16,
                  'chars': ['']}]
    chars = {}
    adv = {'': advance(cv2.imread(str(ITEM_TEX / 'menu_relics.png'), cv2.IMREAD_UNCHANGED), 16)}
    for i, rid in enumerate(ids):
        if (ITEM_TEX / f'relic_{rid}.png').exists():
            c = chr(0xEA01 + i)
            adv[c] = advance(cv2.imread(str(ITEM_TEX / f'relic_{rid}.png'), cv2.IMREAD_UNCHANGED), 16)
            providers.append({'type': 'bitmap', 'file': f'{NS}:item/relic_{rid}.png', 'ascent': TOP - RELIC_Y,
                              'height': 16, 'chars': [c]})
            chars[rid] = c
    write_font('sb_relic', providers)
    return {'font': NS + ':sb_relic', 'cells': RELIC_X, 'chars': chars, 'fallback': '', 'advances': adv}


# ------------------------------------------------------------------ рамки выбора
# рамка вокруг слота окна: x левого края у колонки 0 и шаг, y верха по рядам (на 1 px выше рамки слота)
# w, h — размер рамки (по умолчанию size x size): у реликвии рамка на всю карточку, 3 x 2 слота
MARKS = {'build_select': {'x': 237, 'step': 18, 'rows': [85, 103], 'size': 20},
         'relic_select': {'x': 238, 'step': 54, 'rows': [84], 'w': 56, 'h': 40}}


def marks():
    """Рамка выбранной карточки: золотая обводка с мягким свечением, середина прозрачная."""
    out = {}
    code = 0xED01
    for name, m in MARKS.items():
        h = m.get('h', m.get('size'))
        nw, n = m.get('w', h) * R, h * R
        img = np.zeros((n, nw, 4), np.uint8)
        glow = np.zeros((n, nw), np.float32)
        cv2.rectangle(glow, (R, R), (nw - R - 1, n - R - 1), 1.0, R)
        glow = cv2.GaussianBlur(glow, (0, 0), R * 0.6)
        img[..., :3] = GOLD_HI
        img[..., 3] = np.clip(glow * 170, 0, 255).astype(np.uint8)
        line = np.zeros((n, nw), np.uint8)
        cv2.rectangle(line, (R, R), (nw - R - 1, n - R - 1), 255, R)
        img[line > 0, :3] = GOLD_HI
        img[line > 0, 3] = 255
        file = f'mark_{name}.png'
        save_png(TEX / file, img)
        c = chr(code)
        code += 1
        fonts = []
        for i, y in enumerate(m['rows']):
            font = f'sb_mark_{name}_{i}'
            write_font(font, [{'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': TOP - y,
                               'height': h, 'chars': [c]}])
            fonts.append(f'{NS}:{font}')
        out[name] = {'x': m['x'], 'step': m['step'], 'glyph': c, 'advance': advance(img, h), 'rows': fonts}
    return out


# ------------------------------------------------------------------ полоса кнопок сверху (игрокам с модом)
WINDOW = {'x': 232, 'y': 69, 'width': 176, 'height': 222}
BTN_Y, BTN_H = 47, 16
# глиф кнопки поднят до верха полосы: ascent = height = 35 (выше нельзя), ниже плашки — прозрачно
BTN_GLYPH_H = TOP - BTN_Y
# id — как Controls.Control в плагине; x и ширина в px GUI; строка подписи (или значок); состояния
BUTTONS = [
    ('BACKPACK', 82, 60, 'tab_backpack', ('normal', 'active')),
    ('SHOP', 145, 61, 'tab_shop', ('normal', 'active')),
    ('RECIPES', 209, 62, 'tab_recipes', ('normal', 'active')),
    ('BUILDS', 274, 60, 'tab_builds', ('normal', 'active')),
    ('FIGHT', 478, 44, 'tab_fight', ('normal', 'ready')),
    ('LEAVE', 525, 17, None, ('normal',)),
]


def bgr(h):
    h = h.lstrip('#')
    return np.array([int(h[4:6], 16), int(h[2:4], 16), int(h[0:2], 16)], np.float32)


# материал плашки (materials.plate), кант и строчка: вкладки — кожа, открытая — светлая кожа в латуни,
# «В бой» — крашеная зелёная доска в латуни, «Ждём…» — светлая кожа
TAB = ('brown', 'dark', True)
TAB_ACTIVE = ('tan', 'brass', True)
FIGHT = ('wood_green', 'brass', False)
FIGHT_READY = ('tan', 'dark', True)


def style(bid, state):
    if bid == 'FIGHT':
        return FIGHT_READY if state == 'ready' else FIGHT
    return TAB_ACTIVE if state == 'active' else TAB


def rounded(w, h, rad):
    y, x = np.mgrid[0:h, 0:w] + 0.5
    dx = np.maximum(np.maximum(rad - x, x - (w - rad)), 0)
    dy = np.maximum(np.maximum(rad - y, y - (h - rad)), 0)
    return (dx * dx + dy * dy) <= rad * rad


def frame(width, look):
    """Плашка кнопки (BGR + альфа 0..1) из материала: кожа или доска, кант, строчка."""
    kind, rim, stitch = look
    return M.plate(width * R, BTN_H * R, kind, seed=width * 31 + len(kind), rim=rim, stitch=stitch)


SS = 4                         # значки рисуются в SS раз крупнее и сглаживаются уменьшением


def icon(name, size=10):
    """Значок кнопки без подписи (BGR + альфа 0..1), size px GUI."""
    n = size * R * SS
    color = np.zeros((n, n, 3), np.float32)
    alpha = np.zeros((n, n), np.uint8)
    c = n / 2
    if name == 'ROTATE':
        # круговая стрелка по часовой: дуга от правого низа через низ и левый край к верху, наконечник
        r, t = n * 0.30, max(1, int(n * 0.13))
        cv2.ellipse(alpha, (int(c), int(c)), (int(r), int(r)), 0, 25, 285, 255, t, cv2.LINE_AA)
        a = np.radians(285)
        end = np.array([c + r * np.cos(a), c + r * np.sin(a)])
        tangent = np.array([-np.sin(a), np.cos(a)])
        normal = np.array([np.cos(a), np.sin(a)])
        tip = end + tangent * n * 0.20
        base = [end + normal * n * 0.17, end - normal * n * 0.17]
        cv2.fillPoly(alpha, [np.int32([tip, base[0], base[1]])], 255, cv2.LINE_AA)
        color[:] = bgr('#e8f4fa')
    elif name == 'SELL':
        # монета: тёмный обод, золотая середина, блик и насечка
        cv2.circle(alpha, (int(c), int(c)), int(n * 0.42), 255, -1, cv2.LINE_AA)
        color[:] = bgr('#8a5a16')
        inner = np.zeros((n, n), np.uint8)
        cv2.circle(inner, (int(c), int(c)), int(n * 0.33), 255, -1, cv2.LINE_AA)
        k = inner[..., None] / 255.0
        color = color * (1 - k) + bgr('#e9b443') * k
        shine = np.zeros((n, n), np.uint8)
        cv2.ellipse(shine, (int(c), int(c)), (int(n * 0.24), int(n * 0.24)), 0, 200, 290, 255,
                    max(1, int(n * 0.07)), cv2.LINE_AA)
        k = shine[..., None] / 255.0
        color = color * (1 - k) + bgr('#ffe7a0') * k
        mark = np.zeros((n, n), np.uint8)
        cv2.line(mark, (int(c), int(c - n * 0.15)), (int(c), int(c + n * 0.15)), 255, max(1, int(n * 0.08)),
                 cv2.LINE_AA)
        k = mark[..., None] / 255.0
        color = color * (1 - k) + bgr('#a8741f') * k
    elif name == 'LEAVE':
        t = max(1, int(n * 0.15))
        lo, hi = int(n * 0.24), int(n * 0.76)
        cv2.line(alpha, (lo, lo), (hi, hi), 255, t, cv2.LINE_AA)
        cv2.line(alpha, (hi, lo), (lo, hi), 255, t, cv2.LINE_AA)
        color[:] = bgr('#e2705f')
    rgba = np.dstack([color, alpha.astype(np.float32) / 255.0])
    return cv2.resize(rgba, (size * R, size * R), interpolation=cv2.INTER_AREA)


def over(dst, src, x, y):
    """src поверх dst (оба BGR + альфа 0..1), левый верхний угол src в x, y текселей."""
    h, w = src.shape[:2]
    d = dst[y:y + h, x:x + w]
    a = src[..., 3:4]
    out_a = a + d[..., 3:4] * (1 - a)
    rgb = (src[..., :3] * a + d[..., :3] * d[..., 3:4] * (1 - a)) / np.maximum(out_a, 1e-6)
    dst[y:y + h, x:x + w] = np.dstack([rgb, out_a])


def buttons():
    providers, out = [], []
    code = 0xEB01
    for bid, x, width, label, states in BUTTONS:
        glyphs, adv = {}, 0
        for state in states:
            img = frame(width, style(bid, state))
            if label is None:
                ic = icon(bid)
                over(img, ic, (img.shape[1] - ic.shape[1]) // 2, (img.shape[0] - ic.shape[0]) // 2)
            full = np.zeros((BTN_GLYPH_H * R, width * R, 4), np.float32)
            full[:img.shape[0]] = img
            bgra = np.dstack([np.clip(full[..., :3], 0, 255), np.clip(full[..., 3] * 255, 0, 255)]).astype(np.uint8)
            file = f'button_{bid.lower()}_{state}.png'
            save_png(TEX / file, bgra)
            c = chr(code)
            code += 1
            providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': BTN_GLYPH_H,
                              'height': BTN_GLYPH_H, 'chars': [c]})
            glyphs[state] = c
            adv = advance(bgra, BTN_GLYPH_H)
        entry = {'id': bid, 'x': x, 'width': width, 'glyphs': glyphs, 'advance': adv}
        if label:
            entry['label'] = label
        out.append(entry)
    write_font('sb_buttons', providers)
    return {'font': NS + ':sb_buttons', 'y': BTN_Y, 'height': BTN_H, 'list': out}


# ряд кнопок хотбара без клеток (px GUI холста) — как BAR_COVER в compose_bg.py
BAR_COVER = (238, 264, 402, 284)


def cover():
    """Картинка ряда хотбара без клеток: плагин кладёт её поверх фона игрокам с модом."""
    img = cv2.imread(str(BUILD / 'backpack_bar_cover_r4.png'), cv2.IMREAD_COLOR)
    x0, y0, x1, y1 = BAR_COVER
    assert img is not None and img.shape[:2] == ((y1 - y0) * R, (x1 - x0) * R), None if img is None else img.shape
    providers = [space_provider()]
    glyphs, total, code = '', 0, 0xEC01
    for i, left in enumerate(range(0, img.shape[1], TILE_W * R)):
        tile = cv2.cvtColor(img[:, left:left + TILE_W * R], cv2.COLOR_BGR2BGRA)
        file = f'bar_cover_{i}.png'
        save_png(TEX / file, tile)
        c = chr(code + i)
        providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': TOP - y0,
                          'height': y1 - y0, 'chars': [c]})
        glyphs += c + SPACES[-1]
        total += advance(tile, y1 - y0) - 1
    assert total == x1 - x0, total
    write_font('sb_cover', providers)
    return {'font': NS + ':sb_cover', 'x': x0, 'glyphs': glyphs, 'advance': total}


# ------------------------------------------------------------------ крышка хранилища (игрокам с модом)
# как LID, LID_SHADOW и STORE_TAB в compose_bg.py; кадры сдвига — нижние части крышки растущей высоты
LID = (236, 207, 404, 262)
LID_SHADOW = 3
LID_FRAMES = 3
TAB_ZONE = (236, 198, 57, 9)                # x, y, ширина, высота ярлыка «Хранилище» (зона мода)
ARROW = (284, 200, 7, 5)                    # x, y, ширина, высота стрелки на ярлыке


def arrow(up):
    """Латунный треугольник ▲ или ▼ (BGRA) с тёмной обводкой."""
    w, h = ARROW[2] * R * SS, ARROW[3] * R * SS
    pts = np.float32([(w * 0.08, h * 0.92), (w * 0.92, h * 0.92), (w / 2, h * 0.08)])
    if not up:
        pts[:, 1] = h - pts[:, 1]
    outline = np.zeros((h, w), np.uint8)
    cv2.fillPoly(outline, [pts.astype(np.int32)], 255, cv2.LINE_AA)
    inner = cv2.erode(outline, np.ones((3, 3), np.uint8), iterations=SS * 2)
    img = np.zeros((h, w, 4), np.float32)
    img[..., :3] = M.hexc('#2a1808')
    col = M.vgrad(h, w, [M.hexc('#fff0b0'), M.hexc('#e2b44e'), M.hexc('#9a6a22')])
    k = inner[..., None] / 255.0
    img[..., :3] = img[..., :3] * (1 - k) + col * k
    img[..., 3] = outline
    small = cv2.resize(img, (ARROW[2] * R, ARROW[3] * R), interpolation=cv2.INTER_AREA)
    return np.clip(small, 0, 255).astype(np.uint8)


def storage():
    """Кадры крышки и стрелки ярлыка: плагин рисует их игрокам с модом, когда хранилище свёрнуто."""
    img = cv2.imread(str(BUILD / 'backpack_storage_lid_r4.png'), cv2.IMREAD_UNCHANGED)
    x0, y0, x1, y1 = LID
    full = y1 - y0
    assert img is not None and img.shape[:2] == ((full + LID_SHADOW) * R, (x1 - x0) * R), \
        None if img is None else img.shape
    providers = [space_provider()]
    code = 0xEE01
    frames = []
    for k in range(1, LID_FRAMES + 1):
        h = round(full * k / LID_FRAMES)
        part = img[(full - h) * R:]
        glyphs, total = '', 0
        for i, left in enumerate(range(0, part.shape[1], TILE_W * R)):
            tile = np.ascontiguousarray(part[:, left:left + TILE_W * R])
            file = f'storage_lid_{k}_{i}.png'
            save_png(TEX / file, tile)
            c = chr(code)
            code += 1
            providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': TOP - y0,
                              'height': h + LID_SHADOW, 'chars': [c]})
            glyphs += c + SPACES[-1]
            total += advance(tile, h + LID_SHADOW) - 1
        assert total == x1 - x0, (k, total)
        frames.append({'glyphs': glyphs, 'advance': total})
    arrows, adv = {}, 0
    for name in ('up', 'down'):
        a = arrow(name == 'up')
        file = f'storage_arrow_{name}.png'
        save_png(TEX / file, a)
        c = chr(code)
        code += 1
        providers.append({'type': 'bitmap', 'file': f'{NS}:screen/backpack/{file}', 'ascent': TOP - ARROW[1],
                          'height': ARROW[3], 'chars': [c]})
        arrows[name] = c
        adv = advance(a, ARROW[3])
    write_font('sb_storage', providers)
    return {'font': NS + ':sb_storage', 'x': x0, 'frames': frames, 'arrowX': ARROW[0], 'up': arrows['up'],
            'down': arrows['down'], 'arrowAdvance': adv, 'tab': list(TAB_ZONE), 'lid': [x0, y0, x1 - x0, full]}


def main():
    TEX.mkdir(parents=True, exist_ok=True)
    for old in FONTS.glob('sb_*.json'):
        old.unlink()
    write_font('screen_space', [space_provider()])
    bg = background()
    sheets, slots = sheets_and_fonts()
    layout = {'titleX': TITLE_X, 'spaceFont': SPACE_FONT, 'space': {str(a): c for a, c in SPACES.items()},
              'background': bg, 'sheets': sheets, 'slots': slots, 'bars': bars(), 'relics': relics(),
              'window': WINDOW, 'buttons': buttons(), 'cover': cover(), 'marks': marks(), 'storage': storage()}
    LAYOUT.parent.mkdir(parents=True, exist_ok=True)
    LAYOUT.write_text(json.dumps(layout, ensure_ascii=False, indent=1), encoding='utf-8')
    size = sum(f.stat().st_size for f in TEX.glob('*.png'))
    print('плиток и листов:', len(list(TEX.glob('*.png'))), 'размер, КБ:', size // 1024)


if __name__ == '__main__':
    sys.exit(main())
