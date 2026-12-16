"""Гладкий крупный шрифт для цифр: знаки — линии и дуги в клетке 4x7, рисуются по расстоянию до линий
со сглаживанием, с тёмной обводкой и тенью. Для крупных чисел на экранах (урон, золото, уровень)."""
import math

import numpy as np

W, H = 4.0, 7.0          # клетка знака
GAP = 1.0
STROKE = 0.62            # полутолщина линии в единицах клетки


def _arc(cx, cy, rx, ry, a0, a1, n=18):
    """Дуга от a0 до a1 градусов (0 — вправо, 90 — вверх; y вниз)."""
    out = []
    for i in range(n + 1):
        a = math.radians(a0 + (a1 - a0) * i / n)
        out.append((cx + rx * math.cos(a), cy - ry * math.sin(a)))
    return out


GLYPHS = {
    '0': [_arc(2, 3.5, 1.65, 3.0, 0, 360, 32)],
    '1': [[(0.9, 1.4), (2.3, 0.4), (2.3, 6.6)], [(1.0, 6.6), (3.5, 6.6)]],
    '2': [_arc(2, 2.0, 1.6, 1.6, 160, -40) + [(0.4, 6.6), (3.7, 6.6)]],
    '3': [_arc(2, 1.85, 1.5, 1.45, 155, -90), _arc(2, 4.95, 1.7, 1.65, 90, -155)],
    '4': [[(2.9, 6.6), (2.9, 0.4), (0.3, 4.8), (3.8, 4.8)]],
    '5': [[(3.5, 0.4), (0.8, 0.4), (0.6, 3.2)] + _arc(1.95, 4.75, 1.75, 1.8, 125, -150)],
    '6': [[(3.2, 0.7), (2.2, 0.4), (1.2, 1.0), (0.5, 2.4), (0.3, 4.6)], _arc(2, 4.85, 1.7, 1.75, 0, 360, 28)],
    '7': [[(0.3, 0.4), (3.7, 0.4), (1.5, 6.6)]],
    '8': [_arc(2, 1.85, 1.4, 1.45, 0, 360, 24), _arc(2, 4.95, 1.7, 1.65, 0, 360, 28)],
    '9': [_arc(2, 2.15, 1.7, 1.75, 0, 360, 28), [(3.7, 2.4), (3.5, 4.4), (2.8, 5.8), (1.8, 6.6), (0.8, 6.4)]],
    ',': [[(1.0, 5.9), (0.5, 7.6)]],
    '.': [[(0.75, 6.4), (0.75, 6.45)]],
    '/': [[(3.4, 0.4), (0.6, 6.6)]],
    '%': [_arc(1.0, 1.4, 0.8, 1.0, 0, 360, 14), [(3.6, 0.4), (0.4, 6.6)], _arc(3.0, 5.6, 0.8, 1.0, 0, 360, 14)],
    ' ': [],
}
WIDTHS = {',': 1.6, '.': 1.5, '1': 3.8, ' ': 2.0}


def width(text, height):
    k = height / H
    return sum(WIDTHS.get(ch, W) * k for ch in text) + GAP * k * max(0, len(text) - 1)


def _distance(px, py, lines):
    d = np.full(px.shape, 1e9)
    for line in lines:
        pts = np.asarray(line, float)
        if len(pts) == 1:
            pts = np.vstack([pts, pts])
        for (ax, ay), (bx, by) in zip(pts[:-1], pts[1:]):
            vx, vy = bx - ax, by - ay
            ll = vx * vx + vy * vy
            t = np.clip(((px - ax) * vx + (py - ay) * vy) / ll, 0, 1) if ll > 0 else 0
            d = np.minimum(d, np.hypot(px - (ax + t * vx), py - (ay + t * vy)))
    return d


def draw(img, x, y, text, color, height, outline=(0.05, 0.03, 0.02), shadow=0.55, r=2):
    """Пишет text в img (texel) с левого верхнего угла (x, y) в GUI px, высота знака height GUI px."""
    k = height / H                              # GUI px на единицу клетки
    tex = k * r                                 # texel на единицу клетки
    cx = x
    color = np.asarray(color, float)
    outline = np.asarray(outline, float)
    for ch in text:
        lines = GLYPHS.get(ch, [])
        gw = WIDTHS.get(ch, W)
        if lines:
            X0, Y0 = int(math.floor((cx - k) * r)), int(math.floor((y - k) * r))
            X1, Y1 = int(math.ceil((cx + (gw + 1.5) * k) * r)), int(math.ceil((y + (H + 2.2) * k) * r))
            X0, Y0 = max(0, X0), max(0, Y0)
            X1, Y1 = min(img.shape[1], X1), min(img.shape[0], Y1)
            yy, xx = np.mgrid[Y0:Y1, X0:X1]
            ux = (xx + 0.5) / r - cx
            uy = (yy + 0.5) / r - y
            d = _distance(ux / k, uy / k, lines) * tex            # в texel
            ds = _distance((ux - 0.45 * k) / k, (uy - 0.6 * k) / k, lines) * tex
            sw = STROKE * tex
            ow = sw + 0.9 * r
            sh = np.clip(ow - ds + 0.5, 0, 1) * shadow
            region = img[Y0:Y1, X0:X1]
            region *= (1 - sh[..., None])
            ao = np.clip(ow - d + 0.5, 0, 1)[..., None]
            region[:] = region * (1 - ao) + outline * ao
            a = np.clip(sw - d + 0.5, 0, 1)[..., None]
            # лёгкий градиент сверху вниз: верх светлее
            grad = 1.12 - 0.24 * np.clip(uy / (H * k), 0, 1)[..., None]
            region[:] = region * (1 - a) + np.clip(color * grad, 0, 1) * a
        cx += (gw + GAP) * k
    return cx - x
