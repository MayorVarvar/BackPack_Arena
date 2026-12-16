"""Процедурные материалы фонов меню: доски, кожа, холст, камень, латунь, заклёпки, стежки, надписи.

Картинки — массивы float (h, w, 3) или (h, w, 4) в 0..1. Методы Canvas принимают координаты
в пикселях интерфейса (GUI px); Canvas.r — пикселей текстуры на пиксель интерфейса.
Используется в tools/gui_wood.py (фоны в стиле «Дерево и кожа») и tools/item_icons.py.
"""
import struct
import sys
import zlib
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
import ui_font  # noqa: E402


def hexc(s):
    return np.array([int(s[i:i + 2], 16) for i in (1, 3, 5)], float) / 255


def lerp(a, b, t):
    t = np.clip(t, 0, 1)[..., None]
    return a + (b - a) * t


# ---------------------------------------------------------------- png io

def read_png(path):
    data = Path(path).read_bytes()
    pos, idat, w, h, ctype = 8, b'', 0, 0, 6
    plte = None
    while pos < len(data):
        n, t = struct.unpack('>I4s', data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        if t == b'IHDR':
            w, h, depth, ctype = struct.unpack('>IIBB', body[:10])
            assert depth == 8, (path, depth)
        elif t == b'PLTE':
            plte = np.frombuffer(body, np.uint8).reshape(-1, 3)
        elif t == b'IDAT':
            idat += body
        pos += 12 + n
    bpp = {6: 4, 2: 3, 0: 1, 4: 2, 3: 1}[ctype]
    raw = zlib.decompress(idat)
    stride = 1 + w * bpp
    out = np.zeros((h, w * bpp), np.int32)
    prev = np.zeros(w * bpp, np.int32)
    for y in range(h):
        f = raw[y * stride]
        line = np.frombuffer(raw[y * stride + 1:(y + 1) * stride], np.uint8).astype(np.int32)
        cur = line.copy()
        if f == 1:
            for i in range(bpp, len(cur)):
                cur[i] = (cur[i] + cur[i - bpp]) & 255
        elif f == 2:
            cur = (cur + prev) & 255
        elif f == 3:
            for i in range(len(cur)):
                a = cur[i - bpp] if i >= bpp else 0
                cur[i] = (cur[i] + ((a + prev[i]) >> 1)) & 255
        elif f == 4:
            for i in range(len(cur)):
                a = cur[i - bpp] if i >= bpp else 0
                b = prev[i]
                c = prev[i - bpp] if i >= bpp else 0
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                cur[i] = (cur[i] + pr) & 255
        out[y] = cur
        prev = cur
    img = out.reshape(h, w, bpp).astype(np.uint8)
    if ctype == 6:
        return img
    if ctype == 2:
        return np.concatenate([img, np.full((h, w, 1), 255, np.uint8)], 2)
    if ctype == 3:
        rgb = plte[img[..., 0]]
        return np.concatenate([rgb, np.full((h, w, 1), 255, np.uint8)], 2)
    raise ValueError(ctype)


def write_png(path, arr):
    arr = np.asarray(arr)
    if arr.dtype != np.uint8:
        arr = (np.clip(arr, 0, 1) * 255 + 0.5).astype(np.uint8)
    if arr.shape[2] == 3:
        arr = np.concatenate([arr, np.full(arr.shape[:2] + (1,), 255, np.uint8)], 2)
    h, w = arr.shape[:2]
    raw = b''.join(b'\x00' + arr[y].tobytes() for y in range(h))

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    Path(path).write_bytes(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
                           + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


# ---------------------------------------------------------------- noise

def value_noise(h, w, cy, cx, rng):
    gy, gx = int(h / cy) + 3, int(w / cx) + 3
    g = rng.random((gy, gx))
    ys, xs = np.arange(h) / cy, np.arange(w) / cx
    y0, x0 = ys.astype(int), xs.astype(int)
    fy, fx = ys - y0, xs - x0
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b = g[np.ix_(y0, x0)], g[np.ix_(y0, x0 + 1)]
    c, d = g[np.ix_(y0 + 1, x0)], g[np.ix_(y0 + 1, x0 + 1)]
    top = a + (b - a) * fx[None, :]
    bot = c + (d - c) * fx[None, :]
    return top + (bot - top) * fy[:, None]


def fbm(h, w, rng, octaves):
    """octaves: [(cell_y, cell_x, weight)]"""
    total = sum(o[2] for o in octaves)
    return sum(o[2] * value_noise(h, w, o[0], o[1], rng) for o in octaves) / total


# ---------------------------------------------------------------- materials

def planks(h, w, rng, dark, light, plank=14, joints=(70, 150), vertical=False, nails=True, grain=5.5):
    if vertical:
        return planks(w, h, rng, dark, light, plank, joints, False, nails, grain).transpose(1, 0, 2)
    y = np.arange(h)[:, None].astype(float)
    idx = np.arange(h) // plank
    n = idx.max() + 1
    warp = value_noise(h, w, 9, 60, rng) * 6 + value_noise(h, w, 3, 18, rng) * 1.4
    phase = rng.uniform(0, 50, n)[idx][:, None]
    rings = np.sin((y + warp + phase) * (2 * np.pi / grain))
    streak = value_noise(h, w, 1, 22, rng)
    knots = value_noise(h, w, 10, 10, rng)
    t = 0.52 + 0.2 * rings + 0.32 * (streak - 0.5) - 0.25 * np.clip(knots - 0.78, 0, 1) * 4
    t = t + rng.uniform(-0.13, 0.13, n)[idx][:, None]
    col = lerp(dark, light, t)
    local = np.arange(h) % plank
    col[local == 0] *= 0.42
    col[local == 1] *= 1.14
    col[local == plank - 1] *= 0.78
    for i in range(n):
        y0, y1 = i * plank, min(h, (i + 1) * plank)
        xj = rng.uniform(-joints[1], -10)
        while xj < w:
            xi = int(xj)
            if 0 <= xi < w:
                col[y0 + 1:y1, xi] *= 0.45
                if xi + 1 < w:
                    col[y0 + 1:y1, xi + 1] *= 1.12
                if nails and y1 - y0 >= 8:
                    for ny in (y0 + 3, y1 - 4):
                        for nx in (xi - 4, xi + 4):
                            nail(col, nx, ny)
            xj += rng.uniform(*joints)
    return col


def nail(img, x, y):
    h, w = img.shape[:2]
    if 1 <= x < w - 1 and 1 <= y < h - 1:
        img[y:y + 2, x:x + 2] *= 0.38
        img[y, x] = img[y, x] * 0.0 + np.array([0.62, 0.58, 0.52])


def leather(h, w, rng, base, mottle=0.28, grain=0.1):
    m = fbm(h, w, rng, [(18, 18, 0.5), (7, 7, 0.3), (2.5, 2.5, 0.2)])
    g = rng.random((h, w))
    v = 0.9 + mottle * (m - 0.5) + grain * (g - 0.5)
    return base[None, None, :] * v[..., None]


def canvas_cloth(h, w, rng, base):
    y, x = np.mgrid[0:h, 0:w]
    warp = (y % 2 == 0)
    weft = (x % 2 == 0)
    pat = np.where(warp ^ weft, 1.05, 0.95)
    m = fbm(h, w, rng, [(20, 20, 0.6), (5, 5, 0.4)])
    g = rng.random((h, w))
    v = pat * (0.92 + 0.2 * (m - 0.5) + 0.06 * (g - 0.5))
    return base[None, None, :] * v[..., None]


def stone(h, w, rng, base, dark):
    m = fbm(h, w, rng, [(12, 12, 0.5), (4, 4, 0.3), (1.5, 1.5, 0.2)])
    g = rng.random((h, w))
    t = 0.55 + 0.6 * (m - 0.5) + 0.12 * (g - 0.5)
    return lerp(dark, base, t)


def metal(h, w, base, light, dark, vertical=True):
    """Brushed brass strip: bright band near the top, darker bottom edge."""
    n = h if vertical else w
    t = np.linspace(0, 1, n)
    prof = 0.55 + 0.45 * np.cos((t - 0.3) * np.pi * 1.4)
    prof = np.clip(prof, 0, 1)
    col = lerp(dark, light, prof)
    col = col[:, None, :].repeat(w, 1) if vertical else col[None, :, :].repeat(h, 0)
    return col * 0.6 + base * 0.4


# ---------------------------------------------------------------- canvas

class Canvas:
    def __init__(self, w, h, r=2, rng=None):
        self.r = r
        self.w, self.h = w, h
        self.img = np.zeros((h * r, w * r, 3))
        self.rng = rng or np.random.default_rng(7)

    def t(self, v):
        return int(round(v * self.r))

    def sl(self, x0, y0, x1, y1):
        return slice(self.t(y0), self.t(y1)), slice(self.t(x0), self.t(x1))

    def size(self, x0, y0, x1, y1):
        return self.t(y1) - self.t(y0), self.t(x1) - self.t(x0)

    def put(self, x0, y0, tex):
        ty, tx = self.t(y0), self.t(x0)
        h, w = tex.shape[:2]
        self.img[ty:ty + h, tx:tx + w] = tex[..., :3]

    def paint(self, x0, y0, x1, y1, fn):
        """fn(h, w, rng) -> texture"""
        ys, xs = self.sl(x0, y0, x1, y1)
        h, w = ys.stop - ys.start, xs.stop - xs.start
        self.img[ys, xs] = fn(h, w, self.rng)

    def fill(self, x0, y0, x1, y1, color):
        self.img[self.sl(x0, y0, x1, y1)] = color

    def cushion(self, x0, y0, x1, y1, height, width):
        """Выпуклость: нужна только рельефному холсту (gui_relief.RCanvas)."""

    def shine(self, x0, y0, x1, y1, gloss):
        """Блеск поверхности: нужен только рельефному холсту (gui_relief.RCanvas)."""

    def scale(self, x0, y0, x1, y1, k):
        self.img[self.sl(x0, y0, x1, y1)] *= k

    def blend(self, x0, y0, x1, y1, color, a):
        s = self.sl(x0, y0, x1, y1)
        self.img[s] = self.img[s] * (1 - a) + np.asarray(color) * a

    # texel-precise edges -----------------------------------------------------------
    def bevel(self, x0, y0, x1, y1, k=1, light=1.3, dark=0.55, inset=False):
        """k texels wide: raised (light top/left) or inset (dark top/left)."""
        X0, Y0, X1, Y1 = self.t(x0), self.t(y0), self.t(x1), self.t(y1)
        hi, lo = (dark, light) if inset else (light, dark)
        im = self.img
        for i in range(k):
            im[Y0 + i, X0 + i:X1 - i] *= hi
            im[Y0 + i + 1:Y1 - i, X0 + i] *= hi
            im[Y1 - 1 - i, X0 + i + 1:X1 - i] *= lo
            im[Y0 + i + 1:Y1 - 1 - i, X1 - 1 - i] *= lo

    def outline(self, x0, y0, x1, y1, color, k=1):
        X0, Y0, X1, Y1 = self.t(x0), self.t(y0), self.t(x1), self.t(y1)
        im = self.img
        im[Y0:Y0 + k, X0:X1] = color
        im[Y1 - k:Y1, X0:X1] = color
        im[Y0:Y1, X0:X0 + k] = color
        im[Y0:Y1, X1 - k:X1] = color

    def inner_shadow(self, x0, y0, x1, y1, depth=4, strength=0.45):
        X0, Y0, X1, Y1 = self.t(x0), self.t(y0), self.t(x1), self.t(y1)
        for i in range(depth):
            k = 1 - strength * (1 - i / depth) ** 1.5
            self.img[Y0 + i, X0 + i:X1] *= k
            self.img[Y0 + i + 1:Y1, X0 + i] *= k

    def drop_shadow(self, x0, y0, x1, y1, depth=3, strength=0.5):
        X0, Y0, X1, Y1 = self.t(x0), self.t(y0), self.t(x1), self.t(y1)
        H, W = self.img.shape[:2]
        for i in range(depth):
            k = 1 - strength * (1 - i / depth)
            yy = Y1 + i
            if yy < H:
                self.img[yy, X0 + i + 1:min(W, X1 + i + 1)] *= k
            xx = X1 + i
            if xx < W:
                self.img[Y0 + i + 1:min(H, Y1 + i), xx] *= k

    def rivet(self, cx, cy, rad, base, light, dark):
        """cx, cy in GUI px (centre), rad in texels."""
        CX, CY = cx * self.r, cy * self.r
        H, W = self.img.shape[:2]
        y0, y1 = int(CY - rad - 2), int(CY + rad + 2)
        x0, x1 = int(CX - rad - 2), int(CX + rad + 2)
        for y in range(max(0, y0), min(H, y1)):
            for x in range(max(0, x0), min(W, x1)):
                dx, dy = x + 0.5 - CX, y + 0.5 - CY
                d = (dx * dx + dy * dy) ** 0.5
                if d <= rad:
                    nz = max(0.0, 1 - (d / (rad + 0.3)) ** 2) ** 0.5
                    lit = (-dx * 0.55 - dy * 0.65) / (rad + 0.5) * 0.5 + nz * 0.6
                    c = lerp(dark, light, np.array(0.25 + lit * 0.8))
                    if d > rad - 0.8:
                        c = c * 0.7
                    self.img[y, x] = c
                elif d <= rad + 1.0 and dy > -0.5:
                    self.img[y, x] *= 0.6

    def stitches(self, x0, y0, x1, y1, inset, thread, dash=3, gap=2, shadow=0.55, sides='tlbr'):
        """Dashed stitch line along a rectangle inset (texels) inside [x0,x1)x[y0,y1) GUI px."""
        X0, Y0 = self.t(x0) + inset, self.t(y0) + inset
        X1, Y1 = self.t(x1) - inset - 1, self.t(y1) - inset - 1
        im = self.img
        per = dash + gap

        def seg(points):
            for i, (x, y) in enumerate(points):
                if i % per < dash:
                    im[y, x] = thread
                    if y + 1 < im.shape[0]:
                        im[y + 1, x] *= shadow
                else:
                    im[y, x] *= 0.75
        if 't' in sides:
            seg([(x, Y0) for x in range(X0, X1 + 1)])
        if 'b' in sides:
            seg([(x, Y1) for x in range(X0, X1 + 1)])
        if 'l' in sides:
            seg([(X0, y) for y in range(Y0, Y1 + 1)])
        if 'r' in sides:
            seg([(X1, y) for y in range(Y0, Y1 + 1)])

    def text(self, x, y, text, color, shadow=(0.1, 0.07, 0.05), center=False, scale=1, spacing=1):
        """ui_font at `scale` GUI px per font px; (x, y) top-left (or centre x); spacing — px между буквами."""
        k = max(1, int(round(self.r * scale)))
        if center:
            x = x - (text_width(text) - (1 - spacing) * (len(text) - 1)) * scale / 2
        for layer, (off, col) in enumerate(((1, shadow), (0, color))):
            if col is None:
                continue
            cx = x
            for ch in text:
                pts, gw = glyph(ch)
                for gx, gy in pts:
                    X = int(round((cx + (gx + off) * scale) * self.r))
                    Y = int(round((y + (gy + off) * scale) * self.r))
                    self.img[Y:Y + k, X:X + k] = col
                cx += (gw + spacing) * scale


EXTRA = {
    '×': ([(0, 2), (4, 2), (1, 3), (3, 3), (2, 4), (1, 5), (3, 5), (0, 6), (4, 6)], 5),
    '·': ([(0, 4)], 1),
    '!': ([(0, 0), (0, 1), (0, 2), (0, 3), (0, 4), (0, 6)], 1),
    '-': ([(0, 3), (1, 3), (2, 3), (3, 3)], 4),
    'Щ': ([(x, y) for y in range(6) for x in (0, 2, 4)] + [(x, 6) for x in range(6)] + [(5, 7)], 6),
    'ё': ([(1, 0), (3, 0), (1, 2), (2, 2), (3, 2), (0, 3), (4, 3), (0, 4), (1, 4), (2, 4), (3, 4), (4, 4), (0, 5),
           (1, 6), (2, 6), (3, 6)], 5),
    '.': ([(0, 6)], 1),
    ',': ([(1, 5), (1, 6), (0, 7)], 2),
    ':': ([(0, 2), (0, 6)], 1),
    '/': ([(4, 0), (4, 1), (3, 2), (2, 3), (1, 4), (0, 5), (0, 6)], 5),
    '%': ([(0, 0), (1, 0), (0, 1), (1, 1), (5, 0), (5, 1), (4, 2), (3, 3), (2, 4), (1, 5), (0, 6),
           (4, 5), (5, 5), (4, 6), (5, 6)], 6),
    '—': ([(x, 3) for x in range(6)], 6),
    '(': ([(2, 0), (1, 1), (0, 2), (0, 3), (0, 4), (1, 5), (2, 6)], 3),
    ')': ([(0, 0), (1, 1), (2, 2), (2, 3), (2, 4), (1, 5), (0, 6)], 3),
    '+': ([(2, 1), (2, 2), (0, 3), (1, 3), (2, 3), (3, 3), (4, 3), (2, 4), (2, 5)], 5),
}


def glyph(ch):
    if ch in EXTRA:
        return EXTRA[ch]
    try:
        return ui_font.glyph(ch)
    except KeyError:
        try:
            return ui_font.glyph(ch.upper())
        except KeyError:
            return [], 3


def text_width(text):
    return sum(glyph(c)[1] for c in text) + max(0, len(text) - 1)
