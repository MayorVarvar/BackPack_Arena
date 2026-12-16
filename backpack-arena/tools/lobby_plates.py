"""OpenGL-плашки лагеря: дерево, кожа и латунь с тем же освещением, что у инвентаря."""
from pathlib import Path
import numpy as np

from gui_art import write_png
from gui_relief import RCanvas, render
from gui_wood import button, hexc

def build(out):
    out.mkdir(parents=True, exist_ok=True)
    for key, width, height, color in (
            ('action', 116, 27, '#82562c'), ('tab', 72, 23, '#402c24'), ('side', 32, 32, '#48332a')):
        canvas = RCanvas(width, height, 2, np.random.default_rng(82))
        button(canvas, 0, 0, width, height, hexc(color), bright=key == 'action')
        write_png(out / ('plate_' + key + '.png'), render(canvas))

if __name__ == '__main__':
    build(Path(__file__).resolve().parents[1] / 'resourcepack/assets/backpackarena/textures/gui/lobby')
