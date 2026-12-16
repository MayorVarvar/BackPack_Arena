"""Материалы фона экранов: дерево (доски), кожа со строчкой, латунь и каменные плитки.

Всё рисуется процедурно — шум и простые фигуры, без чужих картинок. Цвета — BGR float32 0..255,
маски и альфа — 0..1. R — текселей на 1 px GUI (как в compose_bg.py и build_screen.py).
"""
import cv2
import numpy as np

R = 4


def hexc(h):
    h = h.lstrip('#')
    return np.array([int(h[4:6], 16), int(h[2:4], 16), int(h[0:2], 16)], np.float32)


# светлый и тёмный тон досок
WOOD = {
    'panel': (hexc('#83573a'), hexc('#3f2817')),     # доски панелей
    'frame': (hexc('#5c3a22'), hexc('#24150b')),     # рама панели
    'dark': (hexc('#4a2f1c'), hexc('#1f130a')),      # утопленные места (карточки, лотки)
    'green': (hexc('#4f7a35'), hexc('#24401a')),     # крашеная доска «В бой»
}
LEATHER = {
    'brown': hexc('#5e3622'),
    'dark': hexc('#2b1a12'),
    'red': hexc('#6e2c20'),
    'tan': hexc('#8c5c34'),
    'green': hexc('#2f5a2c'),
}
STITCH = hexc('#d2ab78')
GROOVE = hexc('#1c1009')
BRASS = (hexc('#f6dc8c'), hexc('#c99a3e'), hexc('#6f4c1c'))


def noise(h, w, cell, seed, octaves=3, stretch=1.0):
    """Плавный шум 0..1 (сумма октав); stretch > 1 вытягивает пятна вдоль x — волокна дерева."""
    rng = np.random.default_rng(seed)
    out = np.zeros((h, w), np.float32)
    amp = 1.0
    for _ in range(octaves):
        gh = int(h / cell) + 3
        gw = int(w / (cell * stretch)) + 3
        small = rng.random((gh, gw)).astype(np.float32)
        big = cv2.resize(small, (int(gw * cell * stretch), int(gh * cell)), interpolation=cv2.INTER_CUBIC)
        out += big[:h, :w] * amp
        amp *= 0.5
        cell = max(1.0, cell / 2)
    lo, hi = float(out.min()), float(out.max())
    return (out - lo) / max(hi - lo, 1e-6)


def rounded(w, h, rad):
    """Маска скруглённого прямоугольника w x h текселей."""
    y, x = np.mgrid[0:h, 0:w] + 0.5
    dx = np.maximum(np.maximum(rad - x, x - (w - rad)), 0)
    dy = np.maximum(np.maximum(rad - y, y - (h - rad)), 0)
    return (dx * dx + dy * dy) <= rad * rad


def ring(mask, width):
    """Кольцо шириной width текселей по краю маски."""
    inner = cv2.erode(mask.astype(np.uint8), np.ones((3, 3), np.uint8), iterations=width) > 0
    return mask & ~inner


def vgrad(h, w, stops):
    """Вертикальный градиент по цветам stops (сверху вниз), h x w x 3."""
    t = np.linspace(0, 1, h, dtype=np.float32)
    pos = np.linspace(0, 1, len(stops))
    col = np.stack([np.interp(t, pos, [s[i] for s in stops]) for i in range(3)], -1).astype(np.float32)
    return np.broadcast_to(col[:, None, :], (h, w, 3)).copy()


def wood(h, w, seed, tone='panel', plank=11.0, vertical=False, joints=True):
    """Доски высотой около plank px GUI: волокна, годичные кольца, сучки, щели и стыки торцов."""
    if vertical:
        return wood(w, h, seed, tone, plank, joints=joints).transpose(1, 0, 2).copy()
    light, dark = WOOD[tone]
    rng = np.random.default_rng(seed)
    out = np.zeros((h, w, 3), np.float32)
    y = 0
    while y < h:
        y1 = min(h, y + max(3, int(round(plank * R * rng.uniform(0.85, 1.15)))))
        if h - y1 < plank * R * 0.5:
            y1 = h
        bh = y1 - y
        s = int(rng.integers(1 << 30))
        grain = noise(bh, w, 1.6 * R, s, octaves=3, stretch=12)
        fine = noise(bh, w, 0.5 * R, s + 1, octaves=2, stretch=8)
        warp = noise(bh, w, 3 * R, s + 2, octaves=2, stretch=5) * 7 * R
        yy = np.arange(bh, dtype=np.float32)[:, None] + warp
        rings = (np.sin(yy * (2 * np.pi / (rng.uniform(2.4, 3.6) * R))) * 0.5 + 0.5) ** 4
        v = np.clip(0.62 * grain + 0.22 * fine + 0.16 * rings, 0, 1)
        col = dark + (light - dark) * v[..., None]
        col *= rng.uniform(0.88, 1.08)
        if rng.random() < 0.45 and bh > 4 * R:
            ky, kx = bh * rng.uniform(0.35, 0.65), w * rng.uniform(0.1, 0.9)
            rx, ry = rng.uniform(1.4, 2.6) * R, rng.uniform(0.7, 1.2) * R
            Y, X = np.mgrid[0:bh, 0:w].astype(np.float32)
            d = ((X - kx) / rx) ** 2 + ((Y - ky) / ry) ** 2
            col *= (1 - 0.5 * np.exp(-d) - 0.12 * np.exp(-d / 6) * (np.sin(np.sqrt(d) * 3) * 0.5 + 0.5))[..., None]
        if joints and w > 40 * R and rng.random() < 0.7:
            jx = int(w * rng.uniform(0.2, 0.8))
            col[:, jx:jx + 2] *= 0.4
            col[:, jx + 2:jx + 3] *= 1.15
        col[:1] *= 1.2                                  # светлая кромка доски
        col[max(0, bh - 2):] *= 0.38                     # щель между досками
        out[y:y1] = col
        y = y1
    return np.clip(out, 0, 255)


def leather(h, w, seed, kind='brown'):
    """Кожа: крупные пятна, поры и пара мягких складок."""
    base = LEATHER[kind]
    rng = np.random.default_rng(seed)
    spots = noise(h, w, 5 * R, seed, octaves=3)
    pores = cv2.GaussianBlur(rng.random((h, w)).astype(np.float32), (0, 0), 0.6)
    k = 0.8 + 0.34 * spots + 0.12 * (pores - 0.5)
    creases = np.zeros((h, w), np.float32)
    for _ in range(int(rng.integers(1, 4))):
        p0 = (int(rng.uniform(0, w)), int(rng.uniform(0, h)))
        p1 = (int(p0[0] + rng.uniform(-14, 14) * R), int(p0[1] + rng.uniform(-6, 6) * R))
        cv2.line(creases, p0, p1, 1.0, max(1, R // 2), cv2.LINE_AA)
    creases = cv2.GaussianBlur(creases, (0, 0), R * 0.5)
    k *= 1 - 0.18 * creases
    return np.clip(base * k[..., None], 0, 255)


def brass(h, w, seed=0):
    """Латунь: блик сверху, тень снизу, лёгкая неровность."""
    col = vgrad(h, w, list(BRASS))
    n = noise(h, w, 2 * R, seed, octaves=2)
    return np.clip(col * (0.92 + 0.16 * n)[..., None], 0, 255)


def stitches(mask, inset, dash=None, gap=None, width=None):
    """Строчка: пунктир по контуру маски, отступив inset текселей внутрь."""
    dash, gap, width = dash or int(1.5 * R), gap or R, width or max(1, R // 2)
    inner = cv2.erode(mask.astype(np.uint8), np.ones((3, 3), np.uint8), iterations=inset)
    out = np.zeros(mask.shape, np.uint8)
    contours, _ = cv2.findContours(inner, cv2.RETR_EXTERNAL, cv2.CHAIN_APPROX_NONE)
    for c in contours:
        pts = c[:, 0, :]
        for i in range(0, len(pts), dash + gap):
            seg = pts[i:i + dash]
            if len(seg) > 1:
                cv2.polylines(out, [seg.reshape(-1, 1, 2)], False, 255, width)
    return out > 0


def sew(fill, mask, inset, color=STITCH):
    """Пришивает строчку: светлая нитка и тёмные проколы под ней."""
    st = stitches(mask, inset)
    holes = np.roll(np.roll(st, 1, 0), 1, 1) & ~st & mask
    fill[holes] *= 0.55
    fill[st] = fill[st] * 0.25 + color * 0.75
    return fill


def shade(h, top=1.12, bottom=0.8):
    """Объём плашки: множитель светлее сверху и темнее снизу (h x 1 x 1)."""
    return np.linspace(top, bottom, h, dtype=np.float32)[:, None, None]


def inner_shadow(mask, depth, strength=0.55):
    """Тень внутри углубления: сильнее у верхнего и левого края (h x w)."""
    m = mask.astype(np.float32)
    shifted = np.zeros_like(m)
    shifted[depth:, depth:] = m[:-depth, :-depth]
    sh = cv2.GaussianBlur(np.clip(m - shifted, 0, 1), (0, 0), depth * 0.7)
    return 1 - strength * np.clip(sh * 1.6, 0, 1) * m


def plate(w, h, kind, seed, rad=1.6, rim='dark', stitch=True, recess=False, alpha=1.0):
    """Плашка w x h текселей (RGBA float, альфа 0..1).

    kind: кожа (brown, dark, red, tan, green), доска (wood_dark, wood_green) или brass;
    rim: dark — тёмный кант, brass — латунный, None — без; recess — утоплена (тень сверху, а не блик).
    """
    m = rounded(w, h, rad * R)
    if kind in LEATHER:
        fill = leather(h, w, seed, kind)
    elif kind.startswith('wood_'):
        fill = wood(h, w, seed, kind[5:], plank=max(1.0, h / R + 2), joints=False)
    else:
        fill = brass(h, w, seed)
    if recess:
        fill *= inner_shadow(m, max(2, R))[..., None]
    else:
        fill *= shade(h)
    if stitch and min(w, h) > 6 * R:
        fill = sew(fill, m, int(1.6 * R))
    if rim:
        edge = ring(m, max(2, R // 2))
        if rim == 'brass':
            fill[edge] = brass(h, w, seed + 1)[edge]
        else:
            fill[edge] = (vgrad(h, w, [hexc('#5a3a22'), GROOVE, hexc('#0d0805')]))[edge]
    rgba = np.zeros((h, w, 4), np.float32)
    rgba[..., :3] = fill
    rgba[..., 3] = m * alpha
    return rgba


def panel(w, h, seed, frame=3):
    """Панель: рама из тёмных досок с латунной кромкой и уголками, внутри — доски (RGBA)."""
    fw = frame * R
    m = rounded(w, h, 2.2 * R)
    out = np.zeros((h, w, 3), np.float32)
    top = wood(fw, w, seed + 1, 'frame', plank=frame + 1, joints=False)
    side = wood(h, fw, seed + 2, 'frame', plank=frame + 1, vertical=True, joints=False)
    out[:, :fw] = side
    out[:, w - fw:] = side[:, ::-1]
    out[:fw] = top
    out[h - fw:] = top[::-1]
    out[fw:h - fw, fw:w - fw] = wood(h - 2 * fw, w - 2 * fw, seed + 3, 'panel')
    # тень от рамы на доски и латунная кромка рамы
    inside = np.zeros((h, w), bool)
    inside[fw:h - fw, fw:w - fw] = True
    out *= inner_shadow(inside, 2 * R, 0.5)[..., None]
    band = np.zeros((h, w), bool)
    band[fw - R // 2 - 1:h - fw + R // 2 + 1, fw - R // 2 - 1:w - fw + R // 2 + 1] = True
    band &= ~inside
    out[band] = brass(h, w, seed + 4)[band]
    # внешний кант: светлее сверху, темнее снизу
    edge = ring(m, 2)
    out[edge] = vgrad(h, w, [hexc('#7a5434'), hexc('#2a180c'), hexc('#0c0703')])[edge]
    # латунные уголки с заклёпкой
    c = 5 * R
    corner = np.zeros((c, c), bool)
    corner[:R + 2, :] = True
    corner[:, :R + 2] = True
    cb = brass(c, c, seed + 5) * shade(c, 1.15, 0.85)
    for flip_y in (False, True):
        for flip_x in (False, True):
            mk, col = corner, cb
            if flip_y:
                mk, col = mk[::-1], col[::-1]
            if flip_x:
                mk, col = mk[:, ::-1], col[:, ::-1]
            ys = slice(h - c - 1, h - 1) if flip_y else slice(1, c + 1)
            xs = slice(w - c - 1, w - 1) if flip_x else slice(1, c + 1)
            region = out[ys, xs]
            region[mk] = col[mk]
            ry = (h - 1 - R) if flip_y else (1 + R)
            rx = (w - 1 - R) if flip_x else (1 + R)
            cv2.circle(out, (rx, ry), max(1, R // 2 + 1), tuple(float(v) for v in hexc('#3a2410')), -1, cv2.LINE_AA)
            cv2.circle(out, (rx - 1, ry - 1), max(1, R // 4), tuple(float(v) for v in hexc('#fff0b8')), -1)
    rgba = np.zeros((h, w, 4), np.float32)
    rgba[..., :3] = np.clip(out, 0, 255)
    rgba[..., 3] = m
    return rgba


def stone(n, seed, dim=1.0):
    """Каменная плитка n x n текселей: потёртая, с крапинками, скосом и швом по краю."""
    rng = np.random.default_rng(seed)
    base = hexc('#8c7054') * rng.uniform(0.9, 1.06) * dim
    spots = noise(n, n, 4 * R, seed, octaves=3)
    grit = rng.random((n, n)).astype(np.float32)
    k = 0.8 + 0.3 * spots
    k = np.where(grit > 0.985, k * 1.22, np.where(grit < 0.02, k * 0.72, k))
    out = base * k[..., None]
    m = rounded(n, n, 1.4 * R)
    bev = max(2, R // 2 + 1)
    out[:bev] *= 1.22
    out[:, :bev] *= 1.12
    out[n - bev:] *= 0.68
    out[:, n - bev:] *= 0.78
    if rng.random() < 0.15:
        # трещина от края: длинная, слегка ломаная, светлая кромка под ней
        x, y = (0, int(rng.uniform(0.2, 0.8) * n)) if rng.random() < 0.5 else (int(rng.uniform(0.2, 0.8) * n), 0)
        a = rng.uniform(0.2, 1.2)
        pts = [(x, y)]
        for _ in range(4):
            a += rng.uniform(-0.5, 0.5)
            x, y = int(x + np.cos(a) * 2.5 * R), int(y + np.sin(a) * 2.5 * R)
            pts.append((x, y))
        crack = np.zeros((n, n), np.uint8)
        cv2.polylines(crack, [np.int32(pts).reshape(-1, 1, 2)], False, 255, 1, cv2.LINE_AA)
        k = crack[..., None] / 255.0
        out = out * (1 - 0.4 * k)
    seam = ~m | ring(m, 1)
    out[seam] = hexc('#2a1f16')
    return np.clip(out, 0, 255)
