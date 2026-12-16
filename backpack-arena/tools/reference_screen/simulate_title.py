"""Что покажет клиент: рисует заголовок окна (JSON Adventure из BackpackScreenTest) по правилам
растровых шрифтов Minecraft 1.21 и шрифтам пака.

Правила клиента (BitmapProvider, BakedGlyph):
  * масштаб глифа = height / высота клетки листа; квад — вся клетка (ширина клетки × масштаб);
  * верх глифа = y строки + 7 − ascent, где y строки заголовка — 6 px от верха окна;
  * сдвиг курсора = (int)(0.5 + ширина до последнего непрозрачного столбца × масштаб) + 1;
  * провайдер space — сдвиг без картинки; цвет текста умножается на цвет глифа.
Окно сундука 176x222 стоит в центре холста 640x360 (GUI 3 на 1080p), заголовок — с (240, 75).

Предметы в слотах рисуются примерно (картинка предмета во всю форму, сумки — кожей): это слой
клиента, а не заголовка, он нужен только чтобы видеть экран целиком.

Запуск: python simulate_title.py build/screen-preview/backpack_title.json resourcepack out.png
        [build/screen-preview/backpack_items.json]
"""
import json
import sys
from pathlib import Path

import cv2
import numpy as np

K = 4                                  # пикселей картинки на 1 px GUI
CW, CH = 640, 360
WX, WY = 232, 69                       # окно сундука 176x222 в центре холста
TITLE_X, TITLE_Y = WX + 8, WY + 6
DEFAULT_COLOR = 0x404040               # цвет заголовка окна без своего цвета
NAMED = {'white': 0xFFFFFF, 'black': 0x000000, 'gold': 0xFFAA00, 'gray': 0xAAAAAA, 'dark_gray': 0x555555,
         'red': 0xFF5555, 'green': 0x55FF55, 'yellow': 0xFFFF55, 'aqua': 0x55FFFF}


class Font:
    def __init__(self, pack, key):
        ns, path = key.split(':', 1)
        data = json.loads((pack / 'assets' / ns / 'font' / (path + '.json')).read_text(encoding='utf-8'))
        self.glyphs = {}
        for provider in data['providers']:
            kind = provider['type']
            if kind == 'space':
                for ch, adv in provider['advances'].items():
                    self.glyphs.setdefault(ch, ('space', adv))
            elif kind == 'bitmap':
                fns, fpath = provider['file'].split(':', 1)
                img = cv2.imread(str(pack / 'assets' / fns / 'textures' / fpath), cv2.IMREAD_UNCHANGED)
                assert img is not None, provider['file']
                if img.shape[2] == 3:
                    img = cv2.cvtColor(img, cv2.COLOR_BGR2BGRA)
                rows = provider['chars']
                n_rows, n_cols = len(rows), max(len(r) for r in rows)
                cell_w, cell_h = img.shape[1] // n_cols, img.shape[0] // n_rows
                height = provider.get('height', 8)
                ascent = provider['ascent']
                assert ascent <= height, (key, ascent, height)
                scale = height / cell_h
                for r, row in enumerate(rows):
                    for c, ch in enumerate(row):
                        if ch == '\0' or ch in self.glyphs:
                            continue
                        cell = img[r * cell_h:(r + 1) * cell_h, c * cell_w:(c + 1) * cell_w]
                        cols = np.nonzero(cell[..., 3].max(axis=0))[0]
                        actual = int(cols[-1]) + 1 if len(cols) else 0
                        advance = int(0.5 + actual * scale) + 1
                        self.glyphs[ch] = ('bitmap', cell, ascent, height, scale, advance)

    def glyph(self, ch):
        return self.glyphs.get(ch)


def color_of(style, inherited):
    c = style.get('color')
    if c is None:
        return inherited
    if c.startswith('#'):
        return int(c[1:], 16)
    return NAMED[c]


def walk(component, inherited_font, inherited_color, out):
    """Обход дерева компонентов в порядке вывода: (текст, шрифт, цвет)."""
    if isinstance(component, str):
        out.append((component, inherited_font, inherited_color))
        return
    font = component.get('font', inherited_font)
    color = color_of(component, inherited_color)
    if component.get('text'):
        out.append((component['text'], font, color))
    for child in component.get('extra', []):
        walk(child, font, color, out)


def draw_glyph(canvas, cell, x, top, scale, color):
    """Глиф на холсте: квад всей клетки, размер клетки × масштаб, без сглаживания (как в клиенте)."""
    w = int(round(cell.shape[1] * scale * K))
    h = int(round(cell.shape[0] * scale * K))
    if w <= 0 or h <= 0:
        return
    img = cv2.resize(cell, (w, h), interpolation=cv2.INTER_NEAREST).astype(np.float32) / 255
    tint = np.array([(color & 255) / 255, (color >> 8 & 255) / 255, (color >> 16 & 255) / 255], np.float32)
    rgb, a = img[..., :3] * tint, img[..., 3:4]
    x0, y0 = int(round(x * K)), int(round(top * K))
    cx0, cy0 = max(0, x0), max(0, y0)
    cx1, cy1 = min(canvas.shape[1], x0 + w), min(canvas.shape[0], y0 + h)
    if cx0 >= cx1 or cy0 >= cy1:
        return
    sub_rgb = rgb[cy0 - y0:cy1 - y0, cx0 - x0:cx1 - x0]
    sub_a = a[cy0 - y0:cy1 - y0, cx0 - x0:cx1 - x0]
    region = canvas[cy0:cy1, cx0:cx1]
    canvas[cy0:cy1, cx0:cx1] = region * (1 - sub_a) + sub_rgb * sub_a


def render_title(title, pack, canvas):
    runs = []
    walk(title, 'minecraft:default', DEFAULT_COLOR, runs)
    fonts = {}
    x = TITLE_X
    missing = []
    for text, font_key, color in runs:
        font = fonts.get(font_key) or fonts.setdefault(font_key, Font(pack, font_key))
        for ch in text:
            g = font.glyph(ch)
            if g is None:
                missing.append((font_key, hex(ord(ch))))
                continue
            if g[0] == 'space':
                x += g[1]
                continue
            _, cell, ascent, height, scale, advance = g
            draw_glyph(canvas, cell, x, TITLE_Y + 7 - ascent, scale, color)
            x += advance
    return x, missing


def paste(canvas, img, x, y, w, h):
    """Картинка предмета в прямоугольник (px GUI) с прозрачностью."""
    if img is None:
        return
    if img.shape[2] == 3:
        img = cv2.cvtColor(img, cv2.COLOR_BGR2BGRA)
    pw, ph = int(round(w * K)), int(round(h * K))
    im = cv2.resize(img, (pw, ph), interpolation=cv2.INTER_NEAREST).astype(np.float32) / 255
    x0, y0 = int(round(x * K)), int(round(y * K))
    a = im[..., 3:4]
    canvas[y0:y0 + ph, x0:x0 + pw] = canvas[y0:y0 + ph, x0:x0 + pw] * (1 - a) + im[..., :3] * a


def count(canvas, text, right, bottom):
    """Число стопки, как у клиента: белое с тенью, правым краем к {@code right}, низом к {@code bottom}."""
    scale = 0.32 * K / 4
    (w, h), _ = cv2.getTextSize(text, cv2.FONT_HERSHEY_SIMPLEX, scale * 4, 2)
    x, y = int(right * K) - w, int(bottom * K)
    for dx, shade in ((K, 0.24), (0, 1.0)):            # тень, затем сам текст
        mask = np.zeros(canvas.shape[:2], np.uint8)     # putText умеет только 8-битные картинки
        cv2.putText(mask, text, (x + dx, y + dx), cv2.FONT_HERSHEY_SIMPLEX, scale * 4, 255, 2)
        canvas[mask > 0] = shade


def render_items(items, pack, canvas, hotbar=True):
    """Предметы в слотах; hotbar=False — ряд хотбара спрятан (у игрока с модом кнопки сверху)."""
    tex = pack / 'assets/backpackarena/textures/item'
    leather = cv2.imread(str(tex / 'bag/leather_brown_0.png'), cv2.IMREAD_UNCHANGED)
    slot = lambda col, row: (WX + 7 + 18 * col, WY + 17 + 18 * row)
    for cx, cy in items['bags']:
        sx, sy = slot(cx, cy)
        paste(canvas, leather, sx, sy, 18, 18)
    for p in items['items']:
        sx, sy = slot(p['x0'], p['y0'])
        w, h = 18 * (p['x1'] - p['x0'] + 1), 18 * (p['y1'] - p['y0'] + 1)
        img = cv2.imread(str(tex / (p['id'] + '.png')), cv2.IMREAD_UNCHANGED)
        if img is not None and p.get('rotation', 0) % 4:
            img = np.rot90(img, -(p['rotation'] % 4)).copy()
        side = min(w, h) - 2
        paste(canvas, img, sx + (w - side) / 2, sy + (h - side) / 2, side, side)
    # витрина магазина (ShopScreenTest): товар, ценник с числом цены, плашки с иконками
    for i, offer in enumerate(items.get('offers', [])):
        sx, sy = slot(2 * i, 0)
        if not offer['id']:
            paste(canvas, cv2.imread(str(tex / 'tile_check.png'), cv2.IMREAD_UNCHANGED), sx + 1, sy + 1, 16, 16)
            continue
        paste(canvas, cv2.imread(str(tex / (offer['id'] + '.png')), cv2.IMREAD_UNCHANGED), sx + 1, sy + 1, 16, 16)
        paste(canvas, cv2.imread(str(tex / ('price_' + offer['rarity'] + '.png')), cv2.IMREAD_UNCHANGED),
              sx + 1, sy + 19, 16, 16)
        count(canvas, str(offer['price']), sx + 17, sy + 35)
    # любые предметы по номерам слотов окна с числом стопки (RecipeScreenTest)
    for s in items.get('slots', []):
        sx, sy = slot(s['slot'] % 9, s['slot'] // 9)
        paste(canvas, cv2.imread(str(tex / (s['id'] + '.png')), cv2.IMREAD_UNCHANGED), sx + 1, sy + 1, 16, 16)
        if s.get('count', 1) > 1:
            count(canvas, str(s['count']), sx + 17, sy + 17)
    if 'offers' in items:
        plates = {(0, 4): 'ui_reroll', (5, 4): 'ui_craft', (0, 5): 'tile_banish', (5, 5): 'ui_hand'}
        for (col, row), name in plates.items():
            sx, sy = slot(col, row)
            paste(canvas, cv2.imread(str(tex / (name + '.png')), cv2.IMREAD_UNCHANGED), sx + 1, sy + 1, 16, 16)
    for i, item_id in enumerate(items['storage'][:27]):
        sx, sy = WX + 8 + 18 * (i % 9), WY + 139 + 18 * (i // 9)
        paste(canvas, cv2.imread(str(tex / (item_id + '.png')), cv2.IMREAD_UNCHANGED), sx, sy, 16, 16)
    if not hotbar:
        return
    buttons = {1: 'ui_reroll', 2: 'ui_gold', 3: 'ui_shop', 4: 'ui_backpack', 7: 'ui_battle', 8: 'ui_heart'}
    for col, name in buttons.items():
        paste(canvas, cv2.imread(str(tex / (name + '.png')), cv2.IMREAD_UNCHANGED), WX + 8 + 18 * col, WY + 197, 16, 16)


def main():
    title_path, pack, out = Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3])
    title = json.loads(title_path.read_text(encoding='utf-8'))
    canvas = np.zeros((CH * K, CW * K, 3), np.float32)
    canvas[:] = (0.12, 0.10, 0.10)                      # размытый мир за окном
    end_x, missing = render_title(title, pack, canvas)
    if len(sys.argv) > 4:
        # заголовок с крышкой ряда хотбара — экран игрока с модом: мод эти слоты не рисует
        modded = 'sb_cover' in title_path.read_text(encoding='utf-8')
        render_items(json.loads(Path(sys.argv[4]).read_text(encoding='utf-8')), pack, canvas, hotbar=not modded)
    img = np.clip(canvas * 255, 0, 255).astype(np.uint8)
    out.parent.mkdir(parents=True, exist_ok=True)
    cv2.imwrite(str(out), img)
    gui4 = img[45 * K:315 * K, 80 * K:560 * K]           # GUI 4 на 1080p: видно 480x270 вокруг окна
    cv2.imwrite(str(out.with_name(out.stem + '_gui4.png')), gui4)
    print('курсор в конце:', end_x, 'нет глифов:', len(missing), missing[:5])


if __name__ == '__main__':
    main()
