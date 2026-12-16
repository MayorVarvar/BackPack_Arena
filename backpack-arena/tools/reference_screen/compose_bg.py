"""Фон экрана рюкзака из картинки-примера, разложенный под сетку слотов Minecraft.

Холст — 640x360 px GUI (весь экран при масштабе 3 на 1080p), окно сундука 176x222 в центре
(x 232, y 69). Всё важное лежит в 82..558 x 47..309 — это видно и при масштабе 4 на 1080p
(480x270). Плотность — R текселей на 1 px GUI.

Слои: сцена (картинка без старых панелей) → Бастион (вырезан, сдвинут, крупнее) → панели
(рисуются чётко по слотам) → постоянные надписи и значки (вырезаны из картинки).
Отдельно: «живые» данные (числа, имена, полоски) и предметы — только для предпросмотра.

--shop — фон магазина: всё то же, кроме середины окна (витрина из пяти карточек, строка шансов и
четыре кнопки-плашки вместо сетки рюкзака). Сцену берёт из кэша полного прогона: сначала нужен он.
--recipes — фон рецептов: пять строк «лоток из двух ингредиентов → результат, справа две строки текста» и ряд
«‹ Назад · готово · Дальше ›». Тоже из кэша.
--builds — фон сборок: две строки карточек (значки героев), под чертой разбор выбранной (название,
предметы, кнопки «Разложить», «Посмотреть», «Удалить») и широкая «Сохранить текущую». Из кэша.
--view — просмотр сборки: фон рюкзака с надписью «СБОРКА» вместо «РЮКЗАК». Из кэша.
--relic — выбор реликвии: три карточки (значок, редкость), разбор выбранной, ряд «что ещё может выпасть» и
золотая «Взять реликвию». Из кэша.
"""
import sys
import cv2
import numpy as np

import materials as M
import patchfill

sys.path.insert(0, str(__import__('pathlib').Path(__file__).resolve().parents[1]))
import ui_font  # noqa: E402

import os
from pathlib import Path

SRC, HERO_MASK, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
SCREENS = {'--shop': 'shop', '--recipes': 'recipes', '--builds': 'builds', '--view': 'build', '--relic': 'relic'}
SCREEN = next((name for flag, name in SCREENS.items() if flag in sys.argv), None)
SHOP = SCREEN == 'shop'
RECIPES = SCREEN == 'recipes'
BUILDS = SCREEN == 'builds'
RELIC = SCREEN == 'relic'
GRID = SCREEN in (None, 'build')                    # в окне клетки рюкзака 9x6
REUSE = '--reuse' in sys.argv or '--nohero' in sys.argv or SCREEN is not None
NOHERO = '--nohero' in sys.argv
PREFIX = SCREEN + '_' if SCREEN else 'backpack_'
CACHE = Path(OUT) / 'cache'
CACHE.mkdir(parents=True, exist_ok=True)
S = 1672 / 640.0          # px картинки на 1 px GUI
R = 4                     # текселей фона на 1 px GUI
K = R / S                 # картинка → холст
CW, CH = 640, 360
WX, WY = 232, 69

pic = cv2.imread(SRC)
PH, PW = pic.shape[:2]
hero_m = np.load(HERO_MASK).astype(bool)


def hexc(h):
    h = h.lstrip('#')
    return np.array([int(h[4:6], 16), int(h[2:4], 16), int(h[0:2], 16)], np.float32)


# ---------------------------------------------------------------- раскладка (px GUI)
# вкладок на фоне нет: полосу кнопок сверху рисует плагин игрокам с клиентским модом — там они кликаются
TAB_Y = (47, 63)
CHIPS = [(338, 386), (389, 419), (422, 472)]
STATS = (82, 67, 228, 193)
RELICS = (82, 197, 228, 290)
BACK = (232, 67, 408, 197)
STORE = (232, 199, 408, 290)
LEVEL = (412, 67, 558, 114)
NEXT = (412, 234, 558, 290)
HINTS = (82, 294, 558, 309)
HERO_CX, HERO_BOTTOM, HERO_SCALE = 499.0, 238.1, 1.15

# старые места на картинке (px картинки)
OLD_TABS = [(192, 162, 322, 208), (326, 162, 448, 208), (452, 162, 556, 208), (561, 162, 672, 208),
            (677, 162, 806, 208)]
OLD_CHIPS = [(867, 162, 998, 208), (1002, 162, 1086, 208), (1090, 162, 1190, 208)]
O_STATS = (193, 225, 586, 549)
O_RELICS = (193, 555, 586, 749)
O_CENTER = (600, 225, 1009, 749)
O_LEVEL = (1024, 224, 1406, 336)
O_NEXT = (1024, 620, 1406, 750)
O_HINTS = (193, 758, 1403, 805)
OLD_UI = OLD_TABS + OLD_CHIPS + [(189, 221, 590, 552), (189, 552, 590, 752), (596, 221, 1013, 753),
                                 (1020, 220, 1410, 340), (1020, 616, 1410, 753), (189, 755, 1406, 807)]

# ---------------------------------------------------------------- сцена без старых панелей
yy, xx = np.mgrid[0:PH, 0:PW]
m_ui = np.zeros((PH, PW), bool)
for x0, y0, x1, y1 in OLD_UI:
    m_ui[y0:y1, x0:x1] = True
m_hero = cv2.dilate(hero_m.astype(np.uint8), np.ones((7, 7), np.uint8)) > 0
gone = m_ui | m_hero
SCENE_CACHE, NOHERO_CACHE = CACHE / 'scene_pic.png', CACHE / 'scene_nohero_pic.png'
REUSE = REUSE and SCENE_CACHE.exists() and NOHERO_CACHE.exists()
scene = cv2.imread(str(SCENE_CACHE)) if REUSE else cv2.inpaint(pic, gone.astype(np.uint8) * 255, 6, cv2.INPAINT_TELEA)

# новый Бастион: где он ляжет на картинке (для расчёта открытых мест)
hy, hx = np.nonzero(hero_m)
hx0, hx1, hy0, hy1 = hx.min(), hx.max() + 1, hy.min(), hy.max() + 1
hcx = (hx0 + hx1) / 2
A_pic = np.float32([[HERO_SCALE, 0, HERO_CX * S - hcx * HERO_SCALE],
                    [0, HERO_SCALE, HERO_BOTTOM * S - hy1 * HERO_SCALE]])
new_hero_pic = cv2.warpAffine(hero_m.astype(np.uint8), A_pic, (PW, PH), flags=cv2.INTER_NEAREST) > 0

cover = np.zeros((PH, PW), bool)
for x0, y0, x1, y1 in ([(a, TAB_Y[0], b, TAB_Y[1]) for a, b in CHIPS]
                       + [STATS, RELICS, BACK, STORE, LEVEL, NEXT, HINTS]):
    cover[int(y0 * S) + 2:int(y1 * S) - 2, int(x0 * S) + 2:int(x1 * S) - 2] = True
cover_panels = cover.copy()
cover |= cv2.erode(new_hero_pic.astype(np.uint8), np.ones((5, 5), np.uint8)) > 0
exposed = gone & ~cover
n, lab, st, _ = cv2.connectedComponentsWithStats(exposed.astype(np.uint8))
print('открытых кусков', n - 1, 'px', int(exposed.sum()))
for i in range(1, n if not REUSE else 1):
    x, y, w, h, area = st[i]
    if area < 3:
        continue
    pad = 110
    box = (max(0, x - pad), max(0, y - pad), min(PW, x + w + pad), min(PH, y + h + pad))
    scene = patchfill.fill(scene, lab == i, box, p=11, forbid=gone)
if not REUSE:
    cv2.imwrite(str(SCENE_CACHE), scene)
    # без героя: место под новым Бастионом тоже заполнить сценой
    under = gone & ~exposed & ~cover_panels
    nohero = scene.copy()
    n2, lab2, st2, _ = cv2.connectedComponentsWithStats(under.astype(np.uint8))
    for i in range(1, n2):
        x, y, w, h, area = st2[i]
        if area < 3:
            continue
        pad = 120
        bx = (max(0, x - pad), max(0, y - pad), min(PW, x + w + pad), min(PH, y + h + pad))
        nohero = patchfill.fill(nohero, lab2 == i, bx, p=11, forbid=gone)
    cv2.imwrite(str(NOHERO_CACHE), nohero)
scene_nohero = cv2.imread(str(NOHERO_CACHE))

# ---------------------------------------------------------------- холст
W, H = CW * R, CH * R
canvas = cv2.resize(scene_nohero if NOHERO else scene, (W, H), interpolation=cv2.INTER_LANCZOS4).astype(np.float32)


def blend(dst, x, y, rgba):
    """RGBA (float, альфа 0..1) поверх холста; x, y — тексели, можно за краем."""
    h, w = rgba.shape[:2]
    x0, y0, x1, y1 = max(0, x), max(0, y), min(dst.shape[1], x + w), min(dst.shape[0], y + h)
    if x1 <= x0 or y1 <= y0:
        return
    src = rgba[y0 - y:y1 - y, x0 - x:x1 - x]
    a = src[..., 3:4]
    dst[y0:y1, x0:x1] = dst[y0:y1, x0:x1] * (1 - a) + src[..., :3] * a


# Бастион: вырез с мягким краем, крупнее, по центру правой колонки
cut = pic[hy0:hy1, hx0:hx1].astype(np.float32)
alpha = cv2.GaussianBlur(hero_m[hy0:hy1, hx0:hx1].astype(np.float32), (0, 0), 0.7)
k = K * HERO_SCALE
size = (int(round((hx1 - hx0) * k)), int(round((hy1 - hy0) * k)))
pre = cv2.resize(cut * alpha[..., None], size, interpolation=cv2.INTER_CUBIC)
al = np.clip(cv2.resize(alpha, size, interpolation=cv2.INTER_CUBIC), 0, 1)
hero_rgba = np.dstack([np.clip(pre / np.maximum(al[..., None], 1e-3), 0, 255), al])
if not NOHERO:
    blend(canvas, int(round(HERO_CX * R - size[0] / 2)), int(round(HERO_BOTTOM * R - size[1])), hero_rgba)


# ---------------------------------------------------------------- панели
def rrect(x0, y0, x1, y1, rad):
    """Маска скруглённого прямоугольника в текселях (размер холста не нужен — локально)."""
    w, h = x1 - x0, y1 - y0
    y, x = np.mgrid[0:h, 0:w] + 0.5
    dx = np.maximum(np.maximum(rad - x, x - (w - rad)), 0)
    dy = np.maximum(np.maximum(rad - y, y - (h - rad)), 0)
    return (dx * dx + dy * dy) <= rad * rad


def box(g, fill, a, border=None, top=None, bottom=None, rad=2.2, bw=2, inner=None, shadow=0.0):
    """Панель по px GUI: заливка с прозрачностью, рамка bw текселей, светлее сверху, темнее снизу."""
    x0, y0, x1, y1 = (int(round(v * R)) for v in g)
    m = rrect(x0, y0, x1, y1, rad * R)
    h, w = m.shape
    if shadow:
        sh = cv2.GaussianBlur(np.pad(m.astype(np.float32), 8), (0, 0), 4) * shadow
        blend(canvas, x0 - 8 + 2, y0 - 8 + 3, np.dstack([np.zeros(sh.shape + (3,), np.float32), sh]))
    rgba = np.zeros((h, w, 4), np.float32)
    rgba[m, :3] = fill
    rgba[m, 3] = a
    if inner is not None:
        e1 = cv2.erode(m.astype(np.uint8), np.ones((3, 3), np.uint8), iterations=bw) > 0
        e2 = cv2.erode(e1.astype(np.uint8), np.ones((3, 3), np.uint8)) > 0
        ring = e1 & ~e2
        rgba[ring, :3] = inner
        rgba[ring, 3] = max(a, 0.9)
    if border is not None:
        e = cv2.erode(m.astype(np.uint8), np.ones((3, 3), np.uint8), iterations=bw) > 0
        ring = m & ~e
        col = np.broadcast_to(border, (h, w, 3)).copy()
        yy_ = np.mgrid[0:h, 0:w][0]
        if top is not None:
            col[yy_ < h * 0.35] = top
        if bottom is not None:
            col[yy_ > h * 0.65] = bottom
        rgba[ring, :3] = col[ring]
        rgba[ring, 3] = 1.0
    blend(canvas, x0, y0, rgba)


# материалы (materials.py): панели — доски в раме с латунной кромкой, плашки — кожа со строчкой,
# клетки — каменные плитки
def seed_of(g):
    return int(sum(v * k for v, k in zip(g, (7, 13, 17, 19)))) & 0x7FFFFFFF


def drop_shadow(x0, y0, m, strength):
    sh = cv2.GaussianBlur(np.pad(m.astype(np.float32), 8), (0, 0), 4) * strength
    blend(canvas, x0 - 8 + 2, y0 - 8 + 3, np.dstack([np.zeros(sh.shape + (3,), np.float32), sh]))


def material(g, rgba, shadow=0.0):
    """Готовую плашку материала (RGBA) — на холст в прямоугольник g (px GUI)."""
    x0, y0 = int(round(g[0] * R)), int(round(g[1] * R))
    if shadow:
        drop_shadow(x0, y0, rgba[..., 3] > 0, shadow)
    blend(canvas, x0, y0, rgba)


def size(g):
    x0, y0, x1, y1 = (int(round(v * R)) for v in g)
    return x1 - x0, y1 - y0


def panel(g):
    material(g, M.panel(*size(g), seed_of(g)), shadow=0.55)


def sub(g, a=0.55):
    """Утопленная кожаная вставка (блок «Ур.», реликвии, комплекты, счётчики)."""
    w, h = size(g)
    material(g, M.plate(w, h, 'dark', seed_of(g), recess=True, stitch=min(w, h) > 10 * R, alpha=min(1.0, 0.5 + a * 0.9)))


def leather(g, kind='brown', rim='dark', stitch=True, shadow=0.0, recess=False):
    """Кожаная плашка (кнопки, строки, полоса подсказок)."""
    material(g, M.plate(*size(g), kind, seed_of(g), rim=rim, stitch=stitch, recess=recess), shadow=shadow)


for x0, x1 in CHIPS:
    leather((x0, TAB_Y[0], x1, TAB_Y[1]), 'dark', rim='brass', stitch=False, shadow=0.35)
for g in (STATS, RELICS, BACK, STORE, LEVEL, NEXT):
    panel(g)
leather(HINTS, 'brown', shadow=0.35)


def hline(x0, x1, y, col, a=1.0, t=3):
    canvas[int(y * R) - t // 2:int(y * R) - t // 2 + t, int(x0 * R):int(x1 * R)] = \
        canvas[int(y * R) - t // 2:int(y * R) - t // 2 + t, int(x0 * R):int(x1 * R)] * (1 - a) + col * a


def vline(x, y0, y1, col, a=1.0, t=3):
    sl = (slice(int(y0 * R), int(y1 * R)), slice(int(x * R) - t // 2, int(x * R) - t // 2 + t))
    canvas[sl] = canvas[sl] * (1 - a) + col * a


DIV = M.GROOVE
DIV_HI = hexc('#9a6c44')
# статистика: сетка 2x3 с разделителями-канавками
SX0, SY0, SX1, SY1 = STATS
ROWS = [SY0 + 18.5, SY0 + 54.5, SY0 + 90.5]
for y in ROWS:
    hline(SX0 + 5, SX1 - 5, y, DIV)
    hline(SX0 + 5, SX1 - 5, y + 0.75, DIV_HI, a=0.5, t=1)
vline((SX0 + SX1) / 2, ROWS[0], SY1 - 5, DIV)
vline((SX0 + SX1) / 2 + 0.75, ROWS[0], SY1 - 5, DIV_HI, a=0.5, t=1)

# реликвии: счётчик, ряд ячеек, блок комплектов
RX0, RY0, RX1, RY1 = RELICS
sub((RX1 - 28, RY0 + 4, RX1 - 6, RY0 + 15))
sub((RX0 + 6, RY0 + 19, RX1 - 6, RY0 + 39))
sub((RX0 + 6, RY0 + 42, RX1 - 6, RY1 - 5))


def cell(fx, fy, line=None, inside=None, a=0.92):
    """Каменная плитка 18x18 px GUI с левым верхним углом fx, fy (как рамка слота у Minecraft).

    a < 0.9 — плитка темнее (лотки «для обзора»); line и inside остались от прежнего вида и не нужны.
    """
    x0, y0 = int(round(fx * R)), int(round(fy * R))
    n = 18 * R
    tile = M.stone(n, seed_of((fx, fy, 18, 18)), dim=0.82 if a < 0.9 else 1.0)
    blend(canvas, x0, y0, np.dstack([tile, np.ones((n, n), np.float32)]))


def rim(fx, fy):
    """Латунная оправа поверх каменной плитки: клетка результата, значок реликвии."""
    x0, y0 = int(round(fx * R)), int(round(fy * R))
    n = 18 * R
    m = M.rounded(n, n, 1.4 * R)
    edge = M.ring(m, max(2, R // 2 + 1))
    rgba = np.zeros((n, n, 4), np.float32)
    rgba[..., :3] = M.brass(n, n, seed_of((fx, fy, 1, 1)))
    rgba[..., 3] = edge
    blend(canvas, x0, y0, rgba)


# плашки экранов: строки списков — тёмная кожа, кнопки — коричневая, главная кнопка — зелёная или светлая
# с латунным кантом, лотки — утопленная кожа (sub)
def row(g):
    leather(g, 'dark', shadow=0.25)


def button(g, kind='brown', rim_kind='dark'):
    leather(g, kind, rim=rim_kind, shadow=0.35)


RELIC_CELLS = [((RX0 + RX1) / 2 - 49 + i * 20, RY0 + 20) for i in range(5)]
for fx, fy in RELIC_CELLS:
    cell(fx, fy)

# рюкзак 9x6 и хранилище 9x3 + ряд кнопок: рамки ровно по слотам сундука
TOP_CELLS = [(WX + 7 + 18 * c, WY + 17 + 18 * r) for r in range(6) for c in range(9)]
INV_CELLS = [(WX + 7 + 18 * c, WY + 138 + 18 * r) for r in range(3) for c in range(9)]
BAR_CELLS = [(WX + 7 + 18 * c, WY + 196) for c in range(9)]
for fx, fy in INV_CELLS + (TOP_CELLS if GRID else []):
    cell(fx, fy)

# магазин: пять карточек (товар, ценник, метка рецепта) через колонку, под ними строка шансов
# (её пишет плагин), ниже четыре плашки по 4 слота: Обновить, Крафт, Изгнание, Выкуп
CARD_COLS = [0, 2, 4, 6, 8]
PLATES = [(0, 4), (5, 4), (0, 5), (5, 5)]          # (первая колонка, ряд) — значок в первом слоте
if SHOP:
    for c in CARD_COLS:
        fx = WX + 7 + 18 * c
        sub((fx - 3, WY + 15, fx + 21, WY + 17 + 54 + 2))                                # лоток карточки
        for r in range(3):
            cell(fx, WY + 17 + 18 * r)
    for c, r in PLATES:
        fx, fy = WX + 7 + 18 * c, WY + 17 + 18 * r
        button((fx - 1, fy + 0.5, fx + 73, fy + 17.5))
        cell(fx, fy)
# рецепты: пять строк — лоток на два разных ингредиента (одинаковые — стопкой), стрелка, клетка
# результата, справа место под название и состояние (пишет плагин); внизу плашки «Назад», «Дальше»
RECIPE_ROWS = 5
NAV = [(0, 5), (6, 5)]                              # (первая колонка, ряд), по 3 слота


def arrow(cx, cy, color, a=0.95):
    """Стрелка «→» с центром cx, cy (px GUI): древко и наконечник."""
    n = 14 * R
    blk = np.zeros((n, n, 4), np.float32)
    m = np.zeros((n, n), np.uint8)
    c = n // 2
    cv2.rectangle(m, (int(1.5 * R), c - R), (int(9 * R), c + R - 1), 255, -1)
    cv2.fillPoly(m, [np.array([(int(8 * R), c - int(3.6 * R)), (int(12.5 * R), c), (int(8 * R), c + int(3.6 * R))],
                              np.int32)], 255)
    blk[..., :3] = color
    blk[..., 3] = (m > 0) * a
    sh = np.zeros_like(blk)
    sh[..., 3] = np.clip(cv2.dilate((m > 0).astype(np.float32), np.ones((3, 3), np.uint8)) * 0.7, 0, 1)
    X, Y = int(round(cx * R)) - c, int(round(cy * R)) - c
    blend(canvas, X + 2, Y + 2, sh)
    blend(canvas, X, Y, blk)


if RECIPES:
    for r in range(RECIPE_ROWS):
        fx0, fy = WX + 7, WY + 17 + 18 * r
        row((fx0 - 1, fy + 0.5, fx0 + 163, fy + 17.5))
        sub((fx0 + 0.5, fy + 1.5, fx0 + 35.5, fy + 16.5))                               # лоток ингредиентов
        for c in range(2):
            cell(fx0 + 18 * c, fy, a=0.75)
        arrow(fx0 + 18 * 2 + 9, fy + 9, hexc('#e2b44e'))
        cell(fx0 + 18 * 3, fy)
        rim(fx0 + 18 * 3, fy)                                                            # результат
    for c, r in NAV:
        fx, fy = WX + 7 + 18 * c, WY + 17 + 18 * r
        button((fx - 1, fy + 0.5, fx + 55, fy + 17.5))
# сборки: две строки карточек (значок героя; выбранную плагин обводит рамкой), черта, строка разбора
# (название, состояние, дата и состав — пишет плагин), ряд предметов сборки, три кнопки и «Сохранить»
BUILD_ACTIONS = [(0, 4), (3, 4), (6, 4)]            # (первая колонка, ряд), по 3 слота
if BUILDS:
    fx0 = WX + 7
    sub((fx0 - 2.5, WY + 15, fx0 + 164.5, WY + 17 + 36 + 2))                            # лоток карточек
    for r in range(2):
        for c in range(9):
            cell(fx0 + 18 * c, WY + 17 + 18 * r)
    fy = WY + 17 + 18 * 2
    row((fx0 - 1, fy + 0.5, fx0 + 163, fy + 17.5))                                       # разбор сборки
    fy = WY + 17 + 18 * 3
    sub((fx0 - 1, fy + 0.5, fx0 + 163, fy + 17.5))                                       # предметы сборки
    for c in range(9):
        cell(fx0 + 18 * c, fy, a=0.75)
    for c, r in BUILD_ACTIONS:
        fx, fy = WX + 7 + 18 * c, WY + 17 + 18 * r
        button((fx + (1 if c else -1), fy + 0.5, fx + (53 if c < 6 else 55), fy + 17.5))
    fy = WY + 17 + 18 * 5
    button((fx0 - 1, fy + 0.5, fx0 + 163, fy + 17.5), 'green', 'brass')                  # Сохранить
# реликвия: три карточки на одной панели (значок в средней колонке, под ним редкость — пишет плагин;
# выбранную плагин обводит рамкой), разбор выбранной (название и описание), ряд реликвий, которые ещё могут
# выпасть, и золотая «Взять реликвию»
RELIC_ICONS = [1, 4, 7]                             # колонка значка карточки, ряд 0
if RELIC:
    fx0 = WX + 7
    sub((fx0 - 2.5, WY + 15, fx0 + 164.5, WY + 17 + 36 + 2))                            # лоток карточек
    for x in (fx0 + 54, fx0 + 108):
        vline(x, WY + 19, WY + 17 + 36 - 2, DIV, a=0.9, t=2)
        vline(x + 0.75, WY + 19, WY + 17 + 36 - 2, DIV_HI, a=0.35, t=1)
    for c in RELIC_ICONS:
        fx = fx0 + 18 * c
        glow = np.zeros((36 * R, 36 * R, 4), np.float32)
        g = np.zeros((36 * R, 36 * R), np.float32)
        cv2.circle(g, (18 * R, 18 * R), 13 * R, 1.0, -1)
        g = cv2.GaussianBlur(g, (0, 0), 4 * R)
        glow[..., :3] = hexc('#e2b44e')
        glow[..., 3] = g * 0.3
        blend(canvas, int((fx - 9) * R), int((WY + 17 - 9) * R), glow)
        cell(fx, WY + 17)
        rim(fx, WY + 17)
    fy = WY + 17 + 18 * 2
    row((fx0 - 1, fy + 3.5, fx0 + 163, fy + 35.5))                                       # разбор реликвии
    fy = WY + 17 + 18 * 4
    sub((fx0 - 1, fy + 0.5, fx0 + 163, fy + 17.5))                                       # что ещё может выпасть
    for c in range(9):
        cell(fx0 + 18 * c, fy, a=0.75)
    fy = WY + 17 + 18 * 5
    button((fx0 - 1, fy + 0.5, fx0 + 163, fy + 17.5), 'tan', 'brass')                    # Взять
# ряд кнопок без клеток: им плагин закрывает этот ряд у игроков с модом (кнопки у них сверху)
BAR_COVER = (WX + 6, WY + 195, WX + 170, WY + 215)
if not NOHERO and not SCREEN:
    bx0, by0, bx1, by1 = (int(v * R) for v in BAR_COVER)
    cv2.imwrite(OUT + 'backpack_bar_cover_r4.png', np.clip(canvas[by0:by1, bx0:bx1], 0, 255).astype(np.uint8))

# ярлык хранилища на раме (справа на нём плагин рисует стрелку ▲/▼ игрокам с модом) и крышка, которой
# хранилище сворачивается: вертикальные доски, латунные полосы, кожаная табличка под число предметов
STORE_TAB = (STORE[0] + 4, STORE[1] - 1.2, STORE[0] + 61, STORE[1] + 8)
LID = (236, 207, 404, 262)
LID_SHADOW = 3


def lid():
    """Крышка хранилища (BGRA uint8) с тенью снизу: build_screen.py режет из неё кадры сдвига."""
    x0, y0, x1, y1 = LID
    w, h = (x1 - x0) * R, (y1 - y0) * R
    m = M.rounded(w, h, 1.6 * R)
    body = M.wood(h, w, 4242, 'panel', plank=14, vertical=True) * M.shade(h, 1.1, 0.82)
    for sy in (5, h // R - 9):                                  # латунные полосы с заклёпками
        band = slice(sy * R, (sy + 3) * R)
        body[band] = M.brass(3 * R, w, sy) * M.shade(3 * R, 1.15, 0.8)
        for cx in range(6, w // R - 4, 14):
            cv2.circle(body, (cx * R, sy * R + 3 * R // 2), R // 2 + 1, tuple(float(v) for v in hexc('#4a3014')), -1,
                       cv2.LINE_AA)
    px0, py0, pw, ph = w // 2 - 48 * R, (227 - y0) * R, 96 * R, 14 * R    # табличка под «В хранилище: N»
    plaque = M.plate(pw, ph, 'dark', 77, rim='brass', stitch=True)
    a = plaque[..., 3:4]
    body[py0:py0 + ph, px0:px0 + pw] = body[py0:py0 + ph, px0:px0 + pw] * (1 - a) + plaque[..., :3] * a
    edge = M.ring(m, 2)
    body[edge] = M.vgrad(h, w, [hexc('#7a5434'), hexc('#2a180c'), hexc('#0c0703')])[edge]
    out = np.zeros((h + LID_SHADOW * R, w, 4), np.float32)
    out[:h, :, :3] = body
    out[:h, :, 3] = m
    fade = np.linspace(0.55, 0, LID_SHADOW * R, dtype=np.float32)[:, None]
    out[h:, R:w - R, 3] = np.broadcast_to(fade, (LID_SHADOW * R, w - 2 * R))
    out[..., 3] = np.clip(out[..., 3], 0, 1) * 255
    return np.clip(out, 0, 255).astype(np.uint8)


if not NOHERO and not SCREEN:
    cv2.imwrite(OUT + 'backpack_storage_lid_r4.png', lid())
for fx, fy in BAR_CELLS:
    cell(fx, fy, line=hexc('#2b4a5a'), inside=hexc('#0b1820'))
sub((BACK[2] - (40 if GRID else 48), BACK[1] + 4, BACK[2] - 7, BACK[1] + 16))

# карточка уровня: блок «Ур.», плашка класса, дорожка опыта
LX0, LY0, LX1, LY1 = LEVEL
sub((LX0 + 7, LY0 + 6, LX0 + 34, LY0 + 31))
leather((LX0 + 42, LY0 + 23, LX0 + 89, LY0 + 33), 'red', stitch=False)
leather((LX0 + 7, LY1 - 8, LX1 - 7, LY1 - 5), 'dark', rim='brass', stitch=False, recess=True)


# ---------------------------------------------------------------- куски картинки
def piece(bx, mode='text', color=None, thr=None):
    """Вырезает надпись или значок с тёмной панели: альфа по отличию от фона рамки куска."""
    x0, y0, x1, y1 = bx
    p = pic[y0:y1, x0:x1].astype(np.float32)
    ring = np.concatenate([p[0], p[-1], p[:, 0], p[:, -1]])
    bg = np.median(ring, 0)
    d = p - bg
    if mode == 'text':
        flat = p.reshape(-1, 3)
        top = flat[np.argsort(flat.sum(1))[-max(1, len(flat) // 8):]].mean(0)
        c = top if color is None else color
        v = c - bg
        a = np.clip((d * v).sum(2) / max(float((v * v).sum()), 1.0), 0, 1)
        a = np.clip((a - 0.06) / 0.94, 0, 1)
        rgb = np.broadcast_to(c, p.shape).astype(np.float32)
    else:
        a = np.clip(np.sqrt((d * d).sum(2)) / (thr or 80.0), 0, 1)
        a = np.where(a < 0.12, 0, a)
        rgb = np.clip(bg + d / np.maximum(a[..., None], 0.05), 0, 255)
    return np.dstack([rgb, a]).astype(np.float32)


def put(rgba, gx, gy, scale=1.0, shadow=0.0, target=None):
    target = canvas if target is None else target
    k = K * scale
    h, w = rgba.shape[:2]
    size = (max(1, int(round(w * k))), max(1, int(round(h * k))))
    a = rgba[..., 3]
    pre = cv2.resize(rgba[..., :3] * a[..., None], size, interpolation=cv2.INTER_CUBIC)
    al = np.clip(cv2.resize(a, size, interpolation=cv2.INTER_CUBIC), 0, 1)
    big = np.dstack([np.clip(pre / np.maximum(al[..., None], 1e-3), 0, 255), al])
    X, Y = int(round(gx * R)), int(round(gy * R))
    if shadow:
        sh = np.zeros_like(big)
        sh[..., 3] = np.clip(cv2.dilate(al, np.ones((3, 3), np.uint8)) * shadow, 0, 1)
        blend(target, X + 2, Y + 2, sh)
    blend(target, X, Y, big)


def mapper(old, new):
    """Перенос точки картинки из старой панели в новую (px GUI)."""
    ox0, oy0, ox1, oy1 = old
    nx0, ny0, nx1, ny1 = new
    return lambda x, y: (nx0 + (x - ox0) / (ox1 - ox0) * (nx1 - nx0), ny0 + (y - oy0) / (oy1 - oy0) * (ny1 - ny0))


def move(bx, m, mode='text', scale=1.0, shadow=0.0, target=None, **kw):
    gx, gy = m(bx[0], bx[1])
    put(piece(bx, mode, **kw), gx, gy, scale, shadow, target)


GOLD = hexc('#f2cf7a')
# плашки
CHIP_ICONS = [(876, 170, 914, 201), (1012, 170, 1046, 201), (1100, 170, 1142, 201)]
for (ix0, iy0, ix1, iy1), (nx0, nx1) in zip(CHIP_ICONS, CHIPS):
    put(piece((ix0, iy0, ix1, iy1), 'icon'), nx0 + 3, TAB_Y[0] + 2.2)

ms = mapper(O_STATS, STATS)
move((211, 237, 380, 266), ms, shadow=0.8, color=GOLD)                                  # СТАТИСТИКА
for bx in [(258, 289, 312, 315), (443, 289, 520, 315), (258, 381, 312, 407), (443, 381, 530, 407),
           (258, 471, 342, 497), (443, 471, 499, 497)]:
    move(bx, ms)                                                                          # подписи
for bx in [(214, 283, 254, 322), (403, 283, 440, 319), (216, 376, 249, 416), (403, 379, 441, 414),
           (215, 466, 252, 509), (403, 466, 442, 506)]:
    move(bx, ms, 'icon')                                                                  # значки

mr = mapper(O_RELICS, RELICS)
gx, gy = mr(211, 567)
put(piece((211, 567, 347, 597), color=GOLD), RELICS[0] + 8, RELICS[1] + 4.5, shadow=0.8)  # РЕЛИКВИИ



def pixel_text(text, gx, gy, color, height=8, shadow=0.8):
    """Надпись пиксельным шрифтом заголовков (5x7, растянут до высоты букв примера), как put()."""
    w = ui_font.width(text)
    px = [[None] * (w + 2) for _ in range(9)]
    ui_font.draw(px, 0, 0, text, (1, 1, 1, 255), shadow=None)
    mask = np.array([[1.0 if v else 0.0 for v in row] for row in px], np.float32)[:7, :w]
    a = cv2.resize(mask, (w * R, height * R), interpolation=cv2.INTER_NEAREST)
    big = np.dstack([np.broadcast_to(color, a.shape + (3,)), a]).astype(np.float32)
    X, Y = int(round(gx * R)), int(round(gy * R))
    if shadow:
        sh = np.zeros_like(big)
        sh[..., 3] = np.clip(cv2.dilate(a, np.ones((3, 3), np.uint8)) * shadow, 0, 1)
        blend(canvas, X + 2, Y + 2, sh)
    blend(canvas, X, Y, big)


if SHOP:
    pixel_text('МАГАЗИН', BACK[0] + 9, BACK[1] + 7, GOLD)                                  # МАГАЗИН
elif RECIPES:
    pixel_text('РЕЦЕПТЫ', BACK[0] + 9, BACK[1] + 7, GOLD)                                  # РЕЦЕПТЫ
elif BUILDS:
    pixel_text('СБОРКИ', BACK[0] + 9, BACK[1] + 7, GOLD)                                   # СБОРКИ
elif SCREEN == 'build':
    pixel_text('СБОРКА', BACK[0] + 9, BACK[1] + 7, GOLD)                                   # СБОРКА
elif RELIC:
    pixel_text('РЕЛИКВИЯ', BACK[0] + 9, BACK[1] + 7, GOLD)                                 # РЕЛИКВИЯ
else:
    put(piece((618, 236, 778, 266), color=GOLD), BACK[0] + 7, BACK[1] + 5, shadow=0.8)   # РЮКЗАК
leather(STORE_TAB, 'dark', rim='brass', stitch=False, shadow=0.4)                     # ярлык на раме
put(piece((618, 516, 760, 546), color=GOLD), STORE[0] + 7, STORE[1] + 0.6, scale=0.74, shadow=0.6)

ml = mapper(O_LEVEL, LEVEL)
move((1058, 244, 1095, 272), ml)                                                          # Ур.
mn = mapper(O_NEXT, NEXT)
move((1041, 632, 1240, 664), mn, shadow=0.8, color=GOLD)                                  # СЛЕДУЮЩИЙ БОЙ

# строку подсказок внизу рисует плагин (живые подсказки по ситуации), в фоне — только пустая плашка

bg_img = np.clip(canvas, 0, 255).astype(np.uint8)
cv2.imwrite(OUT + PREFIX + ('bg_r4_nohero.png' if NOHERO else 'bg_r4.png'), bg_img)
if SCREEN:
    cv2.imwrite(OUT + PREFIX + 'preview_gui4.png', bg_img[45 * R:315 * R, 80 * R:560 * R])
    print('ok', SCREEN, 'nohero' if NOHERO else '')
    sys.exit(0)
if NOHERO:
    print('ok nohero')
    sys.exit(0)

# ---------------------------------------------------------------- предпросмотр: живые данные и предметы
live = canvas.copy()
for bx in [(250, 319, 320, 356), (431, 319, 474, 356), (250, 411, 274, 448), (431, 411, 482, 448),
           (254, 501, 334, 539), (431, 501, 499, 539)]:
    move(bx, ms, target=live, color=hexc('#ffffff'))
move((516, 571, 567, 595), mr, target=live, color=GOLD)                                   # 2/5
SETS = [((219, 659, 316, 680), (517, 665, 561, 693), 432 / 508), ((219, 699, 294, 723), (520, 704, 561, 733), 375 / 508)]
for i, (name, cnt, frac) in enumerate(SETS):
    y = RELICS[1] + 45 + i * 14
    put(piece(name, color=hexc('#ffffff')), RELICS[0] + 10, y, target=live)
    c = piece(cnt, color=hexc('#ffffff'))
    put(c, RELICS[2] - 10 - c.shape[1] / S, y, target=live)
    bx0, bx1, by = RELICS[0] + 10, RELICS[2] - 30, y + 10
    live[int(by * R):int(by * R) + 7, int(bx0 * R):int(bx1 * R)] = hexc('#0b1820')
    live[int(by * R) + 1:int(by * R) + 6, int(bx0 * R):int((bx0 + (bx1 - bx0) * frac) * R)] = hexc('#e9b443')
    live[int(by * R) + 1:int(by * R) + 3, int(bx0 * R):int((bx0 + (bx1 - bx0) * frac) * R)] = hexc('#ffd977')
put(piece((903, 238, 978, 266), color=GOLD), BACK[2] - 36, BACK[1] + 5.2, target=live)    # 7/54
move((1064, 272, 1092, 306), ml, target=live, color=hexc('#ffffff'))                      # 3
move((1131, 241, 1272, 279), ml, target=live, color=hexc('#ffffff'))                      # Бастион
pc = piece((1149, 285, 1244, 305), color=hexc('#e8f4fa'))
put(pc, LEVEL[0] + 65.5 - pc.shape[1] / S / 2, LEVEL[1] + 24.3, target=live)              # Защитник
move((1336, 284, 1389, 309), ml, target=live, color=hexc('#ffffff'))                      # 40%
bx0, bx1, by = LEVEL[0] + 7, LEVEL[2] - 7, LEVEL[3] - 8
live[int(by * R) + 3:int(by * R) + 10, int(bx0 * R) + 3:int((bx0 + (bx1 - bx0) * 0.4) * R)] = hexc('#e9b443')
live[int(by * R) + 3:int(by * R) + 6, int(bx0 * R) + 3:int((bx0 + (bx1 - bx0) * 0.4) * R)] = hexc('#ffd977')
move((1096, 664, 1199, 704), mn, target=live, color=hexc('#ffffff'))                      # Эльма
move((1316, 668, 1377, 704), mn, target=live, color=GOLD)                                 # ур. 3
move((1096, 704, 1319, 739), mn, target=live)                                             # 4 Победы · 2 Жизни
for (vx0, vy0, vx1, vy1), (nx0, nx1), dx in zip([(915, 172, 965, 200), (1050, 172, 1068, 200), (1143, 172, 1175, 200)], CHIPS, (17, 17, 19.5)):
    put(piece((vx0, vy0, vx1, vy1), color=hexc('#ffffff')), nx0 + dx, TAB_Y[0] + 2.6, target=live)

ITEM = 'D:/Backpack_Brawl/backpack-arena/resourcepack/assets/backpackarena/textures/item/'


def icon(name, fx, fy):
    im = cv2.imread(ITEM + name + '.png', cv2.IMREAD_UNCHANGED).astype(np.float32)
    if im.shape[0] != 16 * R:
        im = cv2.resize(im, (16 * R, 16 * R), interpolation=cv2.INTER_NEAREST)
    rgba = np.dstack([im[..., :3], im[..., 3] / 255.0])
    blend(live, int((fx + 1) * R), int((fy + 1) * R), rgba)


for (c, r), name in {(0, 0): 'iron_sword', (1, 0): 'shield', (3, 1): 'healing_potion', (4, 1): 'diamond',
                     (6, 2): 'apple', (2, 3): 'iron_chestplate', (7, 4): 'swiftness_potion'}.items():
    icon(name, *TOP_CELLS[r * 9 + c])
icon('arrow_bundle', *INV_CELLS[0])
icon('amethyst_shard', *INV_CELLS[1])
for c, name in enumerate([None, 'ui_reroll', 'ui_gold', 'ui_shop', 'ui_backpack', 'ui_craft', 'spellbook',
                          'ui_battle', 'ui_heart']):
    if name:
        icon(name, *BAR_CELLS[c])
icon('relic_fire_crystal', *RELIC_CELLS[0])
icon('relic_forest_charm', *RELIC_CELLS[1])

full = np.clip(live, 0, 255).astype(np.uint8)
cv2.imwrite(OUT + 'backpack_preview_full.png', full)
# как видит игрок 1920x1080: масштаб 4 — вырез 480x270 вокруг окна; масштаб 3 — весь холст 640x360
cv2.imwrite(OUT + 'backpack_preview_gui4.png', full[45 * R:315 * R, 80 * R:560 * R])
cv2.imwrite(OUT + 'backpack_preview_gui3.png', cv2.resize(full, (1920, 1080), interpolation=cv2.INTER_NEAREST))
print('ok')
