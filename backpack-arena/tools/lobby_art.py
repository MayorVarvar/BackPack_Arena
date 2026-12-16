"""Фон лагеря, вкладки ванильного клиента и шрифт панорамы главного меню."""
import json
from pathlib import Path

import cv2
import numpy as np

import gui_art
import gui_relief
import gui_wood


def camp_image(width, height):
    path = Path(__file__).resolve().parents[1] / 'design/lobby-camp.png'
    image = cv2.imdecode(np.frombuffer(path.read_bytes(), np.uint8), cv2.IMREAD_COLOR)
    source_h, source_w = image.shape[:2]
    scale = max(width / source_w, height / source_h)
    resized = cv2.resize(image, (round(source_w * scale), round(source_h * scale)), interpolation=cv2.INTER_AREA)
    x, y = (resized.shape[1] - width) // 2, (resized.shape[0] - height) // 2
    return resized[y:y + height, x:x + width, ::-1].astype(float) / 255


def write_assets(root):
    pack = root / 'assets/backpackarena'
    folder = pack / 'textures/gui'
    providers = [{'type': 'space', 'advances': {'\uf800': -240, '\uf801': -1, '\uf802': -641, '\uf803': -401, '\uf804': -162}}]

    def glyph(name, image, code, ascent, height):
        gui_art.write_png(folder / (name + '.png'), image)
        providers.append({'type': 'bitmap', 'file': 'backpackarena:gui/' + name + '.png',
                          'ascent': ascent, 'height': height, 'chars': [chr(code)]})

    scene = camp_image(640, 360) * 0.78
    # Позиции значений берутся из тех же строк screen/backpack.json, что у экранов матча.
    def panel(x, y, width, height, labels):
        card = gui_relief.RCanvas(width, height, 1, np.random.default_rng(7))
        gui_wood.button(card, 0, 0, width, height, gui_wood.HEADER)
        for dx, dy, label in labels:
            card.text(dx, dy, label, gui_wood.CREAM)
        scene[y:y + height, x:x + width] = gui_relief.render(card)

    panel(77, 69, 148, 98, [(9, 8, 'Лагерь'), (12, 25, 'Кубки'), (82, 25, 'Монеты'),
                            (12, 61, 'Квесты'), (82, 61, 'Сундуки')])
    panel(413, 69, 148, 39, [(12, 7, 'Ур.')])
    for row in range(2):
        for col in range(5):
            index = row * 5 + col
            tile = scene[row * 180:(row + 1) * 180, col * 128:(col + 1) * 128]
            glyph('lobby_camp_' + str(index), tile, 0xE010 + index, 82 - row * 180, 180)

    tabs = gui_relief.RCanvas(162, 18, 2, np.random.default_rng(31))
    tabs.fill(0, 0, 162, 18, gui_wood.EDGE)
    for start, end, label in ((0, 36, 'Играть'), (36, 72, 'Герои'), (72, 108, 'Профиль'), (108, 162, 'Улучшения')):
        tone = 'g' if start == 0 else 'w'
        gui_wood.button(tabs, start + 0.5, 0.5, end - 0.5, 17.5, tone)
        scale = min(1.0, (end - start - 5) / gui_art.text_width(label))
        tabs.text((start + end) / 2, (18 - 7 * scale) / 2, label, gui_wood.CREAM, center=True, scale=scale)
    ribbon = gui_relief.render(tabs)
    for col in range(2):
        glyph('lobby_tabs_' + str(col), ribbon[:, col * 162:(col + 1) * 162], 0xE000 + col, -4, 18)
    (pack / 'font/lobby_tabs.json').write_text(json.dumps({'providers': providers}, indent=2) + '\n',
                                               encoding='utf-8')


if __name__ == '__main__':
    import sys
    from gui_bg import tiles

    root = Path(sys.argv[1])
    write_assets(root)
    for index, tile in tiles('main_menu'):
        gui_art.write_png(root / f'assets/backpackarena/textures/gui/main_menu_{index}.png', tile)
