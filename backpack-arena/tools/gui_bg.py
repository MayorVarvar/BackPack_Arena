"""Фоны меню в стиле макета: картинка 176x222 под окно сундука на 6 рядов.

Фон рисуется глифом шрифта backpackarena:gui в заголовке окна (см. GuiTheme.java), поэтому
он ложится поверх серой текстуры сундука, но под предметами. Пустые слоты меню — прозрачные
предметы backpackarena:blank, так что виден фон.

usage: python tools/gui_bg.py resourcepack
"""
import json
import numpy as np
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
from svg2png import png  # noqa: E402
import gui_relief  # noqa: E402
import gui_wood  # noqa: E402
from gui_art import write_png  # noqa: E402

W, H = 176, 222
META_SHOP_HEIGHT = 132  # Шесть рядов меню и нижняя рамка, см. ArenaMenuStyle.CHEST_SHOP_HEIGHT.
META_SHOP_GLYPH = '\uE028'  # GuiTheme.META_SHOP; E01B принадлежит старой высокой панели.


def hexc(s, a=255):
    return (int(s[1:3], 16), int(s[3:5], 16), int(s[5:7], 16), a)


def canvas():
    """Все фоновые элементы остаются привязаны к сетке слотов в координатах GUI."""
    return gui_wood.lobby(17)


def rect(px, x0, y0, x1, y1, fill, border=None, shade=None):
    px.fill(x0, y0, x1, y1, normalized(fill))
    if border is not None:
        px.outline(x0, y0, x1, y1, normalized(border), 1)


def normalized(rgba):
    return np.array(rgba[:3], dtype=float) / 255


def slot_box(s):
    """Клетка слота меню: левый верх рамки 18x18."""
    c, r = s % 9, s // 9
    return 7 + 18 * c, 17 + 18 * r


def tile(px, slots, color, border):
    """Кнопка-плитка на один или несколько слотов: узор, светлая рамка, тёмная кайма."""
    xs = [slot_box(s)[0] for s in slots]
    ys = [slot_box(s)[1] for s in slots]
    x0, y0, x1, y1 = min(xs), min(ys), max(xs) + 18, max(ys) + 18
    rect(px, x0, y0, x1, y1, hexc('#0c0c0d'), None)
    color_tile(px, x0 + 1, y0 + 1, x1 - x0 - 2, y1 - y0 - 2, hexc(color), hexc(border))

def slot(px, s):
    gui_wood.socket(px, *slot_box(s))


# Большие плитки 3x2 слота в стиле плиточных меню: узор, светлая рамка, тёмная полоса с подписью.
# Иконка раздела — предмет в верхнем среднем слоте плитки (tools/ui_icons.py, 24 px).
BIG = {
    'green': ('#1fae4b', '#63de89'), 'purple': ('#7a3fe4', '#a77dff'), 'orange': ('#f08a12', '#ffbb5e'),
    'red': ('#d8343c', '#ff7d83'), 'blue': ('#2f74d8', '#7fb0ff'), 'gray': ('#2b2b2e', '#55555a'),
}
# (колонка 0..2, строка 0..2, цвет, подпись); порядок колонок/строк = MainMenu.TILES
BIG_LAYOUTS = {
    'play': [
        (0, 0, 'green', 'Тренировка'), (1, 0, 'red', 'Дуэль'), (2, 0, 'blue', 'Обучение'),
        (1, 1, 'gray', 'Смотреть'),
    ],
}


def mix(c, k):
    """Осветление (k > 0) или затемнение (k < 0) цвета."""
    if k >= 0:
        return tuple(round(v + (255 - v) * k) for v in c[:3]) + (255,)
    return tuple(round(v * (1 + k)) for v in c[:3]) + (255,)


def big_tile(px, col, row, color, label):
    tone = {'green': 'g', 'purple': 'u', 'orange': 'o', 'red': 'r', 'blue': 'b', 'gray': 'w'}[color]
    gui_wood.big(px, col, row, tone, label)


def big_menu(name):
    px = canvas()
    for col, row, color, label in BIG_LAYOUTS[name]:
        big_tile(px, col, row, color, label)
    return px


def color_tile(px, x0, y0, w, h, base, edge, label=None, strip=True, bright=False):
    # Эмаль притемнена, чтобы золотая рамка и пиктограмма оставались читаемы на любом фоне.
    enamel = normalized(base) * 0.58 + np.array([0.055, 0.035, 0.012])
    gui_wood.button(px, x0, y0, x0 + w, y0 + h, enamel, label, bright=bright)


def slot_xy(col, row):
    return 7 + 18 * col, 17 + 18 * row


# герои для фонов выбора героя: id, имя, цвет (как в heroes.yml)
HEROES = [('bastion', 'Бастион', '#4F7FA8'), ('elma', 'Эльма', '#C8562A'),
          ('bortnik', 'Бортник', '#B8901E'), ('silva', 'Сильва', '#4E8A2A')]
HERO_COLS = [1, 3, 5, 7]


def hero_screen(selected, locked):
    """Выбор героя (HeroMenu): крупный герой, опыт, способность, уникальные предметы, характеристики,
    кубик и плитки героев, «Новые герои», «Назад» / «Играть» («Открыть») / арена."""
    px = canvas()
    hid, name, color = HEROES[selected]
    block(px, 0, 0, 3, 2, color, dim=locked)
    block(px, 4, 0, 4, 0, 'g')
    trough(px, 5, 0, 8)
    block(px, 4, 1, 6, 1, 'b')
    block(px, 7, 1, 8, 1, 'y')
    cells(px, range(22, 27))
    block(px, 0, 3, 0, 3, 'w')
    for i, (_, _, c) in enumerate(HEROES):
        block(px, HERO_COLS[i], 3, HERO_COLS[i] + 1, 3, c, bright=i == selected, dim=i != selected)
    block(px, 0, 4, 8, 4, 'w', 'Новые герои', dim=True)
    block(px, 0, 5, 1, 5, 'w', 'Назад')
    block(px, 2, 5, 6, 5, 'y' if locked else 'g', 'Открыть' if locked else 'Играть')
    block(px, 7, 5, 8, 5, 'r')
    return px


def chests_screen():
    """Сундуки: три большие плитки, ряд «Мои сундуки», полоса и этапы ежедневных трофеев, «Назад»."""
    px = canvas()
    for col, color, label in ((0, 'green', 'Бесплатный'), (1, 'orange', 'Путь побед'), (2, 'purple', 'Трофеи')):
        big_tile(px, col, 0, color, label)
    x, y = slot_xy(0, 2)
    color_tile(px, x + 1, y + 1, 34, 16, hexc('#2b2b2e'), hexc('#55555a'), 'Мои')
    for c in range(2, 9):
        slot(px, 18 + c)
    x, y = slot_xy(0, 3)
    color_tile(px, x + 1, y + 1, 160, 16, mix(hexc('#7a3fe4'), -0.35), hexc('#a77dff'), 'Ежедневные трофеи')
    for c in range(1, 7):
        slot(px, 36 + c)
    x, y = slot_xy(0, 5)
    rect(px, x, y, x + 36, y + 18, hexc('#0c0c0d'), None)
    color_tile(px, x + 1, y + 1, 34, 16, hexc('#2b2b2e'), hexc('#55555a'), 'Назад')
    return px


# арены по порядку arenas.yml: цвет плитки и подпись (short)
ARENAS = [('green', 'Площадка'), ('blue', 'Рынок'), ('purple', 'Волшебник'),
          ('orange', 'Пасека'), ('green', 'Чаща'), ('red', 'Кузница')]


def arenas_screen():
    """Арены: шесть больших плиток 3x2, полоса кубков, «Назад»."""
    px = canvas()
    for i, (color, label) in enumerate(ARENAS):
        big_tile(px, i % 3, i // 3, color, label)
    x, y = slot_xy(0, 4)
    color_tile(px, x + 1, y + 1, 160, 16, mix(hexc('#b8860b'), -0.35), hexc('#ffd24a'))
    x, y = slot_xy(0, 5)
    rect(px, x, y, x + 36, y + 18, hexc('#0c0c0d'), None)
    color_tile(px, x + 1, y + 1, 34, 16, hexc('#2b2b2e'), hexc('#55555a'), 'Назад')
    return px


def strip(px, row, c0, c1, color, label=None):
    """Широкая плитка в одну строку слотов c0..c1 включительно."""
    x, y = slot_xy(c0, row)
    w = 18 * (c1 - c0 + 1)
    rect(px, x, y, x + w, y + 18, hexc('#0c0c0d'), None)
    base, edge = TILES[color]
    color_tile(px, x + 1, y + 1, w - 2, 16, hexc(base) if label else mix(hexc(base), -0.35), hexc(edge), label)


def quests_screen():
    """Квесты (QuestsMenu): три задания дня (плитки 3x2, полосу прогресса рисуют предметы bar_*),
    испытания сезона, сезонный дар, «Сезон», нижние вкладки."""
    px = canvas()
    for col, color in enumerate(('g', 'b', 'o')):
        block(px, 3 * col, 0, 3 * col + 2, 1, color)
    strip(px, 2, 0, 8, 'u', 'Испытания сезона')
    cells(px, range(27, 35))
    strip(px, 4, 0, 1, 'y', 'Дар')
    cells(px, range(38, 43))
    strip(px, 4, 7, 8, 'u', 'Сезон')
    nav(px, 'events')
    return px


def season_screen():
    """Сезон (SeasonMenu): звезда и полоса сезона, 27 уровней наград, уровень и опыт, нижние вкладки."""
    px = canvas()
    block(px, 0, 0, 0, 0, 'y')
    strip(px, 0, 1, 8, 'u', 'Сезонный пропуск')
    cells(px, range(9, 36))
    block(px, 0, 4, 0, 4, 'y')
    trough(px, 1, 4, 8)
    nav(px, 'events')
    return px


# Раскладки экранов: 6 строк по 9 слотов, как в draw() меню.
#   .  фон (пустая панель или предмет без клетки)   #  клетка слота
#   w  серая плитка  u фиолетовая  g зелёная  o оранжевая  r красная  b синяя  y золотая
TILES = {
    'w': ('#2b2b2e', '#55555a'), 'u': ('#7a3fe4', '#a77dff'), 'g': ('#1fae4b', '#63de89'),
    'o': ('#f08a12', '#ffbb5e'), 'r': ('#d8343c', '#ff7d83'), 'b': ('#2f74d8', '#7fb0ff'),
    'y': ('#b8860b', '#ffd24a'),
}
MASKS = {
    'hero': ['.........', '.........', '#########', '#########', '#########', '....y....'],
    'profile': ['.........', '....b....', '.........', '#########', '#########', '#########'],
    'catalog': ['.........', '#########', '#########', '#########', '#########', 'WWwOOOw..'],
    'upgrade': ['.........', '#########', '#########', '#########', '#########', 'WWwBBBw..'],
    'backpack': ['#########'] * 6,
    'builds_match': ['.........', '#########', '#########', '#########', '.........', 'WW.GGG...'],
    'watch': ['.........', '#########', '#########', '#########', '.........', 'WW.......'],
    'history': ['.........', '#########', '#########', '#########', '.........', 'WW.......'],
    'recipes': ['###w#....', '###w#....', '###w#....', '###w#....', '###w#....', 'WWw...w..'],
    'builds': ['.........', '#########', '#########', '#########', '.........', 'WW.......'],
    'artifacts': ['.........', '#########', '#########', '#########', '.........', 'WW.......'],
    'item_card': ['.........', '..#y.###.', '.#######.', '.####....', '.####....', 'WW.......'],
}
# порядок = глифы , , ... (GuiTheme.java)
SCREENS = ['main_menu', 'shop', 'hero', 'relic', 'unique', 'results', 'profile', 'catalog', 'upgrade', 'backpack',
           'recipes', 'builds', 'play', 'collections', 'artifacts', 'item_card'] + [
    'hero_%d_%s' % (i, s) for i in range(4) for s in ('open', 'locked')] + [
    'builds_match', 'watch', 'history', 'meta_shop', 'chests', 'arenas', 'quests', 'season',
    'collections_heroes', 'collections_relics', 'leaders', 'achievements', 'results_loss', 'results_draw', 'gifts', 'gift_choice']  # \uE018, \uE019, \uE01A  #  + 2*i + locked


# подписи широких кнопок: (экран, строка) → текст; заглавная буква маски = широкая плитка того же цвета
WIDE_LABELS = {
    ('catalog', 5, 3): 'Рецепты', ('upgrade', 5, 3): 'Карточки',
    ('builds_match', 5, 3): 'Сохранить',
}
BACK_ROW = 5  # «Назад» — широкая плитка в колонках 0–1 нижней строки (WW)


def from_mask(mask, name=''):
    px = canvas()
    for r, row in enumerate(mask):
        c = 0
        while c < 9:
            ch = row[c]
            s = r * 9 + c
            if ch.isupper() and ch.lower() in TILES:
                end = c
                while end < 9 and row[end] == ch:
                    end += 1
                x0, y0 = slot_box(s)
                base, edge = TILES[ch.lower()]
                rect(px, x0, y0, x0 + 18 * (end - c), y0 + 18, hexc('#0c0c0d'), None)
                label = WIDE_LABELS.get((name, r, c))
                if label is None and ch == 'W' and c == 0 and r == BACK_ROW:
                    label = 'Назад'
                color_tile(px, x0 + 1, y0 + 1, 18 * (end - c) - 2, 16, hexc(base), hexc(edge), label)
                c = end
                continue
            if ch == '#':
                slot(px, s)
            elif ch in TILES:
                tile(px, [s], *TILES[ch])
            c += 1
    return px


# ---------------------------------------------------------------- экраны вкладок (Hud.java)

TONES = dict(TILES, k=('#1a1a1d', '#3a3a3f'))


def block(px, c0, r0, c1, r1, color, label=None, bright=False, dim=False):
    """Плитка на прямоугольник слотов: колонки c0..c1, строки r0..r1 включительно; color — ключ TONES или #hex."""
    x0, y0 = slot_xy(c0, r0)
    if color == 'k':
        gui_wood.socket(px, x0, y0, c1 - c0 + 1, r1 - r0 + 1)
        return
    x1, y1 = slot_xy(c1 + 1, r1 + 1)
    rect(px, x0, y0, x1, y1, hexc('#0c0c0d'), None)
    if color.startswith('#'):
        base, edge = hexc(color), mix(hexc(color), 0.35)
    else:
        base, edge = hexc(TONES[color][0]), hexc(TONES[color][1])
    if dim:
        base, edge = mix(base, -0.45), mix(edge, -0.3)
    color_tile(px, x0 + 1, y0 + 1, x1 - x0 - 2, y1 - y0 - 2, base, edge, label, bright=bright)


def trough(px, c0, row, c1):
    gui_wood.trough(px, c0, row, c1)


def cells(px, slots):
    for s in slots:
        slot(px, s)


# нижние вкладки Hud.Tab: имя, колонки
NAV = (('shop', 0, 1), ('collections', 2, 3), ('battle', 4, 4), ('profile', 5, 6), ('events', 7, 8))


def nav(px, active):
    for name, c0, c1 in NAV:
        block(px, c0, 5, c1, 5, 'y' if name == active else 'w', bright=name == active)


def top(px):
    """Верхняя полоса Hud.top: уровень, опыт, кубки, монеты, самоцветы."""
    block(px, 0, 0, 0, 0, 'b')
    trough(px, 1, 0, 3)
    block(px, 5, 0, 5, 0, 'y')
    block(px, 6, 0, 7, 0, 'y')
    block(px, 8, 0, 8, 0, 'g')


def tab_screen(active, *, height=H):
    px = gui_wood.screen(17, height=height)
    top(px)
    nav(px, active)
    return px


def battle_screen():
    """«Битва» (MainMenu): арены, квесты, герой, сундуки, сезон, лидеры, «Играть», сборки."""
    px = tab_screen('battle')
    block(px, 0, 1, 1, 2, 'r', 'Арены')
    block(px, 0, 3, 1, 3, 'b')
    block(px, 2, 1, 6, 3, '#3a2d5c')
    block(px, 7, 1, 8, 2, 'o')
    block(px, 7, 3, 8, 3, 'u')
    block(px, 0, 4, 1, 4, 'y')
    block(px, 2, 4, 6, 4, 'g', 'Играть')
    block(px, 7, 4, 8, 4, 'w')
    return px


def collections_screen(view):
    """«Коллекции» (CollectionsMenu): вкладки предметы / герои / артефакты / рецепты, листание, сетка 9x3."""
    px = tab_screen('collections')
    for i, color in enumerate(('o', 'r', 'u', 'b')):
        block(px, 2 * i, 1, 2 * i + 1, 1, color, bright=i == view, dim=i < 3 and i != view)
    block(px, 8, 1, 8, 1, 'w')
    cells(px, range(18, 45))
    return px


def meta_shop_screen():
    """«Магазин» (MetaShopMenu): сундуки за самоцветы, товары за монеты, товар дня, обмен, улучшения."""
    px = tab_screen('shop', height=META_SHOP_HEIGHT)
    for i, (color, label) in enumerate((('#B87333', 'Бронзовый'), ('#8F99A4', 'Серебряный'), ('#C9A227', 'Золотой'))):
        block(px, 3 * i, 1, 3 * i + 2, 2, color, label)
    block(px, 0, 3, 1, 3, 'b')
    block(px, 2, 3, 3, 3, 'b')
    block(px, 4, 3, 5, 3, 'u')
    block(px, 6, 3, 8, 3, 'r')
    block(px, 0, 4, 3, 4, 'g')
    block(px, 4, 4, 5, 4, 'y')
    block(px, 6, 4, 8, 4, 'u')
    return px


def profile_screen():
    """«Профиль» (ProfileMenu): шапка, рейтинг, бои, герои, вкладки «История / Достижения / Сборки»."""
    px = canvas()
    slot(px, 0)
    block(px, 1, 0, 3, 0, 'w')
    block(px, 4, 0, 5, 0, 'b')
    block(px, 6, 0, 6, 0, 'y')
    block(px, 7, 0, 8, 0, 'g')
    block(px, 0, 1, 0, 1, 'w')
    for c in (1, 3, 5, 7):
        block(px, c, 1, c + 1, 1, 'k')
    block(px, 1, 2, 4, 2, 'g')
    block(px, 5, 2, 8, 2, 'r')
    block(px, 0, 3, 0, 3, 'w')
    block(px, 1, 3, 2, 3, 'k')
    block(px, 3, 3, 4, 3, 'k')
    block(px, 5, 3, 8, 3, 'u')
    for c in (0, 3, 6):
        block(px, c, 4, c + 2, 4, 'w')
    nav(px, 'profile')
    return px


def leaders_screen():
    """Таблица лидеров (LeadersMenu): сезон и сортировка, пьедестал, места 4-21, своё место, все / онлайн."""
    px = canvas()
    block(px, 0, 0, 4, 0, 'u')
    block(px, 5, 0, 6, 0, 'w')
    block(px, 7, 0, 8, 0, 'w')
    block(px, 1, 1, 2, 1, '#8F99A4')
    block(px, 3, 1, 5, 1, 'y', bright=True)
    block(px, 6, 1, 7, 1, '#B87333')
    cells(px, range(18, 36))
    block(px, 0, 4, 4, 4, 'g')
    block(px, 5, 4, 6, 4, 'w')
    block(px, 7, 4, 8, 4, 'w')
    nav(px, 'battle')
    return px


def achievements_screen():
    """Достижения (AchievementsMenu): категории, очки, ступени 9x3, «Назад», «Забрать всё», «Все»."""
    px = canvas()
    cells(px, range(0, 6))
    block(px, 6, 0, 8, 0, 'g')
    cells(px, range(9, 36))
    block(px, 0, 4, 1, 4, 'w', 'Назад')
    block(px, 3, 4, 5, 4, 'g')
    block(px, 7, 4, 8, 4, 'w')
    nav(px, 'profile')
    return px


def shop_screen():
    """Магазин матча (ShopMenu): герой, жизни, победы, обзор, соперник, золото; «Обновить», пять карточек
    товаров (предмет, ценник, метка рецепта), «В бой!»; кузнец и изгнание; рецепты, реликвии, сборки;
    «Рюкзак»."""
    px = canvas()
    block(px, 0, 0, 0, 0, 'w')
    block(px, 1, 0, 1, 0, 'r')
    block(px, 2, 0, 2, 0, 'y')
    block(px, 3, 0, 4, 0, 'w')
    block(px, 5, 0, 6, 0, 'u')
    block(px, 7, 0, 8, 0, 'y')
    block(px, 0, 1, 1, 2, 'b')
    for c in range(2, 7):
        block(px, c, 1, c, 3, 'k')
    block(px, 7, 1, 8, 2, 'g', 'В бой!')
    block(px, 0, 3, 1, 3, 'w')
    block(px, 7, 3, 8, 3, 'r')
    block(px, 0, 4, 1, 4, 'w')
    cells(px, range(38, 43))
    block(px, 7, 4, 8, 4, 'w')
    block(px, 0, 5, 8, 5, 'o', 'Рюкзак')
    return px


# вердикт итогов раунда: цвет полосы и подпись (ResultsMenu, GuiTheme.results)
VERDICTS = {'win': ('g', 'Победа!'), 'loss': ('r', 'Поражение'), 'draw': ('y', 'Ничья')}


def results_screen(outcome):
    """Итоги раунда (ResultsMenu): вердикт, «Вы» против соперника, полосы урона, блока и лечения
    навстречу друг другу, золото, крафт, «Дальше», жизни, победы."""
    px = canvas()
    color, label = VERDICTS[outcome]
    block(px, 0, 0, 8, 0, color, label)
    block(px, 0, 1, 3, 1, 'g', 'Вы')
    block(px, 5, 1, 8, 1, 'r', 'Соперник')
    for row in (2, 3, 4):
        trough(px, 0, row, 3)
        block(px, 4, row, 4, row, 'k')
        trough(px, 5, row, 8)
    block(px, 0, 5, 1, 5, 'y')
    block(px, 2, 5, 2, 5, 'u')
    block(px, 3, 5, 5, 5, 'g', 'Дальше')
    block(px, 6, 5, 6, 5, 'r')
    block(px, 7, 5, 8, 5, 'y')
    return px


def relic_screen():
    """Выбор реликвии (RelicMenu): полоса, три карточки (реликвия и отметка выбора), ваши реликвии,
    «Взять», все реликвии."""
    px = canvas()
    block(px, 0, 0, 8, 0, 'u', 'Реликвия')
    for c in (2, 4, 6):
        block(px, c, 2, c, 3, 'k')
    block(px, 0, 4, 0, 4, 'w')
    cells(px, range(37, 40))     # economy.yml max-relics: 3
    block(px, 6, 4, 8, 4, 'g', 'Взять')
    block(px, 0, 5, 0, 5, 'w')
    cells(px, range(46, 54))
    return px


def unique_screen():
    """Выбор уникального предмета (UniqueMenu): полоса и золото, две карточки, «Обновить», «Взять»."""
    px = canvas()
    block(px, 0, 0, 7, 0, 'y', 'Уникальный предмет')
    block(px, 8, 0, 8, 0, 'y')
    for c in (3, 5):     # economy.yml unique-choices: 2 — UniqueMenu.slots(2)
        block(px, c, 2, c, 3, 'k')
    block(px, 1, 4, 3, 4, 'b')
    block(px, 5, 4, 7, 4, 'g', 'Взять')
    return px


def gifts_screen(choice):
    px = canvas()
    if choice:
        block(px, 0, 0, 8, 0, 'u', 'Дар сезона')
        cells(px, (20, 22, 24, 29, 31, 33))
        block(px, 0, 4, 2, 4, 'w')
        block(px, 6, 4, 8, 4, 'g', 'Взять дар')
    else:
        block(px, 0, 0, 6, 0, 'u', 'Дары сезона')
        block(px, 7, 0, 8, 0, 'y')
        cells(px, (10, 12, 14, 16, 19, 21, 23, 25, 28, 30, 32, 34))
        block(px, 0, 4, 2, 4, 'w')
        cells(px, (39, 40, 41))
        block(px, 6, 4, 8, 4, 'g', 'Улучшить')
        block(px, 0, 5, 1, 5, 'w', 'Назад')
    return px


SCREEN_FUNCS = {
    'relic': relic_screen, 'unique': unique_screen,
    'shop': shop_screen, 'results': lambda: results_screen('win'),
    'results_loss': lambda: results_screen('loss'), 'results_draw': lambda: results_screen('draw'),
    'main_menu': battle_screen, 'meta_shop': meta_shop_screen, 'profile': profile_screen,
    'collections': lambda: collections_screen(0), 'collections_heroes': lambda: collections_screen(1),
    'collections_relics': lambda: collections_screen(2), 'leaders': leaders_screen,
    'achievements': achievements_screen, 'gifts': lambda: gifts_screen(False), 'gift_choice': lambda: gifts_screen(True),
}


# экраны матча в стиле «Дерево и кожа» (tools/gui_wood.py): фон 352x444 — четыре глифа 176x222
# (атлас шрифта 256x256, больше в один глиф не влезает), каждый рисуется на 88x111 GUI px.
# Левый верхний — прежний символ экрана, остальные три — 0xE100 + 3 * (номер среди WOOD) + 0..2;
# порядок вывода и сдвиги — GuiTheme.tiled().
# порядок закреплён: номер n в GuiTheme.tiled(); новые экраны — только в конец
WOOD = ['shop', 'relic', 'unique', 'results', 'backpack', 'results_loss', 'results_draw',
        'main_menu', 'play', 'arenas', 'builds'] + ['hero_%d_%s' % (i, s) for i in range(4) for s in ('open', 'locked')]
assert sorted(WOOD) == sorted(gui_wood.SCREENS)
TILE_W, TILE_H = 176, 222
DARK_CHEST = (34, 21, 13, 255)          # подложка окна сундука: края сглаженных иконок смешиваются с ней


def tiles(name):
    img = gui_wood.build(name)
    for k in range(4):
        y, x = divmod(k, 2)
        yield k, img[y * TILE_H:(y + 1) * TILE_H, x * TILE_W:(x + 1) * TILE_W]


def minecraft_overrides(root):
    """Тёмная подложка окна сундука и пустая надпись «Инвентарь» — её место занимает табличка фона."""
    gui = root / 'assets/minecraft/textures/gui/container'
    gui.mkdir(parents=True, exist_ok=True)
    (gui / 'generic_54.png').write_bytes(png(256, 256, [[DARK_CHEST] * 256 for _ in range(256)]))
    lang = root / 'assets/minecraft/lang'
    lang.mkdir(parents=True, exist_ok=True)
    for code in ('en_us', 'ru_ru', 'uk_ua'):
        (lang / (code + '.json')).write_text(json.dumps({'container.inventory': ''}) + chr(10), encoding='utf-8')


def main():
    root = Path(sys.argv[1])
    pack = root / 'assets/backpackarena'
    out = pack / 'textures/gui'
    out.mkdir(parents=True, exist_ok=True)
    providers = [{'type': 'space', 'advances': {
        '': -1, '': -8, '': -16, '': -32, '': -64, '': -128}}]
    for i, name in enumerate(SCREENS):
        if name in gui_wood.SCREENS:
            j = WOOD.index(name)
            chars = [chr(0xE000 + i)] + [chr(0xE100 + 3 * j + k) for k in range(3)]
            for k, tile in tiles(name):
                write_png(out / ('%s_%d.png' % (name, k)), tile)
                providers.append({'type': 'bitmap', 'file': 'backpackarena:gui/%s_%d.png' % (name, k),
                                  'ascent': 13 if k < 2 else 13 - TILE_H // 2, 'height': TILE_H // 2,
                                  'chars': [chars[k]]})
            (out / (name + '.png')).unlink(missing_ok=True)
            continue
        if name.startswith('hero_'):
            _, idx, state = name.split('_')
            px = hero_screen(int(idx), state == 'locked')
        elif name == 'chests':
            px = chests_screen()
        elif name == 'arenas':
            px = arenas_screen()
        elif name == 'quests':
            px = quests_screen()
        elif name == 'season':
            px = season_screen()
        elif name in SCREEN_FUNCS:
            px = SCREEN_FUNCS[name]()
        else:
            px = big_menu(name) if name in BIG_LAYOUTS else from_mask(MASKS[name], name)
        # Одиночный глиф помещается в атлас 256×256 при 1 texel/GUI px.
        rendered = gui_relief.render(px).reshape(px.h, px.r, px.w, px.r, 3).mean(axis=(1, 3))
        write_png(out / (name + '.png'), rendered)
        glyph = META_SHOP_GLYPH if name == 'meta_shop' else chr(0xE000 + i)
        providers.append({'type': 'bitmap', 'file': 'backpackarena:gui/' + name + '.png',
                          'ascent': 13, 'height': px.h, 'chars': [glyph]})
    (pack / 'font').mkdir(exist_ok=True)
    (pack / 'font/gui.json').write_text(json.dumps({'providers': providers}, indent=2) + chr(10), encoding='utf-8')
    minecraft_overrides(root)
    from camp_panels import build as build_camp_panels
    build_camp_panels(root)
    print('gui:', len(SCREENS), 'фонов, из них', len(WOOD), 'в стиле «Дерево и кожа»')


if __name__ == '__main__':
    main()
