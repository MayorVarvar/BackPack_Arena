"""Детальные 3D-модели героев для крупных витрин (рюкзак на весь экран): объёмные, как иконки
предметов (item_render), а не кубоиды Minecraft из hero_models.py.

Ось y — вверх, z — к зрителю, x — вправо от зрителя. Рост ~42 единицы, ступни на y = 0.
"""
import math

import numpy as np

import item_render as ir
from item_models import eyes

SKIN = '#e2aa7c'
CHAIN = ('#8e98a2', '#5e6872')
BLUE, BLUE_DARK, BLUE_DEEP = '#2f6aa8', '#224c7a', '#183a60'
GOLD, GOLD_DARK = '#e2b53e', '#a87a22'
BOOT, BOOT_LIGHT = '#3a2618', '#5a3c24'
BELT = '#5a3a22'
# сталь с голубым отливом: светлая грань, основная, тень
STEEL = ('#b4bfca', '#86929e', '#5a6470')


def _chain(x, y, z):
    """Кольчуга: шахматка колец."""
    return CHAIN[0] if (int(y * 2.2) + int(x * 2.2 + z)) % 2 else CHAIN[1]


def _plate(base, lines=0.0):
    """Сталь с гравировкой: тонкие тёмные линии через каждые 2.5 единицы по высоте."""
    def color(x, y, z):
        if lines and (y % 2.5) < 0.35:
            return ir.mix(base, -0.25)
        return base
    return color


def _rivets(m, pts, color=GOLD, r=0.45):
    for p in pts:
        m.ellipsoid(p, r, color, jit=0, gloss=2.2)


def bastion():
    """Бастион: латы с гравировкой и заклёпками поверх кольчуги, синий табард с золотым гербом,
    шлем с гребнем и плюмажем, плащ со складками, щит на левой руке, поднятый меч в правой."""
    m = ir.Model(401)
    light, mid, dark = STEEL

    # плащ сзади: волны складок по ширине, расширяется книзу
    def cloak_in(x, y, z):
        wide = 5.2 + (25 - y) * 0.12
        wave = np.sin(x * 1.25) * 0.55 * np.clip((25 - y) / 12, 0, 1)
        back = -3.6 - (np.abs(x) / 9) ** 2 * 1.4 + wave
        return (np.abs(x) <= wide) & (z <= back) & (z >= back - 1.6)

    def cloak_col(x, y, z):
        fold = math.sin(x * 1.25)
        base = BLUE_DARK if fold > -0.3 else BLUE_DEEP
        return GOLD_DARK if y < 4.2 else base
    m.solid(((-10, 10), (3, 25.5), (-8, -2)), cloak_in, cloak_col)

    # ноги: сапоги с отворотом, поножи с наколенниками, кольчуга под коленом
    for s in (-1, 1):
        m.ellipsoid((s * 3, 1.6, 0.9), (2.3, 1.8, 3.5), BOOT)
        m.cylinder(s * 3, 0.2, 2.6, 4.2, 2.45, BOOT_LIGHT)
        m.capsule((s * 3, 4, 0), (s * 3, 7.2, 0), 2.1, mid, gloss=1.6)
        m.capsule((s * 3, 7.2, 0), (s * 3, 9.0, 0), 2.0, '#7e8892')
        m.recolor(lambda x, y, z, s=s: 7.4 < y < 8.8 and abs(x - s * 3) < 2.2, CHAIN[1])
        m.capsule((s * 3, 9.0, 0), (s * 3, 12, 0), 2.3, mid, gloss=1.6)
        m.ellipsoid((s * 3, 8.2, 1.4), (1.9, 1.5, 1.3), light, gloss=2.0)
        _rivets(m, [(s * 3, 8.2, 2.75)], GOLD, 0.4)
        m.recolor(lambda x, y, z, s=s: 4.0 < y < 4.5 and abs(x - s * 3) < 2.4, GOLD_DARK)

    # кольчужная юбка, набедренные пластины, пояс с пряжкой и сумкой
    m.solid(((-6, 6), (9.5, 15.5), (-4.6, 4.6)),
            lambda x, y, z: (x / (4.6 + (15.5 - y) * 0.26)) ** 2 + (z / 3.9) ** 2 <= 1, _chain)
    for s in (-1, 1):
        m.solid(((s * 4.2 - 3, s * 4.2 + 3), (11, 15), (-1, 4.6)),
                lambda x, y, z, s=s: ((x - s * 4.2) / 2.6) ** 2 + ((z - 1.5) / 3.1) ** 2 <= 1,
                _plate(mid, 1), gloss=1.6)
    m.cylinder(0, 0, 14.6, 16.2, 5.0, BELT, rz=4.0)
    m.box(-1.3, 14.3, 3.6, 1.3, 16.5, 4.5, GOLD, gloss=2.0)
    m.box(-0.5, 14.9, 4.4, 0.5, 15.9, 4.7, GOLD_DARK)
    m.box(3.0, 12.8, 2.0, 5.4, 15.4, 4.2, BOOT_LIGHT)
    m.box(3.0, 14.6, 2.0, 5.4, 15.4, 4.4, BELT)

    # корпус: кираса с гравировкой и заклёпками, табард с гербом и золотой каймой
    m.ellipsoid((0, 20.5, 0), (5.6, 6.2, 4.2), _plate(mid, 1), gloss=1.6)
    m.recolor(lambda x, y, z: z > 1.8 and abs(x) < 3.2 and y < 25, BLUE)
    m.solid(((-3.2, 3.2), (9.5, 15), (3, 4.7)), lambda x, y, z: np.abs(x) <= 3.2 - (15 - y) * 0.1, BLUE)
    m.recolor(lambda x, y, z: z > 1.8 and abs(x) + abs(y - 20.5) < 2.3, GOLD)
    m.recolor(lambda x, y, z: z > 1.8 and abs(x) + abs(y - 20.5) < 1.2, BLUE_DEEP)
    m.recolor(lambda x, y, z: z > 1.8 and 2.9 < abs(x) < 3.6 and y < 25, GOLD)
    _rivets(m, [(s * 4.6, y, 2.6) for s in (-1, 1) for y in (18.0, 21.0, 24.0)], light, 0.42)
    # горжет из трёх колец
    for i, y in enumerate((25.0, 25.9, 26.8)):
        m.cylinder(0, 0, y, y + 0.9, 3.0 - i * 0.25, mid if i % 2 else light, gloss=1.8)

    # наплечники: три пластины с золотой каймой и заклёпками
    for s in (-1, 1):
        for i, (dy, k) in enumerate(((0, 1.0), (-1.4, 0.92), (-2.6, 0.82))):
            m.ellipsoid((s * (6.6 + i * 0.2), 24.2 + dy, 0), (3.3 * k, 2.4 * k, 3.5 * k),
                        light if i == 0 else mid, gloss=2.0)
        m.recolor(lambda x, y, z, s=s: s * x > 6.0 and 21.0 < y < 21.6, GOLD)
        _rivets(m, [(s * 6.6, 25.6, 2.6), (s * 8.4, 24.6, 2.2)], GOLD, 0.42)

    # руки: кольчуга, налокотник, наруч с гравировкой, латная перчатка с пальцами
    for s, hand in ((-1, (-8.6, 13.8, 4.8)), (1, (7.6, 14.2, 5.0))):
        elbow = (s * 7.7, 17.5, 1.3)
        m.capsule((s * 6.8, 22.5, 0), elbow, 1.8, CHAIN[0])
        m.recolor(lambda x, y, z, s=s: s * x > 6 and 18 < y < 22.4, CHAIN[1])
        m.ellipsoid(elbow, 1.9, light, gloss=2.0)
        m.capsule(elbow, (hand[0], hand[1] + 0.6, hand[2] - 0.6), 1.9, _plate(mid, 1), gloss=1.6)
        m.ellipsoid(hand, 1.85, dark, gloss=1.4)
        for f in range(3):
            m.box(hand[0] - 1.4, hand[1] - 1.0 + f * 0.75, hand[2] + 1.3, hand[0] + 1.4,
                  hand[1] - 0.6 + f * 0.75, hand[2] + 1.9, mid)

    # меч в правой руке, остриём вверх: дол, гарда с завитками, рукоять в коже, навершие
    m.capsule((-8.6, 12.0, 4.8), (-8.6, 15.6, 4.8), 0.75, BELT)
    m.ellipsoid((-8.6, 11.3, 4.8), 1.0, GOLD, gloss=2.2)
    m.box(-11.4, 15.6, 4.2, -5.8, 16.6, 5.4, GOLD, gloss=2.0)
    for s in (-1, 1):
        m.ellipsoid((-8.6 + s * 2.9, 16.4, 4.8), 0.65, GOLD, gloss=2.2)
    m.solid(((-10.2, -7.0), (16.6, 34.5), (4.3, 5.3)),
            lambda x, y, z: np.abs(x + 8.6) <= 1.3 * np.clip((34.5 - y) / 2.6, 0, 1),
            lambda x, y, z: '#7c8894' if abs(x + 8.6) < 0.25 and y < 31 else (light if x < -8.6 else mid),
            gloss=2.4)

    # щит: стальной обод с заклёпками, синее поле, золотой крест с умбоном
    kite = [(-5, 7), (5, 7), (5, 0), (0, -8), (-5, 0)]
    m.extrude([(x + 9.5, y + 14) for x, y in kite], 5.6, 7.0, dark, gloss=1.6)
    inner = [(-4, 6), (4, 6), (4, 0.4), (0, -6.6), (-4, 0.4)]
    m.extrude([(x + 9.5, y + 14) for x, y in inner], 7.0, 7.4, BLUE)
    m.recolor(lambda x, y, z: z > 7.0 and (int(x * 1.2) % 3 == 0), ir.mix(BLUE, -0.08))
    m.box(9.0, 8.5, 7.4, 10.0, 19.5, 7.8, GOLD, gloss=2.0)
    m.box(6.2, 16.0, 7.4, 12.8, 17.0, 7.8, GOLD, gloss=2.0)
    m.ellipsoid((9.5, 16.5, 7.9), 1.1, GOLD, gloss=2.4)
    _rivets(m, [(5.0, 20.5, 7.1), (14.0, 20.5, 7.1), (14.0, 14.3, 7.1), (5.0, 14.3, 7.1), (9.5, 6.8, 7.1)],
            light, 0.4)

    # голова: шлем с гребнем, обручем и прорезью; нащёчники, наносник, брови, усы, борода; плюмаж
    m.ellipsoid((0, 32.4, 0), (4.7, 4.6, 4.7), light, gloss=2.0)
    m.carve(lambda x, y, z: (z > 0.5) & (y > 27.6) & (y < 32.6) & (np.abs(x) < 3.1))
    m.ellipsoid((0, 30.6, 0.6), (3.5, 3.8, 3.7), SKIN)
    m.box(-0.5, 35.6, -3.6, 0.5, 37.2, 3.6, mid, gloss=2.0)              # гребень
    m.box(-0.45, 30.0, 3.9, 0.45, 33.6, 4.8, mid, gloss=2.0)             # наносник
    for s in (-1, 1):
        m.ellipsoid((s * 3.6, 30.4, 1.2), (0.9, 2.0, 1.6), mid, gloss=1.8)
    eyes(m, 0, 31.3, 3.9, gap=1.5, r=0.55)
    m.ellipsoid((0, 32.3, 4.0), (2.4, 0.35, 0.4), '#5a3a22', jit=0)
    for s in (-1, 1):
        m.ellipsoid((s * 1.25, 29.3, 4.0), (1.35, 0.55, 0.6), '#6b4626', jit=0)
    m.ellipsoid((0, 28.0, 3.3), (1.8, 1.2, 1.0), '#7a5030')
    m.recolor(lambda x, y, z: 32.5 < y < 33.4 and z > -1.5, GOLD)
    _rivets(m, [(s * 3.9, 32.95, 2.4) for s in (-1, 1)], GOLD_DARK, 0.4)
    m.tube([(0, 37.0, 0), (0, 40.0, -1.8), (0, 39.8, -5.0), (0, 37.0, -7.6), (0, 33.4, -8.6)],
           [1.4, 2.0, 1.9, 1.5, 0.8], lambda t: BLUE if t < 0.4 else (BLUE_DARK if t < 0.8 else BLUE_DEEP))
    m.ellipsoid((0, 36.9, 0), 1.0, GOLD, gloss=2.2)
    return m


HEROES = {'bastion': bastion}
