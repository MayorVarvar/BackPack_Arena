"""Фоны «Дерево и кожа» как 3D-рельеф: рисуются через OpenGL с тем же светом, что у иконок предметов.

RCanvas — холст gui_art.Canvas, который вместо нарисованных бликов и теней запоминает высоту:
  drop_shadow — деталь поднята над фоном (кнопка, табличка), inner_shadow — утоплена (гнездо, лоток),
  bevel — скруглённый край (выпуклый или вдавленный), rivet — купол заклёпки, shine — блеск (латунь, эмаль).
Цвет (img) остаётся «без света». render(c) превращает высоты в сетку треугольников, считает нормали,
рассеянный свет, блик, мягкие тени от света слева сверху и затенение в углублениях (ambient occlusion),
а видеокарта рисует сетку вид сверху в кадр вдвое чётче фона; затем кадр сводится к размеру фона.
"""
import os

import numpy as np

import gl
import gui_art
import icon_render

BACKEND = os.environ.get('GUI_BACKEND', 'opengl')   # opengl | vulkan (tools/vk_render.py)
UP = 2                                     # кадр рельефа вдвое чётче фона
LIGHT = np.array([-0.55, -0.62, 0.52])     # к свету: влево, вверх (строки вниз — минус), к зрителю
LIGHT = LIGHT / np.linalg.norm(LIGHT)
AMBIENT = 0.42
SHININESS = 36
SPEC = 0.55
GROOVE = 1.2                               # глубина щели под обводкой, px интерфейса на texel
GRAIN = 1.4                                # рельеф от рисунка дерева и кожи, px интерфейса на 1 яркости


def _smooth(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


class RCanvas(gui_art.Canvas):
    def __init__(self, w, h, r=2, rng=None, *, crisp_labels=False):
        super().__init__(w, h, r, rng)
        self.hgt = np.zeros((h * r, w * r))
        self.gloss = np.zeros((h * r, w * r))
        self.labels = [] if crisp_labels else None

    def text(self, x, y, text, color, shadow=(0.1, 0.07, 0.05), center=False, scale=1, spacing=1):
        if self.labels is None:
            super().text(x, y, text, color, shadow, center, scale, spacing)
            return
        if center:
            width = gui_art.text_width(text) - (1 - spacing) * (len(text) - 1)
            x -= width * scale / 2
        self.labels.append((round(x), round(y), text, color, shadow, scale, spacing))

    def _edge(self, x0, y0, x1, y1):
        """Срезы прямоугольника и расстояние каждого texel до его края, в px интерфейса."""
        Y0, Y1, X0, X1 = self.t(y0), self.t(y1), self.t(x0), self.t(x1)
        H, W = self.hgt.shape
        Y0, Y1, X0, X1 = max(0, Y0), min(H, Y1), max(0, X0), min(W, X1)
        if Y1 <= Y0 or X1 <= X0:
            return None, None
        yy = np.arange(Y0, Y1)[:, None]
        xx = np.arange(X0, X1)[None, :]
        d = np.minimum(np.minimum(yy - Y0, Y1 - 1 - yy), np.minimum(xx - X0, X1 - 1 - xx)) + 0.5
        return (slice(Y0, Y1), slice(X0, X1)), d / self.r

    def bevel(self, x0, y0, x1, y1, k=1, light=1.3, dark=0.55, inset=False):
        s, d = self._edge(x0, y0, x1, y1)
        if s is None:
            return
        lift = 0.55 * k * _smooth(d / (0.5 * k + 0.35))
        self.hgt[s] += -lift if inset else lift

    def inner_shadow(self, x0, y0, x1, y1, depth=4, strength=0.45):
        s, d = self._edge(x0, y0, x1, y1)
        if s is None:
            return
        self.hgt[s] -= 0.45 * depth * _smooth(d / 0.7)

    def drop_shadow(self, x0, y0, x1, y1, depth=3, strength=0.5):
        s, d = self._edge(x0, y0, x1, y1)
        if s is None:
            return
        self.hgt[s] += 0.6 * depth * _smooth(d / 0.35)

    def outline(self, x0, y0, x1, y1, color, k=1):
        """Тёмная обводка — это щель между деталями: она ещё и прорезана вглубь."""
        super().outline(x0, y0, x1, y1, color, k)
        X0, Y0, X1, Y1 = self.t(x0), self.t(y0), self.t(x1), self.t(y1)
        g = GROOVE * k / self.r
        for ys, xs in ((slice(Y0, Y0 + k), slice(X0, X1)), (slice(Y1 - k, Y1), slice(X0, X1)),
                       (slice(Y0, Y1), slice(X0, X0 + k)), (slice(Y0, Y1), slice(X1 - k, X1))):
            self.hgt[ys, xs] -= g

    def cushion(self, x0, y0, x1, y1, height, width):
        """Выпуклая «подушка»: край скруглён на width px, середина выше на height px."""
        s, d = self._edge(x0, y0, x1, y1)
        if s is not None:
            self.hgt[s] += height * np.sin(np.pi / 2 * np.clip(d / width, 0, 1))

    def shine(self, x0, y0, x1, y1, gloss):
        s, _ = self._edge(x0, y0, x1, y1)
        if s is not None:
            self.gloss[s] = gloss

    def rivet(self, cx, cy, rad, base, light, dark):
        """Купол заклёпки: цвет — латунь без нарисованного света, высота — полусфера."""
        CX, CY = cx * self.r, cy * self.r
        H, W = self.img.shape[:2]
        y0, y1 = max(0, int(CY - rad - 2)), min(H, int(CY + rad + 2))
        x0, x1 = max(0, int(CX - rad - 2)), min(W, int(CX + rad + 2))
        yy, xx = np.mgrid[y0:y1, x0:x1]
        dist = np.hypot(xx + 0.5 - CX, yy + 0.5 - CY)
        cap = dist <= rad + 0.35
        col = gui_art.lerp(dark, light, np.array(0.62))
        self.img[y0:y1, x0:x1][cap] = col
        dome = np.sqrt(np.clip(1 - (dist / (rad + 0.35)) ** 2, 0, 1)) * (rad * 0.9 + 0.6) / self.r
        self.hgt[y0:y1, x0:x1] = np.maximum(self.hgt[y0:y1, x0:x1], np.where(cap, self.hgt[y0:y1, x0:x1] + dome, -1e9))
        self.gloss[y0:y1, x0:x1][cap] = 1.0


def _blur(a, radius):
    """Размытие окном (2·radius + 1)² через суммы по строкам и столбцам."""
    if radius <= 0:
        return a
    p = np.pad(a, radius, mode='edge')
    c = np.cumsum(np.pad(p, ((1, 0), (0, 0))), 0)
    a = (c[2 * radius + 1:] - c[:-2 * radius - 1]) / (2 * radius + 1)
    c = np.cumsum(np.pad(a, ((0, 0), (1, 0))), 1)
    return (c[:, 2 * radius + 1:] - c[:, :-2 * radius - 1]) / (2 * radius + 1)


def _shift(a, dy, dx, fill):
    out = np.full_like(a, fill)
    H, W = a.shape
    ys, yd = (slice(0, H - dy), slice(dy, H)) if dy >= 0 else (slice(-dy, H), slice(0, H + dy))
    xs, xd = (slice(0, W - dx), slice(dx, W)) if dx >= 0 else (slice(-dx, W), slice(0, W + dx))
    out[yd, xd] = a[ys, xs]
    return out


def _shadow(h, px):
    """Видимость света 0..1: идём от точки к свету и смотрим, не выше ли рельеф луча. h — в texel."""
    flat = np.hypot(LIGHT[0], LIGHT[1])
    rise = LIGHT[2] / flat
    vis = np.zeros_like(h)
    spread = (-0.12, 0.0, 0.12)
    for a in spread:
        ca, sa = np.cos(a), np.sin(a)
        dx, dy = LIGHT[0] / flat, LIGHT[1] / flat
        dx, dy = dx * ca - dy * sa, dx * sa + dy * ca
        lit = np.ones_like(h)
        for step in range(1, int(5 * px) + 1):
            oy, ox = int(round(dy * step)), int(round(dx * step))
            other = _shift(h, -oy, -ox, -1e9)
            over = other - (h + rise * step)
            lit = np.minimum(lit, np.clip(1 - over / (0.6 * px), 0, 1))
        vis += lit
    vis /= len(spread)
    return _blur(vis, 1)


def _gpu():
    if icon_render._gpu_cache is None:
        icon_render._gpu_cache = icon_render._Gpu()
    return icon_render._gpu_cache


icon_render._gpu_cache = getattr(icon_render, '_gpu_cache', None)


def _draw(color, height):
    """Видеокарта: квадрат на каждый texel (свой цвет, z = высота), камера сверху, ортогональная."""
    g = _gpu()
    H, W = height.shape
    target = gl.Framebuffer(g.gl, W, H)
    zmax = max(1.0, float(np.abs(height).max()))
    m = np.eye(4)
    m[0, 0], m[0, 3] = 2 / W, -1
    m[1, 1], m[1, 3] = -2 / H, 1
    m[2, 2] = -0.5 / zmax
    try:
        g.white.bind()
        g.program.use()
        g.program.set_int('u_texture', 0)
        g.program.set_int('u_pass', 0)
        g.program.set_matrix('u_mvp', m)
        g.gl.glEnable(gl.GL_DEPTH_TEST)
        g.gl.glDepthFunc(gl.GL_LESS)
        target.bind()
        target.clear()
        rows = 96
        corners = ((0, 0), (1, 0), (1, 1), (0, 0), (1, 1), (0, 1))
        for y0 in range(0, H, rows):
            y1 = min(H, y0 + rows)
            yy, xx = np.mgrid[y0:y1, 0:W]
            n = yy.size
            verts = np.zeros((n, 6, 10), np.float32)
            for i, (cx, cy) in enumerate(corners):
                verts[:, i, 0] = (xx + cx).ravel()
                verts[:, i, 1] = (yy + cy).ravel()
                verts[:, i, 2] = height[y0:y1].ravel()
                verts[:, i, 3:6] = color[y0:y1].reshape(n, 3)
                verts[:, i, 8] = 1.0
            mesh = gl.Mesh(g.gl, verts.reshape(-1, 10), icon_render._LAYOUT)
            try:
                mesh.draw()
            finally:
                mesh.delete()
        g.gl.check('relief')
        return target.read()[..., :3].astype(np.float64) / 255
    finally:
        target.delete()


def render(c):
    """Готовый фон (H·r, W·r, 3) в 0..1 из холста RCanvas."""
    r = c.r
    albedo = np.repeat(np.repeat(c.img, UP, 0), UP, 1)
    gloss = np.repeat(np.repeat(c.gloss, UP, 0), UP, 1)
    lum = c.img @ np.array([0.3, 0.55, 0.15])
    hgt = c.hgt + GRAIN * (lum - _blur(lum, 3))
    hgt = np.repeat(np.repeat(hgt, UP, 0), UP, 1)
    px = r * UP                                    # texel кадра на px интерфейса
    h = _blur(hgt * px, 1)                         # высота в texel кадра, сглаженная

    gy, gx = np.gradient(h)
    n = np.stack([-gx, -gy, np.ones_like(h)], -1)
    n /= np.linalg.norm(n, axis=-1, keepdims=True)
    ndl = np.clip(n @ LIGHT, 0, None)
    vis = _shadow(h, px)
    occ = np.clip(1 - 0.09 * np.clip(_blur(h, 3 * px) - h, 0, None), 0.5, 1)
    half = LIGHT + np.array([0, 0, 1.0])
    half /= np.linalg.norm(half)
    spec = np.clip(n @ half, 0, 1) ** SHININESS * SPEC * gloss * vis
    shade = AMBIENT * occ + (1 - AMBIENT) * ndl / LIGHT[2] * vis * (0.55 + 0.45 * occ)
    color = np.clip(albedo * shade[..., None] + spec[..., None], 0, 1)

    if BACKEND == 'vulkan':
        import vk_render
        frame = vk_render.draw(color, h / px)
    else:
        frame = _draw(color, h / px)
    H, W = c.img.shape[:2]
    result = frame.reshape(H, UP, W, UP, 3).mean((1, 3))
    if c.labels:
        # Один пиксель глифа покрывает целую ячейку GUI. Так освещение и уменьшение
        # текстуры в один глиф не размывают полупиксельные края кириллицы.
        layer = gui_art.Canvas(c.w, c.h, 1)
        layer.img[:] = -1
        for x, y, text, color, shadow, scale, spacing in c.labels:
            layer.text(x, y, text, color, shadow, scale=scale, spacing=spacing)
        letters = layer.img.repeat(r, axis=0).repeat(r, axis=1)
        np.copyto(result, letters, where=letters >= 0)
    return result
