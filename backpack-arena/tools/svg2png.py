"""Конвертер пиксельных SVG (rect 16x16) из макета в PNG-текстуры Minecraft.

usage: svg2png.py <mapping.json> <svg_dir> <pack_root> <svg_copy_dir>
mapping.json: {"<texture key>": "<asset id>", ...}
"""
import json
import re
import struct
import sys
import zlib
from pathlib import Path

RECT = re.compile(r'<rect\s+([^>]*?)/?>')
ATTR = re.compile(r'(\w[\w-]*)="([^"]*)"')


def parse(svg_text):
    vb = re.search(r'viewBox="0 0 (\d+) (\d+)"', svg_text)
    w, h = int(vb.group(1)), int(vb.group(2))
    px = [[(0, 0, 0, 0)] * w for _ in range(h)]
    for m in RECT.finditer(svg_text):
        a = dict(ATTR.findall(m.group(1)))
        fill = a.get('fill', '#000000')
        if not re.fullmatch(r'#[0-9a-fA-F]{6}', fill):
            raise ValueError('unsupported fill ' + fill)
        alpha = round(float(a.get('fill-opacity', a.get('opacity', '1'))) * 255)
        rgba = (int(fill[1:3], 16), int(fill[3:5], 16), int(fill[5:7], 16), alpha)
        x, y = int(float(a.get('x', 0))), int(float(a.get('y', 0)))
        for yy in range(y, y + int(float(a['height']))):
            for xx in range(x, x + int(float(a['width']))):
                if 0 <= xx < w and 0 <= yy < h:
                    px[yy][xx] = rgba
    return w, h, px


def png(w, h, px):
    raw = b''.join(b'\x00' + b''.join(bytes(p) for p in row) for row in px)

    def chunk(t, d):
        return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)

    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def ascii_art(px):
    return '\n'.join(''.join('.' if p[3] == 0 else '#' for p in row) for row in px)


def main():
    mapping = json.loads(Path(sys.argv[1]).read_text(encoding='utf-8'))
    svg_dir, pack, svg_copy = Path(sys.argv[2]), Path(sys.argv[3]), Path(sys.argv[4])
    tex = pack / 'assets/backpackarena/textures/item'
    models = pack / 'assets/backpackarena/models/item'
    items = pack / 'assets/backpackarena/items'
    for d in (tex, models, items, svg_copy):
        d.mkdir(parents=True, exist_ok=True)
    for key, asset in sorted(mapping.items()):
        text = (svg_dir / (asset + '.svg')).read_text(encoding='utf-8')
        w, h, px = parse(text)
        (tex / (key + '.png')).write_bytes(png(w, h, px))
        (svg_copy / (key + '.svg')).write_text(text, encoding='utf-8')
        (models / (key + '.json')).write_text(json.dumps(
            {'parent': 'minecraft:item/generated', 'textures': {'layer0': 'backpackarena:item/' + key}}, indent=2) + '\n')
        (items / (key + '.json')).write_text(json.dumps(
            {'model': {'type': 'minecraft:model', 'model': 'backpackarena:item/' + key}}, indent=2) + '\n')
    print('textures:', len(mapping))


if __name__ == '__main__':
    if len(sys.argv) == 3 and sys.argv[1] == '--ascii':
        print(ascii_art(parse(Path(sys.argv[2]).read_text(encoding='utf-8'))[2]))
    else:
        main()
