"""Рисование сетки рельефа через Vulkan (wgpu с бэкендом Vulkan): та же сетка и те же цвета, что у
gui_relief._draw через OpenGL, — квадрат на каждый texel, камера сверху, буфер глубины.

Шейдер на WGSL wgpu сам переводит в SPIR-V для Vulkan, поэтому Vulkan SDK не нужен.
"""
import os

import numpy as np

os.environ.setdefault('WGPU_BACKEND_TYPE', 'Vulkan')
import wgpu  # noqa: E402

_SHADER = """
struct Out {
    @builtin(position) pos: vec4<f32>,
    @location(0) color: vec3<f32>,
};

@vertex
fn vs(@location(0) pos: vec3<f32>, @location(1) color: vec3<f32>) -> Out {
    var o: Out;
    o.pos = vec4<f32>(pos, 1.0);
    o.color = color;
    return o;
}

@fragment
fn fs(i: Out) -> @location(0) vec4<f32> {
    return vec4<f32>(i.color, 1.0);
}
"""

_device = None
_adapter_info = None


def _gpu():
    global _device, _adapter_info
    if _device is None:
        adapter = wgpu.gpu.request_adapter_sync(power_preference='high-performance')
        _adapter_info = adapter.info
        _device = adapter.request_device_sync()
    return _device


def adapter_info():
    _gpu()
    return _adapter_info


def draw(color, height):
    """color (H, W, 3) в 0..1, height (H, W) в px интерфейса → кадр (H, W, 3) в 0..1."""
    device = _gpu()
    H, W = height.shape
    zmax = max(1.0, float(np.abs(height).max()))

    tex = device.create_texture(size=(W, H, 1), format=wgpu.TextureFormat.rgba8unorm,
                                usage=wgpu.TextureUsage.RENDER_ATTACHMENT | wgpu.TextureUsage.COPY_SRC)
    depth = device.create_texture(size=(W, H, 1), format=wgpu.TextureFormat.depth24plus,
                                  usage=wgpu.TextureUsage.RENDER_ATTACHMENT)
    module = device.create_shader_module(code=_SHADER)
    pipeline = device.create_render_pipeline(
        layout='auto',
        vertex={'module': module, 'entry_point': 'vs', 'buffers': [{
            'array_stride': 6 * 4, 'step_mode': wgpu.VertexStepMode.vertex,
            'attributes': [{'format': wgpu.VertexFormat.float32x3, 'offset': 0, 'shader_location': 0},
                           {'format': wgpu.VertexFormat.float32x3, 'offset': 12, 'shader_location': 1}]}]},
        primitive={'topology': wgpu.PrimitiveTopology.triangle_list, 'cull_mode': wgpu.CullMode.none},
        depth_stencil={'format': wgpu.TextureFormat.depth24plus, 'depth_write_enabled': True,
                       'depth_compare': wgpu.CompareFunction.less},
        multisample=None,
        fragment={'module': module, 'entry_point': 'fs',
                  'targets': [{'format': wgpu.TextureFormat.rgba8unorm}]},
    )

    rows = 96
    corners = ((0, 0), (1, 0), (1, 1), (0, 0), (1, 1), (0, 1))
    first = True
    for y0 in range(0, H, rows):
        y1 = min(H, y0 + rows)
        yy, xx = np.mgrid[y0:y1, 0:W]
        n = yy.size
        verts = np.zeros((n, 6, 6), np.float32)
        z = (0.5 - 0.5 * height[y0:y1] / zmax * 0.5).ravel()   # выше — ближе (меньше z)
        for i, (cx, cy) in enumerate(corners):
            verts[:, i, 0] = ((xx + cx) * 2 / W - 1).ravel()
            verts[:, i, 1] = (1 - (yy + cy) * 2 / H).ravel()
            verts[:, i, 2] = z
            verts[:, i, 3:6] = color[y0:y1].reshape(n, 3)
        data = verts.reshape(-1, 6)
        buf = device.create_buffer_with_data(data=data.tobytes(), usage=wgpu.BufferUsage.VERTEX)
        enc = device.create_command_encoder()
        rp = enc.begin_render_pass(
            color_attachments=[{'view': tex.create_view(), 'load_op': wgpu.LoadOp.clear if first else wgpu.LoadOp.load,
                                'store_op': wgpu.StoreOp.store, 'clear_value': (0, 0, 0, 0)}],
            depth_stencil_attachment={'view': depth.create_view(),
                                      'depth_load_op': wgpu.LoadOp.clear if first else wgpu.LoadOp.load,
                                      'depth_store_op': wgpu.StoreOp.store, 'depth_clear_value': 1.0})
        rp.set_pipeline(pipeline)
        rp.set_vertex_buffer(0, buf)
        rp.draw(len(data))
        rp.end()
        device.queue.submit([enc.finish()])
        first = False

    raw = device.queue.read_texture({'texture': tex, 'mip_level': 0, 'origin': (0, 0, 0)},
                                    {'offset': 0, 'bytes_per_row': W * 4, 'rows_per_image': H}, (W, H, 1))
    img = np.frombuffer(raw, np.uint8).reshape(H, W, 4)
    return img[..., :3].astype(np.float64) / 255
