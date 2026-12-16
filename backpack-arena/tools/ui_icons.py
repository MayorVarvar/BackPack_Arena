"""Иконки разделов меню: 3D-сцены из вокселей (и плоские спрайты), отрендеренные через OpenGL.

Рендер — OpenGL на видеокарте (tools/icon_render.py поверх tools/gl.py): изометрия с буфером
глубины, свет по сторонам граней (верх светлее, бока темнее) и затенение углов у соседних вокселей,
сглаженные края и тёмный контур — как иконки в плиточных меню. Портреты героев — их настоящие
3D-модели с текстурой (lobby_heroes.py). Текстуры в RES = 4 раза крупнее места в интерфейсе
(64, 96 и 192 px), поэтому иконки чётче пиксельного слота; клетки сумок и полоски — пиксель-арт.

Каждая иконка в двух размерах:
  key, key_w2       18 px — ширина клетки, по центру слота (_w2 — между двумя слотами);
                    для клеток и плиток в одну строку, за край не вылезает;
  key_l, key_l_w2   26 px — верхний слот плитки в две строки, над подписью;
  key_c             26 px по центру плитки 2×2 (предмет в её левом верхнем слоте).
Плюс полоски bar_* (Hud.bar) и клетки сумок cell_* (ItemRenderer.bagCell).

usage: python tools/ui_icons.py resourcepack [preview.png]
"""
import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
from icon_render import Flat, Scene, hexc, render, render_smooth  # noqa: E402
import lobby_heroes  # noqa: E402
from svg2png import png  # noqa: E402

SIZE = 24                   # крупная иконка (_l), px интерфейса
SMALL = 16                  # обычная иконка: ровно слот
RES = 4                     # px текстуры на пиксель интерфейса


# ---------------------------------------------------------------- сцены


def crossed_swords():
    s = Scene()
    for sign, blade in ((1, '#E4E8EC'), (-1, '#C9D1DA')):
        for i in range(11):
            x = 5 + sign * (i - 5)
            s.put(x, i + 3, 0, blade)
        gx = 5 + sign * (-3)
        for d in (-1, 0, 1):
            s.put(gx + d * sign, 2 + d, 0, '#F2C14E')
        s.put(5 + sign * -4, 1, 0, '#6B4A2B')
        s.put(5 + sign * -5, 0, 0, '#6B4A2B')
    return s


def tower():
    s = Scene()
    s.box(0, 0, 0, 7, 9, 7, '#9AA3AD')
    s.box(1, 0, 1, 6, 9, 6, '#7F8892')
    for x, z in ((0, 0), (2, 0), (4, 0), (6, 0), (0, 2), (0, 4), (0, 6), (6, 2), (6, 4), (6, 6), (2, 6), (4, 6)):
        s.put(x, 9, z, '#B4BCC6')
    s.box(2, 0, 7, 5, 4, 8, '#4A3212')
    s.box(3, 9, 3, 4, 14, 4, '#6B4A2B')
    s.box(4, 12, 3, 7, 14, 4, '#D8343C')
    return s


def head():
    s = Scene()
    s.box(0, 0, 0, 8, 8, 8, '#E0B48C')
    s.box(0, 6, 0, 8, 8, 8, '#5A3A1E')
    s.box(0, 0, 0, 8, 8, 2, '#5A3A1E')
    s.box(0, 4, 0, 1, 6, 8, '#5A3A1E')
    s.box(7, 4, 0, 8, 6, 8, '#5A3A1E')
    s.put(2, 3, 7, '#FFFFFF')
    s.put(5, 3, 7, '#FFFFFF')
    s.put(3, 3, 7, '#2B3A55')
    s.put(4, 3, 7, '#2B3A55')
    s.box(3, 1, 7, 5, 2, 8, '#9A5A3C')
    return s


def book():
    s = Scene()
    # Полевой справочник: кожа, латунные уголки и заметная закладка.
    s.box(0, 0, 0, 11, 1, 8, '#3B291F')
    s.box(0, 1, 0, 10, 3, 8, '#E1CC9A')
    s.box(0, 3, 0, 11, 4, 8, '#316367')
    s.box(0, 0, 0, 2, 4, 8, '#583822')
    for z in (0, 6):
        s.box(9, 4, z, 11, 5, z + 2, '#E0AB54')
    s.box(4, 4, 2, 7, 5, 5, '#AF804A')
    s.put(5, 5, 3, '#F4DA8A')
    s.box(3, 2, 7, 5, 3, 10, '#A84C3A')
    return s


def coins():
    s = Scene()
    # Две стопки видны в одном слоте даже на минимальном масштабе интерфейса.
    for cx, cz, count in ((-2, -2, 4), (3, 2, 2)):
        for level in range(count):
            for x in range(-4, 5):
                for z in range(-4, 5):
                    distance = math.hypot(x, z)
                    if distance > 3.8:
                        continue
                    s.put(cx + x, 2 * level, cz + z, '#B07929')
                    s.put(cx + x, 2 * level + 1, cz + z, '#E9AF42' if distance > 2.7 else '#F8D477')
    return s


def chest():
    s = Scene()
    s.box(0, 0, 0, 11, 5, 8, '#71452B')
    s.box(0, 5, 0, 11, 8, 8, '#9B6039')
    s.box(0, 4, 0, 11, 5, 8, '#302723')
    for x in (1, 8):
        s.box(x, 0, 0, x + 2, 8, 8, '#4D585C')
        s.box(x, 7, 0, x + 2, 8, 8, '#8A9B9A')
        s.put(x, 2, 8, '#CDB56F')
    s.box(4, 2, 8, 7, 6, 9, '#EFC268')
    s.put(5, 3, 9, '#3B2A1A')
    return s


def scroll():
    s = Scene()
    for x in range(11):
        for y in range(4):
            for z in range(4):
                if math.hypot(y - 1.5, z - 1.5) <= 2.1:
                    s.put(x, y, z, '#F2E3B3' if 0 < x < 10 else '#8A5A2B')
    s.box(3, 0, 4, 8, 1, 7, '#F2E3B3')
    s.box(5, 1, 4, 7, 3, 5, '#D8343C')
    return s


def crown():
    s = Scene()
    for x in range(-5, 6):
        for z in range(-5, 6):
            d = math.hypot(x, z)
            if 3.4 <= d <= 5.2:
                s.box(x, 0, z, x + 1, 3, z + 1, '#F2C14E')
                s.put(x, 3, z, '#FFD970')
    for a in range(5):
        ang = math.radians(a * 72 + 18)
        x, z = round(4.3 * math.cos(ang)), round(4.3 * math.sin(ang))
        s.box(x, 3, z, x + 1, 6, z + 1, '#F2C14E')
        s.put(x, 6, z, '#FFD970')
    for ang, gem in ((90, '#FF5A5A'), (162, '#5AA9FF'), (18, '#3DDC84')):
        x, z = round(5 * math.cos(math.radians(ang))), round(5 * math.sin(math.radians(ang)))
        s.put(x, 1, z, gem)
    return s


def tutorial_book():
    s = Scene()
    s.box(0, 0, 0, 12, 1, 8, '#1FAE4B')
    for x in range(12):
        lift = 1 + (2 if x in (0, 11) else 1 if x in (1, 10) else 0)
        s.box(x, 1, 1, x + 1, 1 + lift, 7, '#F2EEE4')
    s.box(6, 1, 0, 6, 2, 8, '#1FAE4B')
    for x, y in ((3, 0), (4, 0), (5, 0)):
        s.put(x, 2, 3 + y, '#3B3B3B')
    for x in (7, 8, 9):
        s.put(x, 2, 4, '#3B3B3B')
    return s


def spyglass():
    s = Scene()
    for i in range(10):
        r = 1.6 if i < 6 else 1.2
        for y in range(-2, 3):
            for z in range(-2, 3):
                if math.hypot(y, z) <= r:
                    s.put(i, y + i // 2, z, '#C58A1E' if i in (0, 5, 9) else '#8A5A2B')
    return s


def backpack():
    s = Scene()
    s.box(0, 0, 0, 9, 10, 6, '#8A5A2B')
    s.box(0, 7, 0, 9, 10, 6, '#A06A35')
    s.box(1, 1, 6, 8, 6, 7, '#6B4A2B')
    s.box(3, 3, 7, 6, 5, 8, '#F2C14E')
    s.box(0, 6, 0, 9, 7, 6, '#3B2A1A')
    s.box(2, 10, 2, 7, 11, 4, '#5A3A1E')
    return s


def gem():
    s = Scene()
    rows = [(0, 1), (1, 2), (2, 3), (3, 4), (4, 4), (5, 3), (6, 2), (7, 1)]
    for y, r in rows:
        for x in range(-r, r + 1):
            for z in range(-r, r + 1):
                if abs(x) + abs(z) <= r:
                    s.put(x, y, z, '#9B6BFF' if y < 4 else '#C9A7FF')
    s.put(0, 8, 0, '#E9DDFF')
    return s


def anvil():
    s = Scene()
    s.box(1, 0, 1, 9, 2, 6, '#3A434D')
    s.box(3, 2, 2, 7, 5, 5, '#4E5862')
    s.box(0, 5, 1, 11, 8, 6, '#5D6873')
    s.box(11, 6, 2, 13, 8, 5, '#5D6873')
    s.box(0, 8, 1, 11, 9, 6, '#7F8892')
    return s


def emerald():
    s = Scene()
    rows = [(0, 1), (1, 2), (2, 3), (3, 3), (4, 3), (5, 3), (6, 2), (7, 1)]
    for y, r in rows:
        for x in range(-r, r + 1):
            for z in range(-1, 2):
                if abs(x) <= r:
                    s.put(x, y, z, '#3DDC84' if (x + y) % 3 else '#7CF0A8')
    return s


def trophy():
    s = Scene()
    s.box(-3, 0, -2, 4, 1, 3, '#8A5A2B')
    s.box(-1, 1, 0, 2, 4, 1, '#E0A82E')
    for y in range(4, 10):
        r = 2 if y < 6 else 3
        s.box(-r, y, -r + 1, r + 1, y + 1, r, '#F2C14E')
    s.box(-2, 9, -1, 3, 10, 2, '#FFD970')
    s.box(-5, 6, 0, -4, 9, 1, '#E0A82E')
    s.box(5, 6, 0, 6, 9, 1, '#E0A82E')
    return s


def cards():
    s = Scene()
    for i, (col, dx) in enumerate((('#2f74d8', 0), ('#7a3fe4', 2), ('#1fae4b', 4))):
        s.box(dx, i, 0, dx + 6, i + 1, 9, '#F2EEE4')
        s.box(dx + 1, i + 1, 1, dx + 5, i + 2, 8, col)
    return s


def colored_chest(body, lid, band, lock):
    """Сундук в цветах редкости: корпус, крышка, оковка, замок."""
    def build():
        s = Scene()
        s.box(0, 0, 0, 14, 5, 9, body)
        s.box(0, 5, 0, 14, 6, 9, '#39261D')
        s.box(0, 6, 0, 14, 8, 9, lid)
        s.box(0, 8, 1, 14, 9, 8, lid)
        s.box(0, 9, 3, 14, 10, 6, lid)
        for x in (1, 11):
            s.box(x, 0, 0, x + 2, 8, 9, band)
            s.box(x, 8, 1, x + 2, 9, 8, band)
            s.box(x, 9, 3, x + 2, 10, 6, band)
        s.box(5, 2, 9, 9, 7, 10, '#39261D')
        s.box(5, 3, 10, 9, 7, 11, lock)
        s.box(6, 4, 11, 8, 6, 12, '#39261D')
        return s
    return build


def lootbox(main, accent):
    """Лутбокс: куб с лентами крест-накрест и знаком вопроса сверху."""
    def build():
        s = Scene()
        s.box(0, 0, 0, 9, 8, 9, main)
        s.box(4, 0, 0, 5, 9, 9, accent)
        s.box(0, 0, 4, 9, 9, 5, accent)
        s.box(3, 9, 3, 6, 10, 6, accent)
        return s
    return build


# ---------------------------------------------------------------- арены


def arena_training():
    """Тренировочное чучело: столб, соломенное тело с мишенью."""
    s = Scene()
    s.box(-4, 0, -3, 5, 1, 4, '#5E8C3A')
    s.box(0, 1, 0, 1, 5, 1, '#6B4A2B')
    s.box(-2, 5, -1, 3, 11, 2, '#D9B45A')
    s.box(-4, 8, 0, 5, 9, 1, '#6B4A2B')
    s.box(-1, 7, 2, 2, 10, 3, '#D8343C')
    s.put(0, 8, 3, '#F2EEE4')
    s.box(-1, 11, -1, 2, 13, 2, '#E8CB7A')
    return s


def arena_market():
    """Прилавок под полосатым навесом с товаром."""
    s = Scene()
    s.box(0, 0, 0, 11, 4, 6, '#8A5A2B')
    s.box(0, 4, 0, 11, 5, 6, '#A06A35')
    s.box(0, 0, 0, 1, 10, 1, '#6B4A2B')
    s.box(10, 0, 0, 11, 10, 1, '#6B4A2B')
    for x in range(-1, 12):
        s.box(x, 10, -1, x + 1, 11, 7, '#D8343C' if x % 2 == 0 else '#F2EEE4')
    s.box(1, 5, 2, 3, 7, 4, '#3DDC84')
    s.box(4, 5, 2, 6, 6, 4, '#F2C14E')
    s.box(7, 5, 1, 9, 7, 4, '#E07A3A')
    return s


def arena_wizard():
    """Колпак волшебника со звёздами."""
    s = Scene()
    s.box(-5, 0, -5, 6, 1, 6, '#3B2A8A')
    for y in range(1, 12):
        r = max(0, 4 - y // 3)
        dx = y // 4
        s.box(-r + dx, y, -r, r + 1 + dx, y + 1, r + 1, '#5A3FC4')
    s.box(-4, 1, -4, 5, 2, 5, '#F2C14E')
    s.put(0, 5, 4, '#FFE58A')
    s.put(2, 8, 3, '#FFE58A')
    s.put(-2, 3, 5, '#FFE58A')
    return s


def arena_apiary():
    """Улей-колода с пчёлами."""
    s = Scene()
    s.box(-1, 0, -1, 10, 1, 8, '#6B4A2B')
    for i, (y0, y1, r) in enumerate(((1, 4, 0), (4, 7, 0), (7, 10, 1))):
        s.box(r, y0, r, 9 - r, y1, 7 - r, '#E0A82E' if i % 2 == 0 else '#C58A1E')
    s.box(3, 1, 7, 6, 3, 8, '#2B2B2E')
    s.box(1, 10, 1, 8, 11, 6, '#8A5A2B')
    for x, y, z in ((11, 8, 4), (-2, 11, 3), (9, 12, 1)):
        s.put(x, y, z, '#F2C14E')
        s.put(x + 1, y, z, '#2B2B2E')
    return s


def arena_forest():
    """Ель в несколько ярусов."""
    s = Scene()
    s.box(-1, 0, -1, 2, 3, 2, '#6B4A2B')
    for y0, r in ((3, 5), (6, 4), (9, 3), (12, 1)):
        for y in range(y0, y0 + 3):
            rr = r - (y - y0)
            if rr < 0:
                continue
            s.box(-rr, y, -rr, rr + 1, y + 1, rr + 1, '#2E8B47' if y % 2 else '#1F6B36')
    s.put(0, 15, 0, '#3DDC84')
    return s


def arena_forge():
    """Горн: каменная печь с огнём и молот."""
    s = Scene()
    s.box(0, 0, 0, 10, 8, 8, '#5D6873')
    s.box(0, 8, 0, 10, 9, 8, '#7F8892')
    s.box(2, 1, 8, 8, 6, 9, '#2B2B2E')
    s.box(3, 1, 8, 7, 3, 9, '#E07A3A')
    s.box(4, 3, 8, 6, 5, 9, '#F2C14E')
    s.box(3, 9, 3, 5, 13, 5, '#3A434D')
    s.box(6, 9, 3, 7, 12, 4, '#6B4A2B')
    s.box(5, 12, 2, 9, 14, 5, '#9AA3AD')
    return s


def lock():
    """Навесной замок: закрытая арена или предмет."""
    s = Scene()
    s.box(0, 0, 0, 9, 7, 4, '#F2C14E')
    s.box(0, 6, 0, 9, 7, 4, '#FFD970')
    s.box(1, 7, 1, 2, 11, 3, '#9AA3AD')
    s.box(7, 7, 1, 8, 11, 3, '#9AA3AD')
    s.box(1, 11, 1, 8, 12, 3, '#B4BCC6')
    s.box(4, 2, 4, 5, 5, 5, '#2B2B2E')
    return s


# ---------------------------------------------------------------- квесты и сезон


def single_sword():
    """Меч остриём вверх: выиграть бой."""
    s = Scene()
    for i in range(10):
        s.put(0, i + 4, 0, '#E4E8EC' if i % 3 else '#C9D1DA')
    s.box(-2, 3, 0, 3, 4, 1, '#F2C14E')
    s.box(0, 0, 0, 1, 3, 1, '#6B4A2B')
    s.put(0, 14, 0, '#FFFFFF')
    return s


def flag():
    """Флаг на древке: пройти забег до конца."""
    s = Scene()
    s.box(-3, 0, -2, 4, 1, 3, '#5D6873')
    s.box(0, 1, 0, 1, 15, 1, '#6B4A2B')
    s.put(0, 15, 0, '#F2C14E')
    for y in range(9, 14):
        for x in range(1, 9):
            s.put(x, y + (x // 3) % 2 * 0, 0, '#D8343C' if (x + y) % 4 else '#FF7D83')
    return s


def check():
    """Галочка: награда получена (плоская, с бликом по верхней кромке)."""
    s = Flat()
    a, b, c = (0.08, 0.52), (0.38, 0.84), (0.94, 0.16)
    s.stroke(a, b, 0.11, '#2FB86B')
    s.stroke(b, c, 0.11, '#2FB86B')
    s.disc(b[0], b[1] - 0.02, 0.11, '#2FB86B', 12)
    s.stroke((a[0] + 0.02, a[1] - 0.05), (b[0], b[1] - 0.08), 0.05, '#7CF0A8')
    s.stroke((b[0], b[1] - 0.08), (c[0] - 0.03, c[1] - 0.02), 0.05, '#7CF0A8')
    return s


def star():
    """Звезда сезона: пять лучей, у каждого светлая и тёмная грань."""
    return star_scene(1.0)


def star_scene(k):
    """Звезда размером k от полной (k < 1 — для звёздных клеток рюкзака)."""
    s = Flat()
    cx, cy, big, small = 0.5, 0.54 if k == 1.0 else 0.5, 0.5 * k, 0.21 * k
    pts = [(cx + (big if i % 2 == 0 else small) * math.cos(math.radians(-90 + 36 * i)),
            cy + (big if i % 2 == 0 else small) * math.sin(math.radians(-90 + 36 * i))) for i in range(10)]
    for i in range(10):
        s.poly([(cx, cy), pts[i], pts[(i + 1) % 10]], '#E0A82E' if i % 2 == 0 else '#FFD970')
    return s


def gift(box, ribbon):
    """Подарок: коробка с лентой и бантом."""
    def build():
        s = Scene()
        s.box(0, 0, 0, 9, 7, 9, box)
        s.box(-1, 7, -1, 10, 9, 10, box)
        s.box(4, 0, -1, 5, 9, 10, ribbon)
        s.box(-1, 0, 4, 10, 9, 5, ribbon)
        s.box(2, 9, 4, 4, 11, 5, ribbon)
        s.box(5, 9, 4, 7, 11, 5, ribbon)
        s.put(4, 9, 4, ribbon)
        return s
    return build


# ---------------------------------------------------------------- профиль и лидеры


def medal():
    """Медаль на ленте: достижения (плоская)."""
    s = Flat()
    s.poly([(0.14, 0.0), (0.38, 0.0), (0.6, 0.46), (0.4, 0.5)], '#D8343C')
    s.poly([(0.62, 0.0), (0.86, 0.0), (0.6, 0.5), (0.4, 0.46)], '#2F74D8')
    s.disc(0.5, 0.68, 0.32, '#C58A1E')
    s.disc(0.5, 0.68, 0.26, '#F2C14E')
    s.disc(0.47, 0.65, 0.14, '#FFD970')
    return s


def dice():
    """Игральный кубик: случайный герой."""
    s = Scene()
    s.box(0, 0, 0, 8, 8, 8, '#F2F4F7')
    pip = '#2B2B2E'
    for x, z in ((2, 2), (5, 5), (2, 5), (5, 2)):
        s.put(x, 7, z, pip)
    for x, y in ((2, 5), (5, 2)):
        s.put(x, y, 7, pip)
    for y, z in ((2, 2), (4, 4), (5, 5)):
        s.put(7, y, z, pip)
    return s


def podium():
    """Пьедестал на три места: таблица лидеров."""
    s = Scene()
    s.box(0, 0, 0, 4, 5, 4, '#C9D1DA')
    s.box(4, 0, 0, 8, 8, 4, '#F2C14E')
    s.box(8, 0, 0, 12, 3, 4, '#B87333')
    s.box(5, 8, 1, 7, 10, 3, '#FFD970')
    return s


# ---------------------------------------------------------------- матч: магазин и итоги


def heart():
    """Сердце: жизни матча."""
    s = Flat()
    s.disc(0.29, 0.33, 0.25, '#D8343C')
    s.disc(0.71, 0.33, 0.25, '#D8343C')
    s.poly([(0.05, 0.42), (0.95, 0.42), (0.5, 0.96)], '#D8343C')
    s.disc(0.26, 0.28, 0.09, '#FF8A8E')
    return s


def reroll():
    """Две стрелки по кругу: обновить магазин."""
    s = Flat()
    r, w = 0.33, 0.085
    for k, col in ((0, '#3DDC84'), (1, '#9CF5C0')):
        a0, span, steps = math.pi * k + 0.45, math.pi - 0.9, 10
        angs = [a0 + span * i / steps for i in range(steps + 1)]
        for a, b in zip(angs, angs[1:]):
            s.stroke((0.5 + r * math.cos(a), 0.5 + r * math.sin(a)),
                     (0.5 + r * math.cos(b), 0.5 + r * math.sin(b)), w, col)
        e = angs[-1]
        ex, ey = 0.5 + r * math.cos(e), 0.5 + r * math.sin(e)
        tx, ty, nx, ny = -math.sin(e), math.cos(e), math.cos(e), math.sin(e)
        s.poly([(ex + tx * 0.2, ey + ty * 0.2), (ex + nx * 0.17, ey + ny * 0.17), (ex - nx * 0.17, ey - ny * 0.17)],
               col)
    return s


def banish():
    """Запретный знак на камне: камень изгнания."""
    s = Flat()
    s.poly([(0.22, 0.18), (0.62, 0.06), (0.9, 0.32), (0.86, 0.78), (0.46, 0.96), (0.1, 0.7)], '#7F8892')
    s.disc(0.5, 0.52, 0.31, '#D8343C')
    s.disc(0.5, 0.52, 0.2, '#7F8892')
    s.stroke((0.3, 0.32), (0.7, 0.72), 0.065, '#D8343C')
    return s


def shield():
    """Щит: заблокированный урон."""
    s = Flat()
    s.poly([(0.1, 0.06), (0.9, 0.06), (0.9, 0.5), (0.5, 0.96), (0.1, 0.5)], '#9AA3AD')
    s.poly([(0.2, 0.15), (0.8, 0.15), (0.8, 0.48), (0.5, 0.84), (0.2, 0.48)], '#2F74D8')
    s.poly([(0.44, 0.15), (0.56, 0.15), (0.56, 0.8), (0.44, 0.8)], '#F2C14E')
    return s


def hint(level):
    """Метка рецепта под карточкой магазина: белая — предмет входит в рецепт, жёлтая — часть уже
    есть, зелёная — рецепт готов (RecipeHints)."""
    def build():
        s = Flat()
        if level == 'ready':
            s.disc(0.5, 0.5, 0.42, '#1FAE4B')
            s.stroke((0.28, 0.52), (0.44, 0.68), 0.075, '#FFFFFF')
            s.stroke((0.44, 0.68), (0.74, 0.32), 0.075, '#FFFFFF')
            return s
        col = '#FFE45C' if level == 'partial' else '#F2F4F7'
        s.disc(0.5, 0.5, 0.38, col)
        s.disc(0.5, 0.5, 0.24, '#2B2B2E')
        if level == 'partial':
            s.poly([(0.5 + 0.24 * math.cos(a), 0.5 + 0.24 * math.sin(a))
                    for a in (math.pi / 2 + math.pi * i / 12 for i in range(13))], col)
        return s
    return build


ICONS = {
    'tile_play': crossed_swords,
    'tile_arenas': tower,
    'tile_profile': head,
    'tile_collections': book,
    'tile_shop': coins,
    'tile_chests': chest,
    'tile_quests': scroll,
    'tile_season': crown,
    'tile_tutorial': tutorial_book,
    'tile_watch': spyglass,
    'tile_items': backpack,
    'tile_artifacts': gem,
    'tile_recipes': anvil,
    'tile_gems': emerald,
    'tile_trophy': trophy,
    'tile_cards': cards,
    'chest_free': colored_chest('#8A5A2B', '#A06A35', '#1FAE4B', '#63DE89'),
    'chest_bronze': colored_chest('#8A5A2B', '#A06A35', '#B87333', '#E0A070'),
    'chest_silver': colored_chest('#5D6873', '#7F8892', '#C9D1DA', '#F2F4F7'),
    'chest_gold': colored_chest('#8A5A2B', '#A06A35', '#F2C14E', '#FFE58A'),
    'chest_daily_bronze': colored_chest('#2F5D8A', '#3B74AA', '#B87333', '#E0A070'),
    'chest_daily_silver': colored_chest('#2F5D8A', '#3B74AA', '#C9D1DA', '#F2F4F7'),
    'chest_daily_gold': colored_chest('#2F5D8A', '#3B74AA', '#F2C14E', '#FFE58A'),
    'box_small': lootbox('#7A3FE4', '#F2C14E'),
    'box_big': lootbox('#D8343C', '#F2C14E'),
    'arena_training': arena_training,
    'arena_market': arena_market,
    'arena_wizard_shop': arena_wizard,
    'arena_apiary': arena_apiary,
    'arena_forest': arena_forest,
    'arena_forge': arena_forge,
    'tile_lock': lock,
    'quest_sword': single_sword,
    'quest_flag': flag,
    'tile_check': check,
    'season_star': star,
    'gift_0': gift('#8A5A2B', '#E0A070'),
    'gift_1': gift('#5D6873', '#F2F4F7'),
    'gift_2': gift('#2F74D8', '#F2C14E'),
    'gift_3': gift('#7A3FE4', '#FFE58A'),
    'gift_4': gift('#D8343C', '#FFD970'),
    'tile_medal': medal,
    'tile_dice': dice,
    'tile_leaders': podium,
    'tile_heart': heart,
    'tile_reroll': reroll,
    'tile_banish': banish,
    'tile_shield': shield,
    'hint_possible': hint('possible'),
    'hint_partial': hint('partial'),
    'hint_ready': hint('ready'),
}
# ценники магазина (монеты price_*) и клетки сумок рисует tools/item_icons.py
BAR_COLORS = {'blue': ('#5AA9FF', '#9CCBFF', '#2F74D8'), 'lime': ('#8FDC6A', '#C2F0A8', '#4E9A2A'),
              'gold': ('#F2C14E', '#FFE58A', '#C58A1E'), 'red': ('#E5484D', '#FF8A8E', '#A8262B')}


def bars(pack):
    """Полоски bar_<цвет>_<0..8>: слот целиком (18 px), заполнено k восьмых слева; bar_<цвет>_r_<k> —
    справа (полоса растёт влево). Несколько слотов подряд складываются в одну полосу (Hud.bar)."""
    n = 32
    for name, (main, light, darkc) in BAR_COLORS.items():
        for k in range(9):
            for rev in (False, True):
                px = [[(0, 0, 0, 0)] * n for _ in range(n)]
                for y in range(10, 22):
                    for x in range(n):
                        if (n - 1 - x if rev else x) < 4 * k:
                            c = light if y < 12 else darkc if y >= 20 else main
                            px[y][x] = hexc(c) + (255,)
                        else:
                            px[y][x] = (30, 30, 32, 255) if 11 <= y <= 20 else (12, 12, 13, 255)
                key = 'bar_%s_%s%d' % (name, 'r_' if rev else '', k)
                (pack / 'textures/item' / (key + '.png')).write_bytes(png(n, n, px))
                model(pack, key, key, 1.125, 0, 0)


def model(pack, key, texture, scale, dx, dy):
    """Модель предмета key с текстурой texture: масштаб и сдвиг в интерфейсе (px, +y вверх)."""
    (pack / 'models/item' / (key + '.json')).write_text(json.dumps({
        'parent': 'minecraft:item/generated',
        'textures': {'layer0': 'backpackarena:item/' + texture},
        'display': {'gui': {'rotation': [0, 0, 0], 'translation': [dx, dy, 0], 'scale': [scale, scale, scale]}},
    }, indent=2) + '\n')
    (pack / 'items' / (key + '.json')).write_text(json.dumps(
        {'model': {'type': 'minecraft:model', 'model': 'backpackarena:item/' + key}}, indent=2) + '\n')


def icon(scene, size):
    """Гладкая иконка на size px интерфейса: текстура size × RES px."""
    return render_smooth(scene, size * RES, RES)


def texture(pack, key, pixels):
    (pack / 'textures/item' / (key + '.png')).write_bytes(png(pixels.shape[1], pixels.shape[0], pixels))


def main():
    pack = Path(sys.argv[1]) / 'assets/backpackarena'
    rendered = {}

    def register(key, small, large):
        rendered[key] = (small, large)
        texture(pack, key, small)
        texture(pack, key + '_l', large)
        model(pack, key, key, 0.875, 0, 0)
        model(pack, key + '_w2', key, 0.875, 9, 0)
        model(pack, key + '_l', key + '_l', 1.25, 0, -4)
        model(pack, key + '_l_w2', key + '_l', 1.25, 9, -4)
        model(pack, key + '_c', key + '_l', 1.25, 9, -9)

    for key, scene in ICONS.items():
        register(key, icon(scene(), SMALL), icon(scene(), SIZE))
    # При полной перерисовке меню сохраняем тот же ракурс и те же материалы, что на экране боя.
    for hero in lobby_heroes.HEROES:
        key = 'tile_hero_' + hero
        portraits = lobby_heroes.portraits(lobby_heroes.project(hero, pack))
        register(key, portraits[''], portraits['_l'])
        texture(pack, key + '_big', portraits['_big'])
        model(pack, key + '_big', key + '_big', 2.25, 0, 0)
        model(pack, key + '_big_w2', key + '_big', 2.25, 9, 0)
    bars(pack)
    print('иконок:', len(rendered))
    if len(sys.argv) > 2:
        preview(list(rendered.values()), Path(sys.argv[2]))


def preview(icons, path):
    """Лист предпросмотра: по 10 иконок в ряд, у каждой 16 px и 24 px рядом (текстуры 1:1)."""
    cols, gap = 10, 8
    cw, ch = (SMALL + SIZE) * RES + gap, SIZE * RES + gap
    sheet = np.zeros((ch * ((len(icons) + cols - 1) // cols), cw * cols, 4), np.float64)
    sheet[...] = (30, 30, 32, 255)
    for i, pair in enumerate(icons):
        x0, y0 = (i % cols) * cw, (i // cols) * ch
        for pixels in pair:
            h, w = pixels.shape[:2]
            alpha = pixels[..., 3:4] / 255
            cell = sheet[y0:y0 + h, x0:x0 + w]
            cell[..., :3] = pixels[..., :3] * alpha + np.array((60, 60, 64)) * (1 - alpha)
            x0 += w
    path.write_bytes(png(sheet.shape[1], sheet.shape[0], sheet.round().astype(np.uint8)))


if __name__ == '__main__':
    main()
