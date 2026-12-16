"""Фоны экранов матча в стиле «Дерево и кожа» (макет утверждён): 352x444 — вдвое крупнее окна сундука.

Окно 176x222 GUI px, слоты сундука на 6 рядов на своих местах: верх — x = 7 + 18c, y = 17 + 18r
(рамка слота 18x18), хранилище — y = 138 + 18r, хотбар — y = 196. Вместо надписи «Инвентарь»
(в паке она пустая, lang/*.json) — латунная табличка «Хранилище».

Кнопки — латунная рамка и эмаль цвета плитки (ключи как в gui_bg.py: g, r, b, u, y, o, w, k);
'k' — утопленная тёмная панель (карточка, место под предмет).
"""
import numpy as np

import gui_relief
from gui_art import Canvas, canvas_cloth, hexc, leather, metal, planks, text_width

W, H = 176, 222
R = 2               # пикселей текстуры на пиксель интерфейса

FRAME = (hexc('#24140b'), hexc('#58371f'))
EDGE = hexc('#120904')
TRAY = hexc('#5a4630')
TRAY_LINE = hexc('#2b261b')
CRATE = (hexc('#5a3a1e'), hexc('#a47444'))
SOCKET = hexc('#2a1c10')
STRAP = hexc('#43291a')
BRASS = hexc('#b48a3c')
BRASS_LIGHT = hexc('#f6e09e')
BRASS_DARK = hexc('#5a3f15')
THREAD = hexc('#d8c08a')
PLATE_TEXT = hexc('#3a2410')
CREAM = hexc('#f6e7c4')
COUNTER = (hexc('#7a5230'), hexc('#c08a52'))
HEADER = hexc('#1c120b')
FELT = hexc('#3d5a3a')
VELVET = hexc('#3a2450')

ENAMEL = {
    'b': hexc('#2c5d8c'), 'g': hexc('#3d8a36'), 'r': hexc('#9c3326'), 's': hexc('#585e66'),
    'u': hexc('#6a3f8e'), 'y': hexc('#b8892a'), 'o': hexc('#b8641e'), 'w': hexc('#6b4424'),
}


def top_frame(c, r):
    return 7 + 18 * c, 17 + 18 * r


def inv_frame(c, r):
    return 7 + 18 * c, 138 + 18 * r


def bar_frame(c):
    return 7 + 18 * c, 196


# ---------------------------------------------------------------- общие части

def brass_plate(c, x0, y0, x1, y1):
    h, w = c.size(x0, y0, x1, y1)
    c.put(x0, y0, metal(h, w, BRASS, BRASS_LIGHT, BRASS_DARK))
    c.shine(x0, y0, x1, y1, 1.0)
    c.outline(x0, y0, x1, y1, BRASS_DARK * 0.6, 1)
    c.bevel(x0 + 0.5, y0 + 0.5, x1 - 0.5, y1 - 0.5, k=1, light=1.2, dark=0.75)


def base(c):
    width, height = c.w, c.h
    c.paint(0, 0, width, height, lambda h, w, rng: planks(h, w, rng, *FRAME, plank=18, joints=(90, 170)))
    c.outline(0, 0, width, height, EDGE, 1)
    c.bevel(0.5, 0.5, width - 0.5, height - 0.5, k=2, light=1.3, dark=0.62)
    for x, y in ((0, 0), (width - 6, 0), (0, height - 6), (width - 6, height - 6)):
        brass_plate(c, x + 0.5, y + 0.5, x + 5.5, y + 5.5)
        c.rivet(x + 3, y + 3, 1.6, BRASS, BRASS_LIGHT, BRASS_DARK)


def header(c):
    """Тёмная табличка под заголовок: текст пишет клиент с x = 8, y = 6."""
    x0, y0, x1, y1 = 5, 3, 171, 15.5
    c.paint(x0, y0, x1, y1, lambda h, w, rng: leather(h, w, rng, HEADER * 1.25, mottle=0.35, grain=0.12))
    c.inner_shadow(x0, y0, x1, y1, depth=3, strength=0.5)
    c.outline(x0 - 0.5, y0 - 0.5, x1 + 0.5, y1 + 0.5, EDGE, 1)
    brass_plate(c, x0 - 0.5, y1 + 0.5, x1 + 0.5, y1 + 1.5)


def tray(c, x0, y0, x1, y1, fill):
    c.outline(x0 - 0.5, y0 - 0.5, x1 + 0.5, y1 + 0.5, EDGE, 1)
    c.paint(x0, y0, x1, y1, fill)
    c.inner_shadow(x0, y0, x1, y1, depth=6, strength=0.55)
    c.bevel(x0 - 1, y0 - 1, x1 + 1, y1 + 1, k=1, light=1.2, dark=0.7, inset=True)


def socket(c, x, y, w=1, h=1, rim=True, color=None):
    """Гнездо под предмет: утопленный прямоугольник из w x h рамок слота с внутренней тенью."""
    x1, y1 = x + 18 * w, y + 18 * h
    col = SOCKET if color is None else color
    c.paint(x + 0.5, y + 0.5, x1 - 0.5, y1 - 0.5, lambda hh, ww, rng: leather(hh, ww, rng, col, mottle=0.25, grain=0.08))
    c.inner_shadow(x + 0.5, y + 0.5, x1 - 0.5, y1 - 0.5, depth=4, strength=0.6)
    X1, Y1 = c.t(x1) - 1, c.t(y1) - 1
    if rim:
        c.outline(x, y, x1, y1, BRASS_DARK * 0.9, 1)
        c.img[c.t(y):Y1 + 1, X1] = BRASS * 0.95
        c.img[Y1, c.t(x):X1 + 1] = BRASS * 0.95
    else:
        c.outline(x, y, x1, y1, EDGE * 1.5, 1)
        c.img[c.t(y) + 1:Y1 + 1, X1] *= 3.2
        c.img[Y1, c.t(x) + 1:X1 + 1] *= 3.2


def plate(c, cx, y0, text, pad=6, h=10):
    """Латунная табличка с выгравированной надписью, по центру cx."""
    w = text_width(text) + 2 * pad
    x0 = round(cx - w / 2)
    x1 = x0 + w
    c.drop_shadow(x0, y0, x1, y0 + h, depth=3, strength=0.5)
    brass_plate(c, x0, y0, x1, y0 + h)
    c.text(x0 + pad, y0 + (h - 7) / 2, text, PLATE_TEXT, shadow=BRASS_LIGHT * 0.95)
    c.rivet(x0 + 2.5, y0 + h / 2, 1.3, BRASS * 0.9, BRASS_LIGHT, BRASS_DARK)
    c.rivet(x1 - 2.5, y0 + h / 2, 1.3, BRASS * 0.9, BRASS_LIGHT, BRASS_DARK)


def button(c, x0, y0, x1, y1, tone, label=None, label_y=None, bright=False, dim=False):
    """Кнопка: латунная рамка, эмаль, блик сверху, подпись (по умолчанию — внизу)."""
    enamel = ENAMEL[tone] if isinstance(tone, str) else tone
    if dim:
        enamel = enamel * 0.55
    c.drop_shadow(x0, y0, x1, y1, depth=3, strength=0.55)
    c.outline(x0, y0, x1, y1, EDGE, 1)
    brass_plate(c, x0 + 0.5, y0 + 0.5, x1 - 0.5, y1 - 0.5)
    ix0, iy0, ix1, iy1 = x0 + 2, y0 + 2, x1 - 2, y1 - 2

    def fill(h, w, rng):
        img = leather(h, w, rng, enamel, mottle=0.18, grain=0.06)
        img = img * np.linspace(1.18, 0.82, h)[:, None, None]
        img[: max(2, h // 2)] *= 1.08
        return img
    c.paint(ix0, iy0, ix1, iy1, fill)
    c.shine(ix0, iy0, ix1, iy1, 0.3)
    c.cushion(ix0, iy0, ix1, iy1, 1.2, min(4.0, (min(ix1 - ix0, iy1 - iy0)) / 2))
    c.outline(ix0 - 0.5, iy0 - 0.5, ix1 + 0.5, iy1 + 0.5, (BRASS_LIGHT if bright else BRASS_DARK * 0.7), 1)
    c.bevel(ix0, iy0, ix1, iy1, k=1, light=1.35, dark=0.7)
    if label:
        ty = label_y if label_y is not None else (iy1 - 9 if iy1 - iy0 > 20 else (iy0 + iy1) / 2 - 3.5)
        # У длинных слов убираем только нужные межбуквенные пиксели.
        width = text_width(label)
        available = max(1, int(ix1 - ix0))
        spacing = 1 - max(0, width - available) / max(1, len(label) - 1)
        c.text((ix0 + ix1) / 2, ty, label, CREAM, shadow=EDGE, center=True, spacing=max(0, spacing))


def block(c, c0, r0, c1, r1, tone, label=None, bright=False, dim=False):
    """Кнопка на прямоугольник слотов: колонки c0..c1, строки r0..r1 включительно; 'k' — тёмная панель."""
    x0, y0 = top_frame(c0, r0)
    x1, y1 = top_frame(c1 + 1, r1 + 1)
    if tone == 'k':
        socket(c, x0, y0, c1 - c0 + 1, r1 - r0 + 1, rim=True)
        return
    button(c, x0, y0, x1, y1, tone, label, bright=bright, dim=dim)


def trough(c, c0, row, c1):
    """Желоб полоски: заливку рисуют предметы bar_* поверх."""
    x0, y0 = top_frame(c0, row)
    x1 = top_frame(c1 + 1, row)[0]
    c.outline(x0, y0 + 1, x1, y0 + 17, EDGE, 1)
    c.fill(x0 + 0.5, y0 + 1.5, x1 - 0.5, y0 + 16.5, hexc('#160d07'))
    c.inner_shadow(x0 + 0.5, y0 + 1.5, x1 - 0.5, y0 + 16.5, depth=3, strength=0.5)
    X1, Y1 = c.t(x1) - 1, c.t(y0 + 17) - 1
    c.img[Y1, c.t(x0):X1 + 1] = BRASS * 0.8


def cells(c, slots):
    for s in slots:
        x, y = top_frame(s % 9, s // 9)
        socket(c, x, y)


def storage(c, label='Хранилище'):
    """Хранилище (27 слотов) на досках ящика, табличка с подписью, ремень хотбара с гнёздами кнопок."""
    tray(c, 5, 136.5, 171, 193.5,
         lambda h, w, rng: planks(h, w, rng, *CRATE, plank=12, joints=(90, 160), nails=False))
    for r in range(3):
        for col in range(9):
            x, y = inv_frame(col, r)
            socket(c, x, y, rim=False)
    plate(c, 88, 126.5, label)
    x0, y0, x1, y1 = 4, 195, 172, 215
    c.outline(x0 - 0.5, y0 - 0.5, x1 + 0.5, y1 + 0.5, EDGE, 1)
    c.paint(x0, y0, x1, y1, lambda h, w, rng: leather(h, w, rng, STRAP, mottle=0.3, grain=0.1))
    c.bevel(x0, y0, x1, y1, k=1, light=1.25, dark=0.6)
    c.stitches(x0, y0, x1, y1, 2, THREAD, sides='tb')
    for col in range(9):
        x, y = bar_frame(col)
        socket(c, x, y, rim=True, color=SOCKET * (1.3 if col else 0.9))


def screen(seed, top_area=True, with_storage=False, *, height=H):
    c = gui_relief.RCanvas(W, height, R, np.random.default_rng(seed), crisp_labels=True)
    base(c)
    header(c)
    if top_area:
        tray(c, 5, 16.5, 171, 126, lambda h, w, rng: planks(h, w, rng, hexc('#2e1c10'), hexc('#5e3f24'), plank=16,
                                                            joints=(120, 200), nails=False))
    if with_storage:
        storage(c)
    return c


# ---------------------------------------------------------------- экраны

def backpack():
    """Рюкзак 6x9: холщовое дно, клетки-кармашки, латунные заклёпки на углах клеток."""
    c = screen(3, top_area=False, with_storage=True)
    tray(c, 5, 16.5, 171, 126, lambda h, w, rng: canvas_cloth(h, w, rng, TRAY))
    for r in range(6):
        for col in range(9):
            x, y = top_frame(col, r)
            c.scale(x + 1, y + 1, x + 17, y + 17, 0.86)
            c.inner_shadow(x + 1, y + 1, x + 17, y + 17, depth=4, strength=0.45)
            c.bevel(x + 0.5, y + 0.5, x + 17.5, y + 17.5, k=1, light=1.0, dark=1.25)
            c.outline(x, y, x + 18, y + 18, TRAY_LINE, 1)
    for r in range(7):
        for col in range(10):
            x, y = top_frame(col, r)
            c.rivet(x, y, 1.3, BRASS * 0.85, BRASS_LIGHT * 0.9, BRASS_DARK)
    return c


def shop():
    """Магазин матча (ShopMenu): полоса героя, прилавок с пятью товарами, кнопки, реликвии, «Рюкзак»."""
    c = screen(5, top_area=False, with_storage=True)
    tray(c, 5, 16.5, 171, 126, lambda h, w, rng: planks(h, w, rng, hexc('#2e1c10'), hexc('#5e3f24'), plank=16,
                                                        joints=(120, 200), nails=False))
    x0, y0, x1, y1 = 5, 16.5, 171, 36.5
    c.paint(x0, y0, x1, y1, lambda h, w, rng: leather(h, w, rng, STRAP, mottle=0.3, grain=0.1))
    c.stitches(x0, y0, x1, y1, 2, THREAD, sides='b')
    for col, wdt, color in ((0, 1, ENAMEL['y'] * 0.55), (1, 1, ENAMEL['r'] * 0.45), (2, 1, ENAMEL['y'] * 0.4),
                            (3, 2, None), (5, 2, ENAMEL['r'] * 0.38), (7, 2, ENAMEL['y'] * 0.45)):
        x, y = top_frame(col, 0)
        socket(c, x, y, wdt, 1, rim=True, color=color)

    # прилавок: товар, ценник-монета, метка рецепта
    cx0, cy0 = top_frame(2, 1)
    cx1, cy1 = top_frame(7, 4)
    cx0, cx1 = cx0 - 1, cx1 + 1
    c.drop_shadow(cx0, cy0, cx1, cy1, depth=4, strength=0.55)
    c.outline(cx0 - 0.5, cy0 - 0.5, cx1 + 0.5, cy1 + 0.5, EDGE, 1)
    c.paint(cx0, cy0, cx1, cy1, lambda h, w, rng: planks(h, w, rng, *COUNTER, plank=14, joints=(200, 300),
                                                         nails=False))
    c.bevel(cx0, cy0, cx1, cy1, k=2, light=1.25, dark=0.65)
    for i in range(5):
        x, y = top_frame(2 + i, 1)
        if i:
            X = c.t(x)
            c.img[c.t(cy0) + 2:c.t(cy1) - 2, X - 1] *= 0.5
            c.img[c.t(cy0) + 2:c.t(cy1) - 2, X] *= 1.15
        c.paint(x + 1.5, y + 1.5, x + 16.5, y + 16.5, lambda h, w, rng: leather(h, w, rng, FELT, mottle=0.25, grain=0.1))
        c.inner_shadow(x + 1.5, y + 1.5, x + 16.5, y + 16.5, depth=3, strength=0.55)
        c.outline(x + 1, y + 1, x + 17, y + 17, BRASS_DARK, 1)
        c.scale(x + 2, y + 19, x + 16, y + 35, 0.82)
        c.inner_shadow(x + 2, y + 19, x + 16, y + 35, depth=3, strength=0.4)
    block(c, 0, 1, 1, 2, 'b')
    x, y = top_frame(7, 1)
    button(c, x, y, x + 36, y + 36, 'g', 'В бой!', label_y=y + 26)
    block(c, 0, 3, 1, 3, 's')
    block(c, 7, 3, 8, 3, 'r')
    block(c, 0, 4, 1, 4, 'u')
    block(c, 7, 4, 8, 4, 'w')
    for i in range(5):
        x, y = top_frame(2 + i, 4)
        socket(c, x, y, rim=True, color=ENAMEL['u'] * 0.4 if i < 4 else ENAMEL['y'] * 0.35)
    x, y = top_frame(0, 5)
    button(c, x, y, x + 162, y + 18, 'w', 'Рюкзак', label_y=y + 5.5)
    return c


VERDICTS = {'win': ('g', 'Победа!'), 'loss': ('r', 'Поражение'), 'draw': ('y', 'Ничья')}


def results(outcome):
    """Итоги раунда (ResultsMenu): вердикт, «Вы» и «Соперник», полосы урона, блока и лечения,
    золото, крафт, «Дальше», жизни, победы."""
    c = screen(7)
    tone, label = VERDICTS[outcome]
    block(c, 0, 0, 8, 0, tone, label)
    block(c, 0, 1, 3, 1, 'g', 'Вы')
    block(c, 5, 1, 8, 1, 'r', 'Соперник')
    x, y = top_frame(4, 1)
    c.rivet(x + 9, y + 9, 4.5, BRASS, BRASS_LIGHT, BRASS_DARK)
    for row in (2, 3, 4):
        trough(c, 0, row, 3)
        block(c, 4, row, 4, row, 'k')
        trough(c, 5, row, 8)
    block(c, 0, 5, 1, 5, 'y')
    block(c, 2, 5, 2, 5, 'u')
    block(c, 3, 5, 5, 5, 'g', 'Дальше')
    block(c, 6, 5, 6, 5, 'r')
    block(c, 7, 5, 8, 5, 'y')
    return c


def relic():
    """Выбор реликвии (RelicMenu): полоса, три карточки на бархате, ваши реликвии, «Взять», все реликвии."""
    c = screen(9)
    block(c, 0, 0, 8, 0, 'u', 'Реликвия')
    x0, y0 = top_frame(1, 1)
    x1, y1 = top_frame(8, 4)
    c.outline(x0 - 0.5, y0 + 2.5, x1 + 0.5, y1 - 1.5, EDGE, 1)
    c.paint(x0, y0 + 3, x1, y1 - 2, lambda h, w, rng: leather(h, w, rng, VELVET, mottle=0.3, grain=0.08))
    c.inner_shadow(x0, y0 + 3, x1, y1 - 2, depth=5, strength=0.5)
    for col in (2, 4, 6):
        block(c, col, 2, col, 3, 'k')
    block(c, 0, 4, 0, 4, 'w')
    cells(c, range(37, 40))
    block(c, 6, 4, 8, 4, 'g', 'Взять')
    block(c, 0, 5, 0, 5, 'w')
    cells(c, range(46, 54))
    return c


def unique():
    """Выбор уникального предмета (UniqueMenu): полоса и золото, две карточки, «Обновить», «Взять»."""
    c = screen(11)
    block(c, 0, 0, 7, 0, 'y', 'Уникальный предмет')
    block(c, 8, 0, 8, 0, 'y')
    x0, y0 = top_frame(2, 1)
    x1, y1 = top_frame(7, 4)
    c.outline(x0 - 0.5, y0 + 2.5, x1 + 0.5, y1 - 1.5, EDGE, 1)
    c.paint(x0, y0 + 3, x1, y1 - 2, lambda h, w, rng: leather(h, w, rng, FELT, mottle=0.3, grain=0.08))
    c.inner_shadow(x0, y0 + 3, x1, y1 - 2, depth=5, strength=0.5)
    for col in (3, 5):
        block(c, col, 2, col, 3, 'k')
    block(c, 1, 4, 3, 4, 'b')
    block(c, 5, 4, 7, 4, 'g', 'Взять')
    return c


# ---------------------------------------------------------------- вход в игру (вне матча)

def lobby(seed):
    return screen(seed)


def big(c, col, row, tone, label):
    """Большая кнопка 3x2 слота (PlayMenu, ArenasMenu): иконка раздела — в верхнем среднем слоте."""
    x0, y0 = 7 + 54 * col, 17 + 36 * row
    button(c, x0 + 1, y0 + 1, x0 + 53, y0 + 35, tone, label)


# нижние вкладки Hud.Tab: имя, колонки
NAV = (('shop', 0, 1), ('collections', 2, 3), ('battle', 4, 4), ('profile', 5, 6), ('events', 7, 8))


def tab(seed, active):
    """Экран вкладки (Hud): сверху уровень, опыт, кубки, монеты, самоцветы; снизу вкладки."""
    c = lobby(seed)
    block(c, 0, 0, 0, 0, 'b')
    trough(c, 1, 0, 3)
    block(c, 5, 0, 5, 0, 'y')
    block(c, 6, 0, 7, 0, 'y')
    block(c, 8, 0, 8, 0, 'g')
    for name, c0, c1 in NAV:
        block(c, c0, 5, c1, 5, 'y' if name == active else 'w', bright=name == active, dim=name != active)
    return c


def main_menu():
    """Лагерь: навигация сверху, герой в центре, кошелёк у нижнего края окна."""
    from lobby_art import camp_image

    c = lobby(13)
    brass_plate(c, 4.5, 15.5, 171.5, 108)
    # Окно стоит на (232, 69) панорамы; сцена продолжается за латунной рамой.
    scene = camp_image(640 * R, 360 * R)
    c.put(6, 17, scene[86 * R:175 * R, 238 * R:402 * R])
    c.inner_shadow(6, 17, 170, 106, depth=2, strength=0.30)
    c.text(9, 5, 'Главное меню', CREAM)
    for col in range(9):
        socket(c, *top_frame(col, 1), color=hexc('#36251c'))
    block(c, 0, 5, 0, 5, 'b')
    trough(c, 1, 5, 3)
    for col in range(4, 9):
        socket(c, *top_frame(col, 5))
    return c


def play():
    """«Играть» (PlayMenu): тренировка, дуэль, обучение, просмотр боёв."""
    c = lobby(15)
    for col, row, tone, label in ((0, 0, 'g', 'Тренировка'), (1, 0, 'r', 'Дуэль'), (2, 0, 'b', 'Обучение'),
                                  (1, 1, 's', 'Смотреть')):
        big(c, col, row, tone, label)
    block(c, 0, 5, 0, 5, 'w')       # «Назад» (PlayMenu.BACK = 45): стрелка — предмет поверх
    return c


# арены по порядку arenas.yml: тон кнопки и подпись (short)
ARENAS = [('g', 'Площадка'), ('b', 'Рынок'), ('u', 'Волшебник'), ('o', 'Пасека'), ('g', 'Чаща'), ('r', 'Кузница')]


def arenas():
    """Арены (ArenasMenu): шесть больших кнопок, полоса кубков, «Назад»."""
    c = lobby(17)
    for i, (tone, label) in enumerate(ARENAS):
        big(c, i % 3, i // 3, tone, label)
    trough(c, 0, 4, 8)
    block(c, 0, 5, 1, 5, 'w', 'Назад')
    return c


def builds():
    """Сохранённые сборки (BuildsMenu вне матча): 27 гнёзд, «Назад»."""
    c = lobby(19)
    cells(c, range(9, 36))
    block(c, 0, 5, 1, 5, 'w', 'Назад')
    return c


# герои для фонов выбора героя: цвет как в heroes.yml
HEROES = ['#4F7FA8', '#C8562A', '#B8901E', '#4E8A2A']
HERO_COLS = [1, 3, 5, 7]


def hero(selected, locked):
    """Выбор героя (HeroMenu): крупный герой, опыт, способность, уникальные предметы, кубик и герои,
    «Новые герои», «Назад» / «Играть» («Открыть») / арена."""
    c = lobby(21 + 2 * selected + locked)
    color = hexc(HEROES[selected])
    x0, y0 = top_frame(0, 0)
    x1, y1 = top_frame(4, 3)
    button(c, x0, y0, x1, y1, color * 0.75, dim=locked)
    block(c, 4, 0, 4, 0, 'g')
    trough(c, 5, 0, 8)
    block(c, 4, 1, 6, 1, 'b')
    block(c, 7, 1, 8, 1, 'y')
    cells(c, range(22, 27))
    block(c, 0, 3, 0, 3, 'w')
    for i, col in enumerate(HEROES):
        x0, y0 = top_frame(HERO_COLS[i], 3)
        button(c, x0, y0, x0 + 36, y0 + 18, hexc(col) * 0.8, bright=i == selected, dim=i != selected)
    block(c, 0, 4, 8, 4, 'w', 'Новые герои', dim=True)
    block(c, 0, 5, 1, 5, 'w', 'Назад')
    block(c, 2, 5, 6, 5, 'y' if locked else 'g', 'Открыть' if locked else 'Играть')
    block(c, 7, 5, 8, 5, 'r')
    return c


SCREENS = {
    'main_menu': main_menu, 'play': play, 'arenas': arenas, 'builds': builds,
    **{'hero_%d_%s' % (i, s): (lambda i=i, s=s: hero(i, s == 'locked')) for i in range(4) for s in ('open', 'locked')},
    'backpack': backpack, 'shop': shop, 'results': lambda: results('win'),
    'results_loss': lambda: results('loss'), 'results_draw': lambda: results('draw'),
    'relic': relic, 'unique': unique,
}


def build(name):
    """Готовый фон экрана: 3D-рельеф через OpenGL (gui_relief)."""
    return gui_relief.render(SCREENS[name]())
