# -*- coding: utf-8 -*-
"""Воксельные модели предметов для tools/item_icons.py (оси и единицы — tools/item_render.py).

Каждый предмет из items.yml — вызов строителя-архетипа (меч, топор, зелье, питомец…) со своими
цветами и пропорциями: ITEMS[id] — функция без аргументов, возвращающая Model. Длинные предметы
стоят остриём вверх (+y), лицевая сторона смотрит на зрителя (+z), «правый бок» (+x) тоже виден.
"""
import math

import numpy as np

from item_render import Model, blend, mix, polygon

# палитры металлов и материалов: (светлый, средний, тёмный)
STEEL = ('#f1f5f8', '#c3ccd5', '#8a95a1')
STONE = ('#c8c8c8', '#9a9a9a', '#6a6a6a')
GOLDS = ('#fff2a8', '#f0c040', '#b07a18')
DIAMOND = ('#d8fffb', '#5fe3d6', '#239e9a')
NETHERITE = ('#857c8c', '#57505e', '#332e38')
WOOD = ('#c89a62', '#9a6e3e', '#6b4626')
DARKWOOD = ('#8a5a34', '#66401f', '#452912')
PALEWOOD = ('#e2c494', '#c4a06a', '#93703f')
AMETHYST = ('#f3d8ff', '#b475ec', '#7442b4')
ICE = ('#f2ffff', '#b2e6fb', '#6aaee0')
WIND = ('#f6ffff', '#c4ecf4', '#80bccc')
FLINT = ('#7a7a84', '#4c4c55', '#2c2c33')
PRISMARINE = ('#b8f0e0', '#5fb8a4', '#2f7c6c')
LEAF = ('#b6e86a', '#6cb83a', '#3f7c22')
IVORY = ('#fffbea', '#e8dcb8', '#b4a47c')
GOLD = '#e2b53e'
LEATHER = '#5a3a22'
RED = '#c03030'
FIRE = ('#fff6b0', '#ffb030', '#e0501e')
SOUL = ('#e0ffff', '#5fe0f0', '#2a8cc8')
MAGMA = ('#ffd060', '#ff7a1e', '#b8320e')


def pal_color(pal, t):
    """t < -0.45 — светлая кромка, > 0.45 — тёмная, иначе средний тон."""
    return pal[0] if t < -0.45 else pal[2] if t > 0.45 else pal[1]


# ---------------------------------------------------------------- общие детали

def shaft(m, y0, y1, pal=WOOD, r=1.05, wrap=None, wrap_to=None, cx=0.0, cz=1.0, bands=()):
    """Древко или рукоять вдоль y с полосками дерева; wrap — обмотка до wrap_to, bands — кольца."""
    for y in range(int(math.floor(y0)), int(math.ceil(y1))):
        c = pal[1] if (y // 2) % 3 else pal[2]
        if wrap is not None and y < (wrap_to if wrap_to is not None else y0 + 6):
            c = mix(wrap, -0.18) if y % 2 else wrap
        m.cylinder(cx, cz, max(y, y0), min(y + 1, y1), r, c)
    for y, color in bands:
        m.cylinder(cx, cz, y, y + 1.2, r + 0.35, color, gloss=1.4)


def blade(m, y0, length, hw, pal, tip=5.0, fuller=True, z=1.0, th=1.1, curve=0.0, gloss=1.6):
    """Клинок вдоль +y: ромб в сечении (кромки светлая и тёмная), дол посередине, изгиб curve."""
    top = y0 + length

    def half(y):
        return np.where(y < top - tip, hw, hw * np.clip((top - y) / tip, 0, 1))

    def bend(y):
        return curve * ((y - y0) / length) ** 2

    def inside(x, y, zz):
        h = half(y)
        xc = x - bend(y)
        return (np.abs(xc) <= h) & (np.abs(zz - z) <= th * (1 - 0.55 * np.abs(xc) / np.maximum(h, 1e-3)) + 0.05)

    def color(x, y, zz):
        h = float(half(np.float64(y)))
        t = (x - bend(y)) / max(h, 1e-3)
        if fuller and abs(t) < 0.22 and y0 + 1.5 < y < top - tip - 1.5:
            return mix(pal[1], -0.14)
        return pal_color(pal, t)
    m.solid(((-hw - abs(curve) - 1, hw + abs(curve) + 1), (y0, top), (z - th - 0.5, z + th + 0.5)), inside, color,
            gloss=gloss)


def flame(m, cx, cy, cz, h, w, pal=FIRE, glow=True):
    """Язык пламени: капля, сужающаяся вверх; внутри светлее."""
    light, mid, dark = pal

    def inside(x, y, z):
        t = np.clip((y - cy) / h, 0, 1)
        r = w * np.sqrt(np.clip(t * 4, 0, 1)) * (1 - t) ** 0.9 + 0.3 * (1 - t)
        sway = 0.8 * np.sin(t * 5)
        return (y >= cy) & (y <= cy + h) & ((x - cx - sway) ** 2 + ((z - cz) / 0.8) ** 2 <= r * r)

    def color(x, y, z):
        t = (y - cy) / h
        d = abs(x - cx - 0.8 * math.sin(t * 5))
        return light if d < w * 0.35 and t < 0.6 else mid if t < 0.75 else dark
    m.solid(((cx - w - 1.5, cx + w + 1.5), (cy, cy + h), (cz - w, cz + w)), inside, color, jit=0.0,
            gloss=0.2 if glow else 1.0)


def crystal(m, base, tip, r, pal, gloss=1.8):
    """Кристалл-призма с острой верхушкой: от base к tip, радиус r."""
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    length = float(np.linalg.norm(d))
    u = d / length
    lo, hi = np.minimum(b, t) - r, np.maximum(b, t) + r

    def inside(x, y, z):
        px, py, pz = x - b[0], y - b[1], z - b[2]
        s = px * u[0] + py * u[1] + pz * u[2]
        qx, qy, qz = px - s * u[0], py - s * u[1], pz - s * u[2]
        rr = np.where(s < length * 0.7, r, r * np.clip((length - s) / (length * 0.3), 0, 1))
        # шестигранник: максимум проекций на три направления
        a = np.abs(qx * 0.87 + qz * 0.5)
        bb = np.abs(qx * 0.87 - qz * 0.5)
        cc = np.abs(qz) + 0 * qy
        return (s >= 0) & (s <= length) & (np.maximum(np.maximum(a, bb), cc) <= rr * 0.95)

    def color(x, y, z):
        s = (x - b[0]) * u[0] + (y - b[1]) * u[1] + (z - b[2]) * u[2]
        side = (x - b[0]) * u[1] - (y - b[1]) * u[0]
        if s > length * 0.72:
            return pal[0]
        return pal[0] if side < -r * 0.4 else pal[2] if side > r * 0.45 else pal[1]
    m.solid(tuple(zip(lo, hi)), inside, color, jit=0.01, gloss=gloss)


def spikes(m, center, radius, n, length, color, r=0.9, seed=0):
    """Шипы по сфере: n штук длиной length."""
    golden = math.pi * (3 - math.sqrt(5))
    cx, cy, cz = center
    for i in range(n):
        yy = 1 - 2 * (i + 0.5) / n
        rad = math.sqrt(1 - yy * yy)
        th = golden * i + seed
        d = (math.cos(th) * rad, yy, math.sin(th) * rad)
        p0 = (cx + d[0] * radius * 0.8, cy + d[1] * radius * 0.8, cz + d[2] * radius * 0.8)
        p1 = (cx + d[0] * (radius + length), cy + d[1] * (radius + length), cz + d[2] * (radius + length))
        m.capsule(p0, p1, r, color, 0.25, gloss=1.5)


# ---------------------------------------------------------------- оружие ближнего боя

def sword(bl=STEEL, guard=GOLD, grip=LEATHER, pommel=GOLD, length=24, hw=2.2, tip=5.0, gem=RED, seed=1,
          grip_len=7, guard_w=5.5, curve=0.0, fuller=True):
    m = Model(seed)
    for y in range(0, grip_len):
        m.cylinder(0, 1, y, y + 1, 1.0 if y % 2 else 1.15, mix(grip, -0.2) if y % 2 else grip)
    m.ellipsoid((0, -1.3, 1), (1.8, 1.7, 1.8), pommel, gloss=1.3)
    gy = grip_len + 1
    m.capsule((-guard_w, gy, 1), (guard_w, gy, 1), 1.25, guard, gloss=1.3)
    m.ellipsoid((0, gy, 1), (2.2, 1.7, 1.7), guard, gloss=1.3)
    if gem:
        m.ellipsoid((0, gy, 2.5), (0.9, 0.9, 0.7), gem, gloss=2.2)
    blade(m, gy + 1, length, hw, bl, tip, fuller, curve=curve)
    return m


def greatsword():
    """Меч титана: широкий незеритовый клинок с золотым долом, длинная рукоять."""
    m = sword(NETHERITE, GOLD, '#3a2a40', GOLD, length=32, hw=3.6, tip=7, gem='#5fe3d6', grip_len=10,
              guard_w=8, seed=11)
    m.recolor(lambda x, y, z: (abs(x) < 0.7) & (y > 13) & (y < 36), '#e2b53e')
    return m


def geode_sword():
    m = sword(AMETHYST, '#c3ccd5', '#3a2a50', '#b475ec', length=24, gem='#f3d8ff', seed=12)
    for i, (x, y, s) in enumerate(((-2.4, 14, 1), (2.4, 18, -1), (-2.4, 23, 1), (2.3, 27, -1))):
        crystal(m, (x, y, 1), (x - 2.6 * s, y + 3.2, 1.6), 1.0, AMETHYST)
    return m


def stormblade():
    m = sword(WIND, '#8a95a1', '#2f4f6a', '#c3ccd5', length=22, hw=2.0, gem='#5fe0f0', seed=13)
    pts = [(2.6 * math.cos(t), 11 + t * 2.4, 1 + 2.6 * math.sin(t)) for t in np.linspace(0, 7.5, 24)]
    m.tube(pts, 0.4, '#e8fbff')
    return m


def leaf_blade():
    m = Model(14)
    for y in range(0, 7):
        m.cylinder(0, 1, y, y + 1, 1.05, '#6a4a22' if y % 2 else '#7f5a2a')
    m.ellipsoid((0, -1.2, 1), (1.6, 1.5, 1.6), GOLD)
    m.capsule((-5, 8, 1), (5, 8.6, 1), 1.1, GOLD, gloss=1.3)
    for s in (-1, 1):
        m.capsule((s * 5, 8.6, 1), (s * 6.5, 10.5, 1), 0.8, '#6cb83a')

    def inside(x, y, z):
        t = np.clip((y - 9) / 24, 0, 1)
        half = 4.2 * np.sin(np.pi * np.clip(t * 0.95 + 0.05, 0, 1)) ** 0.8
        return (y >= 9) & (y <= 33) & (np.abs(x - 0.6 * np.sin(t * 3)) <= half) & (np.abs(z - 1) <= 0.9)

    def color(x, y, z):
        t = (y - 9) / 24
        xc = x - 0.6 * math.sin(t * 3)
        if abs(xc) < 0.45:
            return '#2f6a1c'
        if abs((y - 9) % 4 - abs(xc) * 0.9) < 0.5 and abs(xc) < 3:
            return '#4f9a2c'
        return LEAF[0] if xc < -1.5 else LEAF[2] if xc > 1.8 else LEAF[1]
    m.solid(((-6, 6), (9, 33), (-0.5, 2.5)), inside, color, gloss=1.2)
    return m


def dragon_tooth():
    m = Model(15)
    for y in range(0, 8):
        m.cylinder(0, 1, y, y + 1, 1.15, '#4a2a5a' if y % 2 else '#5f3a72')
    m.ellipsoid((0, -1.4, 1), (1.9, 1.8, 1.9), '#b475ec', gloss=1.5)
    m.capsule((-4.5, 9, 1), (4.5, 9, 1), 1.6, IVORY[2])
    for s in (-1, 1):
        m.capsule((s * 4.5, 9, 1), (s * 6, 11.5, 1), 1.0, IVORY[1], 0.3)

    def inside(x, y, z):
        t = np.clip((y - 10) / 24, 0, 1)
        xc = x + 5 * t * t
        half = 3.6 * (1 - t) ** 0.7 + 0.2
        return (y >= 10) & (y <= 34) & (np.abs(xc) <= half) & (np.abs(z - 1) <= 1.3 * (1 - np.abs(xc) / (half + 0.3)))

    def color(x, y, z):
        t = (y - 10) / 24
        xc = x + 5 * t * t
        if t > 0.75:
            return '#fff8e8'
        return IVORY[0] if xc < -1.2 else IVORY[2] if xc > 1.6 else IVORY[1]
    m.solid(((-9, 6), (10, 34), (-1, 3)), inside, color, gloss=1.4)
    return m


def flint_knife():
    m = Model(16)
    for y in range(0, 8):
        m.cylinder(0, 1, y, y + 1, 1.2, WOOD[1] if y % 3 else WOOD[2])
    for y in (2.5, 5.5):
        m.cylinder(0, 1, y, y + 0.8, 1.45, '#d8c08a')

    def inside(x, y, z):
        t = np.clip((y - 8) / 14, 0, 1)
        half = 3.0 * (1 - t ** 1.6) + 0.2
        xc = x - 0.8 * t
        return (y >= 8) & (y <= 22) & (np.abs(xc) <= half) & (np.abs(z - 1) <= 1.2 * (1 - np.abs(xc) / (half + 0.4)))

    def color(x, y, z):
        k = (int(x * 1.3 + y * 0.7) % 3)
        return FLINT[k]
    m.solid(((-4, 5), (8, 22), (-1, 3)), inside, color, jit=0.06, gloss=1.4)
    m.capsule((-2.5, 8, 1), (2.5, 8, 1), 0.9, '#d8c08a')
    return m


def axe(head=STEEL, handle=WOOD, length=28, size=1.0, double=False, grip=LEATHER, seed=2, trim=None):
    m = Model(seed)
    shaft(m, 0, length, handle, wrap=grip, wrap_to=6)
    m.ellipsoid((0, length, 1), (1.3, 1.1, 1.3), handle[2])
    light, mid, dark = head
    cy = length - 6.5 * size

    def blade_side(sign):
        def inside(x, y, z):
            d = -sign * x - 1
            half = 3.5 * size + d * 0.5
            edge = 13 * size - 0.035 / size * (y - cy) ** 2
            return (d >= 0) & (d <= 13 * size) & (np.abs(y - cy) <= half) & (d <= edge)

        def color(x, y, z):
            d = -sign * x - 1
            if trim and 2.2 < d < 3.2:
                return trim
            return light if d > 11 * size else mid if d > 2 else dark
        span = 15 * size
        x0, x1 = (-span, -1) if sign > 0 else (1, span)
        m.solid(((x0, x1), (cy - 11 * size, cy + 11 * size), (0, 2)), inside, color, gloss=1.5)
    blade_side(1)
    if double:
        blade_side(-1)
    else:
        m.box(1, cy - 2.5 * size, 0, 4 * size, cy + 2.5 * size, 2, dark)
        m.box(4 * size, cy - 1.5 * size, 0, 5 * size, cy + 1.5 * size, 2, mid)
    m.box(-2, cy - 3.5 * size, -1, 2, cy + 3.5 * size, 3, mix(dark, -0.2))
    return m


def thorn_cleaver():
    m = axe(STEEL, WOOD, length=30, size=1.05, seed=21)
    pts = [(1.3 * math.cos(t), 4 + t * 1.6, 1 + 1.3 * math.sin(t)) for t in np.linspace(0, 12, 30)]
    m.tube(pts, 0.55, '#4f9a2c')
    for i in range(7):
        y = 6 + i * 3.2
        s = 1 if i % 2 else -1
        m.capsule((s * 1.5, y, 1.5), (s * 3.0, y + 1.2, 2.2), 0.45, '#e8e0b0', 0.15)
    for x, y in ((-6, 26), (-9, 21), (-6, 16)):
        m.capsule((x, y, 2), (x - 0.8, y + 0.8, 3.6), 0.5, '#4f9a2c', 0.2)
    return m


def cleaver(pal=DIAMOND, seed=22):
    m = Model(seed)
    shaft(m, 0, 11, DARKWOOD, r=1.3, bands=((3, '#c3ccd5'), (7.5, '#c3ccd5')))
    m.ellipsoid((0, -0.5, 1), (1.7, 1.4, 1.7), '#8a95a1')

    def inside(x, y, z):
        return (x >= -9) & (x <= 4) & (y >= 10) & (y <= 30 - 0.12 * (x + 9)) & (np.abs(z - 1) <= 1.2 - 0.06 * (4 - x))

    def color(x, y, z):
        if x < -7.6:
            return pal[0]
        if (x - 1.5) ** 2 + (y - 26) ** 2 < 2.2:
            return mix(pal[2], -0.4)
        return pal[1] if x < 1 else pal[2]
    m.solid(((-9, 4), (10, 31), (-1, 3)), inside, color, gloss=1.7)
    m.box(-1.5, 9.5, -0.5, 4.5, 12, 2.5, '#8a95a1')
    return m


def greataxe():
    """Секира урожая: золотая двусторонняя, с колосьями на древке."""
    m = axe(GOLDS, DARKWOOD, length=32, size=1.25, double=True, seed=23, trim='#c86a1e')
    for i in range(4):
        y = 8 + i * 3
        for s in (-1, 1):
            m.ellipsoid((s * 1.6, y, 1.6), (0.7, 1.2, 0.6), '#e8c44a')
    m.ellipsoid((0, 33.5, 1), (1.6, 2.2, 1.6), '#e8c44a')
    return m


def pickaxe(head=DIAMOND, handle=WOOD, length=28, span=12.0, seed=3, sparkles=None):
    m = Model(seed)
    shaft(m, 0, length, handle, wrap=LEATHER, wrap_to=5)
    top = length - 1.5
    light, mid, dark = head
    xs = np.linspace(-span, span, 26)
    pts = [(x, top - 0.035 * x * x, 1) for x in xs]
    rs = [0.45 + 1.6 * (1 - abs(x) / span) ** 0.7 for x in xs]
    m.tube(pts, rs, lambda t: light if t < 0.25 else mid if t < 0.75 else dark, gloss=1.6)
    m.box(-1.6, top - 2.6, -0.6, 1.6, top + 2.2, 2.6, mix(dark, -0.25))
    if sparkles:
        for x, y in sparkles:
            m.ellipsoid((x, y, 3.2), (0.9, 0.9, 0.5), '#fff8c0', jit=0, gloss=0.3)
    return m


def hoe_blade(m, top, pal, reach=7.0, drop=6.0, side=-1):
    """Лезвие глефы: выходит вбок от верха древка и загибается вниз."""
    pts = [(0, top, 1), (side * reach * 0.5, top + 1.5, 1), (side * reach, top - 0.5, 1), (side * reach * 1.15, top - drop, 1)]
    m.tube(pts, [1.3, 1.6, 1.3, 0.35], lambda t: pal[0] if t < 0.3 else pal[1] if t < 0.7 else pal[2], gloss=1.6)


def glaive(pal=STEEL, length=36, seed=31):
    m = Model(seed)
    shaft(m, 0, length, DARKWOOD, wrap=LEATHER, wrap_to=4, bands=((length - 2, '#8a95a1'),))
    blade(m, length - 1, 13, 2.6, pal, tip=6, fuller=False, curve=-3.5)
    m.capsule((0, length, 1), (3.5, length + 2.5, 1), 0.8, pal[2], 0.3)
    return m


def halberd():
    m = Model(32)
    length = 40
    shaft(m, 0, length, DARKWOOD, wrap='#3a5a9a', wrap_to=5, bands=((length - 9, GOLD),))
    blade(m, length, 9, 1.6, DIAMOND, tip=4, fuller=False)
    cy = length - 4

    def inside(x, y, z):
        d = -x - 1
        return (d >= 0) & (d <= 9) & (np.abs(y - cy) <= 2.5 + d * 0.55) & (d <= 9 - 0.05 * (y - cy) ** 2)

    def color(x, y, z):
        d = -x - 1
        return DIAMOND[0] if d > 7.5 else DIAMOND[1] if d > 1.5 else DIAMOND[2]
    m.solid(((-10, -1), (cy - 9, cy + 9), (0, 2)), inside, color, gloss=1.7)
    m.tube([(1, cy, 1), (4, cy + 0.5, 1), (5.5, cy - 2.5, 1)], [1.0, 0.8, 0.25], DIAMOND[2])
    m.box(-1.6, cy - 3, -0.6, 1.6, cy + 3, 2.6, GOLD)
    return m


def spear(head=STEEL, shaft_pal=WOOD, length=34, head_len=10, hw=2.6, seed=33, wrap=LEATHER, band=GOLD,
          head_crystal=False):
    m = Model(seed)
    shaft(m, 0, length, shaft_pal, wrap=wrap, wrap_to=5, bands=((length - 1.5, band),))
    if head_crystal:
        crystal(m, (0, length - 1, 1), (0, length + head_len, 1), hw, head)
        for s in (-1, 1):
            crystal(m, (0, length + 1, 1), (s * 3.5, length + 5.5, 1.2), 1.1, head)
    else:
        def inside(x, y, z):
            t = np.clip((y - length) / head_len, 0, 1)
            half = hw * np.sin(np.pi * np.clip(t * 0.85 + 0.15, 0, 1)) ** 0.7 * (1 - t * 0.2)
            return (y >= length) & (y <= length + head_len) & (np.abs(x) <= half) & \
                (np.abs(z - 1) <= 1.0 * (1 - np.abs(x) / (half + 0.4)))

        def color(x, y, z):
            return head[0] if x < -0.8 else head[2] if x > 0.9 else head[1]
        m.solid(((-hw - 1, hw + 1), (length, length + head_len), (-0.5, 2.5)), inside, color, gloss=1.6)
    return m


def javelin():
    m = spear(GOLDS, ('#4a7ac8', '#2f5fb8', '#1f3f80'), length=36, head_len=11, seed=34, wrap='#c3ccd5', band=GOLD)
    m.ellipsoid((0, 30, 2.3), (1.3, 1.3, 0.7), '#5fe0f0', gloss=2)
    m.ellipsoid((0, 30, 2.8), (0.5, 0.5, 0.4), '#1f3f80', jit=0)
    return m


def trident():
    m = Model(35)
    length = 30
    shaft(m, 0, length, PRISMARINE, wrap=None, bands=((4, '#2f7c6c'), (length - 1, PRISMARINE[0])))
    m.capsule((-5, length + 1, 1), (5, length + 1, 1), 1.0, PRISMARINE[1], gloss=1.6)
    for x, h in ((-5, 9), (0, 12), (5, 9)):
        top = length + 1 + h
        m.capsule((x, length + 1, 1), (x, top - 2, 1), 0.85, PRISMARINE[0] if x < 0 else PRISMARINE[1], gloss=1.6)
        m.capsule((x, top - 3, 1), (x, top, 1), 1.1, PRISMARINE[0], 0.2, gloss=1.8)
        m.capsule((x, top - 3.5, 1), (x - 1.6 if x <= 0 else x + 1.6, top - 5, 1), 0.6, PRISMARINE[1], 0.2)
    return m


def harpoon():
    m = spear(STEEL, DARKWOOD, length=32, head_len=8, hw=2.2, seed=36, wrap=None, band='#8a95a1')
    for s in (-1, 1):
        m.capsule((s * 1.0, 33, 1), (s * 3.2, 30.5, 1), 0.7, STEEL[2], 0.2)
    pts = [(2.6 * math.cos(t), 6 + t * 0.35, 1 + 2.6 * math.sin(t)) for t in np.linspace(0, 6 * math.pi, 46)]
    m.tube(pts, 0.6, '#d8c08a')
    return m


def scythe():
    m = Model(37)
    length = 34
    shaft(m, 0, length, NETHERITE, r=1.2, wrap='#8a1e24', wrap_to=4, bands=((14, '#c03030'),))
    m.capsule((0, 18, 1), (3.5, 17, 1), 0.8, NETHERITE[2])
    top = length

    def inside(x, y, z):
        u = -x
        curve_y = top - 0.025 * u * u
        th = np.clip(4.2 * (1 - u / 20), 0.2, 4.2)
        return (u >= -1) & (u <= 20) & (y <= curve_y + 1.2) & (y >= curve_y - th) & (np.abs(z - 1) <= 0.9)

    def color(x, y, z):
        u = -x
        curve_y = top - 0.025 * u * u
        th = max(0.2, 4.2 * (1 - u / 20))
        if y < curve_y - th + 1.0:
            return '#ff7070'
        return NETHERITE[0] if y > curve_y else NETHERITE[1]
    m.solid(((-20, 1), (top - 12, top + 2), (-0.5, 2.5)), inside, color, gloss=1.7)
    m.box(-1.8, top - 3, -0.8, 1.8, top + 2, 2.8, '#c03030')
    return m


def mace(head=STONE, seed=41):
    m = Model(seed)
    shaft(m, 0, 16, DARKWOOD, r=1.2, wrap=LEATHER, wrap_to=6)
    m.ellipsoid((0, -0.8, 1), (1.7, 1.4, 1.7), '#8a95a1')
    m.cylinder(0, 1, 16, 18, 1.8, '#8a95a1')
    m.ellipsoid((0, 23, 1), (4.8, 5.2, 4.8), head[1], gloss=1.3)
    for a in range(6):
        ang = a * math.pi / 3
        m.capsule((2.5 * math.cos(ang), 19.5, 1 + 2.5 * math.sin(ang)),
                  (5.6 * math.cos(ang), 23, 1 + 5.6 * math.sin(ang)), 1.0, head[0] if a in (2, 3) else head[2],
                  0.7)
    m.ellipsoid((0, 28.5, 1), (1.6, 1.2, 1.6), head[0])
    return m


def morning_star():
    m = Model(42)
    shaft(m, 0, 15, DARKWOOD, r=1.2, wrap=LEATHER, wrap_to=6)
    m.cylinder(0, 1, 15, 17.5, 1.7, '#8a95a1')
    m.ellipsoid((0, 22.5, 1), 5.0, STEEL[1], gloss=1.6)
    spikes(m, (0, 22.5, 1), 4.6, 16, 3.2, STEEL[0], r=1.0)
    return m


def flail():
    m = Model(43)
    shaft(m, 0, 12, WOOD, r=1.2, wrap=LEATHER, wrap_to=5)
    m.cylinder(0, 1, 12, 13.5, 1.5, '#8a95a1')
    y = 13.5
    for i in range(4):
        m.capsule((0.6 * (i % 2), y, 1), (0.6 * ((i + 1) % 2), y + 2.4, 1), 0.65, '#a8b2bc')
        y += 2.4
    m.ellipsoid((0.8, y + 3.6, 1), 3.8, '#8a95a1', gloss=1.4)
    spikes(m, (0.8, y + 3.6, 1), 3.5, 10, 2.0, STEEL[0], r=0.8, seed=1)
    return m


def war_pick():
    m = Model(44)
    length = 30
    shaft(m, 0, length, DARKWOOD, wrap=LEATHER, wrap_to=5)
    top = length - 1.5
    m.tube([(0, top, 1), (-6, top - 0.5, 1), (-11, top - 3.5, 1)], [1.9, 1.3, 0.3],
           lambda t: STEEL[0] if t < 0.5 else STEEL[1], gloss=1.6)
    m.box(1, top - 2.2, -0.6, 5.5, top + 2.2, 2.6, STEEL[1], gloss=1.4)
    m.box(5.5, top - 2.8, -1.1, 7, top + 2.8, 3.1, STEEL[2], gloss=1.4)
    m.box(-1.7, top - 3, -0.8, 1.7, top + 3, 2.8, STEEL[2])
    m.capsule((0, top + 3, 1), (0, top + 6, 1), 0.9, STEEL[0], 0.2)
    return m


# ---------------------------------------------------------------- луки и арбалеты

def bow(wood=('#b98a52', '#8a5f34', '#5f3e20'), length=15, depth=7.0, seed=3, grip=LEATHER, tips='#e6d6a8',
        string='#e8e2d0', leaves=None, feathers=None):
    m = Model(seed)
    pts = []
    for i in range(-length * 2, length * 2 + 1):
        y = i / 2
        pts.append((-depth * (1 - (y / length) ** 2) + 2, y, 1))
    rs = [1.25 - 0.55 * abs(p[1]) / length for p in pts]
    m.tube(pts, rs, lambda t: wood[0] if abs(t - 0.5) > 0.3 else wood[1])
    m.capsule((-depth + 2, -2.5, 1), (-depth + 2, 2.5, 1), 1.5, grip)
    m.capsule((2, -length, 1), (2, length, 1), 0.3, string, jit=0.0)
    for s in (-1, 1):
        m.ellipsoid((2, s * length, 1), (0.9, 1.3, 0.9), tips, gloss=1.4)
    if leaves:
        for y, s in ((7, 1), (-7, -1), (10.5, 1), (-10.5, -1)):
            x = -depth * (1 - (y / length) ** 2) + 2
            m.ellipsoid((x - 1.3, y + s * 0.8, 1.6), (1.6, 0.8, 0.6), leaves)
    if feathers:
        for s in (-1, 1):
            for k in range(3):
                y = s * (length - 1.5 - k * 1.2)
                m.capsule((1.6, y, 1), (-1.5 - k * 0.6, y + s * (1.5 + k * 0.4), 1.4), 0.6, feathers[k % len(feathers)],
                          0.25)
    return m


def crossbow(wood=WOOD, metal=STEEL, gem=None, seed=51):
    """Арбалет лёжа: ложе вдоль x, дуги поперёк у переднего конца."""
    m = Model(seed)
    m.capsule((-12, -0.5, 1), (8, 0, 1), 1.6, wood[1])
    m.box(-14, -3.5, -0.2, -10, 0.5, 2.2, wood[2])
    m.box(-6, -4.5, 0, -4, -1, 2, wood[2])
    m.capsule((-2.5, -1.5, 1), (-0.8, -4.2, 1), 0.6, metal[2])
    pts = [(6.5 - 3.5 * (1 - (y / 10) ** 2), y, 1) for y in np.linspace(-10, 10, 21)]
    m.tube(pts, [0.75 + 0.6 * (1 - abs(y / 10)) for y in np.linspace(-10, 10, 21)],
           lambda t: metal[0] if t < 0.5 else metal[1], gloss=1.6)
    m.capsule((6.5, -10, 1), (-2, 0, 1), 0.28, '#e8e2d0', jit=0)
    m.capsule((6.5, 10, 1), (-2, 0, 1), 0.28, '#e8e2d0', jit=0)
    m.capsule((-1, 0.2, 2.2), (9.5, 0.2, 2.2), 0.45, '#8a5f34')
    m.capsule((9, 0.2, 2.2), (11, 0.2, 2.2), 0.8, metal[0], 0.2)
    if gem:
        m.ellipsoid((5.5, 0, 2.6), (1.2, 1.2, 0.8), gem, gloss=2)
    return m


# ---------------------------------------------------------------- посохи, жезлы, факелы

def staff(orb=FIRE, wood=('#7a4a28', '#5a341c'), length=28, seed=10, orb_r=4.0, claws=GOLD, bands=(6, 18)):
    m = Model(seed)
    for y in range(0, length):
        c = wood[(y // 3) % 2]
        if y in bands or y - 1 in bands:
            c = claws
        m.cylinder(0, 1, y, y + 1, 1.05, c)
    for dx in (-3, 2):
        m.box(dx, length - 2, 0, dx + 1, length + 3, 2, claws)
    light, mid, dark = orb
    cy = length + 4

    def color(x, y, z):
        d = math.sqrt((x + 1) ** 2 + (y - cy - 1) ** 2)
        return light if d < orb_r * 0.45 else mid if d < orb_r * 0.8 else dark
    m.ellipsoid((0, cy, 1), orb_r, color, gloss=0.6)
    return m


def tri_orb_staff():
    m = staff(FIRE, ('#3a5a9a', '#2a4478'), length=38, seed=61, orb_r=4.6, claws=GOLD, bands=(8, 20, 30))
    cy = 42

    def color(x, y, z):
        a = math.atan2(y - cy, x)
        k = int(((a + math.pi) / (2 * math.pi)) * 3) % 3
        return ('#ff8a3a', '#7fd8ff', '#c070ff')[k]
    m.ellipsoid((0, cy, 1), 4.6, color, gloss=0.8)
    m.ellipsoid((-1.3, cy + 1.2, 4), 1.3, '#ffffff', jit=0)
    return m


def rod(pal=('#fff4a0', '#ffc030', '#c87a10'), length=26, seed=62, wisps=True):
    """Огненный стержень: светящиеся сегменты с искрами."""
    m = Model(seed)
    for i in range(0, length, 3):
        m.capsule((0, i, 1), (0, i + 2.4, 1), 1.35, pal[1] if (i // 3) % 2 else pal[0], gloss=0.6)
        m.cylinder(0, 1, i + 2.4, i + 3, 0.9, pal[2])
    if wisps:
        for y, s in ((8, 1), (15, -1), (21, 1)):
            flame(m, s * 2.8, y, 1, 4.5, 1.1, FIRE)
    return m


def wand(stick=('#e8e8f0', '#c8c8d8', '#9a9ab0'), tip=FIRE, length=22, seed=63, tip_r=1.8, sparks=4):
    m = Model(seed)
    m.capsule((0, 0, 1), (0, length, 1), 0.85, stick[1], 1.0)
    m.cylinder(0, 1, 0, 3, 1.3, stick[2])
    m.ellipsoid((0, length + 1.3, 1), tip_r, tip[0], jit=0, gloss=0.3)
    m.ellipsoid((0, length + 1.3, 1), (tip_r + 0.9, tip_r + 0.9, tip_r * 0.6), tip[1], jit=0, gloss=0.3,
                cut=lambda x, y, z: z > 1.4)
    rng = np.random.default_rng(seed)
    for i in range(sparks):
        a = rng.uniform(0, 2 * math.pi)
        d = rng.uniform(3.5, 5.5)
        m.ellipsoid((d * math.cos(a), length + 1 + d * math.sin(a) * 0.8, 2), 0.7, tip[1], jit=0, gloss=0.3)
    return m


def torch(flame_pal=FIRE, handle=('#8a5f34', '#6a4626'), length=16, seed=64, cup='#8a95a1', big=1.0, wings=None):
    m = Model(seed)
    shaft(m, 0, length, (handle[0], handle[0], handle[1]), r=1.15)
    m.lathe([(length - 1, 1.4), (length + 1.5, 2.6), (length + 2.5, 3.0)], cup, cz=1, gloss=1.4)
    flame(m, 0, length + 1.5, 1, 9 * big, 3.0 * big, flame_pal)
    if wings:
        for s in (-1, 1):
            for k in range(3):
                m.capsule((s * 2.6, length - 1 - k * 1.5, 1), (s * (6 - k), length + 2 - k * 1.8, 1), 0.7, wings[k % 2],
                          0.25)
    return m


def scepter():
    m = Model(65)
    length = 30
    shaft(m, 0, length, ('#e8eef4', '#c3ccd5', '#8a95a1'), r=1.0, bands=((6, '#5fa8e0'), (16, '#5fa8e0')))
    m.lathe([(length - 1, 1.2), (length + 1, 2.4), (length + 2, 2.6)], '#c3ccd5', cz=1, gloss=1.5)
    crystal(m, (0, length + 1, 1), (0, length + 11, 1), 2.4, ICE)
    for s in (-1, 1):
        crystal(m, (s * 1, length + 2, 1), (s * 4.5, length + 7, 1.3), 1.2, ICE)
    return m


def magma_staff():
    m = Model(66)
    length = 32
    for y in range(0, length):
        c = '#3a3236' if (y // 2) % 3 else '#2a2428'
        if y % 7 == 3:
            c = MAGMA[1]
        m.cylinder(0, 1, y, y + 1, 1.2, c)
    for dx in (-3.5, 2.5):
        m.box(dx, length - 3, 0, dx + 1, length + 3, 2, '#3a3236')

    def color(x, y, z):
        v = math.sin(x * 1.3 + y * 0.9) + math.cos(z * 1.7 - y * 0.6)
        return MAGMA[0] if v > 1.1 else MAGMA[1] if v > -0.2 else '#5a2a1e'
    m.ellipsoid((0, length + 4, 1), 4.4, color, gloss=0.5)
    return m


# ---------------------------------------------------------------- зелья и бутылки

def potion(liquid='#e0303a', kind='round', seed=4, glass='#dbe8f2', cork='#9a6a3c', sparkle=None):
    m = Model(seed)
    if kind == 'round':
        cy, r = 9, 8.5

        def body(x, y, z):
            return (x / r) ** 2 + ((y - cy) / r) ** 2 + (z / (r * 0.85)) ** 2 <= 1
        neck = 16
        bounds = ((-9, 10), (0, 19), (-8, 9))
        level = cy + 3.5
    elif kind == 'tall':
        def body(x, y, z):
            t = np.clip(y / 15, 0, 1)
            rr = 7.5 - 3.5 * t ** 2
            return (y >= 0) & (y <= 15) & (x * x + (z / 0.9) ** 2 <= rr * rr)
        neck = 15
        bounds = ((-8, 8), (0, 16), (-8, 8))
        level = 10
    elif kind == 'splash':
        def body(x, y, z):
            t = np.clip(y / 14, 0, 1)
            rr = 5 + 3.2 * np.sin(np.pi * t) ** 0.6
            return (y >= 0) & (y <= 14) & (x * x + (z / 0.85) ** 2 <= rr * rr)
        neck = 13.5
        bounds = ((-9, 9), (0, 15), (-8, 8))
        level = 11
    else:  # 'flask' — пузатая бутылочка опыта
        def body(x, y, z):
            return (x / 7.5) ** 2 + ((y - 7) / 7) ** 2 + (z / 6.5) ** 2 <= 1
        neck = 13
        bounds = ((-8, 8), (0, 15), (-7, 7))
        level = 11

    def color(x, y, z):
        if y < level:
            k = 0.15 if (x < -3 and y > level - 6) else (-0.22 if y < 3 else 0)
            return mix(liquid, k)
        return glass
    m.solid(bounds, body, color, gloss=2.0)
    m.cylinder(0, 0, neck, neck + 5, 2.4, glass, gloss=2)
    m.cylinder(0, 0, neck + 4.5, neck + 6, 3.0, mix(glass, -0.1), gloss=2)
    m.cylinder(0, 0, neck + 5.5, neck + 9, 2.0, cork)
    hx = -5 if kind != 'tall' else -4
    for x, y in ((hx, level + 1), (hx + 1, level + 2), (hx, level + 2)):
        m.ellipsoid((x, y, 6.5 if kind == 'round' else 5.5), 0.7, '#ffffff', jit=0)
    if kind == 'splash':
        m.tube([(5.5, 13, 0), (8.5, 10, 0), (7.5, 5, 0)], 0.8, glass)
    if sparkle:
        for x, y in ((-4, 4), (3, 7), (0, 2.5), (4, 3)):
            m.ellipsoid((x, y, 6.6), 0.8, sparkle, jit=0, gloss=0.2)
    return m


def bucket(content=MAGMA, seed=71):
    m = Model(seed)

    def inside(x, y, z):
        t = np.clip(y / 14, 0, 1)
        rr = 6.2 + 2.2 * t
        return (y >= 0) & (y <= 14) & (x * x + z * z <= rr * rr) & ~((x * x + z * z <= (rr - 1.1) ** 2) & (y > 1.2))
    m.solid(((-9, 9), (0, 14), (-9, 9)), inside,
            lambda x, y, z: STEEL[0] if x < -4 else STEEL[2] if x > 4 else STEEL[1], gloss=1.6)

    def lava(x, y, z):
        v = math.sin(x * 0.9) + math.cos(z * 1.1 + x * 0.4)
        return content[0] if v > 0.9 else content[1] if v > -0.5 else content[2]
    m.solid(((-8, 8), (1, 12.6), (-8, 8)), lambda x, y, z: x * x + z * z <= (6.2 + 2.2 * y / 14 - 1.1) ** 2,
            lava, jit=0, gloss=0.4)
    pts = [(-8.2 + 16.4 * t, 14 + 6 * math.sin(math.pi * t), 0) for t in np.linspace(0, 1, 13)]
    m.tube(pts, 0.55, STEEL[2])
    return m


def jar(content='#fff6dc', lid=GOLD, seed=72, label=None):
    m = Model(seed)
    m.cylinder(0, 0, 0, 13, 6.5, lambda x, y, z: mix(content, 0.1) if x < -2 else content, gloss=1.4)
    m.cylinder(0, 0, 10, 13, 6.6, '#dbe8f2', gloss=2.0)
    m.cylinder(0, 0, 13, 14, 5.2, '#dbe8f2', gloss=2.0)
    m.cylinder(0, 0, 14, 17, 6.0, lid, gloss=1.3)
    m.ellipsoid((0, 17.2, 0), (4.5, 1.2, 4.5), mix(lid, 0.2))
    if label:
        m.solid(((-5, 5), (3, 8), (5, 7.2)), lambda x, y, z: x * x + z * z <= 6.9 ** 2, label)
    for x, y in ((-4, 9), (-4.5, 8)):
        m.ellipsoid((x, y, 5), 0.6, '#ffffff', jit=0)
    return m


def honey_bottle():
    m = potion('#f0a020', 'flask', seed=73, cork='#c88a3a')
    m.ellipsoid((-1, 6, 6.3), (2.6, 1.6, 0.6), '#ffd060', jit=0)
    return m


# ---------------------------------------------------------------- еда

def apple(skin='#d8312b', seed=6, gold=False):
    m = Model(seed, jit=0.01)
    r = 9

    def inside(x, y, z):
        dy = (y - 9) / (r * 0.92)
        dent = np.where(y > 13, 0.12 * np.exp(-((x * x + z * z) / 10)), 0)
        return (x / r) ** 2 + dy * dy + (z / r) ** 2 <= 1 - dent

    def color(x, y, z):
        k = 0.22 if (x < -2 and y > 11) else -0.25 if y < 4 else 0
        if x > 4 and y < 8:
            k -= 0.1
        return mix(skin, k)
    m.solid(((-10, 11), (0, 19), (-10, 11)), inside, color, gloss=2.4 if gold else 1.8)
    m.box(0, 17, 0, 1, 22, 1, '#5a3a1e')
    m.solid(((1, 8), (18, 23), (0, 1)), lambda x, y, z: np.abs(y - 20 - (x - 1) * 0.15) <= 1.6 - np.abs(x - 4.5) * 0.35,
            '#4fa63a')
    m.put(-5, 13, 8, '#ffffff', 0)
    m.put(-6, 12, 8, '#fff0e0', 0)
    if gold:
        for x, y in ((5, 14), (-3, 4), (6, 6)):
            m.ellipsoid((x, y, 7.5), 0.8, '#fffbd0', jit=0, gloss=0.2)
    return m


def bread():
    m = Model(81, jit=0.02)

    def inside(x, y, z):
        return (x / 11) ** 2 + ((y - 3) / 5.5) ** 2 + (z / 6.5) ** 2 <= 1

    def color(x, y, z):
        if y > 5.5 and abs((x + 0.6 * z) % 5 - 2.5) < 0.6:
            return '#f0d090'
        return '#c88a3a' if y > 3 else '#9a6224'
    m.solid(((-11, 11), (-3, 9), (-7, 7)), inside, color, gloss=0.8,)
    m.carve(lambda x, y, z: y < 0)
    return m


def berries():
    m = Model(82)
    m.tube([(0, 14, 0), (0.5, 17, 0), (2, 19, 0)], 0.45, '#5a3a1e')
    m.ellipsoid((3.5, 18.5, 0), (2.8, 1.2, 1.4), '#4fa63a')
    m.ellipsoid((-2.8, 16.5, 0), (2.4, 1.1, 1.3), '#3f8a2e')
    for i, (x, y, z) in enumerate(((-3, 5, 1), (3, 5, 0), (0, 9, 1), (-4, 11, -1), (4, 11, 1), (0, 3, 3), (1, 14, 0))):
        m.ellipsoid((x, y, z), 3.0, mix('#d0213a', 0.1 if i % 2 else -0.05), gloss=2.0)
        m.ellipsoid((x - 1, y + 1, z + 2.4), 0.6, '#ffd0d8', jit=0)
    return m


def melon_slice():
    m = Model(83)

    def inside(x, y, z):
        r = np.sqrt(x * x + y * y)
        return (y >= 0) & (r <= 12) & (np.abs(z) <= 2.2) & (np.abs(x) <= y * 1.2 + 0.5)

    def color(x, y, z):
        r = math.sqrt(x * x + y * y)
        if r > 10.8:
            return '#3f8a2e' if r > 11.5 else '#c8e890'
        if (int(x * 2) * 7 + int(y * 2) * 13) % 23 == 0:
            return '#ffe680'
        if r > 4 and abs(math.sin(math.atan2(y, x) * 9 + r)) > 0.97:
            return '#3a1a10'
        return '#f05050'
    m.solid(((-13, 13), (0, 13), (-3, 3)), inside, color, gloss=1.3)
    for x, y in ((-4, 6), (3, 8), (0, 10), (5, 4)):
        m.ellipsoid((x, y, 2.6), 0.8, '#fff2a0', jit=0, gloss=0.2)
    return m


def cake(wide=False, seed=84):
    m = Model(seed)
    w = 13 if wide else 8
    m.box(-w, 0, -6, w, 7, 6, lambda x, y, z: '#f4ead8' if y > 5 else '#c8783a', gloss=1.0)
    m.box(-w - 0.5, 6, -6.5, w + 0.5, 8, 6.5, '#fff8f0', gloss=1.4)
    for i in range(-w + 1, w, 3):
        m.capsule((i, 7, 6.6), (i, 4 - (i % 2) * 1.5, 6.6), 0.8, '#f0a020', gloss=1.8)
    for x in range(-w + 3, w - 1, 5):
        m.ellipsoid((x, 9, 0), 1.3, RED if not wide else '#f0a020', gloss=1.8)
    return m


def golden_fruit():
    m = Model(85, jit=0.01)

    def inside(x, y, z):
        t = (y - 8) / 9
        rr = 6.5 * np.sqrt(np.clip(1 - t * t, 0, 1)) * (1 + 0.25 * np.clip(-t, 0, 1))
        return x * x + z * z <= rr * rr

    def color(x, y, z):
        return '#fff4a0' if x < -2.5 and y > 9 else '#f2c14e' if y > 3 else '#c8901e'
    m.solid(((-9, 9), (-1, 17), (-9, 9)), inside, color, gloss=2.4)
    m.tube([(0, 16.5, 0), (0.6, 19, 0)], 0.5, '#5a3a1e')
    for s in (-1, 1):
        m.ellipsoid((s * 2.6, 19.5, 0), (2.4, 0.9, 1.2), '#8fdc6a')
    for x, y in ((-4, 12), (3, 5), (5, 11)):
        m.ellipsoid((x, y, 6), 0.8, '#ffffff', jit=0, gloss=0.2)
    return m


def rabbit_leg():
    m = Model(86)
    m.capsule((-7, -6, 0), (-3, -2, 0), 1.0, '#f4ecd8')
    for s in (-1, 1):
        m.ellipsoid((-7.5 + s * 0.8, -6.5 - s * 0.8, 0), 1.4, '#f4ecd8')

    def color(x, y, z):
        return '#c87a3a' if (x + y) % 4 < 2 else '#a85a24'
    m.ellipsoid((2, 3, 0), (7, 6, 5), color, gloss=1.2)
    m.ellipsoid((-1.5, 6, 3.5), (2.2, 1.4, 0.8), '#e8a060', jit=0)
    return m


def potato():
    m = Model(87)

    def color(x, y, z):
        if y > 2 and abs(x) < 3 and z > 3:
            return '#fff0c0'
        return '#c8964a' if (int(x * 1.7 + z) % 5) else '#8a5a2a'
    m.ellipsoid((0, 4, 0), (9, 6, 6), color, gloss=1.0)
    m.ellipsoid((0, 9.5, 2.5), (3.0, 0.8, 1.6), '#fff4d0', jit=0)
    m.ellipsoid((0.5, 10.3, 2.5), (1.4, 0.6, 0.9), '#f0d040', jit=0)
    return m


def pie():
    m = Model(88)
    m.cylinder(0, 0, 0, 4, 10, '#c88a3a')
    m.cylinder(0, 0, 3.5, 5, 9.4, lambda x, y, z: '#e88a2a' if (int(x * 0.8) + int(z * 0.8)) % 2 else '#f4a040',
               gloss=1.3)
    for a in range(12):
        ang = a * math.pi / 6
        m.ellipsoid((9.6 * math.cos(ang), 4.5, 9.6 * math.sin(ang)), 1.5, '#e8b060')
    m.ellipsoid((0, 5.6, 0), (2.4, 0.8, 2.4), '#fff4d0')
    return m


def stew():
    m = Model(89)

    def bowl(x, y, z):
        rr = np.sqrt(x * x + z * z)
        return (y >= 0) & (y <= 7) & (rr <= 5.5 + 5 * np.sqrt(np.clip(y / 7, 0, 1))) & \
            ~((rr <= 4.5 + 5 * np.sqrt(np.clip(y / 7, 0, 1))) & (y > 1.2))
    m.solid(((-11, 11), (0, 7), (-11, 11)), bowl, lambda x, y, z: '#8a5a34' if x < 0 else '#6a4226', gloss=1.0)
    m.cylinder(0, 0, 1, 6, 9.2, '#c06a2a', gloss=0.8)
    for x, z, c in ((-3, 1, '#f0a040'), (3, -2, '#e8e0a0'), (0, 4, '#c03030'), (-1, -4, '#8fdc6a'), (4, 3, '#f0a040')):
        m.ellipsoid((x, 6.2, z), (1.8, 1.0, 1.8), c)
    for x in (-2.5, 1.5):
        m.tube([(x, 8, 0), (x + 0.8, 10, 0), (x, 12, 0)], 0.5, '#f0f0f0')
    return m


# ---------------------------------------------------------------- камни, слитки, материалы

def gem(colors=DIAMOND, seed=7):
    m = Model(seed)
    light, mid, dark = colors

    def hw(y):
        return np.where(y >= 10, 5 + (14 - y) * 0.9, np.maximum(0.0, 8.6 * (y / 10)))

    def inside(x, y, z):
        w = hw(y)
        return (y >= 0) & (y <= 14) & (np.abs(x) / np.maximum(w, 0.01) + np.abs(z) / np.maximum(w * 0.55, 0.01) <= 1)

    def color(x, y, z):
        if y >= 12.5:
            return light
        if y >= 10:
            return mix(mid, 0.25) if x < 0 else mid
        return mid if x < 0 else dark
    m.solid(((-10, 11), (0, 15), (-6, 7)), inside, color, gloss=1.8)
    for x, y in ((-2, 12), (-3, 11)):
        m.put(x, y, 2, '#ffffff', 0)
    return m


def shard_cluster(pal=AMETHYST, seed=91, n=3, big=1.0):
    m = Model(seed)
    m.ellipsoid((0, 0, 0), (6 * big, 1.6, 4), mix(pal[2], -0.35))
    tips = [((0, 0, 0), (0.5, 15 * big, 0.5), 2.6 * big), ((-3, 0, 0.5), (-7 * big, 10 * big, 1), 1.9 * big),
            ((3, 0, 0), (7 * big, 9 * big, 0.5), 1.8 * big), ((0, 0, 2), (2, 7 * big, 4.5), 1.4 * big)]
    for b, t, r in tips[:n + 1]:
        crystal(m, b, t, r, pal)
    return m


def heart_of_sea():
    m = Model(92)

    def color(x, y, z):
        a = math.atan2(z, x)
        if abs(math.sin(a * 4 + y * 0.3)) > 0.85:
            return '#e8fbff'
        return '#3a8ad8' if y > 0 else '#2a5aa8'
    m.ellipsoid((0, 0, 0), (7, 8, 7), color, gloss=2.2)
    m.ellipsoid((0, 0, 6.3), (2.6, 3.2, 1.2), '#7fd8ff', gloss=2.5)
    m.ellipsoid((-0.8, 1, 7.2), (0.8, 1.0, 0.5), '#ffffff', jit=0)
    return m


def pearl(main=('#7fe8d0', '#2a9a88', '#0f4a44'), seed=93, ring=None):
    m = Model(seed)

    def color(x, y, z):
        d = math.sqrt(x * x + y * y)
        return main[2] if d < 2.2 and z > 4 else main[1] if d < 5 else main[0] if x < -2 else main[1]
    m.ellipsoid((0, 0, 0), 7, color, gloss=2.4)
    m.ellipsoid((-2.5, 2.5, 5.6), (1.2, 1.2, 0.8), '#ffffff', jit=0)
    if ring:
        pts = [(9 * math.cos(t), 2.5 * math.sin(t), 9 * math.sin(t)) for t in np.linspace(0, 2 * math.pi, 37)]
        m.tube(pts, 0.6, ring)
    return m


def elemental_orb():
    m = Model(94)
    m.lathe([(0, 5), (1.5, 5.5), (3, 3), (4.5, 3.8)], GOLD, gloss=1.5)
    for a in range(3):
        ang = a * 2 * math.pi / 3
        m.capsule((3 * math.cos(ang), 4, 3 * math.sin(ang)), (4.5 * math.cos(ang), 9, 4.5 * math.sin(ang)), 0.7, GOLD)

    def color(x, y, z):
        a = math.atan2(y - 10, x) + 0.6 * math.sin(z * 0.5)
        k = int(((a + math.pi) / (2 * math.pi)) * 3) % 3
        return ('#ff7a3a', '#7fd8ff', '#b070ff')[k]
    m.ellipsoid((0, 10.5, 0), 5.8, color, gloss=1.4)
    m.ellipsoid((-2, 12.5, 4.5), 1.2, '#ffffff', jit=0)
    return m


def ingot(pal=STEEL, seed=95):
    m = Model(seed)

    def inside(x, y, z):
        inset = (y / 5) * 2.2
        return (y >= 0) & (y <= 5) & (np.abs(x) <= 10 - inset) & (np.abs(z) <= 4.5 - inset * 0.6)

    def color(x, y, z):
        return pal[0] if y > 4.4 else pal[1] if x < 3 else pal[2]
    m.solid(((-10, 10), (0, 5), (-5, 5)), inside, color, gloss=1.8)
    m.box(-6, 4.6, -1, -2, 5.2, 0, mix(pal[0], 0.3))
    return m


def cactus():
    m = Model(96)

    def color(x, y, z):
        a = math.atan2(z, x)
        return '#3f8a2e' if math.cos(a * 8) > 0.6 else '#5fae3e'
    m.cylinder(0, 0, 0, 18, 4.6, color, rz=4.6)
    m.ellipsoid((0, 18, 0), (4.6, 1.8, 4.6), '#5fae3e')
    for i in range(14):
        a = i * 2.4
        y = 2 + (i * 1.3) % 15
        m.capsule((4.4 * math.cos(a), y, 4.4 * math.sin(a)), (6 * math.cos(a), y + 0.4, 6 * math.sin(a)), 0.3,
                  '#f4ecc0', 0.12, jit=0)
    m.ellipsoid((0, 20.3, 0), (2.2, 1.2, 2.2), '#ff7ab8')
    m.ellipsoid((0, 21, 0), 0.8, '#ffe680', jit=0)
    m.box(-6, -2, -6, 6, 0, 6, '#c88a3a')
    return m


def bone(seed=97):
    m = Model(seed)
    m.capsule((-6, -6, 0), (6, 6, 0), 1.7, IVORY[0])
    for x, y in ((-6, -6), (6, 6)):
        s = 1 if x > 0 else -1
        m.ellipsoid((x + s * 0.8 - 1.4, y + s * 0.8 + 1.4, 0), 2.1, IVORY[0])
        m.ellipsoid((x + s * 0.8 + 1.4, y + s * 0.8 - 1.4, 0), 2.1, IVORY[1])
    return m


def whetstone():
    m = Model(98)
    m.box(-9, 0, -3, 9, 2, 3, WOOD[2])
    for s in (-1, 1):
        m.box(s * 7 - 1, 0, -1, s * 7 + 1, 11, 1, WOOD[1])

    def color(x, y, z):
        return '#b4b4b4' if (int(x) + int(y)) % 3 else '#9a9a9a'
    m.solid(((-6.5, 6.5), (2.5, 15.5), (-2, 2)), lambda x, y, z: x * x + (y - 9) ** 2 <= 6.4 ** 2, color, gloss=0.8)
    m.capsule((-7, 9, 0), (7, 9, 0), 0.8, '#8a95a1')
    m.capsule((7, 9, 0), (10, 12, 0), 0.6, '#8a95a1')
    return m


def rune_stone():
    m = Model(99)

    def color(x, y, z):
        if z > 2.3 and ((abs(x) < 0.6 and 3 < y < 14) or (abs(y - 11 + abs(x) * 0.8) < 0.6 and abs(x) < 3.5)
                        or (abs(y - 5 - abs(x) * 0.6) < 0.6 and abs(x) < 3.5)):
            return '#7fe8ff'
        return '#6a6474' if (int(x * 0.8) + int(y * 0.6)) % 3 else '#585262'
    m.solid(((-7, 7), (0, 17), (-3, 3)),
            lambda x, y, z: (np.abs(x) <= 6.5 - np.clip(y - 13, 0, 4) * 0.8) & (np.abs(z) <= 2.8),
            color, gloss=0.7)
    return m


def snowball():
    m = Model(100, jit=0.04)
    m.ellipsoid((0, 0, 0), 7, lambda x, y, z: '#ffffff' if y > -1 else '#dceaf8', gloss=0.8)
    return m


def wind_charge():
    m = Model(101)
    m.ellipsoid((0, 0, 0), 5.5, '#c4ecf4', gloss=0.6)
    for k in range(3):
        pts = [((6 + k) * math.cos(t + k * 2), (6 + k) * math.sin(t + k * 2) * 0.9, 1.5 * math.sin(t * 2 + k))
               for t in np.linspace(0, 4.2, 16)]
        m.tube(pts, 0.7, ('#f6ffff', '#a8e0f0', '#e0fbff')[k])
    return m


def rocket():
    m = Model(102)
    m.capsule((0, -8, 1), (0, 4, 1), 0.6, WOOD[1])
    m.cylinder(0, 1, 2, 16, 3.0, lambda x, y, z: '#d83a3a' if int(y) % 5 else '#f4ecd8', gloss=1.0)
    m.lathe([(16, 3.2), (18, 2.5), (21, 0.4)], '#f0c040', cz=1)
    m.capsule((0, 21, 1), (0, 22.5, 1), 0.3, '#5a3a1e')
    return m


# ---------------------------------------------------------------- доспехи и щиты

def helmet(main=('#e8eef4', '#c3ccd5', '#8a95a1'), kind='knight', seed=111, trim=None):
    m = Model(seed)

    def inside(x, y, z):
        return (x / 9) ** 2 + (np.maximum(y - 6, 0) / 8) ** 2 + (z / 8.5) ** 2 <= 1

    def color(x, y, z):
        if trim and abs(y - 6.5) < 0.9:
            return trim
        return main[0] if x < -3 and y > 8 else main[2] if x > 5 else main[1]
    m.solid(((-9, 9), (0, 14), (-9, 9)), inside, color, gloss=1.5)
    m.carve(lambda x, y, z: ((x / 7.5) ** 2 + (np.maximum(y - 6, 0) / 6.5) ** 2 + (z / 7) ** 2 <= 1) & (y < 12))
    if kind == 'knight':
        m.recolor(lambda x, y, z: (z > 4) & (np.abs(y - 6) < 0.9) & (np.abs(x) < 6), '#1a1a20')
        m.recolor(lambda x, y, z: (z > 4) & (np.abs(x) < 0.7) & (y < 6) & (y > 1), '#1a1a20')
        m.capsule((0, 14, 0), (0, 16, -2), 1.0, RED)
        m.ellipsoid((0, 16.5, -3.5), (1.2, 2.2, 3.0), RED)
    elif kind == 'cap':
        m.box(-9.5, 0, -9.5, 9.5, 1.5, 9.5, mix(main[1], -0.15))
        m.carve(lambda x, y, z: (x * x / 72 + z * z / 72 <= 1) & (y < 1.5))
        for x in range(-6, 7, 3):
            m.ellipsoid((x, 7.6, 7.2), 0.5, '#e8d8b0', jit=0)
    elif kind == 'pauldron':
        m.carve(lambda x, y, z: y < 5)
        spikes(m, (0, 6, 0), 8.5, 9, 3.4, '#f1f5f8', r=1.0)
    return m


def crown(seed=112):
    m = Model(seed)

    def inside(x, y, z):
        rr = np.sqrt(x * x + z * z)
        top = 5 + 3.2 * (np.cos(np.arctan2(z, x) * 5) > 0.3)
        return (rr <= 7.5) & (rr >= 5.8) & (y >= 0) & (y <= top)
    m.solid(((-8, 8), (0, 9), (-8, 8)), inside, lambda x, y, z: GOLDS[0] if x < -2 else GOLDS[1], gloss=2.0)
    for a in range(5):
        ang = a * 2 * math.pi / 5
        m.ellipsoid((7.4 * math.cos(ang), 8.2, 7.4 * math.sin(ang)), 1.0, '#f2c12e', gloss=1.5)
    m.ellipsoid((0, 2.6, 7.5), (1.4, 1.4, 0.8), '#2b2118')
    m.ellipsoid((0, 2.6, 7.9), (1.0, 1.4, 0.6), '#f2c12e')
    m.ellipsoid((-4.5, 2.6, 6.2), 0.9, RED, gloss=2)
    m.ellipsoid((4.5, 2.6, 6.2), 0.9, '#5fe3d6', gloss=2)
    return m


def chestplate(main=STEEL, seed=113, kind='plate', trim=None, emblem=None, m=None, k=1.0, dy=0.0):
    m = m or Model(seed)
    outline = [(-10, 18), (-5, 19), (-3, 15), (3, 15), (5, 19), (10, 18), (11, 12), (8, 10), (7.5, 0), (-7.5, 0),
               (-8, 10), (-11, 12)]

    def color(x, y, z):
        if kind == 'chain':
            return main[0] if (int(x * 1.6) + int(y * 1.6)) % 2 else main[2]
        if trim and (y < 1.5 or (abs(abs(x) - 4.3) < 0.7 and y > 13)):
            return trim
        return main[0] if x < -4 else main[2] if x > 5 else main[1]
    pts = np.array(outline, float) * k + np.array([0, dy])

    def inside(x, y, z):
        u, v = x / k, (y - dy) / k
        bulge = (2.4 - 0.004 * (u * u * 2.5 + (v - 9) ** 2 * 3)) * k
        return polygon(pts, x, y) & (z <= bulge) & (z >= -1.5 * k)

    def shade(x, y, z):
        return color(x / k, (y - dy) / k, z)
    m.solid(((-11 * k, 11 * k), (dy, dy + 19 * k), (-2 * k, 3 * k)), inside, shade,
            gloss=0.6 if kind == 'chain' else 1.5)
    m.carve(lambda x, y, z: ((x / k) ** 2 / 9 + ((y - dy) / k - 17) ** 2 / 6 <= 1) & (z > -1.6 * k))
    if emblem:
        m.box(-0.8 * k, dy + 4 * k, 2 * k, 0.8 * k, dy + 13 * k, 3.2 * k, emblem)
        m.box(-3.5 * k, dy + 9 * k, 2 * k, 3.5 * k, dy + 10.6 * k, 3.2 * k, emblem)
    return m


def greaves(main=STEEL, seed=114):
    m = Model(seed)
    m.box(-7, 22, -2, 7, 26, 2.5, main[1], gloss=1.5)
    for s in (-1, 1):
        m.solid(((s * 4 - 3, s * 4 + 3), (0, 22.5), (-2.5, 3)),
                lambda x, y, z, s=s: ((x - s * 3.5) / 3.2) ** 2 + (z / 2.6) ** 2 <= 1,
                lambda x, y, z: main[0] if x < -4 else main[2] if x > 4 else main[1], gloss=1.5)
        m.ellipsoid((s * 3.5, 12, 2.2), (2.2, 2.0, 1.2), main[0], gloss=1.8)
    return m


def boots(main='#8a5a32', seed=115):
    m = Model(seed)
    for s, dz in ((-1, -2), (1, 2)):
        x0 = s * 4.5
        m.cylinder(x0, dz, 4, 13, 2.8, main)
        m.box(x0 - 2.8, 0, dz - 2.8, x0 + 6, 4.5, dz + 2.8, main)
        m.ellipsoid((x0 + 5.5, 2.2, dz), (2.5, 2.2, 2.8), main)
        m.box(x0 - 3.2, 11, dz - 3.2, x0 + 3.2, 13.5, dz + 3.2, mix(main, -0.25))
        m.box(x0 - 3, 0, dz - 3, x0 + 7, 1, dz + 3, mix(main, -0.45))
    return m


def shield(wood=('#c08848', '#9c6430'), rim='#b8c2cc', boss='#e0e6ec', seed=5, emblem=None, spiked=False,
           honeycomb=False):
    m = Model(seed)

    def half(y):
        return np.where(y >= 9, 10, 10 * np.sqrt(np.maximum(0.0, y / 9)))

    def inside(x, y, z):
        return (y >= 0) & (y <= 24) & (np.abs(x) <= half(y))

    def edge(x, y):
        return min(float(half(np.float64(y))) - abs(x), 24 - y, y * 0.8)

    def color(x, y, z):
        if edge(x, y) < 2.2:
            return rim
        if honeycomb:
            q = (x / 2.6) + (y / 4.5)
            r_ = (y / 4.5) * 2
            hx = abs(((q % 1) - 0.5)) + abs(((r_ % 1) - 0.5))
            return '#ffb020' if hx < 0.6 else '#c87a10'
        return wood[int((x + 10) // 4) % 2]
    m.solid(((-11, 11), (0, 25), (0, 2)), inside, color)
    m.solid(((-11, 11), (0, 25), (2, 3)), lambda x, y, z: inside(x, y, z) & (np.minimum(np.minimum(
        half(y) - np.abs(x), 24 - y), y * 0.8) < 2.2), rim)
    if emblem:
        emblem(m)
    else:
        m.solid(((-4, 5), (10, 19), (2, 5)), lambda x, y, z: x * x + (y - 14.5) ** 2 + (z - 2) ** 2 * 2.5 <= 13, boss,
                gloss=1.6)
    for x, y in ((-7, 21), (7, 21), (-7, 8), (7, 8)):
        m.ellipsoid((x, y, 3), 0.8, mix(rim, 0.3), gloss=1.5)
    if spiked:
        for x, y in ((0, 14.5), (-5.5, 18), (5.5, 18), (-5, 9.5), (5, 9.5), (0, 5)):
            m.capsule((x, y, 2.5), (x, y, 7.5 if (x, y) == (0, 14.5) else 5.8), 1.1, '#e8eef4', 0.15, gloss=1.6)
    return m


def guardian_emblem(m):
    m.ellipsoid((0, 14, 2.8), (5.5, 5.0, 1.4), '#5fb8a4', gloss=1.6)
    m.ellipsoid((0, 14, 3.8), (2.6, 2.4, 0.8), '#f4f8f0')
    m.ellipsoid((0.5, 14, 4.4), (1.3, 1.6, 0.6), '#c03030')
    for a in range(6):
        ang = a * math.pi / 3
        m.capsule((5 * math.cos(ang), 14 + 4.6 * math.sin(ang), 2.6), (7 * math.cos(ang), 14 + 6.4 * math.sin(ang), 2.6),
                  0.7, GOLD, 0.3)


def gate():
    """Крепостные ворота-щит: доски, железные полосы и решётка."""
    m = Model(116)

    def inside(x, y, z):
        top = 22 + 3 * np.sqrt(np.clip(1 - (x / 11) ** 2, 0, 1))
        return (np.abs(x) <= 11) & (y >= 0) & (y <= top)

    def color(x, y, z):
        return DARKWOOD[int((x + 11) // 3.6) % 2]
    m.solid(((-11, 11), (0, 25), (0, 2.5)), inside, color)
    for y in (4, 15):
        m.box(-11.5, y, 2.4, 11.5, y + 2, 3.4, '#5a5f66', gloss=1.4)
        for x in (-9, -3, 3, 9):
            m.ellipsoid((x, y + 1, 3.6), 0.8, '#c3ccd5', jit=0)
    for x in (-6, 0, 6):
        m.box(x - 0.7, 0, 2.6, x + 0.7, 21 + 2.5 * math.sqrt(1 - (x / 11) ** 2), 3.6, '#3a3f46', gloss=1.4)
    m.ellipsoid((0, 9.5, 3.4), (1.6, 1.6, 0.9), GOLD)
    m.capsule((0, 8.4, 4), (0, 6.6, 4.3), 0.6, GOLD)
    return m


def armor_stand():
    m = Model(117)
    m.box(-7, 0, -4, 7, 1.6, 4, '#9a9a9a')
    m.capsule((0, 1, 0), (0, 27, 0), 0.8, WOOD[1])
    m.capsule((-4, 9, 0), (4, 9, 0), 0.7, WOOD[1])
    chestplate(STEEL, m=m, k=0.62, dy=13)
    m.capsule((-8, 24.2, -0.5), (8, 24.2, -0.5), 0.8, WOOD[2])
    m.ellipsoid((0, 29.5, 0), (2.6, 2.8, 2.6), WOOD[0])
    return m


# ---------------------------------------------------------------- приспособления

def clock(seed=121, compass=False):
    m = Model(seed)
    m.solid(((-8.5, 8.5), (-8.5, 8.5), (0, 3.2)), lambda x, y, z: x * x + y * y <= 72,
            lambda x, y, z: GOLDS[0] if x < -3 else GOLDS[2] if x > 4 else GOLDS[1], gloss=2)

    def face(x, y, z):
        if compass:
            if abs(x) < 1.3 - y * 0.2 and 0 < y < 5.5:
                return RED
            if abs(x) < 1.3 + y * 0.2 and -5.5 < y <= 0:
                return '#e8eef4'
            return '#d8c8a0'
        if abs(x) < 0.6 and 0 < y < 5:
            return '#2a2a30'
        if abs(y) < 0.6 and 0 < x < 3.5:
            return '#2a2a30'
        return '#3a5a9a' if y < -2 + 1.5 * math.sin(x * 0.4) else '#8ad0ff'
    m.solid(((-6.5, 6.5), (-6.5, 6.5), (3, 3.8)), lambda x, y, z: x * x + y * y <= 42, face, gloss=1.4, jit=0)
    m.ellipsoid((0, 8.8, 1.6), (1.5, 1.2, 1.2), GOLD)
    m.ellipsoid((-2.8, 3, 4.1), (1.0, 1.0, 0.4), '#ffffff', jit=0)
    return m


def spyglass():
    m = Model(122)
    m.capsule((0, 0, 1), (0, 9, 1), 2.6, '#c08a3a', gloss=1.6)
    m.capsule((0, 9, 1), (0, 17, 1), 2.1, '#d8a050', gloss=1.6)
    m.capsule((0, 17, 1), (0, 23, 1), 1.6, '#e8b860', gloss=1.6)
    for y in (0.5, 9, 17):
        m.cylinder(0, 1, y - 0.5, y + 0.9, 2.9 - y * 0.06, '#7a5212')
    m.ellipsoid((0, 23.5, 1), (1.2, 0.5, 1.2), '#9fe0ff', jit=0)
    return m


def quiver(feather='#f4ecd8', seed=123, glow=None, tips=None):
    m = Model(seed)
    for i, x in enumerate((-2.5, 0, 2.5, -1.2, 1.3)):
        top = 22 + (i % 3)
        m.capsule((x, 6, -0.5 + (i % 2)), (x * 1.3, top, -0.5 + (i % 2)), 0.45, '#8a5f34')
        m.solid(((x * 1.3 - 1.8, x * 1.3 + 1.8), (top - 4, top), (-1.5 + (i % 2), 0.5 + (i % 2))),
                lambda xx, y, z, x=x: np.abs(xx - x * 1.3) <= 1.6 * (1 - (y - (top - 4)) / 5),
                glow if glow and i % 2 == 0 else feather)
    m.solid(((-5, 5), (0, 17), (-4, 4)), lambda x, y, z: (x / (4.2 + y * 0.04)) ** 2 + (z / 3.4) ** 2 <= 1,
            lambda x, y, z: '#8a5a32' if int(y) % 6 > 0 else '#5a3a22', gloss=0.8)
    m.box(-4.6, 14, -3.7, 4.6, 16, 3.7, '#c8a050')
    m.capsule((-4, 15, 0), (3, -1, 4), 0.6, LEATHER)
    return m


def feathers(colors=('#f4ecd8', '#e0503a', '#5aa9ff'), seed=124):
    m = Model(seed)
    for i, (dx, c) in enumerate(zip((-3.5, 0, 3.5), colors)):
        ang = (dx / 3.5) * 0.35
        x0, y0 = dx * 0.3, 0

        def inside(x, y, z, ang=ang, x0=x0):
            u = (x - x0) * math.cos(ang) + y * math.sin(ang)
            v = -(x - x0) * math.sin(ang) + y * math.cos(ang)
            t = np.clip(v / 20, 0, 1)
            return (v >= 3) & (v <= 20) & (np.abs(u) <= 2.6 * np.sin(np.pi * t) ** 0.6) & (np.abs(z - i * 0.6) <= 0.6)

        def color(x, y, z, ang=ang, x0=x0, c=c):
            u = (x - x0) * math.cos(ang) + y * math.sin(ang)
            v = -(x - x0) * math.sin(ang) + y * math.cos(ang)
            if abs(u) < 0.3:
                return '#f8f4e8'
            return mix(c, -0.12) if int(v + abs(u) * 2) % 3 == 0 else c
        m.solid(((-10, 10), (0, 21), (-1, 3)), inside, color, gloss=0.5)
        m.capsule((x0, 0, i * 0.6), (x0 + 20 * math.sin(ang) * 0.15, 3.5, i * 0.6), 0.35, '#f8f4e8')
    m.capsule((-3, 5, 2.2), (3, 5, 2.2), 0.6, '#c8a050')
    return m


def arrows(n=3, tip=STEEL, fletch=('#f4ecd8', '#e8e0d0'), seed=125, glow=None, tie='#c03030'):
    m = Model(seed)
    for i in range(n):
        off = (i - (n - 1) / 2) * 2.6
        ang = off * 0.05
        x0 = off * 0.6
        top = 22
        m.capsule((x0, 0, i * 0.5), (x0 + top * ang, top, i * 0.5), 0.45, '#9a6e3e')
        tx = x0 + top * ang
        m.solid(((tx - 2, tx + 2), (top - 0.5, top + 4), (i * 0.5 - 0.8, i * 0.5 + 0.8)),
                lambda x, y, z, tx=tx: np.abs(x - tx) <= 1.7 * (1 - (y - top + 0.5) / 4.5), tip[1], gloss=1.6)
        for s in (-1, 1):
            m.solid(((x0 - 2.5, x0 + 2.5), (0, 5), (i * 0.5 - 0.4, i * 0.5 + 0.4)),
                    lambda x, y, z, x0=x0, s=s: (s * (x - x0) >= 0) & (s * (x - x0) <= 1.8 - np.abs(y - 2.5) * 0.4),
                    glow if glow else fletch[i % 2], jit=0.0)
    if tie:
        m.capsule((-4, 9, 1.5), (4, 9, 1.5), 0.7, tie)
    return m


def horn():
    """Рог эха: дуга от узкого конца к раструбу, латунные кольца."""
    m = Model(126)
    pts, rs = [], []
    n = 24
    for i in range(n):
        t = i / (n - 1)
        a = math.radians(205 - 175 * t)
        pts.append((9 * math.cos(a) + 2, 9 * math.sin(a) + 9 + t * 5, 1))
        rs.append(0.7 + 3.6 * t ** 1.5)
    m.tube(pts, rs, lambda t: blend('#7a6448', '#f2e8d2', min(1.0, t * 1.5)))
    for i in (9, 15, 20):
        m.capsule(pts[i], pts[i + 1], rs[i] + 0.45, '#c9a24a', rs[i + 1] + 0.45, gloss=1.6)
    d = np.array(pts[-1]) - np.array(pts[-2])
    d /= np.linalg.norm(d)
    end = np.array(pts[-1]) + d * 0.6
    m.ellipsoid(tuple(end), (rs[-1] * 0.75, rs[-1] * 0.75, rs[-1] * 0.75), '#2a2018', jit=0)
    return m


def lantern(flame_pal=SOUL, seed=127, metal=('#6a7078', '#454a52', '#2e3238')):
    """Фонарь: железная рамка без стёкол — между прутьями видно пламя."""
    m = Model(seed)
    m.box(-5, 0, -5, 5, 2, 5, metal[1])
    m.box(-4.5, 13, -4.5, 4.5, 15, 4.5, metal[1])
    m.box(-2.5, 15, -2.5, 2.5, 16.5, 2.5, metal[0])
    for x in (-4.2, 4.2):
        for z in (-4.2, 4.2):
            m.box(x - 0.5, 2, z - 0.5, x + 0.5, 13, z + 0.5, metal[2])
    m.cylinder(0, 0, 2, 3.4, 2.4, '#5fe0f0' if flame_pal is SOUL else '#ffb030', gloss=0.3)
    flame(m, 0, 3.2, 0, 9.5, 3.2, flame_pal)
    m.tube([(0, 16.5, 0), (-2.5, 20, 0), (0, 22.5, 0), (2.5, 20, 0), (0, 16.5, 0)], 0.5, metal[2])
    return m


def banner(cloth=('#f4f4f4', '#d8d8d8'), pattern=None, pole=WOOD, seed=128, top=GOLD):
    m = Model(seed)
    m.capsule((0, -2, 0), (0, 30, 0), 0.8, pole[1])
    m.capsule((-7, 28, 0), (7, 28, 0), 0.7, pole[2])
    m.ellipsoid((0, 31, 0), 1.3, top, gloss=1.5)

    def inside(x, y, z):
        bottom = 6 + np.where(np.abs(x) < 3.5, 4 - np.abs(x), 0)
        wave = 0.7 * np.sin(y * 0.35 + x * 0.2)
        return (np.abs(x) <= 6.5) & (y >= bottom) & (y <= 27.5) & (np.abs(z - 1.2 - wave) <= 0.55)

    def color(x, y, z):
        if pattern:
            return pattern(x, y)
        return cloth[0] if (int(y) % 4) else cloth[1]
    m.solid(((-7, 7), (5, 28), (-1, 3.5)), inside, color, gloss=0.4)
    return m


def war_pattern(x, y):
    if abs(x) < 1.0 or abs(y - 19) < 1.0:
        return '#c03030'
    return '#f4f4f4' if y > 9 else '#e0e0e0'


def royal_pattern(x, y):
    if (x * x + (y - 18) ** 2) < 9:
        return '#c03030' if (x * x + (y - 18) ** 2) < 3 else GOLDS[0]
    return '#f0c040' if (int(y) % 4) else '#d8a830'


def basket():
    m = Model(129)

    def inside(x, y, z):
        rr = 7.5 + y * 0.18
        return (y >= 0) & (y <= 9) & (np.abs(x) <= rr + 2) & (np.abs(z) <= rr - 1.5)

    def color(x, y, z):
        return '#c8964a' if (int(y * 1.2) + int((x + z) * 0.8)) % 2 else '#a87a34'
    m.solid(((-12, 12), (0, 9), (-10, 10)), inside, color, gloss=0.6)
    m.solid(((-12, 12), (9, 18), (-1, 1)),
            lambda x, y, z: np.abs(np.sqrt((x / 9) ** 2 + ((y - 8.5) / 8) ** 2) - 1) <= 0.1, '#8a5f34')
    m.solid(((-10, 10), (8.5, 11), (-8, 8)), lambda x, y, z: (np.abs(x) <= 8) & (y <= 10 - np.abs(z) * 0.1),
            lambda x, y, z: '#c03030' if (int(x / 2) + int(z / 2)) % 2 else '#f4f4f4')
    m.ellipsoid((-4, 11, 1), 2.4, '#d8312b', gloss=1.8)
    m.ellipsoid((3, 11, -1), (3, 1.8, 2), '#c88a3a')
    return m


def campfire():
    m = Model(130)
    for z, s in ((-3, 1), (3, -1)):
        m.capsule((-12, 1.6, z), (12, 1.6, z), 1.9, WOOD[1], jit=0.04)
        m.ellipsoid((s * 12, 1.6, z), (0.6, 1.8, 1.8), '#e8c890')
    for x, s in ((-6, 1), (6, -1)):
        m.capsule((x, 4.6, -6), (x, 4.6, 6), 1.7, DARKWOOD[1])
    flame(m, -5, 5, 0, 11, 3.2)
    flame(m, 0, 5, 0.5, 14, 3.8)
    flame(m, 5, 5, 0, 10, 3.0)
    return m


def anvil():
    m = Model(131)
    m.box(-7, 0, -4, 7, 2.5, 4, '#45454c')
    m.box(-4, 2.5, -2.5, 4, 8, 2.5, '#3a3a40')

    def inside(x, y, z):
        horn_ = (x > 8) & (np.abs(z) <= 2.6 * (1 - (x - 8) / 6)) & (y >= 9) & (y <= 13 - (x - 8) * 0.4)
        return ((x >= -10) & (x <= 8) & (y >= 8) & (y <= 13) & (np.abs(z) <= 3.2)) | horn_
    m.solid(((-10, 14), (8, 13), (-4, 4)), inside,
            lambda x, y, z: '#7a7a84' if y > 12.3 else '#55555e' if x < 0 else '#4a4a52', gloss=1.4)
    m.box(-8, 12.8, -2.4, -5, 13.3, 2.4, '#9a9aa4')
    return m


def smoker():
    m = Model(132)
    m.cylinder(0, 0, 0, 14, 5, lambda x, y, z: '#c3ccd5' if x < -1 else '#8a95a1', gloss=1.6)
    m.lathe([(14, 5), (17, 3), (18, 1.6), (21, 1.2)], '#a8b2bc', gloss=1.6)
    m.box(5, 2, -3.5, 11, 12, 3.5, LEATHER)
    m.box(10.5, 1, -3.8, 12.5, 13, 3.8, WOOD[1])
    for i in range(3):
        m.ellipsoid((-1 + i * 1.6, 23 + i * 2.6, 0), 1.6 + i * 0.5, ('#e8e8e8', '#d0d0d0', '#bcbcbc')[i], jit=0,
                    gloss=0.2)
    return m


def net():
    m = Model(133)
    for i in range(-3, 4):
        a = i * 3
        m.capsule((a - 2, -9, 0), (a + 2, 9, 0), 0.35, '#e8e0c8', jit=0)
        m.capsule((-9, a - 2, 0.5), (9, a + 2, 0.5), 0.35, '#d8d0b8', jit=0)
    for x, y in ((-9, 9), (9, 9), (-9, -9), (9, -9)):
        m.ellipsoid((x, y, 0.3), 1.2, '#8a95a1')
    m.carve(lambda x, y, z: x * x + y * y > 11.5 ** 2)
    return m


def totem():
    m = Model(134)
    m.box(-4.5, 12, -3, 4.5, 22, 3, '#f0c040', gloss=1.6)
    m.box(-3.5, 22, -2.5, 3.5, 28, 2.5, '#f0c040', gloss=1.6)
    m.box(-3, 24, 2.4, -1, 26, 2.8, '#2a8a5a')
    m.box(1, 24, 2.4, 3, 26, 2.8, '#2a8a5a')
    m.box(-2, 22.5, 2.4, 2, 23.4, 2.8, '#8a5212')
    for s in (-1, 1):
        m.box(s * 4.5, 14, -2, s * 8, 20, 2, '#e0a830')
        m.box(s * 2, 4, -2, s * 4.5, 12, 2, '#d8a028')
    m.box(-2, 4, -2, 2, 12, 2, '#e8b838')
    m.box(-4.5, 17, 2.8, 4.5, 18.4, 3.4, '#2a8a5a')
    return m


def book(cover='#7a3a2a', pages='#f4ecd8', seed=135, clasp=GOLD, gem=None, flames=False):
    m = Model(seed)
    m.box(-7, 0, -1, 7, 18, 4, pages)
    m.box(-7.6, -0.6, 3.6, 7.6, 18.6, 5, cover, gloss=1.0)
    m.box(-7.6, -0.6, -2.4, 7.6, 18.6, -1, mix(cover, -0.2))
    m.box(-8.4, -0.6, -2.4, -6.8, 18.6, 5, mix(cover, -0.1))
    for y in (3, 15):
        m.box(-7.8, y, 4.6, 7.8, y + 1.2, 5.4, clasp)
    m.box(6.6, 7, -0.5, 8.4, 11, 5.2, clasp)
    if gem:
        m.ellipsoid((0, 9, 5.4), (2.0, 2.0, 0.8), gem, gloss=2.2)
    if flames:
        for x in (-4, 0, 4):
            flame(m, x, 18.6, 1.5, 6 + abs(x) * -0.4 + 2, 1.8)
    return m


# ---------------------------------------------------------------- питомцы

def eyes(m, x, y, z, gap=2.2, r=0.9, color='#1a1410', shine=True):
    for s in (-1, 1):
        m.ellipsoid((x + s * gap, y, z), (r, r * 1.1, 0.6), color, jit=0)
        if shine:
            m.ellipsoid((x + s * gap - 0.3, y + 0.35, z + 0.4), 0.3, '#ffffff', jit=0)


def canine(fur=('#d8d8dc', '#a8a8b0', '#7a7a84'), belly='#f4f4f4', seed=141, big=1.0, fox=False, collar=None):
    """Сидящий волчонок/лис мордой к зрителю: крупная голова над туловищем, хвост сбоку."""
    m = Model(seed)
    light, mid, dark = fur
    s = big
    m.ellipsoid((0, 6 * s, 0), (5.5 * s, 7 * s, 5 * s), mid)
    m.ellipsoid((0, 6 * s, 3 * s), (3 * s, 5 * s, 2.4 * s), belly)
    for x in (-2.5, 2.5):
        m.capsule((x * s, 4 * s, 3 * s), (x * s, 0, 3.5 * s), 1.4 * s, mid)
        m.ellipsoid((x * s, 0.4, 4.2 * s), (1.6 * s, 1.0 * s, 1.8 * s), belly if fox else light)
    tail = [(4 * s, 2 * s, -2 * s), (8 * s, 4 * s, -1 * s), (9 * s, 9 * s, 0), (8 * s, 13 * s, 0.5 * s)]
    m.tube(tail, [1.6 * s, 2.4 * s, 2.4 * s, 1.4 * s], mid)
    m.ellipsoid(tail[-1], 1.9 * s, belly if fox else light)
    hy = 15 * s
    m.ellipsoid((0, hy, 1 * s), (5.2 * s, 4.6 * s, 4.6 * s), mid)
    m.ellipsoid((0, hy - 1.6 * s, 4.6 * s), (2.6 * s, 2.0 * s, 2.4 * s), belly if fox else light)
    m.ellipsoid((0, hy - 0.8 * s, 6.8 * s), (0.9 * s, 0.7 * s, 0.6 * s), '#1a1410')
    for x in (-3.2, 3.2):
        m.capsule((x * s, hy + 3 * s, 0.5 * s), (x * 1.15 * s, hy + 7 * s, 0.5 * s), 1.6 * s, dark, 0.3 * s)
        m.ellipsoid((x * s, hy + 4 * s, 1.5 * s), (0.8 * s, 1.4 * s, 0.4 * s), '#e8b0a0' if not fox else '#2a1a10',
                    jit=0)
    eyes(m, 0, hy + 1.0 * s, 4.6 * s, gap=2.2 * s, r=0.9 * s)
    if collar:
        m.solid(((-5 * s, 5 * s), (hy - 4.8 * s, hy - 3.2 * s), (-4 * s, 5 * s)),
                lambda x, y, z: (x / (4.4 * s)) ** 2 + (z / (4.2 * s)) ** 2 <= 1, collar)
        m.ellipsoid((0, hy - 5 * s, 4.4 * s), 1.0 * s, GOLD)
    return m


def cat(seed=142):
    m = canine(('#f4b060', '#e08a30', '#b8641e'), '#fff4e0', seed=seed)
    m.recolor(lambda x, y, z: (np.abs(np.sin(y * 0.9)) > 0.8) & (y > 2) & (y < 12) & (np.abs(x) > 1), '#b8641e')
    return m


def spider(body='#6a5240', eyes_c='#e02020', seed=143, mark=None, stripes=True):
    """Паук: брюшко сзади, головогрудь спереди, восемь ног коленями вверх."""
    m = Model(seed)
    legs = mix(body, 0.18)

    def belly(x, y, z):
        return mix(body, 0.16) if stripes and int((z + 12) * 0.7) % 2 else body
    m.ellipsoid((0, 5, -3.5), (5.5, 4.6, 5.5), belly)
    m.ellipsoid((0, 4.5, 3), (3.8, 3.2, 3.4), mix(body, 0.1))
    if mark:
        m.ellipsoid((0, 9.4, -4.2), (1.2, 0.8, 1.2), mark, jit=0)
        m.ellipsoid((0, 9.3, -2.2), (0.9, 0.7, 0.9), mark, jit=0)
    for side in (-1, 1):
        for k in range(4):
            z = 3.5 - k * 2.2
            knee = (side * 7.5, 9.5 - k * 0.4, z + 0.5)
            foot = (side * 10.5, 0, z - 0.5)
            m.capsule((side * 2.5, 5, z), knee, 0.85, legs)
            m.capsule(knee, foot, 0.75, legs, 0.35)
            m.ellipsoid(knee, 0.95, mix(legs, 0.2))
    for x, y in ((-1.4, 5.4), (1.4, 5.4), (-0.7, 6.6), (0.7, 6.6)):
        m.ellipsoid((x, y, 6.2), 0.7, eyes_c, jit=0, gloss=2)
    return m


def frog(seed=144):
    m = Model(seed)
    green, belly = ('#8fd06a', '#6cb83a', '#4a8a2a'), '#f0e8b0'
    m.ellipsoid((0, 7, 0), (6.5, 8, 5.5), green[1])
    m.ellipsoid((0, 6, 3.4), (4.2, 6, 2.6), belly)
    for s in (-1, 1):
        m.ellipsoid((s * 5.5, 2.5, 1), (3.0, 2.8, 4.2), green[2])
        m.ellipsoid((s * 6.5, 0.6, 4.5), (1.8, 0.8, 1.6), green[0])
        m.capsule((s * 3.5, 9, 2.5), (s * 3.5, 1, 5), 1.0, green[1])
    m.ellipsoid((0, 16.5, 0.5), (6.2, 4.4, 5), green[1])
    m.solid(((-5, 5), (13, 16), (3, 6)), lambda x, y, z: (np.abs(y - 15 + 0.04 * x * x) < 0.4) & (np.abs(x) < 4.5),
            '#3a5a2a')
    for s in (-1, 1):
        m.ellipsoid((s * 3.2, 20, 1.5), 2.2, green[0])
        m.ellipsoid((s * 3.4, 20.3, 3.3), (1.2, 1.3, 0.8), '#1a1410', jit=0)
        m.ellipsoid((s * 3.0, 20.8, 3.9), 0.4, '#ffffff', jit=0)
    return m


def bear(seed=145):
    m = Model(seed)
    fur, light = '#f2f2ee', '#ffffff'
    m.ellipsoid((0, 7, -1), (8.5, 7.5, 7), fur)
    for x in (-4.5, 4.5):
        m.ellipsoid((x, 2.5, 4), (2.8, 2.6, 3), fur)
        m.ellipsoid((x, 1.6, 6.3), (1.8, 1.2, 0.8), '#d8d8d0')
    m.ellipsoid((0, 16.5, 1), (6.5, 5.8, 5.6), fur)
    m.ellipsoid((0, 14.6, 5.4), (3, 2.3, 2.2), light)
    m.ellipsoid((0, 15.4, 7.4), (1.1, 0.8, 0.6), '#1a1410')
    for s in (-1, 1):
        m.ellipsoid((s * 4.6, 21, 0), (2.0, 2.0, 1.4), fur)
        m.ellipsoid((s * 4.6, 21, 1.1), (1.1, 1.1, 0.5), '#c8b8b0', jit=0)
    eyes(m, 0, 17.6, 5.2, gap=2.4, r=0.8)
    return m


def bird(seed=146):
    """Ловчий сокол на ветке: тёмная спинка и крылья, светлая грудка в крапинку, жёлтый клюв."""
    m = Model(seed)
    back, wing, chest, cap = '#5a6878', '#3e4a58', '#f2e8d4', '#2e3846'
    m.capsule((-10, 0, 1), (10, 1.2, 1), 1.4, WOOD[1])
    m.ellipsoid((7, 2.6, 1.6), (1.8, 0.9, 1.1), '#6cb83a')
    m.solid(((-2.5, 2.5), (-3, 6), (-5, -1)), lambda x, y, z: np.abs(x) <= 1.2 + (6 - y) * 0.18, wing)
    m.ellipsoid((0, 10, 0.3), (4.8, 6.8, 4.4), back)

    def breast(x, y, z):
        return '#7a5a3a' if (int(x * 1.5 + 9) + int(y * 1.2)) % 4 == 0 and y < 12 else chest
    m.ellipsoid((0, 9.5, 2.8), (3.3, 5.4, 2.3), breast)
    for s_ in (-1, 1):
        m.ellipsoid((s_ * 4.3, 9.6, -0.4), (1.6, 6.0, 3.8), wing)
        m.ellipsoid((s_ * 4.6, 6.0, -1.2), (1.2, 2.6, 2.4), mix(wing, -0.2))
    for x in (-1.6, 1.6):
        m.capsule((x, 4.2, 1.6), (x, 1.9, 2.3), 0.55, '#f0c040')
    m.ellipsoid((0, 17.8, 0.8), (3.8, 3.6, 3.6), cap)
    m.ellipsoid((0, 16.9, 2.8), (2.7, 2.1, 1.7), chest)
    eyes(m, 0, 18.4, 3.6, gap=1.8, r=0.9)
    m.capsule((0, 17.3, 4.0), (0, 15.7, 5.3), 0.85, '#f0c040', 0.3)
    return m


def bee(seed=8, scale=1.0, crown_=False, fuzz=False):
    m = Model(seed)
    yellow, black = '#f2c12e', '#2b2118'
    s = scale

    def col(x, y, z):
        if -3 * s <= x < -1 * s or 2 * s <= x < 4 * s:
            return black
        return yellow if y > -4 * s else mix(yellow, -0.15)
    m.solid(((-8 * s, 9 * s), (-6 * s, 6 * s), (-6 * s, 6 * s)),
            lambda x, y, z: (x / (8 * s)) ** 2 + (y / (5.5 * s)) ** 2 + (z / (5.5 * s)) ** 2 <= 1, col,
            jit=0.06 if fuzz else None)
    m.box(-9 * s, -1 * s, -1 * s, -7 * s, 1 * s, 1 * s, black)
    for z in (-3, 2):
        m.box(6 * s, 0, z * s, 8 * s, 3 * s, (z + 2) * s, black)
        m.put(round(7 * s), round(2 * s), round((z + 1) * s), '#ffffff', 0)
    m.box(-4 * s, 5 * s, -4 * s, 2 * s, 6 * s, -1 * s, '#dff3ff')
    m.box(-4 * s, 5 * s, 1 * s, 2 * s, 6 * s, 4 * s, '#dff3ff')
    m.box(-3 * s, 6 * s, -4 * s, 1 * s, 7 * s, -2 * s, '#f4fbff')
    m.box(-3 * s, 6 * s, 2 * s, 1 * s, 7 * s, 4 * s, '#f4fbff')
    m.box(6 * s, 5 * s, -3 * s, 7 * s, 8 * s, -2 * s, black)
    m.box(6 * s, 5 * s, 2 * s, 7 * s, 8 * s, 3 * s, black)
    if crown_:
        for a in range(5):
            ang = a * 2 * math.pi / 5
            m.capsule((3 * s + 2.2 * math.cos(ang), 5.2 * s, 2.2 * math.sin(ang)),
                      (3 * s + 2.2 * math.cos(ang), 8 * s, 2.2 * math.sin(ang)), 0.6 * s, GOLD, 0.3 * s)
        m.solid(((0, 6 * s), (4.6 * s, 6 * s), (-3 * s, 3 * s)),
                lambda x, y, z: np.abs(np.sqrt((x - 3 * s) ** 2 + z * z) - 2.2) <= 0.6, GOLD)
    return m


def firefly():
    m = Model(147)
    m.ellipsoid((-2, 0, 0), (4.2, 3.2, 3.2), '#fff27a', jit=0, gloss=0.2)
    m.ellipsoid((-2, 0, 0), (5.2, 4.0, 3.6), '#ffe040', jit=0, gloss=0.2, cut=lambda x, y, z: z > 2.4)
    m.ellipsoid((3, 0.5, 0), (2.8, 2.4, 2.4), '#3a2e2a')
    m.ellipsoid((5.4, 1.2, 0), (1.8, 1.6, 1.8), '#2a2420')
    for s in (-1, 1):
        m.ellipsoid((5.9, 1.8, s * 1.3), 0.6, '#ffffff', jit=0)
        m.capsule((6, 2.6, s * 0.8), (8.5, 5.5, s * 1.6), 0.3, '#2a2420')
        m.solid(((-2, 6), (2, 4), (-6, 6)), lambda x, y, z, s=s: ((x - 2) / 3.5) ** 2 + ((z - s * 3) / 2.6) ** 2 <= 1,
                '#e0f4ff')
    return m


def hive(seed=148, golden=False):
    m = Model(seed)
    wood_ = ('#e8b860', '#c8963a', '#a87428') if not golden else ('#ffe680', '#f0c040', '#c89020')
    m.box(-10, 0, -8, 10, 16, 8, lambda x, y, z: wood_[0] if int(y) % 5 else wood_[2], gloss=1.0)
    m.box(-11, 16, -9, 11, 18.5, 9, wood_[2])
    m.box(-11, -1, -9, 11, 0.5, 9, wood_[2])
    m.carve(lambda x, y, z: (np.abs(x) < 2.6) & (y > 4) & (y < 7) & (z > 6))
    m.box(-2.6, 4, 5.5, 2.6, 7, 6.2, '#2a1a10')
    for x, y in ((-6, 12), (5, 10), (7, 3)):
        m.capsule((x, 16, 8.3), (x, y, 8.3), 1.0, '#f0a020', gloss=2.0)
        m.ellipsoid((x, y, 8.3), 1.4, '#f0a020', gloss=2.0)
    if golden:
        for a in range(5):
            m.capsule((-6 + a * 3, 18.5, 0), (-6 + a * 3, 21, 0), 0.8, GOLD, 0.4)
        m.box(-7, 18.5, -1.5, 7, 19.5, 1.5, GOLD)
    small = bee(seed + 1, scale=0.45)
    for (x, y, z), c in small.vox.items():
        m.vox[(x + 26, y + 30, z + 18)] = c
    return m


def skep():
    """Королевский улей: соломенный купол с короной и пчёлами."""
    m = Model(149)

    def inside(x, y, z):
        return (x / 10) ** 2 + (np.maximum(y - 3, 0) / 14) ** 2 + (z / 10) ** 2 <= 1

    def color(x, y, z):
        return '#f0c860' if int(y * 0.8) % 2 else '#c8963a'
    m.solid(((-10, 10), (0, 17), (-10, 10)), inside, color, gloss=0.8)
    m.carve(lambda x, y, z: (x * x + (y - 3) ** 2 <= 6.5) & (z > 6))
    m.ellipsoid((0, 3, 7.5), (2.2, 2.2, 1.6), '#2a1a10')
    for a in range(5):
        ang = a * 2 * math.pi / 5
        m.capsule((2.6 * math.cos(ang), 16, 2.6 * math.sin(ang)), (3 * math.cos(ang), 20, 3 * math.sin(ang)), 0.7,
                  GOLD, 0.4)
    m.solid(((-4, 4), (15.5, 17.5), (-4, 4)), lambda x, y, z: np.abs(np.sqrt(x * x + z * z) - 2.8) <= 0.8, GOLD)
    for k, (dx, dy, dz) in enumerate(((22, 18, 14), (-24, 26, 10))):
        small = bee(150 + k, scale=0.42)
        for (x, y, z), c in small.vox.items():
            m.vox[(x + dx, y + dy, z + dz)] = c
    return m


# ---------------------------------------------------------------- сумки

def pouch(leather='#8a5a32', seed=9, w=10.0, h=9.0, d=7.0, tie='#d8c08a'):
    m = Model(seed)

    def inside(x, y, z):
        return (x / w) ** 2 + ((y - 8) / h) ** 2 + (z / d) ** 2 <= 1

    def color(x, y, z):
        k = 0.15 if (x < -3 and y > 9) else -0.2 if y < 3 else 0
        return mix(leather, k)
    m.solid(((-w - 1, w + 1), (-1, 16), (-d - 1, d + 1)), lambda x, y, z: inside(x, y, z) & (y < 15), color)
    m.solid(((-5, 6), (14, 17), (-4, 5)), lambda x, y, z: x * x / 25 + z * z / 16 <= 1, mix(leather, -0.15))
    m.solid(((-5, 6), (16, 17), (-4, 5)), lambda x, y, z: x * x / 25 + z * z / 16 <= 1, tie)
    m.solid(((-6, 7), (17, 21), (-5, 6)), lambda x, y, z: x * x / (30 + (y - 17) * 4) + z * z / 20 <= 1,
            mix(leather, 0.08))
    for x in range(-4, 5):
        for y in range(4, 11):
            edge = x in (-4, 4) or y in (4, 10)
            m.put(x, y, round(d), '#e2cf9e' if edge and (x + y) % 2 == 0 else mix(leather, -0.08))
    return m


def tube_bag(color='#8a95a1', seed=161):
    m = Model(seed)
    m.capsule((0, 0, 0), (0, 22, 0), 4.2, color)
    for y in (2, 11, 20):
        m.cylinder(0, 0, y - 0.8, y + 0.8, 4.6, '#5a3a22')
    m.cylinder(0, 0, 22, 25, 4.6, mix(color, -0.25))
    m.capsule((0, 3, 4.5), (0, 19, 4.5), 0.5, '#d8c08a')
    return m


def backpack(main='#a8323a', seed=162, w=9.0):
    m = Model(seed)
    m.box(-w, 0, -4, w, 18, 4, main)
    m.ellipsoid((0, 18, 0), (w, 3.5, 4), main)
    m.box(-w + 1.5, 2, 4, w - 1.5, 10, 7, mix(main, -0.12))
    m.box(-w + 1.5, 9.5, 4, w - 1.5, 11, 7.4, mix(main, -0.3))
    for x in (-w + 2.5, w - 2.5):
        m.box(x - 1, 4, 7, x + 1, 15, 7.6, LEATHER)
        m.ellipsoid((x, 6, 7.8), 0.8, GOLD)
    m.box(-w - 1, 0, -4.5, -w, 14, 3.5, mix(main, -0.2))
    m.box(w, 0, -4.5, w + 1, 14, 3.5, mix(main, -0.2))
    m.tube([(-3, 20.5, 0), (0, 23, 0), (3, 20.5, 0)], 0.8, LEATHER)
    return m


def satchel(main='#7a4a28', seed=163):
    m = Model(seed)
    m.box(-11, 0, -3.5, 11, 13, 3.5, main)
    m.box(-11.2, 6, 3.4, 11.2, 13.6, 4.4, mix(main, 0.08))
    m.box(-1.5, 3.5, 4.2, 1.5, 9, 4.8, LEATHER)
    m.box(-2, 3.5, 4.6, 2, 5, 5.2, GOLD)
    m.tube([(-10.5, 12, 0), (-8, 21, 0), (0, 24, 0), (8, 21, 0), (10.5, 12, 0)], 0.9, LEATHER)
    return m


def corner_bag(main='#3f6b3a', seed=164):
    m = Model(seed)
    m.box(-9, 0, -4, 9, 8, 4, main)
    m.box(-9, 8, -4, -1, 22, 4, main)
    m.box(-9.5, 8, 4, -0.5, 9.4, 4.8, LEATHER)
    m.box(-8, 12, 4, -2, 19, 5, mix(main, -0.15))
    m.box(-1, 2, 4, 7, 7, 5, mix(main, -0.15))
    m.ellipsoid((-5, 15, 5.3), 0.9, GOLD)
    m.ellipsoid((3, 4.5, 5.3), 0.9, GOLD)
    return m


def belt_pouch(main='#b8901e', seed=165):
    m = Model(seed)
    m.box(-14, 6, -1, 14, 10, 1, LEATHER)
    m.box(-2, 5.5, 0.8, 2, 10.5, 1.6, GOLD)
    for x in (-8, 8):
        m.solid(((x - 4.5, x + 4.5), (0, 12), (-1, 5)),
                lambda xx, y, z, x=x: ((xx - x) / 4.5) ** 2 + ((y - 6) / 6.5) ** 2 <= 1, main)
        m.box(x - 4.5, 8, 4, x + 4.5, 12, 5.2, mix(main, -0.2))
        m.ellipsoid((x, 8.5, 5.4), 0.9, GOLD)
    return m


# ---------------------------------------------------------------- все предметы

# кроме оружия, по диагонали в слоте лежат только эти; остальное стоит прямо (тотем, знамя, торт…)
TILTED = {'spyglass', 'echo_horn', 'hunter_quiver', 'arrow_bundle', 'tipped_arrows', 'huntress_arrows'}

ITEMS = {
    # сумки
    'tiny_pouch': lambda: pouch('#d8cdb8', 171, w=8, h=7.5, d=6),
    'twin_pouch': lambda: pouch('#c86a2a', 172),
    'leather_pouch': lambda: pouch('#8a5a32', 9),
    'long_tube': lambda: tube_bag('#9aa4b0'),
    'corner_bag': lambda: corner_bag(),
    'satchel': lambda: satchel(),
    'great_backpack': lambda: backpack('#a8323a'),
    'belt_pouch': lambda: belt_pouch(),
    # мечи
    'wooden_sword': lambda: sword(WOOD, '#7a5230', LEATHER, '#7a5230', 18, gem=None, seed=201),
    'stone_sword': lambda: sword(STONE, '#6a4626', LEATHER, '#6a6a6a', 20, gem=None, seed=202),
    'iron_sword': lambda: sword(seed=203),
    'golden_sword': lambda: sword(GOLDS, '#c3ccd5', '#7a2a2a', '#f0c040', 21, gem='#5fe3d6', seed=204),
    'diamond_sword': lambda: sword(DIAMOND, '#3a3f8a', '#2a2a40', '#5fe3d6', 26, seed=205),
    'titan_greatsword': greatsword,
    'geode_sword': geode_sword,
    'stormblade': stormblade,
    'leaf_blade': leaf_blade,
    'dragon_tooth': dragon_tooth,
    'flint_knife': flint_knife,
    # топоры и тесаки
    'stone_axe': lambda: axe(STONE, WOOD, seed=211),
    'netherite_axe': lambda: axe(NETHERITE, DARKWOOD, size=1.2, seed=212, trim=GOLD),
    'woodcutter_axe': lambda: axe(STEEL, PALEWOOD, length=30, size=1.25, seed=213, grip='#a8323a'),
    'thorn_cleaver': thorn_cleaver,
    'butcher_cleaver': lambda: cleaver(DIAMOND),
    'harvest_greataxe': greataxe,
    # кирки
    'starforged_pickaxe': lambda: pickaxe(NETHERITE, DARKWOOD, seed=221,
                                          sparkles=((-8, 24), (5, 27.5), (9, 23.5), (-3, 28))),
    'deep_pick': lambda: pickaxe(DIAMOND, WOOD, length=30, span=13, seed=222),
    'war_pick': war_pick,
    # древковое
    'trident': trident,
    'iron_glaive': glaive,
    'champion_halberd': halberd,
    'guardian_javelin': javelin,
    'ice_spear': lambda: spear(ICE, ('#e8eef4', '#b8c8d8', '#8a9ab0'), length=30, head_len=11, seed=231,
                               wrap='#5a7ab8', band='#c3ccd5', head_crystal=True),
    'harpoon': harpoon,
    'fury_scythe': scythe,
    # дробящее
    'mace': lambda: mace(('#9aa0a8', '#6a7078', '#454a52')),
    'morning_star': morning_star,
    'flail': flail,
    # луки
    'bow': lambda: bow(seed=241),
    'ancient_bow': lambda: bow(DARKWOOD, length=19, depth=8.5, seed=242, tips=GOLD, leaves='#6cb83a'),
    'falcon_bow': lambda: bow(('#f0ece4', '#c8c0b0', '#8a8070'), length=19, depth=8.0, seed=243, grip='#3a5a9a',
                              tips='#8a95a1', feathers=('#8a6a4a', '#f4ecd8', '#5a4026')),
    'crossbow': lambda: crossbow(),
    'gale_crossbow': lambda: crossbow(('#7ab0d8', '#3a6a9a', '#2a4a70'), WIND, gem='#5fe0f0', seed=244),
    # магия: посохи, жезлы, факелы
    'blaze_rod': lambda: rod(),
    'flame_staff': lambda: staff(seed=251),
    'elemental_staff': tri_orb_staff,
    'ember_wand': lambda: wand(seed=252),
    'magma_staff': magma_staff,
    'spark_wand': lambda: wand(('#a87a4a', '#8a5f34', '#6b4626'), ('#ff8080', '#ff2020', '#a01010'), seed=253,
                               sparks=5),
    'rime_scepter': scepter,
    'frostfire_torch': lambda: torch(SOUL, ('#5a7ab8', '#3a5a9a'), length=24, seed=254, cup='#c3ccd5', big=1.1),
    'phoenix_torch': lambda: torch(FIRE, ('#8a5f34', '#6a4626'), length=15, seed=255, cup=GOLD, big=1.15,
                                   wings=('#e0501e', '#ffb030')),
    'snowball': snowball,
    'wind_charge': wind_charge,
    'signal_rocket': rocket,
    # зелья
    'healing_potion': lambda: potion('#e0303a', 'round', seed=261),
    'swiftness_potion': lambda: potion('#6ac8f0', 'tall', seed=262),
    'strength_potion': lambda: potion('#a02050', 'round', seed=263, cork='#c8a050'),
    'poison_splash': lambda: potion('#5ab83a', 'splash', seed=264),
    'mana_potion': lambda: potion('#3a6ae0', 'flask', seed=265, sparkle='#bfe8ff'),
    'lava_flask': lambda: bucket(MAGMA),
    'royal_jelly': lambda: jar('#fff4dc', GOLD, label='#f0c040'),
    'honey_bottle': honey_bottle,
    # еда
    'apple': lambda: apple(seed=271),
    'golden_apple': lambda: apple('#f2c14e', seed=272, gold=True),
    'bread': bread,
    'sweet_berries': berries,
    'glistering_melon': melon_slice,
    'honey_cake': lambda: cake(wide=True),
    'golden_fruit': golden_fruit,
    'cooked_rabbit': rabbit_leg,
    'baked_potato': potato,
    'pumpkin_pie': pie,
    'harvest_feast': stew,
    # камни и материалы
    'diamond': lambda: gem(DIAMOND, 281),
    'amethyst_shard': lambda: shard_cluster(AMETHYST, 282),
    'frost_crystal': lambda: shard_cluster(ICE, 283, n=3, big=1.1),
    'frost_shards': lambda: shard_cluster(('#e8fbff', '#9ad8f0', '#4a98c8'), 284, n=2, big=0.75),
    'heart_of_sea': heart_of_sea,
    'ender_pearl': lambda: pearl(),
    'elemental_orb': elemental_orb,
    'iron_ingot': lambda: ingot(STEEL, 285),
    'gold_ingot': lambda: ingot(GOLDS, 286),
    'cactus': cactus,
    'bone': bone,
    'whetstone': whetstone,
    'rune_stone': rune_stone,
    # доспехи
    'leather_cap': lambda: helmet(('#b07a4a', '#8a5a32', '#6a4226'), 'cap', seed=291),
    'knight_helm': lambda: helmet(seed=292),
    'spiked_pauldron': lambda: helmet(('#c8ccd4', '#9aa0aa', '#6a707a'), 'pauldron', seed=293),
    'swarm_crown': crown,
    'leather_boots': lambda: boots(),
    'plate_greaves': lambda: greaves(),
    'iron_chestplate': lambda: chestplate(STEEL, 294),
    'chainmail': lambda: chestplate(('#c8ccd4', '#9aa0aa', '#5a606a'), 295, kind='chain'),
    'netherite_plate': lambda: chestplate(NETHERITE, 296, trim=GOLD),
    'paladin_armor': lambda: chestplate(GOLDS, 297, trim='#f4f4f4', emblem='#c03030'),
    'shield': lambda: shield(seed=301),
    'spiked_shield': lambda: shield(('#9c6430', '#7a4a22'), '#8a95a1', seed=302, spiked=True),
    'guardian_shield': lambda: shield(('#3a6ab8', '#2a5aa8'), GOLD, seed=303, emblem=guardian_emblem),
    'honeycomb_shield': lambda: shield(rim='#a87428', seed=304, honeycomb=True),
    'fortress_gate': gate,
    'armor_stand': armor_stand,
    # приспособления
    'clock': lambda: clock(),
    'compass': lambda: clock(seed=311, compass=True),
    'spyglass': spyglass,
    'hunter_quiver': lambda: quiver(),
    'fletching_kit': lambda: feathers(),
    'arrow_bundle': lambda: arrows(3),
    'tipped_arrows': lambda: arrows(3, ('#9af07a', '#5ab83a', '#2a7a1a'), seed=312, tie='#5ab83a'),
    'huntress_arrows': lambda: arrows(3, ('#fff8c0', '#ffe060', '#c8a020'), seed=313, glow='#ffe680', tie=GOLD),
    'echo_horn': horn,
    'soul_lantern': lambda: lantern(SOUL),
    'war_banner': lambda: banner(pattern=war_pattern),
    'royal_standard': lambda: banner(pattern=royal_pattern, pole=DARKWOOD, seed=314),
    'picnic_basket': basket,
    'campfire': campfire,
    'field_anvil': anvil,
    'smoker': smoker,
    'hunting_net': net,
    'totem': totem,
    'spellbook': lambda: book('#5a3a9a', gem='#c070ff'),
    'inferno_tome': lambda: book('#a82a1e', clasp='#3a3a40', gem='#ffb030', flames=True, seed=315),
    # питомцы
    'wolf_pup': lambda: canine(seed=321),
    'alpha_wolf': lambda: canine(('#9aa0aa', '#6a707a', '#454a52'), '#d8d8dc', seed=322, big=1.0, collar=RED),
    'fox': lambda: canine(('#f4a050', '#e07a2a', '#a8501a'), '#fff4e8', seed=323, fox=True),
    'cat_pet': cat,
    'spider_pet': lambda: spider(),
    'black_widow': lambda: spider('#2e262c', '#ff3030', seed=324, mark='#e02020', stripes=False),
    'bee': lambda: bee(),
    'bumblebee_queen': lambda: bee(325, crown_=True, fuzz=True),
    'firefly': firefly,
    'frog_pet': frog,
    'bear_cub': bear,
    'hunting_bird': bird,
    'beehive': lambda: hive(),
    'royal_hive': skep,
}


def fishing_rod(tide=False):
    m = Model(seed=701)
    pole, trim = ('#165c7e', '#53ffff') if tide else ('#cb7832', '#ff5635')
    m.tube([(-5,-10,0), (-3,1,0), (0,9,0), (3,11,0), (6,11,0)], [1.1,1,.85,.7,.5], pole)
    m.capsule((-5,-10,0), (-4,-5,0), 1.45, LEATHER)
    for x,y in [(-5,-10), (-4,-5), (-3,1), (0,9), (5,11)]:
        m.ellipsoid((x,y,0), (1.45,.75,1.4), GOLD)
    for z,r,c in [(0,2.4,GOLD), (1,1.9,pole), (1.8,1,trim)]:
        m.ellipsoid((-2,-3,z), (r,r,1), c)
    m.capsule((6,11,0), (6,-3,0), .43, ICE[0])
    m.ellipsoid((6,1,0),(1.85,2.6,1.85), IVORY[0])
    m.ellipsoid((6,2,0),(2,2,2),trim)
    m.tube([(6,-3,0),(6,-5,0),(5,-6,0),(3,-6,0),(2,-4,0)], .66, STEEL[0])
    return m


def river_fish(warm=False):
    m = Model(seed=702)
    back, stripe, fin = ('#da5418','#ffad27','#ff612b') if warm else ('#1d5bae','#19cde1','#3185e7')
    m.extrude([(-5,0),(-11,5),(-10,0),(-11,-5)], -1,1,fin)
    m.extrude([(-4,2),(-2,6),(3,3),(0,1)], -.75,.75,fin)
    m.ellipsoid((1,0,0), (7.5,4,3.8), lambda x,y,z: back if y>1 else stripe if y>-.8 else IVORY[0])
    m.ellipsoid((5,0,0),(4,3.55,3.6),stripe)
    for s in (-1,1):
        m.capsule((1,0,3*s),(-2,-2.4,4*s),1.25,fin,.65)
        m.ellipsoid((6,1,3*s),(1.55,1.55,.8),IVORY[0])
        m.ellipsoid((6.3,1,3.6*s),(1,1,.75),'#101534')
        for x in (-4,-2,0):
            m.ellipsoid((x,1.2,3*s),(.55,.65,.6),GOLDS[0] if warm else ICE[0])
    return m


def moon_shell():
    m = Model(seed=704)
    m.ellipsoid((0,-3,0),(8,2.5,6),'#874bbc')
    for i in range(-4,5):
        a = i * .33
        m.capsule((0,-3,-4),(7*math.sin(a),1+6*math.cos(a),-2),1.05,
                  '#ef9fda' if i%2 else '#b572df',1.65)
    m.ellipsoid((0,-1,1),(7,1.25,5.25),'#ffbdcc')
    m.ellipsoid((0,1,3),(3.8,3.8,3.8),'#b2f7ff')
    m.ellipsoid((-1,3,5.6),(1,1,1),'#ffffff')
    return m


def storm_eel():
    m = Model(seed=705)
    m.tube([(-13,2,0),(-10,-2,0),(-6,-3,0),(-1,1,0),(3,2,0),(7,0,0)],
           [.6,1.3,1.8,2.4,2.5,3.5], '#3454b5')
    m.ellipsoid((8,0,0),(4.5,3.7,3.8),'#4976da')
    for s in (-1,1):
        m.tube([(-10,-2,1*s),(-6,-2,1.8*s),(-4,-3,1.9*s),(0,2,2.2*s),(1,0,2.3*s),(4,2,2.4*s)],.72,'#ffe132')
        m.ellipsoid((9,1,3*s),(1.6,1.6,1),'#ffeb51')
        m.ellipsoid((9.5,1,3.8*s),(.8,1,.6),'#141237')
    m.extrude([(3,3),(2,7),(6,5),(6,7),(9,2)],-1,1,'#ffcb13')
    return m


def fisher_soup():
    m = Model(seed=706)
    for y,r,c in [(-4,4,LEATHER),(-3,6,'#ac5521'),(-1,7.5,'#c47632'),(0,8.5,GOLD)]:
        m.cylinder(0,0,y-1,y+1,r,c)
    m.cylinder(0,0,1,1.5,7,'#f59626')
    for x,z,c in [(-3,1,ICE[0]),(2,2,LEAF[0]),(2,-2,IVORY[0]),(-2,-3,RED)]:
        m.box(x-1.5,1,z-1,x+1.5,2.5,z+1,c)
    m.capsule((4,1,-1),(8,8,0),.9,WOOD[0])
    return m


ITEMS.update(river_rod=fishing_rod, tide_rod=lambda: fishing_rod(True),
             frost_cod=river_fish, amber_trout=lambda: river_fish(True),
             moon_shell=moon_shell, storm_eel=storm_eel, fisher_soup=fisher_soup)
