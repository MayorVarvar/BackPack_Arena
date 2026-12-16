# -*- coding: utf-8 -*-
"""Воксельные модели реликвий для tools/relic_icons.py (оси и единицы — tools/item_render.py).

RELICS[id] — функция без аргументов, возвращающая Model, по одной на каждую реликвию из relics.yml.
Образы — по названию и действию: камень сердца — сердце, кристалл маны — синие кристаллы и т. д.
Лицевая сторона смотрит на зрителя (+z), длинные предметы стоят вдоль +y.
"""
import math

import numpy as np

from item_models import (AMETHYST, DARKWOOD, GOLD, GOLDS, ICE, LEAF, WOOD, banner, crystal, flame,
                         potion)
from item_render import Model, mix, polygon

STEEL_DARK = ('#d8dee4', '#9aa4ae', '#5f6873')
OBSIDIAN = ('#7a64a8', '#2c2440', '#120e1a')
CLOTH = ('#d4e8ee', '#8fb4c4', '#4f7488')
NAVY = '#22305e'
PARCHMENT = ('#f2e4bc', '#d8c08a', '#a08452')
BRONZE = ('#e8c070', '#b8893a', '#7a5520')


# ---------------------------------------------------------------- общие детали

def shade3(pal, x, y, light=-2.0, dark=3.0):
    """Свет сверху слева: левее light — светлый тон, правее dark — тёмный."""
    t = x - y * 0.3
    return pal[0] if t < light else pal[2] if t > dark else pal[1]


def heart(m, cx, cy, cz, size, pal, depth=None, gloss=1.8, facets=True):
    """Сердце в плоскости xy лицом к зрителю, «подушкой» по z; pal — (светлый, средний, тёмный)."""
    depth = size * 0.55 if depth is None else depth

    def f(x, y):
        u, v = (x - cx) / size, (y - cy) / size
        return (u * u + v * v - 1) ** 3 - u * u * v ** 3

    def inside(x, y, z):
        F = f(x, y)
        th = depth * np.cbrt(np.sqrt(np.clip(-F, 0, None)))
        return (F <= 0) & (np.abs(z - cz) <= th)

    def color(x, y, z):
        u, v = (x - cx) / size, (y - cy) / size
        c = pal[0] if u - v < -0.85 else pal[2] if u - v > 0.6 else pal[1]
        if facets and int((math.atan2(v, u) + math.pi) / (math.pi / 4)) % 2:
            c = mix(c, -0.1)
        return c
    m.solid(((cx - 1.2 * size, cx + 1.2 * size), (cy - 1.05 * size, cy + 1.3 * size), (cz - depth, cz + depth)),
            inside, color, gloss=gloss)
    m.ellipsoid((cx - 0.45 * size, cy + 0.42 * size, cz + depth * 0.72), (0.16 * size, 0.13 * size, 0.1 * size),
                '#ffffff', jit=0)


def disc(m, cx, cy, z0, z1, r, color, gloss=None):
    """Диск лицом к зрителю (ось вдоль z)."""
    m.solid(((cx - r, cx + r), (cy - r, cy + r), (z0, z1)),
            lambda x, y, z: (x - cx) ** 2 + (y - cy) ** 2 <= r * r, color, gloss=gloss)


def loop(m, cx, cy, cz, r, tube, color):
    """Колечко-петля в плоскости xy (для шнурка или цепочки)."""
    pts = [(cx + r * math.cos(t), cy + r * math.sin(t), cz) for t in np.linspace(0, 2 * math.pi, 17)]
    m.tube(pts, tube, color)


def chain(m, points, pal=GOLDS):
    """Цепочка: тонкая нить и звенья-бусины через равные промежутки."""
    m.tube(points, 0.45, pal[1])
    for i in range(len(points) - 1):
        a, b = np.array(points[i], float), np.array(points[i + 1], float)
        n = max(1, int(np.linalg.norm(b - a) / 1.6))
        for k in range(n):
            p = a + (b - a) * (k / n)
            m.ellipsoid(tuple(p), (0.75, 0.75, 0.6), pal[0] if k % 2 else pal[2], gloss=1.6)


def leaf(m, base, tip, width, z0, z1, pal=LEAF):
    """Лист: заострённый с обоих концов, с прожилкой посередине."""
    b, t = np.array(base, float), np.array(tip, float)
    d = t - b
    length = float(np.linalg.norm(d))
    u = d / length
    nrm = np.array([-u[1], u[0]])
    pts = []
    for s in np.linspace(0, 1, 13):
        pts.append(b + d * s + nrm * width * math.sin(math.pi * s) ** 0.8)
    for s in np.linspace(1, 0, 13)[1:-1]:
        pts.append(b + d * s - nrm * width * math.sin(math.pi * s) ** 0.8)

    def color(x, y, z):
        q = (x - b[0]) * nrm[0] + (y - b[1]) * nrm[1]
        return pal[2] if abs(q) < 0.35 else pal[0] if q > 0 else pal[1]
    m.extrude(pts, z0, z1, color, gloss=0.8)


def crystals(m, pal, base_color, seed_shift=0.0):
    """Друза: тёмное основание и три-четыре кристалла веером."""
    m.ellipsoid((0, 0, 0), (6.5, 1.8, 4.2), base_color)
    tips = [((0, 0, 0), (0.5, 15, 0.5), 2.7), ((-3, 0, 0.5), (-7.5, 10, 1), 2.0),
            ((3, 0, 0), (7.5, 9.5, 0.5), 1.9), ((0.5, 0, 2.2), (2.5 + seed_shift, 7, 4.8), 1.4)]
    for b, t, r in tips:
        crystal(m, b, t, r, pal)


def sparkles(m, points, color, r=0.7):
    for p in points:
        m.ellipsoid(p, r, color, jit=0, gloss=0.2)


def rotate_x(y, z, a):
    """Поворот вокруг оси x на угол a (радианы): локальные y, z → мировые."""
    return y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)


# ---------------------------------------------------------------- реликвии прежних 8 образов

def mana_crystal():
    m = Model(301)
    crystals(m, ('#e4ecff', '#7c8cff', '#3c44b0'), '#2a2a48')
    sparkles(m, [(-7, 14, 2), (7, 15, 1), (4, 18, 0)], '#d8e8ff')
    return m


def blood_amulet():
    m = Model(302)
    for side in (-1, 1):
        chain(m, [(side * 1.4, 7.5, -0.5), (side * 4.5, 13, -1), (side * 6, 18, -1.5)])
    loop(m, 0, 7.6, 0, 1.3, 0.5, GOLDS[1])
    m.ellipsoid((0, 0, 0), (5.4, 6.8, 2.0), lambda x, y, z: shade3(GOLDS, x, y), gloss=1.6)
    pal = ('#ff8a8a', '#d0202c', '#7a0c16')
    m.ellipsoid((0, -0.2, 1.0), (4.2, 5.5, 2.3), lambda x, y, z: shade3(pal, x, y, -1.2, 1.8), gloss=2.4)
    m.ellipsoid((-1.6, 2.0, 3.0), (0.9, 1.1, 0.5), '#ffd0d0', jit=0)
    return m


def iron_idol():
    m = Model(303)
    m.box(-7, 0, -5, 7, 2.5, 5, lambda x, y, z: '#7a6a5a' if y > 2 else '#5a4c40')       # постамент
    body = STEEL_DARK

    def torso(x, y, z):
        w = 5.2 - (y - 2.5) * 0.08
        return (np.abs(x) <= w) & (np.abs(z) <= 3.6)
    m.solid(((-5.5, 5.5), (2.5, 12), (-3.6, 3.6)), torso, lambda x, y, z: shade3(body, x, y - 6), gloss=1.5)
    m.capsule((-5.6, 11.3, 0), (5.6, 11.3, 0), 2.1, body[1], gloss=1.5)                 # плечи
    for s in (-1, 1):
        m.capsule((s * 6.6, 10.5, 0.5), (s * 6.2, 5, 1.5), 1.5, body[1] if s < 0 else body[2], gloss=1.5)
    m.box(-3.6, 12.5, -3, 3.6, 19.5, 3, lambda x, y, z: shade3(body, x, y - 16), gloss=1.5)     # голова
    m.box(-4.2, 18.5, -3.4, 4.2, 20.2, 3.4, body[2], gloss=1.5)                                   # обод шлема
    m.box(-0.6, 13.5, 2.9, 0.6, 18.5, 3.5, body[2])                                               # наносник
    for x in (-2.4, 1.0):
        m.box(x, 16, 2.9, x + 1.4, 16.9, 3.4, '#ffb640', jit=0, gloss=0.2)                        # глаза
    m.box(-5.4, 6.5, 3.4, 5.4, 7.8, 3.9, GOLD, gloss=1.6)                                         # пояс
    m.ellipsoid((0, 9.5, 3.7), (1.4, 1.4, 0.6), '#c03030', gloss=2)                               # знак
    return m


def swarm_relic():
    m = Model(304)
    hexagon = [(8.5 * math.cos(math.pi / 6 + k * math.pi / 3), 8.5 * math.sin(math.pi / 6 + k * math.pi / 3))
               for k in range(6)]
    honey = ('#ffe08a', '#f6b630', '#b8761a')
    m.extrude(hexagon, -3, 3, lambda x, y, z: shade3(honey, x, y), gloss=1.4)
    # соты: ячейки в шестиугольной сетке, у края остаётся бортик
    centers = [(i * 3.6 + (j % 2) * 1.8, j * 3.1) for j in range(-3, 4) for i in range(-3, 3)]
    centers = [(cx, cy) for cx, cy in centers if cx * cx + cy * cy < 6.2 ** 2]

    def cells(x, y):
        hit = np.zeros(np.shape(x), bool)
        for cx, cy in centers:
            hit |= (x - cx) ** 2 + (y - cy) ** 2 <= 1.35 ** 2
        return hit
    m.carve(lambda x, y, z: cells(x, y) & (z > 1.8))
    m.recolor(lambda x, y, z: 1.2 < z < 2.0 and bool(cells(x, y)), '#c27a12')
    for x, h in ((-4, 3.5), (1.5, 2.2), (5, 4.5)):
        m.capsule((x, -6, 1.5), (x, -6 - h, 1.8), 1.0, honey[1], 1.4, gloss=1.8)                 # капли
    # пчела на верхнем крае
    m.ellipsoid((3, 9.5, 2.5), (2.6, 1.8, 1.8), lambda x, y, z: '#1e1a14' if int((x + 10) * 1.1) % 2 else '#ffd23a')
    m.ellipsoid((5.4, 10, 2.5), 1.3, '#1e1a14')
    for dx in (-1.2, 1.2):
        m.ellipsoid((3 + dx, 11.8, 1.8), (1.4, 2.0, 0.4), '#eaf6ff', jit=0, gloss=2.2)
    return m


def forest_charm():
    m = Model(305)

    def wood(x, y, z):
        r = math.sqrt(x * x + y * y)
        if r > 6.4:
            return DARKWOOD[1]
        return WOOD[0] if int(r * 1.2) % 2 else WOOD[1]
    disc(m, 0, 0, -1.3, 1.3, 7.2, wood)
    m.tube([(0, 7, 0), (-1.8, 9.5, -0.5), (0, 11.5, -0.8), (1.8, 9.5, -0.5), (0, 7, 0)], 0.55, '#6b4626')
    leaf(m, (-3.5, -4), (3.5, 4.5), 2.8, 1.3, 2.3)
    leaf(m, (-1, -4.5), (-4.5, 1.5), 1.5, 1.0, 1.9, ('#d4f08a', '#8cc84a', '#4f8a2a'))
    m.ellipsoid((3.5, -3.5, 1.9), 1.2, '#b8762e', gloss=1.4)                                      # жёлудь
    m.ellipsoid((3.5, -2.6, 2.0), (1.3, 0.7, 1.2), '#6b4626')
    return m


def fire_crystal():
    m = Model(306)
    crystals(m, ('#ffe08a', '#ff7a1e', '#b8320e'), '#3a2a24', 0.5)
    flame(m, -4.5, 1.2, 2.5, 6, 1.6)
    flame(m, 5, 1.0, 2.5, 4.5, 1.3)
    return m


def heart_stone():
    m = Model(307)
    heart(m, 0, 0, 0, 8, ('#ff9aa8', '#e0384f', '#8a1428'), depth=4.2)
    return m


def second_wind():
    m = Model(308)
    p0, p1 = np.array([-6.0, -11.0]), np.array([5.0, 12.0])
    d = p1 - p0
    length = float(np.linalg.norm(d))
    u = d / length
    nrm = np.array([-u[1], u[0]])

    def coords(x, y):
        px, py = x - p0[0], y - p0[1]
        s = (px * u[0] + py * u[1]) / length
        q = px * nrm[0] + py * nrm[1] - 1.4 * np.sin(np.pi * np.clip(s, 0, 1))
        return s, q

    def inside(x, y, z):
        s, q = coords(x, y)
        env = np.sin(np.pi * np.clip((s - 0.16) / 0.86, 0, 1)) ** 0.6
        notch = (np.abs(s - 0.55) < 0.025) & (q > 1.5)
        return (s >= 0.16) & (s <= 1.0) & (q <= 4.0 * env) & (q >= -3.0 * env) & (np.abs(z) <= 0.55) & ~notch

    def color(x, y, z):
        s, q = coords(np.float64(x), np.float64(y))
        if abs(q) < 0.4:
            return '#fff8e0'
        if int(s * 34 + abs(q) * 1.4) % 5 == 0:
            return '#c8d8e8'
        return '#ffffff' if q > 0 else '#e4ecf4'
    m.solid(((-11, 11), (-12, 13), (-1, 1)), inside, color, gloss=0.6)
    m.tube([(-6, -11, 0), (-4.2, -6, 0.2), (-1.5, 0, 0.4), (1.5, 6, 0.4), (5, 12, 0.2)], [0.6, 0.55, 0.5, 0.4, 0.3],
           '#f4ecd0')
    for k, (y, r) in enumerate(((-3, 4.5), (4, 3.5))):                                           # порывы ветра
        pts = [(-9 + r * math.cos(t), y + r * 0.5 * math.sin(t), 2.5) for t in np.linspace(0.3, 3.6, 9)]
        m.tube(pts, 0.45, '#bfeaf4')
    return m


# ---------------------------------------------------------------- новые реликвии

def ancestor_banner():
    def crest(x, y):
        if abs(x) > 5.4:
            return GOLDS[1]
        r2 = x * x + (y - 18) ** 2
        if r2 < 3:
            return '#7a1418'
        if r2 < 11:
            return GOLDS[0] if x < 0 else GOLDS[1]
        return '#b8282e' if int(y) % 4 else '#9a1e24'
    return banner(pattern=crest, pole=DARKWOOD, seed=309)


def hourglass():
    m = Model(310)
    for y0 in (0, 17):
        m.cylinder(0, 0, y0, y0 + 2.2, 6.8, lambda x, y, z: shade3(DARKWOOD, x, 0, -2, 2.5), gloss=1.2)
        m.cylinder(0, 0, y0 + 0.8, y0 + 1.4, 7.0, GOLDS[1], gloss=1.6)
    for k in range(3):
        a = math.radians(60 + 120 * k)
        m.cylinder(5.4 * math.cos(a), 5.4 * math.sin(a), 2.2, 17, 0.8, DARKWOOD[0])
    sand = ('#f6d890', '#e0b060', '#b08038')

    def glass(x, y, z):
        if y < 6.3 or (12.3 < y < 14.3 and abs(x) < 3.6):
            return sand[0] if x < -1.5 else sand[1] if x < 2 else sand[2]
        if 9 < y < 11 and abs(x) < 0.6:
            return sand[1]
        return '#d8eef8' if x < 1 else '#a8c8dc'
    m.lathe([(2.2, 0.5), (3, 4.2), (6, 4.6), (8.4, 2.6), (9.6, 0.9), (10.8, 2.6), (13, 4.6), (16, 4.2), (17, 0.5)],
            glass, gloss=2.4)
    m.ellipsoid((-2.6, 13.8, 3.6), (0.6, 1.2, 0.4), '#ffffff', jit=0)
    return m


def hawk_eye():
    m = Model(311)

    def almond(x, y, k):
        return np.abs(y) <= k * 5.2 * np.clip(1 - (x / (k * 9.5)) ** 2, 0, None)
    m.solid(((-10, 10), (-6, 6), (-1.5, 1.4)), lambda x, y, z: almond(x, y, 1.0),
            lambda x, y, z: shade3(GOLDS, x, y), gloss=1.6)

    def eye(x, y, z):
        top = 1.2 + 1.4 * np.sqrt(np.clip(1 - (x / 7.6) ** 2 - (y / 4.0) ** 2, 0, None))
        return almond(x, y, 0.8) & (z <= top)

    def eye_color(x, y, z):
        r = math.sqrt(x * x + y * y)
        if abs(x) < 0.6 and abs(y) < 2.9:
            return '#140c06'
        if r < 2.2:
            return '#ffd040'
        if r < 3.4:
            return '#e08a10'
        return '#fff4d8' if x < 3 else '#e8d8b8'
    m.solid(((-8, 8), (-5, 5), (1.2, 2.8)), eye, eye_color, gloss=2.2)
    m.ellipsoid((-1.6, 1.6, 2.7), 0.55, '#ffffff', jit=0)
    m.extrude([(0, 5), (-1.6, 7.5), (0, 10.5), (1.6, 7.5)], -1, 1, GOLDS[0], gloss=1.6)          # верхний шип
    for s in (-1, 1):                                                                             # перья снизу
        leaf(m, (s * 3, -4), (s * 6.5, -12), 1.8, -0.6, 0.4, ('#e8d0a8', '#9a6a3a', '#5a3a1e'))
    return m


def beast_heart():
    m = Model(312)
    heart(m, 0, 0, 0, 7, ('#c0505a', '#8a1c24', '#4a0a10'), depth=3.6)
    m.tube([(-4.5, 5.5, 0), (-3, 9.5, -0.5), (0, 11.5, -0.8), (3, 9.5, -0.5), (4.5, 5.5, 0)], 0.6, '#5a3a22')
    for k in range(3):                                                                            # царапины
        x0 = -3.5 + k * 1.8
        m.recolor(lambda x, y, z, x0=x0: z > 2.4 and abs((x - x0) - (y - 1) * 0.55) < 0.35 and -1 < y < 4,
                  '#2a0408')
    m.capsule((6, -2, 2), (8.5, -8.5, 2.5), 1.3, '#f4ecd8', 0.2, gloss=1.8)                       # клык
    m.tube([(4.5, 5.5, 0), (6.5, 1, 1), (6, -2, 2)], 0.4, '#5a3a22')
    return m


def ember():
    m = Model(313)

    def coal(x, y, z):
        r = 7 + 0.9 * np.sin(x * 0.9 + 1) * np.cos(z * 0.8) + 0.6 * np.sin(y * 1.3)
        return (x / r) ** 2 + ((y - 5) / (r * 0.75)) ** 2 + (z / (r * 0.85)) ** 2 <= 1

    def color(x, y, z):
        crack = abs(math.sin(x * 0.7 + y * 0.5) * math.cos(z * 0.6 - y * 0.4))
        if crack < 0.09:
            return '#ffd060'
        if crack < 0.2:
            return '#ff6a1e'
        return '#3a302a' if x < 0 else '#241e1a'
    m.solid(((-9, 9), (-1, 11), (-8, 8)), coal, color, gloss=0.8)
    flame(m, -1, 8.5, 1, 7, 2.0)
    sparkles(m, [(4, 15, 1), (-4, 17, 0), (1, 19, 1.5)], '#ffb040', 0.6)
    return m


def star_chart():
    m = Model(314)
    stars = [(-5, 3.5), (-2, 0.5), (1.5, 3), (4.5, -1), (2, -4), (-4, -3.5), (5.5, 4)]
    links = [(0, 1), (1, 2), (2, 3), (3, 4), (1, 5)]

    def seg(px, py, a, b):
        (ax, ay), (bx, by) = a, b
        dx, dy = bx - ax, by - ay
        t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)))
        return math.hypot(px - ax - t * dx, py - ay - t * dy)

    def sheet(x, y, z):
        for sx, sy in stars:
            if (x - sx) ** 2 + (y - sy) ** 2 < 0.8:
                return '#fff2a8'
        for i, j in links:
            if seg(x, y, stars[i], stars[j]) < 0.22:
                return '#8fb0ff'
        if abs(x) > 8.3 or abs(y) > 6.3:
            return PARCHMENT[1]
        return NAVY if (int(x * 2) + int(y * 2)) % 7 else mix(NAVY, 0.08)
    m.solid(((-9, 9), (-7, 7.5), (-0.4, 0.4)), lambda x, y, z: (np.abs(x) <= 9) & (np.abs(y) <= 7), sheet,
            gloss=0.6)
    for y in (7.6, -7.6):
        m.capsule((-9.5, y, 0.6), (9.5, y, 0.6), 1.7,
                  lambda x, y, z: PARCHMENT[0] if z > 1.3 else PARCHMENT[1] if z > -0.3 else PARCHMENT[2])
        for x in (-10.6, 10.6):
            m.ellipsoid((x, y, 0.6), (0.9, 1.2, 1.2), GOLDS[1], gloss=1.6)
    return m


def fortress_seal():
    m = Model(315)
    for s in (-1, 1):                                                                             # ленты
        m.extrude([(s * 1, -5), (s * 4.5, -5), (s * 6.5, -13), (s * 4.8, -11.5), (s * 3, -13)], -0.7, 0.3,
                  '#b02a2a' if s < 0 else '#8a1e1e')

    def face(x, y, z):
        r = math.sqrt(x * x + y * y)
        if r > 7.0:
            return shade3(BRONZE, x, y)
        return '#9aa6b8' if x - y < 3 else '#7a8698'
    disc(m, 0, 0, -1.5, 1.5, 8.2, face, gloss=1.3)
    m.solid(((-8.3, 8.3), (-8.3, 8.3), (1.5, 2.0)),
            lambda x, y, z: (x * x + y * y <= 8.2 ** 2) & (x * x + y * y >= 7.0 ** 2), BRONZE[0], gloss=1.6)
    tower = [(-2.6, -5), (2.6, -5), (2.6, 2), (3.6, 2), (3.6, 4.6), (2.3, 4.6), (2.3, 3.6), (0.6, 3.6), (0.6, 4.6),
             (-0.6, 4.6), (-0.6, 3.6), (-2.3, 3.6), (-2.3, 4.6), (-3.6, 4.6), (-3.6, 2), (-2.6, 2)]
    m.extrude(tower, 1.5, 2.7, lambda x, y, z: '#f0f4f8' if x < 0.5 else '#cdd6e0', gloss=1.4)
    m.recolor(lambda x, y, z: z > 2.2 and abs(x) < 0.9 and -5 < y < -2.4, '#3a4250')               # ворота
    m.recolor(lambda x, y, z: z > 2.2 and abs(x) < 0.45 and -0.6 < y < 0.8, '#3a4250')             # окно
    return m


def oath_ring():
    m = Model(316)
    R, r = 6.2, 1.6

    def ring(x, y, z):
        return (np.sqrt(x * x + y * y) - R) ** 2 + (z / 1.2) ** 2 <= r * r
    m.solid(((-8, 8), (-8, 8), (-2.2, 2.2)), ring, lambda x, y, z: shade3(GOLDS, x, y, -3, 2.5), gloss=1.8)
    m.ellipsoid((0, 8, 0), (2.8, 1.4, 2.4), GOLDS[2], gloss=1.6)                                # оправа
    for a in (-1, 1):
        m.capsule((a * 2.2, 8.4, 0), (a * 1.8, 10.6, 0.4), 0.45, GOLDS[0])
    gem = ('#ff8a8a', '#d0202c', '#7a0c16')
    m.ellipsoid((0, 10.6, 0.3), (2.6, 2.6, 2.2), lambda x, y, z: shade3(gem, x, y - 10.6, -0.8, 1.0), gloss=2.4)
    m.ellipsoid((-1.0, 11.7, 2.0), 0.55, '#ffd8d8', jit=0)
    return m


def frost_rune():
    m = Model(317)
    slab = [(-6, -8), (6, -8), (6.6, 5), (3, 8.6), (-5, 7.6), (-6.6, 3)]
    m.extrude(slab, -2, 2, lambda x, y, z: shade3(ICE, x, y, -2.5, 2.5), gloss=1.8)

    def rune(x, y, z):
        if z < 1.4:
            return False
        if abs(x) < 0.7 and -5.5 < y < 5.5:
            return True
        for s in (-1, 1):
            if 1 < y < 5.5 and abs(x - s * (y - 1) * 0.8) < 0.75:
                return True
        return -5.5 < y < -2 and abs(abs(x) - (-2 - y) * 0.8) < 0.7
    m.carve(lambda x, y, z: (z > 1.3) & np.vectorize(rune)(x, y, z))                    # высеченная руна
    m.recolor(lambda x, y, z: 1.0 < z < 1.5 and rune(x, y, 2.0), '#5fe8ff')
    for b, t, r in (((-5.5, -8, 2), (-8.5, -2.5, 3), 1.3), ((5, -8, 2), (8.5, -3.5, 2.5), 1.5),
                    ((6, -8, 0), (9, -5.5, 0), 1.0)):
        crystal(m, b, t, r, ('#ffffff', '#c8f0ff', '#7ab8e8'))
    return m


def arcane_focus():
    m = Model(318)
    m.lathe([(0, 5.2), (1.4, 5.6), (2.8, 3.0), (4.4, 3.8)], lambda x, y, z: shade3(DARKWOOD, x, 0, -2, 2),
            gloss=1.2)
    for k in range(3):
        a = k * 2 * math.pi / 3 + 0.4
        m.capsule((3 * math.cos(a), 4, 3 * math.sin(a)), (4.6 * math.cos(a), 9.5, 4.6 * math.sin(a)), 0.75, GOLD,
                  0.4, gloss=1.6)

    def orb(x, y, z):
        a = math.atan2(y - 10.5, x) + 0.5 * math.sin(z * 0.6)
        k = int(((a + math.pi) / (2 * math.pi)) * 5) % 2
        c = AMETHYST[1] if k else mix(AMETHYST[1], -0.25)
        return mix(c, 0.35) if x < -2 and y > 11 else c
    m.ellipsoid((0, 10.8, 0), 5.8, orb, gloss=2.2)
    m.ellipsoid((-2.1, 13, 4.4), (1.2, 1.0, 0.6), '#ffffff', jit=0)
    sparkles(m, [(-7, 15, 1), (7, 13, 1), (5, 18, 0)], '#e8c8ff')
    return m


def queen_pheromone():
    m = potion(liquid='#f2a81e', kind='tall', seed=319, sparkle='#fff4a0')
    m.cylinder(0, 0, 24, 25.3, 2.5, GOLDS[1], gloss=1.6)                                         # корона
    for k in range(5):
        a = k * 2 * math.pi / 5 + 0.3
        m.capsule((2.2 * math.cos(a), 25, 2.2 * math.sin(a)), (2.4 * math.cos(a), 27.4, 2.4 * math.sin(a)), 0.55,
                  GOLDS[0], 0.25, gloss=1.6)
    return m


def pack_collar():
    m = Model(320)
    tilt = math.radians(38)
    R = 6.6
    strap = ('#a8683a', '#7a4a2a', '#4a2c18')

    def inside(x, y, z):
        ly = y * math.cos(-tilt) - z * math.sin(-tilt)
        lz = y * math.sin(-tilt) + z * math.cos(-tilt)
        rad = np.sqrt(x * x + lz * lz)
        return (np.abs(rad - R) <= 1.1) & (np.abs(ly) <= 1.8)
    m.solid(((-8.5, 8.5), (-8, 8), (-8, 8)), inside, lambda x, y, z: shade3(strap, x, y, -3, 3), gloss=1.0)
    for k in range(9):                                                                            # шипы
        a = k * 2 * math.pi / 9 + 0.2
        ca, sa = math.cos(a), math.sin(a)
        p0 = (ca * (R + 0.8), *rotate_x(0, sa * (R + 0.8), tilt))
        p1 = (ca * (R + 3.4), *rotate_x(0, sa * (R + 3.4), tilt))
        m.capsule(p0, p1, 0.85, '#dfe6ee', 0.15, gloss=1.8)
    front_y, front_z = rotate_x(0, R + 1.2, tilt)
    m.box(-1.6, front_y - 1.9, front_z - 0.6, 1.6, front_y + 1.9, front_z + 0.4, GOLDS[1], gloss=1.6)  # пряжка
    loop(m, 0, front_y - 3.2, front_z + 0.2, 1.0, 0.35, GOLDS[2])
    disc(m, 0, front_y - 6, front_z - 0.3, front_z + 0.5, 2.3, lambda x, y, z: shade3(GOLDS, x, y - front_y + 6),
         gloss=1.8)
    m.recolor(lambda x, y, z: z > front_z + 0.2 and abs(x) < 0.35 and abs(y - front_y + 6) < 1.2, GOLDS[2])
    return m


def obsidian_tip():
    m = Model(321)
    head = [(0, 14), (4.4, 5), (3.4, 2.4), (1.4, 1.5), (1.4, 0), (-1.4, 0), (-1.4, 1.5), (-3.4, 2.4), (-4.4, 5)]
    pts = np.array(head, float)

    def hw(y):
        return np.interp(y, [0, 2.4, 5, 14], [1.4, 3.4, 4.4, 0.01])

    def inside(x, y, z):
        return polygon(pts, x, y) & (np.abs(z) <= 1.7 * (1 - np.abs(x) / np.maximum(hw(y), 0.01)) + 0.2)

    def color(x, y, z):
        if (int(x * 3 + y * 2) % 11) == 0 and z > 0.4:
            return '#b090e8'
        return OBSIDIAN[0] if x < -0.4 and z > 0 else OBSIDIAN[2] if x > 0.6 else OBSIDIAN[1]
    m.solid(((-4.5, 4.5), (0, 14), (-2, 2)), inside, color, gloss=2.6)
    m.capsule((0, -9, 0), (0, 0.5, 0), 1.0, WOOD[1])                                             # древко
    for y in (-1.5, 0):
        m.cylinder(0, 0, y, y + 1.0, 1.35, '#4a2c18' if y else '#5a3a22')
    return m


def wind_cloak():
    m = Model(322)

    def body(x, y, z):
        a = np.arctan2(z, x)
        hem = 0.9 * np.sin(a * 5 + 0.6)
        r = 4.8 + (13 - y) * 0.32                       # от плеч книзу шире
        return (y >= hem) & (y <= 13) & (x * x + (z / 0.62) ** 2 <= r * r)

    def cloth(x, y, z):
        a = math.atan2(z, x)
        fold = math.sin(a * 7)
        c = CLOTH[0] if fold > 0.55 else CLOTH[2] if fold < -0.6 else CLOTH[1]
        return mix(c, -0.12) if x > 3 else mix(c, 0.06) if x < -3 else c
    m.solid(((-10, 10), (-1, 13), (-6.5, 6.5)), body, cloth, gloss=0.6)
    m.ellipsoid((0, 15.6, 0), (4.6, 4.8, 3.9), lambda x, y, z: CLOTH[0] if x < -1.5 else CLOTH[1], gloss=0.6)
    m.ellipsoid((0, 20, -1.4), (1.6, 1.8, 1.4), CLOTH[1], gloss=0.6)                             # кончик капюшона
    m.carve(lambda x, y, z: (z > 1.6) & ((x / 2.7) ** 2 + ((y - 15.0) / 3.2) ** 2 <= 1))           # проём
    m.recolor(lambda x, y, z: z > 0.6 and (x / 2.8) ** 2 + ((y - 15.0) / 3.3) ** 2 <= 1, '#1a2430')
    m.ellipsoid((0, 11.4, 4.6), (1.2, 1.2, 0.7), GOLDS[1], gloss=1.8)                             # застёжка
    for y, x0, x1 in ((3, -13, -5.5), (7.5, -11.5, -5), (12, -12.5, -4.5)):                       # порывы ветра
        pts = [(x, y + 0.9 * math.sin((x - x0) * 0.9), 3) for x in np.linspace(x0, x1, 9)]
        m.tube(pts, [0.25] + [0.5] * 7 + [0.3], '#f0fbff')
    return m


def lucky_coin():
    m = Model(323)

    def face(x, y, z):
        r = math.sqrt(x * x + y * y)
        if r > 6.6:
            return GOLDS[2] if x - y > 4 else GOLDS[1]
        return GOLDS[0] if x - y < -3 else GOLDS[1]
    disc(m, 0, 0, -1.0, 1.0, 7.8, face, gloss=1.8)
    m.solid(((-8, 8), (-8, 8), (1.0, 1.5)),
            lambda x, y, z: (x * x + y * y <= 7.8 ** 2) & (x * x + y * y >= 6.7 ** 2), GOLDS[0], gloss=1.8)
    for k in range(4):                                                                            # клевер
        a = k * math.pi / 2 + math.pi / 4
        disc(m, 1.9 * math.cos(a), 1.2 + 1.9 * math.sin(a), 1.0, 1.9, 1.75,
             lambda x, y, z: LEAF[0] if x < -0.5 and y > 1.5 else LEAF[1] if x < 1 else LEAF[2], gloss=0.9)
    m.tube([(0.2, 1.0, 1.4), (1.0, -1.8, 1.4), (2.2, -4.4, 1.4)], 0.45, LEAF[2])
    return m


def vital_flask():
    m = Model(324)
    leather = ('#b07a46', '#8a5a32', '#5a3a1e')

    def body(x, y, z):
        if abs(z) < 0.45 and int(math.atan2(y - 8, x) * 9) % 2:
            return '#e2cf9e'
        return shade3(leather, x, y - 8, -2.5, 2.5)
    m.ellipsoid((0, 8, 0), (7.6, 7.6, 3.8), body, gloss=1.0)
    heart(m, 0, 7.6, 3.5, 2.8, ('#ff8a8a', '#e0384f', '#8a1428'), depth=0.9, facets=False)
    m.cylinder(0, 0, 14.6, 17, 1.7, BRONZE[1], gloss=1.6)
    m.cylinder(0, 0, 16.6, 19, 1.3, '#9a6a3c')
    m.tube([(-7.4, 9, 0), (-6.5, 15, -0.5), (-3.5, 18.8, -1), (0, 20, -1.2), (3.5, 18.8, -1), (6.5, 15, -0.5),
            (7.4, 9, 0)], 0.6, '#4a2c18')
    return m


RELICS = {
    'mana_crystal': mana_crystal,
    'blood_amulet': blood_amulet,
    'iron_idol': iron_idol,
    'swarm_relic': swarm_relic,
    'forest_charm': forest_charm,
    'fire_crystal': fire_crystal,
    'heart_stone': heart_stone,
    'second_wind': second_wind,
    'ancestor_banner': ancestor_banner,
    'hourglass': hourglass,
    'hawk_eye': hawk_eye,
    'beast_heart': beast_heart,
    'ember': ember,
    'star_chart': star_chart,
    'fortress_seal': fortress_seal,
    'oath_ring': oath_ring,
    'frost_rune': frost_rune,
    'arcane_focus': arcane_focus,
    'queen_pheromone': queen_pheromone,
    'pack_collar': pack_collar,
    'obsidian_tip': obsidian_tip,
    'wind_cloak': wind_cloak,
    'lucky_coin': lucky_coin,
    'vital_flask': vital_flask,
}
# длинные: можно наклонить по диагонали, если так значок крупнее
TILTED = {'ancestor_banner', 'second_wind', 'obsidian_tip'}
