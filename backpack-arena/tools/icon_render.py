"""Рендер иконок через OpenGL (tools/gl.py): воксельные сцены, плоские спрайты и модели из кубоидов.

Сцена превращается в треугольники, видеокарта рисует их в изометрии (вид с +X, +Y, +Z) с буфером
глубины, в SS раз крупнее иконки. Свет зависит от стороны грани, как в Minecraft: верх 1,0,
юг и север 0,82, восток и запад 0,64, низ 0,5. У вокселей углы граней возле соседей затенены
(ambient occlusion, как «мягкое освещение» Minecraft). Кадр уменьшается одним из двух способов:

  render_smooth — гладкая иконка: среднее по блоку SS×SS (сглаженные края) и тёмный контур;
  render        — пиксель-арт: в блоке побеждает самый частый материал (цвет и сторона грани),
                  его оттенки усредняются; блок прозрачен, если пуст больше чем наполовину.
"""
import math
from collections import Counter

import numpy as np

import gl

SS = 4                      # суперсэмплинг: кадр в SS раз крупнее иконки
MARGIN = 1.5                # поле под контур с каждой стороны, в пикселях интерфейса
OUTLINE_WIDTH = 1.0         # толщина контура, в пикселях интерфейса
OUTLINE = (20, 20, 22, 255)
AO = (0.6, 0.74, 0.87, 1.0)  # яркость угла грани: 0..3 свободных соседа из трёх

# сторона грани: нормаль и свет
SIDES = {
    'up': ((0, 1, 0), 1.0),
    'down': ((0, -1, 0), 0.5),
    'south': ((0, 0, 1), 0.82),
    'north': ((0, 0, -1), 0.82),
    'east': ((1, 0, 0), 0.64),
    'west': ((-1, 0, 0), 0.64),
}
FACE_INDEX = {name: i for i, name in enumerate(SIDES)}
FLAT_FACE = len(SIDES)

_VERTEX = """#version 330 core
layout(location = 0) in vec3 a_position;
layout(location = 1) in vec3 a_color;
layout(location = 2) in vec2 a_uv;
layout(location = 3) in float a_shade;
layout(location = 4) in float a_face;
uniform mat4 u_mvp;
out vec3 v_color;
out vec2 v_uv;
out float v_shade;
flat out float v_face;
void main() {
    gl_Position = u_mvp * vec4(a_position, 1.0);
    v_color = a_color;
    v_uv = a_uv;
    v_shade = a_shade;
    v_face = a_face;
}
"""

# проход 0 — цвет со светом; проход 1 — ключ материала: цвет без света и (сторона грани + 1) в альфе
_FRAGMENT = """#version 330 core
in vec3 v_color;
in vec2 v_uv;
in float v_shade;
flat in float v_face;
uniform sampler2D u_texture;
uniform int u_pass;
out vec4 o_color;
void main() {
    vec4 texel = texture(u_texture, v_uv);
    if (texel.a < 0.5) discard;
    vec3 albedo = v_color * texel.rgb;
    if (u_pass == 0) {
        o_color = vec4(albedo * v_shade, 1.0);
    } else {
        o_color = vec4(albedo, (v_face + 1.0) / 255.0);
    }
}
"""
_LAYOUT = [(0, 3), (1, 3), (2, 2), (3, 1), (4, 1)]   # позиция, цвет, uv, свет, сторона
_WHITE = (255, 255, 255)


def hexc(s):
    return int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16)


def _vertex(position, color, uv, shade, face):
    return (*position, *(c / 255 for c in color), *uv, shade, face)


class Scene:
    """Воксели: (x, y, z) → цвет."""

    def __init__(self):
        self.vox = {}

    def put(self, x, y, z, color):
        self.vox[(x, y, z)] = hexc(color) if isinstance(color, str) else tuple(color)

    def box(self, x0, y0, z0, x1, y1, z1, color):
        for x in range(x0, x1):
            for y in range(y0, y1):
                for z in range(z0, z1):
                    self.put(x, y, z, color)

    def triangles(self):
        """Видимые грани вокселей; яркость угла — свет стороны × затенение соседями."""
        out = []
        for (x, y, z), color in self.vox.items():
            for name, (normal, light) in SIDES.items():
                if _add(x, y, z, normal) in self.vox:
                    continue
                corners = _voxel_face(x, y, z, normal)
                ao = [self._occlusion(x, y, z, normal, tangent) for _, tangent in corners]
                shades = [light * AO[a] for a in ao]
                face = FACE_INDEX[name]
                quad = [_vertex(p, color, (0.0, 0.0), s, face) for (p, _), s in zip(corners, shades)]
                out.extend(_split(quad, ao))
        return np.array(out, np.float32).reshape(-1, 10)

    def _occlusion(self, x, y, z, normal, tangent):
        """0..3: сколько из трёх вокселей у угла (два по бокам и диагональный) свободны."""
        (ax, du), (bx, dv) = tangent
        layer = _add(x, y, z, normal)
        side_a = _shift(layer, ax, du) in self.vox
        side_b = _shift(layer, bx, dv) in self.vox
        corner = _shift(_shift(layer, ax, du), bx, dv) in self.vox
        if side_a and side_b:
            return 0
        return 3 - side_a - side_b - corner


def _add(x, y, z, d):
    return x + d[0], y + d[1], z + d[2]


def _shift(p, axis, step):
    q = list(p)
    q[axis] += step
    return tuple(q)


def _voxel_face(x, y, z, normal):
    """Четыре угла грани по кругу: (позиция, ((ось u, ±1), (ось v, ±1))) — куда смотрит угол."""
    axis = next(i for i in range(3) if normal[i])
    u, v = (axis + 1) % 3, (axis + 2) % 3
    corners = []
    for du, dv in ((0, 0), (1, 0), (1, 1), (0, 1)):
        p = [x, y, z]
        p[axis] += 1 if normal[axis] > 0 else 0
        p[u] += du
        p[v] += dv
        corners.append((tuple(p), ((u, 1 if du else -1), (v, 1 if dv else -1))))
    return corners


def _split(quad, ao):
    """Два треугольника; диагональ — между светлыми углами, чтобы тень не тянулась полосой."""
    a, b, c, d = quad
    if ao[0] + ao[2] > ao[1] + ao[3]:
        return [a, b, c, a, c, d]
    return [a, b, d, b, c, d]


class Flat:
    """Плоский спрайт: выпуклые многоугольники в координатах 0..1 (y вниз), рисуются по порядку."""

    def __init__(self):
        self.polys = []

    def poly(self, pts, color):
        self.polys.append((pts, hexc(color)))

    def stroke(self, p, q, w, color):
        """Отрезок толщиной 2w."""
        dx, dy = q[0] - p[0], q[1] - p[1]
        n = math.hypot(dx, dy)
        nx, ny = -dy / n * w, dx / n * w
        self.poly([(p[0] + nx, p[1] + ny), (q[0] + nx, q[1] + ny), (q[0] - nx, q[1] - ny), (p[0] - nx, p[1] - ny)],
                  color)

    def disc(self, cx, cy, r, color, n=32):
        self.poly([(cx + r * math.cos(2 * math.pi * i / n), cy + r * math.sin(2 * math.pi * i / n))
                   for i in range(n)], color)

    def triangles(self):
        out = []
        for pts, color in self.polys:
            fan = [_vertex((x, y, 0.0), color, (0.0, 0.0), 1.0, FLAT_FACE) for x, y in pts]
            for i in range(1, len(fan) - 1):
                out.extend((fan[0], fan[i], fan[i + 1]))
        return np.array(out, np.float32).reshape(-1, 10)


class Cuboids:
    """Модель из кубоидов с текстурой — элементы item-модели Minecraft (from, to, uv граней 0..16).

    min_y обрезает модель снизу (портрет по пояс).
    """

    def __init__(self, elements, texture, min_y=None):
        self.elements = elements
        self.texture = np.asarray(texture, np.uint8)
        self.min_y = min_y

    def triangles(self):
        out = []
        for element in self.elements:
            low, high = list(element['from']), list(element['to'])
            if self.min_y is not None and high[1] <= self.min_y:
                continue
            cut = 0.0
            if self.min_y is not None and low[1] < self.min_y:
                cut = (self.min_y - low[1]) / (high[1] - low[1])
                low[1] = self.min_y
            for name, spec in element['faces'].items():
                u0, v0, u1, v1 = (c / 16 for c in spec['uv'])
                if name in ('south', 'north', 'east', 'west'):
                    v1 = v1 - (v1 - v0) * cut          # низ грани срезан вместе с кубоидом
                uvs = ((u0, v0), (u1, v0), (u1, v1), (u0, v1))
                face = FACE_INDEX[name]
                quad = [_vertex(p, _WHITE, uv, SIDES[name][1], face)
                        for p, uv in zip(_box_face(name, low, high), uvs)]
                out.extend((quad[0], quad[1], quad[2], quad[0], quad[2], quad[3]))
        return np.array(out, np.float32).reshape(-1, 10)


def _box_face(name, low, high):
    """Углы грани кубоида: левый верхний, правый верхний, правый нижний, левый нижний — как текстура
    ложится на грань в Minecraft (смотрим на грань снаружи, верх боковых граней — +Y)."""
    x0, y0, z0 = low
    x1, y1, z1 = high
    return {
        'south': ((x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)),
        'north': ((x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)),
        'east': ((x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)),
        'west': ((x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)),
        'up': ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)),
        'down': ((x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)),
    }[name]


# изометрия: вправо, вверх и к зрителю (вид с +X, +Y, +Z)
_VIEW = np.array([[1, 0, -1], [-1, 2, -1], [1, 1, 1]], np.float64) \
    / np.array([[math.sqrt(2)], [math.sqrt(6)], [math.sqrt(3)]])


def _iso_camera(points, canvas, margin):
    """Матрица в координаты кадра: модель целиком, по центру, с полем margin px кадра по краям."""
    view = points.astype(np.float64) @ _VIEW.T
    low, high = view.min(axis=0), view.max(axis=0)
    center = (low + high) / 2
    scale = (canvas - 2 * margin) / max(high[0] - low[0], high[1] - low[1]) * 2 / canvas
    depth = (high[2] - low[2]) / 2 + 1e-3
    matrix = np.eye(4)
    matrix[0, :3], matrix[0, 3] = _VIEW[0] * scale, -center[0] * scale
    matrix[1, :3], matrix[1, 3] = _VIEW[1] * scale, -center[1] * scale
    matrix[2, :3], matrix[2, 3] = -_VIEW[2] / depth * 0.99, center[2] / depth * 0.99
    return matrix


def _flat_camera(canvas, margin):
    """0..1 (y вниз) → кадр с полем margin px по краям."""
    k = 2 * (canvas - 2 * margin) / canvas
    b = 2 * margin / canvas - 1
    return np.array([[k, 0, 0, b], [0, -k, 0, -b], [0, 0, 1, 0], [0, 0, 0, 1]], np.float64)


class _Gpu:
    """Контекст, шейдеры и кадры — один раз на запуск."""

    def __init__(self):
        self.gl = gl.Context()
        self.program = gl.Program(self.gl, _VERTEX, _FRAGMENT)
        self.white = gl.Texture(self.gl, np.full((1, 1, 4), 255, np.uint8))
        self._targets = {}

    def draw(self, vertices, matrix, texture, depth, canvas):
        """Два прохода по одним треугольникам: (цвет со светом, ключ материала)."""
        target = self._targets.get(canvas)
        if target is None:
            target = self._targets[canvas] = gl.Framebuffer(self.gl, canvas, canvas)
        mesh = gl.Mesh(self.gl, vertices, _LAYOUT)
        own_texture = gl.Texture(self.gl, texture) if texture is not None else None
        try:
            (own_texture or self.white).bind()
            self.program.use()
            self.program.set_int('u_texture', 0)
            self.program.set_matrix('u_mvp', matrix)
            if depth:
                self.gl.glEnable(gl.GL_DEPTH_TEST)
                self.gl.glDepthFunc(gl.GL_LESS)
            else:
                self.gl.glDisable(gl.GL_DEPTH_TEST)
            frames = []
            for render_pass in (0, 1):
                target.bind()
                target.clear()
                self.program.set_int('u_pass', render_pass)
                mesh.draw()
                self.gl.check('draw')
                frames.append(target.read())
            return frames
        finally:
            mesh.delete()
            if own_texture is not None:
                own_texture.delete()


_gpu = None


def render(scene, size):
    """Пиксель-арт size×size (пиксель иконки = пиксель интерфейса): numpy (size, size, 4) uint8."""
    color, key = _frames(scene, size * SS, MARGIN * SS)
    return _outline(_pixelate(color, key, size))


def render_smooth(scene, size, unit):
    """Гладкая иконка size×size со сглаженными краями: numpy (size, size, 4) uint8.

    unit — px иконки на пиксель интерфейса: в нём поле по краям и толщина контура.
    """
    color, key = _frames(scene, size * SS, MARGIN * unit * SS)
    solid = key[..., 3] > 0
    image = np.zeros(color.shape, np.float64)
    image[_dilate(solid, round(OUTLINE_WIDTH * unit * SS))] = OUTLINE
    image[solid, :3] = color[solid, :3]
    image[solid, 3] = 255
    return _downsample(image, size)


def _frames(scene, canvas, margin):
    """Кадр canvas×canvas с полем margin px: (цвет со светом, ключ материала)."""
    global _gpu
    if _gpu is None:
        _gpu = _Gpu()
    vertices = scene.triangles()
    flat = isinstance(scene, Flat)
    matrix = _flat_camera(canvas, margin) if flat else _iso_camera(vertices[:, :3], canvas, margin)
    texture = scene.texture if isinstance(scene, Cuboids) else None
    return _gpu.draw(vertices, matrix, texture, not flat, canvas)


def _dilate(mask, radius):
    """Маска, расширенная кругом радиуса radius px: суммы по строкам, затем сдвиги по вертикали."""
    height, width = mask.shape
    padded = np.zeros((height, width + 2 * radius + 1), np.int32)
    padded[:, radius + 1:radius + 1 + width] = mask
    prefix = np.cumsum(padded, axis=1)
    columns = np.arange(width)
    bands = {}
    out = np.zeros_like(mask)
    for dy in range(-radius, radius + 1):
        half = math.isqrt(radius * radius - dy * dy)
        if half not in bands:
            bands[half] = (prefix[:, columns + radius + 1 + half] - prefix[:, columns + radius - half]) > 0
        band = bands[half]
        if dy >= 0:
            out[dy:, :] |= band[:height - dy, :]
        else:
            out[:height + dy, :] |= band[-dy:, :]
    return out


def _downsample(image, size):
    """Среднее по блокам SS×SS с учётом прозрачности (цвет края не темнеет от пустоты)."""
    alpha = image[..., 3:4] / 255
    premultiplied = (image[..., :3] * alpha).reshape(size, SS, size, SS, 3).mean(axis=(1, 3))
    coverage = alpha.reshape(size, SS, size, SS, 1).mean(axis=(1, 3))
    rgb = np.where(coverage > 0, premultiplied / np.maximum(coverage, 1e-9), 0)
    return np.concatenate([rgb, coverage * 255], axis=-1).round().clip(0, 255).astype(np.uint8)


def _pixelate(color, key, size):
    """Блок SS×SS → пиксель: самый частый материал (при равенстве — встреченный первым), его средний
    оттенок; прозрачно, если пусто больше половины блока."""
    packed = ((key[..., 0].astype(np.uint32) << 24) | (key[..., 1].astype(np.uint32) << 16)
              | (key[..., 2].astype(np.uint32) << 8) | key[..., 3])
    out = np.zeros((size, size, 4), np.uint8)
    for y in range(size):
        for x in range(size):
            rows, cols = slice(y * SS, (y + 1) * SS), slice(x * SS, (x + 1) * SS)
            block = packed[rows, cols].ravel()
            filled = block[(block & 0xFF) != 0]
            if len(filled) * 2 < len(block):
                continue
            winner = Counter(filled.tolist()).most_common(1)[0][0]
            shades = color[rows, cols].reshape(-1, 4)[block == winner, :3]
            out[y, x, :3] = np.round(shades.mean(axis=0))
            out[y, x, 3] = 255
    return out


def _outline(image):
    """Тёмный контур: прозрачные пиксели рядом (по стороне) с непрозрачными."""
    solid = image[..., 3] > 0
    near = np.zeros_like(solid)
    near[1:, :] |= solid[:-1, :]
    near[:-1, :] |= solid[1:, :]
    near[:, 1:] |= solid[:, :-1]
    near[:, :-1] |= solid[:, 1:]
    out = image.copy()
    out[near & ~solid] = OUTLINE
    return out
