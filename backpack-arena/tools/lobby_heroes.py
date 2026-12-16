"""Анимированные герои лагеря из тех же моделей, что и на арене (Python, NumPy, Pillow).

python tools/lobby_heroes.py --create-models  # импортировать бой в Blockbench и отрендерить
python tools/lobby_heroes.py                  # рендер сохранённых проектов Blockbench
"""
import argparse
import base64
import io
import json
import math
import uuid
from pathlib import Path

import numpy as np
from PIL import Image

from gui_art import write_png

ROOT = Path(__file__).resolve().parents[1]
DESIGN = ROOT / 'design/blockbench'
PACK = ROOT / 'resourcepack/assets/backpackarena'
TEXTURES = PACK / 'textures/gui/lobby'
SIZE, FRAMES, SECONDS, SS = 256, 16, 2, 3
HEROES = ('bastion', 'elma', 'bortnik', 'silva')
PIVOTS = {'leg_l': [6, 0, 8], 'leg_r': [10, 0, 8], 'body': [8, 0, 8],
          'head': [8, 12, 8], 'arm_l': [2, 11, 8], 'arm_r': [14, 11, 8]}
# Углы от верхнего левого по часовой стрелке, если смотреть на грань снаружи.
CORNERS = np.array([[x, y, z] for x in (0, 1) for y in (0, 1) for z in (0, 1)])
FACES = {'north': [6, 2, 0, 4], 'south': [3, 7, 5, 1], 'east': [7, 6, 4, 5],
         'west': [2, 3, 1, 0], 'up': [2, 6, 7, 3], 'down': [1, 5, 4, 0]}


def project(hero, pack=PACK):
    """Переносим геометрию, повороты и атлас. Экипировка наследует движение своей кости."""
    def uid(name):
        return str(uuid.uuid5(uuid.NAMESPACE_URL, f'backpackarena/lobby/{hero}/{name}'))

    model = json.loads((pack / f'models/item/model_{hero}.json').read_text(encoding='utf-8'))
    atlas = (pack / f'textures/item/model_{hero}.png').read_bytes()
    width, height = Image.open(io.BytesIO(atlas)).size
    groups = {name: {'name': name, 'uuid': uid(name), 'origin': pivot, 'isOpen': False, 'children': []}
              for name, pivot in PIVOTS.items()}
    groups['body']['children'].extend(groups[name] for name in ('arm_l', 'arm_r', 'head'))
    elements = []
    for index, src in enumerate(model['elements']):
        bone = src['name']
        if bone not in groups:
            raise ValueError(f'{hero} #{index}: неизвестная кость {bone}')
        cube = {'uuid': uid(f'cube/{index}'), 'name': f'{bone}_{index:03}', 'type': 'cube',
                'origin': PIVOTS[bone], 'box_uv': False, 'autouv': 0, 'faces': {},
                'from': src['from'], 'to': src['to']}
        if 'rotation' in src:
            rot = src['rotation']
            cube['origin'] = rot['origin']
            cube['rotation'] = [rot['angle'] if axis == rot['axis'] else 0 for axis in 'xyz']
            if rot.get('rescale'):
                for corner in ('from', 'to'):
                    cube[corner] = [o + (v - o) / math.cos(math.radians(rot['angle'])) if a != rot['axis'] else v
                                    for a, o, v in zip('xyz', rot['origin'], cube[corner])]
        for side in FACES:
            face = src['faces'].get(side)
            if not face:
                cube['faces'][side] = {'texture': None, 'uv': [0, 0, 0, 0]}
            else:
                uv = [v * extent / 16 for v, extent in zip(face['uv'], (width, height) * 2)]
                cube['faces'][side] = {'texture': 0, 'uv': uv, 'rotation': face.get('rotation', 0)}
        elements.append(cube)
        groups[bone]['children'].append(cube['uuid'])

    animators = {}
    # Плечи чуть отстают от корпуса, голова поворачивается независимо. Обе ступни стоят на ковре.
    motions = [('body', 'position', (0, .20, 0), 0), ('body', 'rotation', (0, 1, 0), -.6),
               ('head', 'rotation', (1.7, 4.5, 0), .7), ('arm_l', 'rotation', (2.6, 0, 1.4), -.4),
               ('arm_r', 'rotation', (-2.4, 0, -1.6), -.8)]
    for bone, channel, amplitude, phase in motions:
        animator = animators.setdefault(uid(bone), {'name': bone, 'type': 'bone', 'keyframes': []})
        for i in range(9):
            wave = math.sin(i * math.pi / 4 + phase)
            if channel == 'position':
                wave -= 1  # не открывать щель между ногами и поясом на вдохе
            values = {axis: str(round(a * wave, 4)) for axis, a in zip('xyz', amplitude)}
            animator['keyframes'].append({'uuid': uid(f'{bone}/{channel}/{i}'), 'channel': channel,
                                          'time': SECONDS * i / 8, 'data_points': [values], 'interpolation': 'linear'})
    return {'meta': {'format_version': '4.10', 'model_format': 'free', 'box_uv': False},
            'name': hero, 'resolution': {'width': width, 'height': height}, 'elements': elements,
            'outliner': [groups[name] for name in ('leg_l', 'leg_r', 'body')],
            'textures': [{'name': hero + '.png', 'uuid': uid('texture'), 'id': '0', 'mode': 'bitmap',
                          'source': 'data:image/png;base64,' + base64.b64encode(atlas).decode('ascii'),
                          'internal': True, 'width': width, 'height': height, 'uv_width': width, 'uv_height': height}],
            'animations': [{'uuid': uid('idle'), 'name': 'idle', 'length': SECONDS, 'loop': 'loop',
                            'snapping': 8, 'animators': animators}]}


def rotation(degrees):
    x, y, z = np.radians(degrees)
    sx, sy, sz = np.sin([x, y, z])
    cx, cy, cz = np.cos([x, y, z])
    return (np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
            @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
            @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]))


def transform(origin, angles, offset):
    matrix = np.eye(4)
    matrix[:3, :3] = rotation(angles)
    matrix[:3, 3] = origin + offset - matrix[:3, :3] @ origin
    return matrix


def mesh(cube):
    low, high = np.array(cube['from']), np.array(cube['to'])
    vertices = low + CORNERS * (high - low)
    matrix = transform(np.array(cube['origin']), cube.get('rotation', [0, 0, 0]), np.zeros(3))
    vertices = vertices @ matrix[:3, :3].T + matrix[:3, 3]
    faces = []
    for side, face in cube['faces'].items():
        if face.get('texture') is None:
            continue
        u0, v0, u1, v1 = face['uv']
        uv = np.roll([(u0, v0), (u1, v0), (u1, v1), (u0, v1)], face.get('rotation', 0) // 90, axis=0)
        faces.append(np.column_stack((vertices[FACES[side]], uv)))
    return np.array(faces).reshape(-1, 4, 5)


def animate(data):
    meshes = {cube['uuid']: mesh(cube) for cube in data['elements']}
    idle = next(anim for anim in data['animations'] if anim['name'] == 'idle')
    # Blockbench 5 хранит свойства костей в groups, а связи между ними — в outliner.
    groups = {group['uuid']: group for group in data.get('groups', [])}

    def pose(node, time, parent):
        if isinstance(node, str):
            faces = meshes[node].copy()
            faces[..., :3] = faces[..., :3] @ parent[:3, :3].T + parent[:3, 3]
            return [faces]
        node = {**groups.get(node['uuid'], {}), **node}
        channels = {'rotation': np.array(node.get('rotation', [0, 0, 0]), dtype=float), 'position': np.zeros(3)}
        keys = idle['animators'].get(node['uuid'], {}).get('keyframes', [])
        for channel, value in channels.items():
            track = sorted((k for k in keys if k['channel'] == channel), key=lambda k: k['time'])
            if track:
                for i, axis in enumerate('xyz'):
                    value[i] += np.interp(time, [k['time'] for k in track],
                                          [float(k['data_points'][0][axis]) for k in track])
        matrix = parent @ transform(np.array(node['origin']), channels['rotation'], channels['position'])
        return [part for child in node['children'] for part in pose(child, time, matrix)]

    for i in range(FRAMES):
        t = idle['length'] * i / FRAMES
        yield np.concatenate([part for node in data['outliner'] for part in pose(node, t, np.eye(4))])


def raster(frame, texture, scale, center, size=SIZE, portrait=False):
    """Ортографическая проекция. Грани остаются параллелограммами, UV и глубина линейны."""
    canvas = size * SS
    color = np.zeros((canvas, canvas, 3), np.float32)
    depth = np.full((canvas, canvas), -1000., np.float32)
    normals = np.cross(frame[:, 3, :3] - frame[:, 0, :3], frame[:, 1, :3] - frame[:, 0, :3])
    visible = normals[:, 2] > 1e-8
    normals = normals[visible] / np.linalg.norm(normals[visible], axis=1)[:, None]
    # Тёплый свет костра спереди, более холодный свет неба на боковых гранях.
    key = np.maximum(0, normals @ [.28, .58, .77])
    fill = np.maximum(0, normals @ [-.86, .48, .16])
    light = [.54, .54, .58] + np.outer(key, [.58, .53, .46]) + np.outer(fill, [.18, .24, .33])
    for face, shade in zip(frame[visible], light):
        face[:, :2] = (face[:, :2] - center) * [scale, -scale] + canvas / 2
        x0, y0 = np.floor(face[:, :2].min(axis=0)).astype(int)
        x1, y1 = np.ceil(face[:, :2].max(axis=0)).astype(int)
        if portrait:
            x0, y0 = max(x0, 0), max(y0, 0)
            x1, y1 = min(x1, canvas), min(y1, canvas)
            if x1 <= x0 or y1 <= y0:
                continue
        else:
            assert 0 <= x0 < x1 <= canvas and 0 <= y0 < y1 <= canvas, "Грань обрезана камерой"
        a, b = face[1] - face[0], face[3] - face[0]
        area = a[0] * b[1] - b[0] * a[1]
        x = np.arange(x0, x1) + .5 - face[0, 0]
        y = np.arange(y0, y1)[:, None] + .5 - face[0, 1]
        u = (x * b[1] - y * b[0]) / area
        v = (y * a[0] - x * a[1]) / area
        z = face[0, 2] + u * a[2] + v * b[2]
        row, col = np.where((u >= 0) & (v >= 0) & (u <= 1) & (v <= 1) & (z > depth[y0:y1, x0:x1]))
        if len(row) == 0:
            continue
        uv = face[0, 3:] + np.outer(u[row, col], a[3:]) + np.outer(v[row, col], b[3:])
        tx, ty = np.clip(uv.astype(int), 0, [texture.shape[1] - 1, texture.shape[0] - 1]).T
        samples = texture[ty, tx]
        opaque = samples[:, 3] >= 128
        row, col = row[opaque], col[opaque]
        depth[row+y0, col+x0] = z[row, col]
        color[row+y0, col+x0] = samples[opaque, :3] * shade

    if portrait:
        # Убираем края наплечников по дуге, оставляем свободным верх силуэта и гребень.
        y, x = np.ogrid[:canvas, :canvas]
        outside = (((x + .5) / canvas - .5) / .46)**2 + (np.maximum(0, (y + .5) / canvas - .48) / .48)**2 > 1
        color[outside], depth[outside] = 0, -1000.
    count = (depth > -1000).reshape(size, SS, size, SS).sum(axis=(1, 3))
    rgb = color.reshape(size, SS, size, SS, 3).sum(axis=(1, 3)) / np.maximum(count[..., None], 1)
    # Короткие контактные тени вдоль стыков одежды и краёв доспехов.
    front = depth.reshape(size, SS, size, SS).max(axis=(1, 3))
    for delta in (2, 6):
        for axis in (0, 1):
            for direction in (-delta, delta):
                dz = np.roll(front, direction, axis=axis) - front
                rgb *= np.where((dz > .6) & (dz < 7), .935, 1)[..., None]

    alpha = count / (SS * SS)
    if portrait:
        # Контур сохраняет силуэт на тёмном фоне боя и светлых ячейках меню.
        border = alpha
        for direction in (-1, 1):
            for axis in (0, 1):
                border = np.maximum(border, np.roll(alpha, direction * max(1, size // 80), axis))
        under = (1 - alpha) * border
    else:
        y, x = np.mgrid[:size, :size]
        ground = size / 2 - (0 - center[1]) * scale / SS
        shadow = .50 * np.exp(-((x - size / 2) / 46)**2 - ((y - ground) / 6)**2)
        under = (1 - alpha) * shadow
    rgb = rgb * alpha[..., None] + under[..., None] * [15, 11, 24]
    rgb /= np.maximum((alpha + under)[..., None], 1e-8)
    return np.dstack((rgb.clip(0, 255), (alpha + under) * 255)).round().astype(np.uint8)


def decode_atlas(data):
    image = base64.b64decode(data['textures'][0]['source'].split(',', 1)[1])
    return np.array(Image.open(io.BytesIO(image)).convert('RGBA'))


def portraits(data):
    """Бой и экран результатов используют одну текстуру. Увеличенные варианты нужны меню героев."""
    texture = decode_atlas(data)
    # В маленьком портрете оставляем лицо, ворот и наплечники. Предметы в руках и на спине
    # при таком кадрировании перекрывали бы лицо или торчали бы из края иконки.
    def in_frame(cube):
        low, high = cube['from'], cube['to']
        if high[1] <= 8:
            return False
        if cube['name'].startswith('arm_'):
            return low[2] < 11 and high[0] - low[0] >= 3
        if cube['name'].startswith('body_'):
            return abs((low[0] + high[0]) / 2 - 8) < 4.5
        return True

    cubes = [cube for cube in data['elements'] if in_frame(cube)]
    faces = np.concatenate([mesh(cube) for cube in cubes])
    faces[..., :3] = (faces[..., :3] - [8, 16, 8]) @ rotation([4, 14, 0]).T
    top = faces[..., 1].max()
    wide_hat = data['name'] in ('bortnik', 'elma')
    span = max(19.5 if wide_hat else 15, (top + 6.7) / .91)
    center = [0 if wide_hat else .6, top - .45 * span]
    return {key: raster(faces, texture, size * SS / span, center, size, True)
            for key, size in (('', 64), ('_l', 96), ('_big', 192))}


def render(data):
    texture = decode_atlas(data)

    frames = list(animate(data))
    # Одна камера на весь цикл. Иначе шевеление плеч было бы видно как скольжение ног.
    view = rotation([6, 17, 0])
    for frame in frames:
        frame[..., :3] = (frame[..., :3] - [8, -12, 8]) @ view.T
    coords = np.concatenate(frames)[..., :2].reshape(-1, 2)
    lo, hi = coords.min(axis=0), coords.max(axis=0)
    scale = .91 * SIZE * SS / max(hi[1] - lo[1], 2 * abs(lo[0]), 2 * abs(hi[0]))
    center = [0, lo[1] + .45 * SIZE * SS / scale]
    strip = [raster(frame, texture, scale, center) for frame in frames]
    assert len({f.tobytes() for f in strip}) >= FRAMES // 2, "Анимация не меняет позу"
    return np.hstack(strip)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--create-models', action='store_true', help='перезаписать проекты из моделей боя')
    parser.add_argument('--hero', choices=HEROES, help='обработать одного героя')
    args = parser.parse_args()
    TEXTURES.mkdir(parents=True, exist_ok=True)
    DESIGN.mkdir(parents=True, exist_ok=True)
    for name in ([args.hero] if args.hero else HEROES):
        path = DESIGN / ('lobby_' + name + '.bbmodel')
        if args.create_models:
            path.write_text(json.dumps(project(name), indent=1, ensure_ascii=False) + '\n', encoding='utf-8')
        data = json.loads(path.read_text(encoding='utf-8'))
        write_png(TEXTURES / f'hero_{name}.png', render(data))
        for suffix, pixels in portraits(data).items():
            write_png(PACK / f'textures/item/tile_hero_{name}{suffix}.png', pixels)
        print(f'{name}: {FRAMES} frames, {SIZE}px')


if __name__ == '__main__':
    main()
