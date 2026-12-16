"""Компактные панели лагеря. Запуск: python tools/camp_panels.py resourcepack."""
import json
import sys
from pathlib import Path

import numpy as np

import gui_bg
import gui_wood
from gui_art import read_png, write_png


# Порядок глифов основных экранов задаёт gui_bg.SCREENS, семейства — CampSection.
PAGES = ("hero profile catalog upgrade recipes builds play collections artifacts item_card "
         "builds_match watch history chests arenas quests season collections_heroes collections_relics "
         "leaders achievements gifts gift_choice").split()
PAGES += [f"hero_{i}_{state}" for i in range(4) for state in ("open", "locked")]


def compact_panel(textures, name):
    if name in gui_bg.WOOD:
        tiles = [read_png(textures / f"{name}_{k}.png") for k in range(4)]
        image = np.vstack((np.hstack(tiles[:2]), np.hstack(tiles[2:])))
        image = image.reshape(222, 2, 176, 2, 4).mean(axis=(1, 3)).round().astype(np.uint8)
    else:
        image = read_png(textures / f"{name}.png")
    # Все клики остаются в исходных шести рядах. Возвращаем нижний кант сразу под навигацию.
    return np.concatenate((image[:126], image[-6:]))


def trade_panel(cards):
    canvas = gui_bg.tab_screen("collections" if cards else "shop", height=gui_bg.META_SHOP_HEIGHT)
    for slot in [9, 13, 20, 22, 24, 29, 31, 33, 40 if cards else 17]:
        gui_bg.slot(canvas, slot)
    return render_panel(canvas)


def render_panel(canvas):
    pixels = gui_bg.gui_relief.render(canvas)
    return pixels.reshape(canvas.h, canvas.r, canvas.w, canvas.r, 3).mean(axis=(1, 3))


def build(root):
    pack = root / "assets/backpackarena"
    textures = pack / "textures/gui"
    out = textures / "sections"
    out.mkdir(exist_ok=True)
    providers = [json.loads((pack / "font/gui.json").read_text())["providers"][0]]

    def add(name, glyph, pixels):
        write_png(out / f"{name}.png", pixels)
        providers.append(dict(type="bitmap", file=f"backpackarena:gui/sections/{name}.png",
                              ascent=13, height=gui_bg.META_SHOP_HEIGHT, chars=[chr(glyph)]))

    for name in PAGES:
        add(name, 0xE000 + gui_bg.SCREENS.index(name), compact_panel(textures, name))
    add("daily_offers", 0xE029, trade_panel(False))
    add("rarity_cards", 0xE02A, trade_panel(True))
    grid = gui_wood.screen(19, height=gui_bg.META_SHOP_HEIGHT)
    gui_wood.cells(grid, range(54))
    add("build_detail", 0xE02B, render_panel(grid))
    for name, glyph, source in [("arena_items", 0xE02C, "artifacts"), ("chest_reward", 0xE02D, "history"),
                                ("upgrade_collection", 0xE02E, "collections")]:
        providers.append(dict(type="bitmap", file=f"backpackarena:gui/sections/{source}.png",
                              ascent=13, height=gui_bg.META_SHOP_HEIGHT, chars=[chr(glyph)]))
    (pack / "font/camp_sections.json").write_text(json.dumps(dict(providers=providers), indent=2) + chr(10))


if __name__ == "__main__":
    build(Path(sys.argv[1]))
