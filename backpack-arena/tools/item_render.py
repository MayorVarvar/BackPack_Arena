# -*- coding: utf-8 -*-
"""Объёмные иконки предметов: воксельные модели с гладкими нормалями, OpenGL (tools/gl.py), вид 3/4.

Модель строится в «единицах модели»; единица — FINE×FINE×FINE мелких вокселей, круглые формы задаются
неявными функциями на мелкой сетке (inside(x, y, z) получает массивы numpy). Оси: x вправо, y вверх,
z к зрителю; длинные предметы стоят вдоль +y (остриём вверх).

Нормаль в вершине — градиент размытой заполненности, свет — направленный (сверху слева, от зрителя)
+ блик + затенение углов (AO). Свет задан в координатах экрана, поэтому картинка, повёрнутая вместе
с предметом в рюкзаке, освещена так же, как исходная. Кадр рисуется в SS раз крупнее и уменьшается
усреднением; вокруг — тёмный контур, у картинок для рюкзака ещё и мягкая тень.
"""
import math
import random

import numpy as np

import gl
import icon_render as ir

SS = 4
FINE = 2
OUTLINE = np.array([24, 17, 12], float)
LIGHT_VIEW = np.array([-0.45, 0.72, 0.53])          # в координатах экрана: влево-вверх, к зрителю
AMBIENT, DIFFUSE, SPEC, SHININESS = 0.42, 0.68, 0.32, 24
AO = np.array([0.62, 0.76, 0.88, 1.0])
YAW, PITCH = -24, 20


def hexc(s):
    return int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16)


def mix(c, k):
    """Светлее (k > 0, к белому) или темнее (k < 0)."""
    c = hexc(c) if isinstance(c, str) else c
    if k >= 0:
        return tuple(min(255, round(v + (255 - v) * k)) for v in c)
    return tuple(max(0, round(v * (1 + k))) for v in c)


def blend(a, b, t):
    a = hexc(a) if isinstance(a, str) else a
    b = hexc(b) if isinstance(b, str) else b
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


# ---------------------------------------------------------------- модель

class Model:
    """Воксели на мелкой сетке: (x, y, z) мелких вокселей → цвет; методы принимают единицы модели."""

    def __init__(self, seed=1, k=FINE, jit=0.025):
        self.k = k
        self.vox = {}
        self.rng = random.Random(seed)
        self.jit = jit
        self._tone = {}
        self.gloss = {}

    def _jitter(self, ux, uy, uz, c, jit):
        key = (ux, uy, uz)
        if key not in self._tone:
            self._tone[key] = 1 + self.rng.uniform(-1, 1)
        t = 1 + (self._tone[key] - 1) * jit
        return tuple(max(0, min(255, round(v * t))) for v in c)

    def _set(self, fx, fy, fz, c, jit, gloss):
        k = self.k
        self.vox[(fx, fy, fz)] = self._jitter(fx // k, fy // k, fz // k, c, jit)
        if gloss is not None:
            self.gloss[(fx, fy, fz)] = gloss
        elif (fx, fy, fz) in self.gloss:
            del self.gloss[(fx, fy, fz)]

    def put(self, x, y, z, c, jit=None, gloss=None):
        self.box(x, y, z, x + 1, y + 1, z + 1, c, jit, gloss)

    def box(self, x0, y0, z0, x1, y1, z1, c, jit=None, gloss=None):
        """Прямоугольник в единицах модели (можно дробных: границы — по мелкой сетке)."""
        self.solid(((x0, x1), (y0, y1), (z0, z1)), lambda x, y, z: np.ones(x.shape, bool), c, jit, gloss)

    def solid(self, bounds, inside, color, jit=None, gloss=None):
        """Неявная форма: inside(X, Y, Z) — массивы центров мелких вокселей в единицах модели.
        color — цвет или функция (x, y, z) → цвет для каждого вокселя внутри."""
        k = self.k
        j = self.jit if jit is None else jit
        lo = [math.floor(a * k) for a, _ in bounds]
        hi = [math.ceil(b * k) for _, b in bounds]
        if any(h <= l for l, h in zip(lo, hi)):
            return
        axes = [(np.arange(l, h) + 0.5) / k for l, h in zip(lo, hi)]
        X, Y, Z = np.meshgrid(*axes, indexing='ij')
        inner = (X >= bounds[0][0]) & (X <= bounds[0][1]) & (Y >= bounds[1][0]) & (Y <= bounds[1][1]) \
            & (Z >= bounds[2][0]) & (Z <= bounds[2][1])
        mask = np.broadcast_to(np.asarray(inside(X, Y, Z), bool), X.shape) & inner
        fixed = None if callable(color) else (hexc(color) if isinstance(color, str) else tuple(color))
        for a, b, c in np.argwhere(mask):
            if fixed is None:
                col = color(float(X[a, b, c]), float(Y[a, b, c]), float(Z[a, b, c]))
                col = hexc(col) if isinstance(col, str) else col
            else:
                col = fixed
            self._set(lo[0] + a, lo[1] + b, lo[2] + c, col, j, gloss)

    def carve(self, inside):
        k = self.k
        if not self.vox:
            return
        keys = np.array(list(self.vox.keys()))
        c = (keys + 0.5) / k
        mask = np.broadcast_to(np.asarray(inside(c[:, 0], c[:, 1], c[:, 2]), bool), (len(keys),))
        for key in keys[mask]:
            key = tuple(int(v) for v in key)
            self.vox.pop(key, None)
            self.gloss.pop(key, None)

    def recolor(self, inside, color):
        """Перекрашивает уже поставленные воксели внутри формы."""
        k = self.k
        for key in list(self.vox):
            x, y, z = ((v + 0.5) / k for v in key)
            if inside(np.float64(x), np.float64(y), np.float64(z)):
                col = color(x, y, z) if callable(color) else color
                self.vox[key] = hexc(col) if isinstance(col, str) else tuple(col)

    # ---------------------------------------------------------------- примитивы

    def ellipsoid(self, c, r, color, jit=None, gloss=None, cut=None):
        """Эллипсоид с центром c и полуосями r; cut(x, y, z) — что срезать."""
        (cx, cy, cz), (rx, ry, rz) = c, (r, r, r) if np.isscalar(r) else r

        def inside(x, y, z):
            m = ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 + ((z - cz) / rz) ** 2 <= 1
            return m & ~np.asarray(cut(x, y, z), bool) if cut else m
        self.solid(((cx - rx, cx + rx), (cy - ry, cy + ry), (cz - rz, cz + rz)), inside, color, jit, gloss)

    def capsule(self, p0, p1, r0, color, r1=None, jit=None, gloss=None):
        """Отрезок p0–p1 со скруглёнными концами, радиус от r0 до r1."""
        r1 = r0 if r1 is None else r1
        p0, p1 = np.array(p0, float), np.array(p1, float)
        rr = max(r0, r1)
        lo, hi = np.minimum(p0, p1) - rr, np.maximum(p0, p1) + rr
        d = p1 - p0
        l2 = max(float(d @ d), 1e-9)

        def inside(x, y, z):
            t = np.clip(((x - p0[0]) * d[0] + (y - p0[1]) * d[1] + (z - p0[2]) * d[2]) / l2, 0, 1)
            r = r0 + (r1 - r0) * t
            return (x - p0[0] - t * d[0]) ** 2 + (y - p0[1] - t * d[1]) ** 2 + (z - p0[2] - t * d[2]) ** 2 <= r * r
        self.solid(tuple(zip(lo, hi)), inside, color, jit, gloss)

    def tube(self, points, r, color, jit=None, gloss=None):
        """Ломаная из капсул; r — радиус или список радиусов по точкам; color — цвет или функция (i, t)."""
        rs = list(r) if not np.isscalar(r) else [r] * len(points)
        for i in range(len(points) - 1):
            c = color(i / max(1, len(points) - 2)) if callable(color) else color
            self.capsule(points[i], points[i + 1], rs[i], c, rs[i + 1], jit, gloss)

    def cylinder(self, cx, cz, y0, y1, r, color, jit=None, gloss=None, rz=None):
        """Вертикальный цилиндр (эллиптический, если задан rz)."""
        rz = r if rz is None else rz
        self.solid(((cx - r, cx + r), (y0, y1), (cz - rz, cz + rz)),
                   lambda x, y, z: ((x - cx) / r) ** 2 + ((z - cz) / rz) ** 2 <= 1, color, jit, gloss)

    def extrude(self, points, z0, z1, color, jit=None, gloss=None):
        """Многоугольник points в плоскости xy, выдавленный от z0 до z1."""
        pts = np.array(points, float)
        lo, hi = pts.min(0), pts.max(0)

        def inside(x, y, z):
            return polygon(pts, x, y)
        self.solid(((lo[0], hi[0]), (lo[1], hi[1]), (z0, z1)), inside, color, jit, gloss)

    def lathe(self, profile, color, cx=0.0, cz=0.0, jit=None, gloss=None, squash=1.0):
        """Тело вращения вокруг вертикали: profile — [(y, радиус)] по возрастанию y."""
        prof = np.array(profile, float)
        rmax = prof[:, 1].max()

        def inside(x, y, z):
            r = np.interp(y, prof[:, 0], prof[:, 1], left=-1, right=-1)
            return (x - cx) ** 2 + ((z - cz) / squash) ** 2 <= r * r
        self.solid(((cx - rmax, cx + rmax), (prof[0, 0], prof[-1, 0]), (cz - rmax * squash, cz + rmax * squash)),
                   inside, color, jit, gloss)


def polygon(pts, x, y):
    """Точка (x, y) внутри многоугольника (правило чёт-нечет), массивы numpy."""
    inside = np.zeros(np.shape(x), bool)
    n = len(pts)
    for i in range(n):
        x1, y1 = pts[i]
        x2, y2 = pts[(i + 1) % n]
        cond = ((y1 > y) != (y2 > y)) & (x < (x2 - x1) * (y - y1) / (y2 - y1 + 1e-12) + x1)
        inside ^= cond
    return inside


# ---------------------------------------------------------------- геометрия

_SIDES = [  # нормаль, ось, знак
    ((1, 0, 0), 0, 1), ((-1, 0, 0), 0, -1), ((0, 1, 0), 1, 1), ((0, -1, 0), 1, -1), ((0, 0, 1), 2, 1),
    ((0, 0, -1), 2, -1)]


def _blur(a):
    k = np.array([1, 4, 6, 4, 1], np.float32) / 16
    for axis in range(3):
        a = sum(np.roll(a, s - 2, axis) * k[s] for s in range(5))
    return a


class Mesh:
    """Видимые грани модели с цветом, AO и гладкими нормалями; свет считается для каждого ракурса."""

    def __init__(self, model):
        keys = np.array(list(model.vox.keys()), np.int64)
        lo = keys.min(0) - 3
        hi = keys.max(0) + 4
        shape = tuple(hi - lo)
        occ = np.zeros(shape, bool)
        col = np.zeros(shape + (3,), np.float32)
        gloss = np.ones(shape, np.float32)
        idx = keys - lo
        occ[idx[:, 0], idx[:, 1], idx[:, 2]] = True
        col[idx[:, 0], idx[:, 1], idx[:, 2]] = np.array(list(model.vox.values()), np.float32) / 255
        for key, g in model.gloss.items():
            i = np.array(key) - lo
            gloss[i[0], i[1], i[2]] = g
        normals = self._corner_normals(occ)
        self.quads = []
        for normal, axis, sign in _SIDES:
            vis = occ & ~np.roll(occ, -sign, axis)
            xs, ys, zs = np.nonzero(vis)
            if len(xs) == 0:
                continue
            u, v = (axis + 1) % 3, (axis + 2) % 3
            base = np.stack([xs, ys, zs], 1)
            corners = []
            for du, dv in ((0, 0), (1, 0), (1, 1), (0, 1)):
                p = base.copy()
                if sign > 0:
                    p[:, axis] += 1
                p[:, u] += du
                p[:, v] += dv
                layer = base.copy()
                layer[:, axis] += sign
                a, b, cc = layer.copy(), layer.copy(), layer.copy()
                a[:, u] += 1 if du else -1
                b[:, v] += 1 if dv else -1
                cc[:, u] += 1 if du else -1
                cc[:, v] += 1 if dv else -1
                sa = occ[a[:, 0], a[:, 1], a[:, 2]]
                sb = occ[b[:, 0], b[:, 1], b[:, 2]]
                sc = occ[cc[:, 0], cc[:, 1], cc[:, 2]]
                ao = np.where(sa & sb, 0, 3 - sa.astype(int) - sb.astype(int) - sc.astype(int))
                n = normals[p[:, 0], p[:, 1], p[:, 2]] * 0.8 + np.array(normal, np.float32) * 0.2
                n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-6)
                corners.append(((p + lo).astype(np.float32), AO[ao], n))
            self.quads.append((corners, col[xs, ys, zs], gloss[xs, ys, zs]))
        self.points = np.concatenate([c[0] for corners, _, _ in self.quads for c in corners])

    @staticmethod
    def _corner_normals(occ):
        f = _blur(_blur(occ.astype(np.float32)))
        g = np.stack(np.gradient(f), -1)
        c = np.zeros_like(g)
        for dx in (0, 1):
            for dy in (0, 1):
                for dz in (0, 1):
                    c += np.roll(np.roll(np.roll(g, dx, 0), dy, 1), dz, 2)
        n = -c
        n /= np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-6)
        return n

    def vertices(self, rot):
        light = rot.T @ (LIGHT_VIEW / np.linalg.norm(LIGHT_VIEW))
        half = rot.T @ (LIGHT_VIEW / np.linalg.norm(LIGHT_VIEW) + np.array([0, 0, 1.0]))
        half /= np.linalg.norm(half)
        out = []
        for corners, c, g in self.quads:
            quad = []
            for pos, ao, n in corners:
                diff = np.clip(n @ light, 0, 1)
                spec = np.clip(n @ half, 0, 1) ** SHININESS * SPEC * g
                shade = (AMBIENT + DIFFUSE * diff)[:, None] * ao[:, None]
                rgb = np.clip(c * shade + spec[:, None], 0, 1)
                quad.append(np.concatenate([pos, rgb, np.zeros((len(pos), 2)), np.ones((len(pos), 1)),
                                            np.zeros((len(pos), 1))], 1))
            a, b, cc, d = quad
            out.append(np.stack([a, b, cc, a, cc, d], 1).reshape(-1, 10))
        return np.concatenate(out).astype(np.float32)


# ---------------------------------------------------------------- рендер

def view(roll, yaw=YAW, pitch=PITCH):
    yaw, pitch, roll = (math.radians(a) for a in (yaw, pitch, roll))
    cy, sy, cp, sp, cr, sr = (math.cos(yaw), math.sin(yaw), math.cos(pitch), math.sin(pitch), math.cos(roll),
                              math.sin(roll))
    ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    rx = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]])
    rz = np.array([[cr, -sr, 0], [sr, cr, 0], [0, 0, 1]])
    return rz @ rx @ ry


def extent(mesh, roll):
    """Ширина и высота модели на экране при данном наклоне (в единицах модели)."""
    v = mesh.points.astype(np.float64) @ view(roll).T
    return v[:, 0].max() - v[:, 0].min(), v[:, 1].max() - v[:, 1].min()


def fit(mesh, roll, w, h):
    """Во сколько раз модель помещается в рамку w × h (больше — крупнее на картинке)."""
    ew, eh = extent(mesh, roll)
    return min(w / ew, h / eh)


def _camera(points, rot, cw, ch, margin):
    v = points.astype(np.float64) @ rot.T
    low, high = v.min(0), v.max(0)
    center = (low + high) / 2
    s = min((cw - 2 * margin) / (high[0] - low[0]), (ch - 2 * margin) / (high[1] - low[1]))
    depth = (high[2] - low[2]) / 2 + 1e-3
    m = np.eye(4)
    m[0, :3], m[0, 3] = rot[0] * s * 2 / cw, -center[0] * s * 2 / cw
    m[1, :3], m[1, 3] = rot[1] * s * 2 / ch, -center[1] * s * 2 / ch
    m[2, :3], m[2, 3] = -rot[2] / depth * 0.99, center[2] / depth * 0.99
    return m


class _Gpu:
    def __init__(self):
        if ir._gpu is None:
            ir._gpu = ir._Gpu()
        self.base = ir._gpu
        self.targets = {}

    def draw(self, vertices, matrix, cw, ch):
        g = self.base.gl
        target = self.targets.get((cw, ch))
        if target is None:
            target = self.targets[(cw, ch)] = gl.Framebuffer(g, cw, ch)
        mesh = gl.Mesh(g, vertices, ir._LAYOUT)
        try:
            self.base.white.bind()
            p = self.base.program
            p.use()
            p.set_int('u_texture', 0)
            p.set_matrix('u_mvp', matrix)
            g.glEnable(gl.GL_DEPTH_TEST)
            g.glDepthFunc(gl.GL_LESS)
            frames = []
            for render_pass in (0, 1):
                target.bind()
                target.clear()
                p.set_int('u_pass', render_pass)
                mesh.draw()
                frames.append(target.read())
            return frames
        finally:
            mesh.delete()


_gpu = None


def render(mesh, w, h, unit, roll=0.0, margin=0.7, outline=1.0, shadow=False):
    """Картинка w × h px текстуры; unit — px текстуры на px интерфейса, margin — поле в px интерфейса.
    Возвращает float (h, w, 4) в 0..1, цвет не умножен на альфу."""
    global _gpu
    if _gpu is None:
        _gpu = _Gpu()
    cw, ch = w * SS, h * SS
    rot = view(roll)
    verts = mesh.vertices(rot)
    color, key = _gpu.draw(verts, _camera(mesh.points, rot, cw, ch, margin * unit * SS), cw, ch)
    solid = key[..., 3] > 0
    img = np.zeros(color.shape, np.float64)
    img[ir._dilate(solid, max(1, round(outline * unit * SS)))] = (*OUTLINE, 255)
    img[solid, :3] = color[solid, :3]
    img[solid, 3] = 255
    a = img[..., 3:4] / 255
    pm = (img[..., :3] * a).reshape(h, SS, w, SS, 3).mean((1, 3))
    cov = a.reshape(h, SS, w, SS, 1).mean((1, 3))
    rgb = np.where(cov > 0, pm / np.maximum(cov, 1e-9), 0) / 255
    out = np.concatenate([rgb, cov], -1)
    if shadow:
        out = _shadow(out, unit)
    return out


def _shadow(img, unit, alpha=0.42):
    """Мягкая тень вправо-вниз под картинкой."""
    h, w = img.shape[:2]
    dx, dy = round(0.7 * unit), round(1.0 * unit)
    a = np.zeros((h, w))
    a[dy:, dx:] = img[:h - dy, :w - dx, 3]
    for _ in range(max(1, round(0.6 * unit))):
        a = (a + np.roll(a, 1, 0) + np.roll(a, -1, 0) + np.roll(a, 1, 1) + np.roll(a, -1, 1)) / 5
    sa = a * alpha
    ta = img[..., 3:4]
    out = np.zeros_like(img)
    out[..., 3:4] = ta + sa[..., None] * (1 - ta)
    out[..., :3] = np.where(out[..., 3:4] > 0, img[..., :3] * ta / np.maximum(out[..., 3:4], 1e-9), 0)
    return out


def to_rgba8(img):
    """float (h, w, 4) → uint8 RGBA (прозрачные пиксели — чёрные)."""
    out = np.clip(np.round(img * 255), 0, 255).astype(np.uint8)
    out[out[..., 3] == 0, :3] = 0
    return out
