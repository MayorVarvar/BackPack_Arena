# -*- coding: utf-8 -*-
"""Рендер моделей из кубиков (tools/bb_models.py) через Vulkan (wgpu с бэкендом Vulkan, как tools/vk_render.py).

Две картинки на модель:
  icon — значок 64x64 в стиле объёмных иконок: свет сверху слева (как tools/item_render.py), кадр в SS раз
         крупнее с усреднением, тёмный контур;
  slot — как Minecraft сам нарисует 3D-модель в слоте при масштабе интерфейса 4: поворот display.gui,
         два источника света интерфейса (gui_light side), без сглаживания и контура. Это приближение:
         точный вид проверяется в игре.
Текстура берётся без фильтрации (nearest), как в Minecraft.
"""
import math
import os

import cv2
import numpy as np

import bb_models as bb

os.environ.setdefault('WGPU_BACKEND_TYPE', 'Vulkan')
import wgpu  # noqa: E402

SS = 4
OUTLINE = np.array([24, 17, 12], np.float64)
LIGHT_VIEW = np.array([-0.45, 0.72, 0.53])           # как в item_render.py: влево-вверх, к зрителю
AMBIENT, DIFFUSE = 0.45, 0.62
# свет интерфейса Minecraft для 3D-моделей (Lighting.setupFor3DItems): два источника, рассеянный 0.4
MC_LIGHTS = (np.array([0.2, 1.0, -0.7]), np.array([-0.2, 1.0, 0.7]))
NORMALS = {'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0), 'up': (0, 1, 0),
           'down': (0, -1, 0)}

_SHADER = """
@group(0) @binding(0) var tex: texture_2d<f32>;
@group(0) @binding(1) var smp: sampler;

struct Out {
    @builtin(position) pos: vec4<f32>,
    @location(0) uv: vec2<f32>,
    @location(1) shade: f32,
};

@vertex
fn vs(@location(0) pos: vec3<f32>, @location(1) uv: vec2<f32>, @location(2) shade: f32) -> Out {
    var o: Out;
    o.pos = vec4<f32>(pos, 1.0);
    o.uv = uv;
    o.shade = shade;
    return o;
}

@fragment
fn fs(i: Out) -> @location(0) vec4<f32> {
    let c = textureSample(tex, smp, i.uv);
    if (c.a < 0.5) {
        discard;
    }
    return vec4<f32>(c.rgb * i.shade, 1.0);
}
"""

_device = None


def _gpu():
    global _device
    if _device is None:
        _device = wgpu.gpu.request_adapter_sync(power_preference='high-performance').request_device_sync()
    return _device


def rot(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return {'x': np.array([[1, 0, 0], [0, c, -s], [0, s, c]]),
            'y': np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]]),
            'z': np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])}[axis]


def quads(cubes, atlas):
    """Грани модели: [(4 угла в координатах модели, нормаль, 4 UV в 0..1)] после поворота кубиков."""
    out = []
    for c in cubes:
        m = rot(c.rotation.axis, c.rotation.angle) if c.rotation else np.eye(3)
        o = np.array(c.rotation.origin if c.rotation else (0, 0, 0), np.float64)
        for d in bb.DIRS:
            fw, fh = bb.face_size(c, d)
            corners = [bb.face_point(c, d, u, v) for u, v in ((0, 0), (fw, 0), (fw, fh), (0, fh))]
            pts = [m @ (np.array(p, np.float64) - o) + o for p in corners]
            x, y, w, h = c.uv[d]
            uv = [(x / atlas, y / atlas), ((x + w) / atlas, y / atlas),
                  ((x + w) / atlas, (y + h) / atlas), (x / atlas, (y + h) / atlas)]
            out.append((pts, m @ np.array(NORMALS[d], np.float64), uv))
    return out


def view_matrix(rotation):
    """display.gui: поворот X, затем Y, затем Z (как ItemTransform в Minecraft)."""
    rx, ry, rz = rotation
    return rot('x', rx) @ rot('y', ry) @ rot('z', rz)


def _draw(verts, img, w, h):
    """Кадр w x h (RGBA float 0..255). Ширина цели добита до кратной 64 px (строка чтения — кратна 256 байт)."""
    device = _gpu()
    atlas = img.shape[0]
    tw = -(-w // 64) * 64
    tex = device.create_texture(size=(atlas, atlas, 1), format=wgpu.TextureFormat.rgba8unorm,
                                usage=wgpu.TextureUsage.TEXTURE_BINDING | wgpu.TextureUsage.COPY_DST)
    device.queue.write_texture({'texture': tex, 'mip_level': 0, 'origin': (0, 0, 0)},
                               np.ascontiguousarray(img).tobytes(),
                               {'offset': 0, 'bytes_per_row': atlas * 4, 'rows_per_image': atlas},
                               (atlas, atlas, 1))
    sampler = device.create_sampler(mag_filter=wgpu.FilterMode.nearest, min_filter=wgpu.FilterMode.nearest)
    target = device.create_texture(size=(tw, h, 1), format=wgpu.TextureFormat.rgba8unorm,
                                   usage=wgpu.TextureUsage.RENDER_ATTACHMENT | wgpu.TextureUsage.COPY_SRC)
    depth = device.create_texture(size=(tw, h, 1), format=wgpu.TextureFormat.depth24plus,
                                  usage=wgpu.TextureUsage.RENDER_ATTACHMENT)
    module = device.create_shader_module(code=_SHADER)
    pipeline = device.create_render_pipeline(
        layout='auto',
        vertex={'module': module, 'entry_point': 'vs', 'buffers': [{
            'array_stride': 6 * 4, 'step_mode': wgpu.VertexStepMode.vertex,
            'attributes': [{'format': wgpu.VertexFormat.float32x3, 'offset': 0, 'shader_location': 0},
                           {'format': wgpu.VertexFormat.float32x2, 'offset': 12, 'shader_location': 1},
                           {'format': wgpu.VertexFormat.float32, 'offset': 20, 'shader_location': 2}]}]},
        primitive={'topology': wgpu.PrimitiveTopology.triangle_list, 'cull_mode': wgpu.CullMode.none},
        depth_stencil={'format': wgpu.TextureFormat.depth24plus, 'depth_write_enabled': True,
                       'depth_compare': wgpu.CompareFunction.less},
        multisample=None,
        fragment={'module': module, 'entry_point': 'fs', 'targets': [{'format': wgpu.TextureFormat.rgba8unorm}]})
    group = device.create_bind_group(layout=pipeline.get_bind_group_layout(0), entries=[
        {'binding': 0, 'resource': tex.create_view()}, {'binding': 1, 'resource': sampler}])
    data = verts.copy()
    data[:, 0] = data[:, 0] / tw * 2 - 1                 # px → клип
    data[:, 1] = 1 - data[:, 1] / h * 2
    buf = device.create_buffer_with_data(data=data.astype(np.float32).tobytes(), usage=wgpu.BufferUsage.VERTEX)
    enc = device.create_command_encoder()
    rp = enc.begin_render_pass(
        color_attachments=[{'view': target.create_view(), 'load_op': wgpu.LoadOp.clear,
                            'store_op': wgpu.StoreOp.store, 'clear_value': (0, 0, 0, 0)}],
        depth_stencil_attachment={'view': depth.create_view(), 'depth_load_op': wgpu.LoadOp.clear,
                                  'depth_store_op': wgpu.StoreOp.store, 'depth_clear_value': 1.0})
    rp.set_pipeline(pipeline)
    rp.set_bind_group(0, group)
    rp.set_vertex_buffer(0, buf)
    rp.draw(len(data))
    rp.end()
    device.queue.submit([enc.finish()])
    raw = device.queue.read_texture({'texture': target, 'mip_level': 0, 'origin': (0, 0, 0)},
                                    {'offset': 0, 'bytes_per_row': tw * 4, 'rows_per_image': h}, (tw, h, 1))
    return np.frombuffer(raw, np.uint8).reshape(h, tw, 4)[:, :w].astype(np.float64)


def _projected(faces, view):
    return np.array([view @ (p - 8) for f in faces for p in f[0]])


def fit_scale(cubes, atlas, view, w, h, margin):
    """Px кадра на единицу модели, при котором модель вписывается в w x h с полями margin."""
    pts = _projected(quads(cubes, atlas), view)
    span = pts[:, :2].max(0) - pts[:, :2].min(0)
    return min((w - 2 * margin) / max(span[0], 1e-6), (h - 2 * margin) / max(span[1], 1e-6))


def _vertices(faces, view, w, h, scale, shade_of, center=None):
    """Треугольники в px кадра (x вправо, y вниз); center=None — по центру рамки модели."""
    pts = _projected(faces, view)
    if center is None:
        center = (pts[:, :2].min(0) + pts[:, :2].max(0)) / 2
    zr = max(1.0, np.abs(pts[:, 2]).max()) * 1.05
    tris = []
    for corners, normal, uv in faces:
        s = shade_of(view @ normal)
        q = []
        for p, t in zip(corners, uv):
            v = view @ (p - 8)
            q.append((w / 2 + (v[0] - center[0]) * scale, h / 2 - (v[1] - center[1]) * scale,
                      0.5 - v[2] / zr * 0.5, t[0], t[1], s))
        tris += [q[0], q[1], q[2], q[0], q[2], q[3]]
    return np.array(tris, np.float64)


def _icon_light(n):
    light = LIGHT_VIEW / np.linalg.norm(LIGHT_VIEW)
    return min(1.15, AMBIENT + DIFFUSE * max(0.0, float(n @ light)))


def picture(cubes, img, item_id, w, h, unit, roll=0.0, margin=0.7, outline=1.0):
    """Картинка w x h px в стиле объёмных иконок (как item_render.render): float (h, w, 4) в 0..1.

    unit — px картинки на px интерфейса, margin и outline — в px интерфейса, roll — поворот в плоскости
    экрана (градусы, по часовой — минус), как наклон предмета в рюкзаке."""
    view = rot('z', roll) @ view_matrix(bb.gui_rotation(item_id))
    W, H = w * SS, h * SS
    scale = fit_scale(cubes, img.shape[0], view, W, H, margin * unit * SS)
    frame = _draw(_vertices(quads(cubes, img.shape[0]), view, W, H, scale, _icon_light), img, W, H)
    solid = frame[..., 3] > 0
    out = np.zeros_like(frame)
    ring = cv2.dilate(solid.astype(np.uint8), np.ones((3, 3), np.uint8),
                      iterations=max(1, round(outline * unit * SS))) > 0
    out[ring, :3] = OUTLINE
    out[ring, 3] = 255
    out[solid] = frame[solid]
    a = out[..., 3:4] / 255
    pm = (out[..., :3] * a).reshape(h, SS, w, SS, 3).mean((1, 3))
    cov = a.reshape(h, SS, w, SS, 1).mean((1, 3))
    rgb = np.where(cov > 0, pm / np.maximum(cov, 1e-9), 0) / 255
    return np.concatenate([rgb, cov], -1)


def best_roll(cubes, img, item_id, w, h, rolls):
    """Наклон, при котором модель крупнее в рамке w x h; первый — если выигрыш меньше 12 %."""
    base = view_matrix(bb.gui_rotation(item_id))
    scores = [(fit_scale(cubes, img.shape[0], rot('z', r) @ base, w, h, 0), r) for r in rolls]
    best = max(scores)
    return best[1] if best[0] > scores[0][0] * 1.12 else scores[0][1]


def to_rgba8(pic):
    out = np.clip(np.round(pic * 255), 0, 255).astype(np.uint8)
    out[out[..., 3] == 0, :3] = 0
    return out


def icon(cubes, img, item_id, size=64, margin_px=2.8):
    """Значок 64 x 64 (RGBA uint8): как picture() с полем margin_px px значка."""
    return to_rgba8(picture(cubes, img, item_id, size, size, size / 16, margin=margin_px * 16 / size))


def slot(cubes, img, item_id, gui_scale=4):
    """Как Minecraft нарисует 3D-модель в слоте 16 px: display.gui поворот и масштаб, свет интерфейса."""
    size = 16 * gui_scale
    lights = [l / np.linalg.norm(l) for l in MC_LIGHTS]
    view = view_matrix(bb.gui_rotation(item_id))
    # блок 16 единиц при масштабе 1 занимает весь слот 16 px; центр блока — центр слота
    scale = gui_scale * bb.display(item_id)['gui']['scale'][0]

    def shade(n):
        return min(1.0, 0.4 + 0.6 * sum(max(0.0, float(n @ l)) for l in lights))
    frame = _draw(_vertices(quads(cubes, img.shape[0]), view, size, size, scale, shade, np.zeros(2)), img, size,
                  size)
    return frame.clip(0, 255).astype(np.uint8)
