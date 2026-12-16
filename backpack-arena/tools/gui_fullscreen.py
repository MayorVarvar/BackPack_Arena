"""Макет рюкзака на весь экран: сцена 960x540 GUI px (1080p при масштабе интерфейса 2), окно сундука
176x222 по центру (клетки двигать нельзя), вокруг — разделы в стиле «Дерево и кожа».

Раскладка: слева «Статистика» (строки с иконками), реликвии и сеты; справа уровень героя с опытом,
витрина с 3D-героем в полный рост и карточка «Следующий бой»; сверху золото, жизни, победы, раунд;
снизу подсказки. Важное стоит вплотную к окну: при масштабе 4 на 1080p виден только центр 480x270.
За панелями — сцена: закатное небо, освещённые горы, лес из 3D-ёлок, палатка и костёр (item_render).

Числа и имена на макете — пример: в игре их пишет заголовок окна текстом поверх фона.
Запуск: python tools/gui_fullscreen.py out.png
"""
import math
import sys
from pathlib import Path

import numpy as np

import gui_art
import gui_relief
import gui_wood as gw
import hero_bust
import hero_pixel
import pixel_digits
import item_models
import item_render as ir
import smooth_font
from gui_art import hexc, leather, value_noise

SW, SH = 960, 540
R = 2
WX, WY = (SW - gw.W) // 2, (SH - gw.H) // 2          # окно сундука: 392, 159
PACK = Path(__file__).parent.parent / 'resourcepack/assets/backpackarena/textures/item'

PANEL = hexc('#24170e')
ROW = hexc('#2f1f13')
INK = hexc('#eef2f2')
DIM = hexc('#9fb2b8')
GOLD = hexc('#f2c14e')
SHADOW = PANEL * 0.4
BIG = []        # (x, y, текст, цвет, высота) крупных чисел: рисуются гладким шрифтом после рельефа


# ---------------------------------------------------------------- сцена

def fbm1(n, rng, octaves=5, scale=0.004):
    x = np.arange(n)
    out = np.zeros(n)
    amp, freq = 1.0, scale
    for _ in range(octaves):
        pts = rng.normal(size=int(n * freq) + 3)
        out += amp * np.interp(x * freq, np.arange(len(pts)), pts)
        amp *= 0.5
        freq *= 2.1
    return out


def sky(H, W, rng):
    t = np.linspace(0, 1, H)[:, None, None]
    top, mid, low = hexc('#121a33'), hexc('#3a3352'), hexc('#d0703a')
    u = np.clip((t - 0.5) / 0.5, 0, 1)
    img = np.where(t < 0.5, top + (mid - top) * (t / 0.5), mid + (low - mid) * u ** 1.4)
    img = np.repeat(img, W, 1)
    stars = (rng.random((H, W)) > 0.9992) & (np.arange(H)[:, None] < H * 0.4)
    img[stars] = hexc('#fff4d8') * rng.uniform(0.5, 1.0, stars.sum())[:, None]
    return img


def mountains(img, rng, base, amp, color, snow, haze, scale):
    """Хребет из вершин разной формы: несимметричные склоны, плечи-отроги, левый склон освещён,
    правый в тени, гребень петляет, край рваный, снежные шапки. Возвращает маску хребта."""
    H, W = img.shape[:2]
    count = int(W / (amp * 1.1)) + 3
    xs = np.sort(rng.uniform(-amp * 0.5, W + amp * 0.5, count))
    tops = base - amp * rng.uniform(0.3, 1.0, count)
    kl, kr = rng.uniform(0.6, 1.5, count), rng.uniform(0.6, 1.5, count)
    # плечи: рядом с частью вершин — отрог пониже
    extra = rng.random(count) < 0.5
    side = rng.choice((-1, 1), count)
    xs = np.concatenate([xs, (xs + side * amp * rng.uniform(0.25, 0.45, count))[extra]])
    tops = np.concatenate([tops, (tops + amp * rng.uniform(0.15, 0.3, count))[extra]])
    kl = np.concatenate([kl, kl[extra] * 1.2])
    kr = np.concatenate([kr, kr[extra] * 1.2])
    jag = fbm1(W, rng, scale=0.03) * amp * 0.035
    yy, xx = np.mgrid[0:H, 0:W]
    rock = value_noise(H, W, 14, 14, rng) * 0.6 + value_noise(H, W, 5, 5, rng) * 0.4
    mask = np.zeros((H, W), bool)
    for i in np.argsort(tops):
        x, top = xs[i], tops[i]
        down = yy - top
        reach = np.where(xx < x, (x - xx) * kl[i], (xx - x) * kr[i])
        inside = (down >= reach + jag[None, :]) & (down >= 0)
        if not inside.any():
            continue
        wander = amp * 0.08 * np.sin(down / amp * 4 + i) + down * 0.15 * np.sin(i * 1.7)
        dx = xx - x - wander
        lit = 0.42 + 0.58 / (1 + np.exp(np.clip(dx / 2.5, -50, 50)))
        shade = 1 - 0.45 * np.clip(down / amp, 0, 1)
        col = color[None, None, :] * (lit * shade * (0.85 + 0.3 * rock))[..., None] * 1.25
        cap = down < amp * (0.16 + 0.12 * rock) * (1.0 - 0.6 * (top > base - amp * 0.6))
        col = np.where(cap[..., None], snow * (lit * (0.8 + 0.25 * rock))[..., None], col)
        col = col * (1 - haze) + img * haze
        img[inside] = col[inside]
        mask |= inside
    return mask


def sprite(mesh, w, h, unit, roll=0.0):
    return ir.render(mesh, w, h, unit, roll, margin=0.3, outline=0.6)


def paste(img, spr, cx, by, dark=1.0, tint=None):
    """Спрайт RGBA float: центр по x = cx, низ = by (в texel)."""
    sh, sw = spr.shape[:2]
    x0, y0 = int(cx - sw / 2), int(by - sh)
    H, W = img.shape[:2]
    xs, ys = slice(max(0, x0), min(W, x0 + sw)), slice(max(0, y0), min(H, y0 + sh))
    part = spr[ys.start - y0:ys.stop - y0, xs.start - x0:xs.stop - x0]
    rgb = part[..., :3] * dark
    if tint is not None:
        rgb = rgb * (1 - tint[1]) + tint[0] * tint[1]
    a = part[..., 3:4]
    img[ys, xs] = img[ys, xs] * (1 - a) + rgb * a


def pine(seed):
    m = ir.Model(seed)
    m.cylinder(0, 0, 0, 6, 1.1, '#4a3020')
    for y0, y1, r in ((4, 15, 7.5), (10, 21, 6), (16, 27, 4.2)):
        m.solid(((-r, r), (y0, y1), (-r, r)),
                lambda x, y, z, y0=y0, y1=y1, r=r: np.hypot(x, z) <= r * (y1 - y) / (y1 - y0),
                lambda x, y, z: ir.mix('#2f5a34', -0.25) if (int(x * 2 + z * 3 + y) % 5 == 0) else '#2f5a34')
    return m


def tent(seed=77, cloth='#cdb894', flag='#b8342a'):
    """Палатка из ткани: мягкие складки, шов по коньку, тёплый свет во входе, стойки и вымпел."""
    m = ir.Model(seed)

    def inside(x, y, z):
        half = (13 - y) * 10 / 13 * (1 - 0.025 * np.sin(z * 0.8))
        return (np.abs(x) <= half) & (np.abs(z) <= 9) & (y >= 0)

    def color(x, y, z):
        return ir.mix(cloth, -0.1 * (1 - y / 13) - (0.12 if y > 12 else 0))
    m.solid(((-10.5, 10.5), (0, 13), (-9.2, 9.2)), inside, color, jit=0.0)
    m.recolor(lambda x, y, z: z > 7.5 and abs(x) < (9.5 - y) * 0.48 and y < 9, '#ffb352')
    for zc in (9.5, -9.5):
        m.cylinder(0, zc, 0, 14.5, 0.45, '#5a3a22')
    m.extrude([(0.4, 14.4), (4.2, 13.6), (0.4, 12.8)], 9.3, 9.7, flag)
    return m


def fog(img, y, thick, color, alpha, rng):
    """Полоса тумана: мягкая по высоте, неровная по ширине (шум только вдоль x — без полос)."""
    H, W = img.shape[:2]
    yy = np.arange(H)[:, None]
    n = fbm1(W, rng, scale=0.003)
    tear = 0.55 + 0.45 * (n - n.min()) / (np.ptp(n) + 1e-6)
    f = np.exp(-((yy - y) / thick) ** 2) * tear[None, :] * alpha
    img[:] = img * (1 - f[..., None]) + color * f[..., None]


def night_sky(H, W, rng):
    t = np.linspace(0, 1, H)[:, None, None]
    top, mid, low = hexc('#060b16'), hexc('#142036'), hexc('#3c3a56')
    img = np.where(t < 0.45, top + (mid - top) * (t / 0.45), mid + (low - mid) * np.clip((t - 0.45) / 0.3, 0, 1))
    img = np.repeat(img, W, 1)
    stars = (rng.random((H, W)) > 0.9985) & (np.arange(H)[:, None] < H * 0.42)
    img[stars] = hexc('#e8f0ff') * rng.uniform(0.35, 1.0, stars.sum())[:, None]
    yy, xx = np.mgrid[0:H, 0:W]
    moon = np.hypot(xx - W * 0.2, yy - H * 0.14)
    img += hexc('#9fb8e0')[None, None, :] * np.exp(-(moon / (H * 0.18)) ** 2)[..., None] * 0.18
    img[moon < H * 0.028] = hexc('#f0f2e6')
    return img


def lantern(img, x, y, r, k=1.0, color='#ffaa50', core='#ffe2a0'):
    """Огонёк фонаря, окна или светлячка с ореолом."""
    H, W = img.shape[:2]
    x0, x1, y0, y1 = max(0, int(x - r * 6)), min(W, int(x + r * 6)), max(0, int(y - r * 6)), min(H, int(y + r * 6))
    yy, xx = np.mgrid[y0:y1, x0:x1]
    d = np.hypot(xx - x, yy - y)
    img[y0:y1, x0:x1] += hexc(color)[None, None, :] * (np.exp(-(d / (r * 2.2)) ** 2) * 0.5 * k)[..., None]
    img[y0:y1, x0:x1][d < r * 0.5] = hexc(core)


def scene_backdrop(rng):
    H, W = SH * R, SW * R
    img = night_sky(H, W, rng)
    haze = hexc('#33405a')
    far = mountains(img, rng, H * 0.56, H * 0.28, hexc('#3a4a68'), hexc('#a8b8cc'), 0.4, 0.003)
    fog(img, H * 0.55, H * 0.04, haze, 0.55, rng)
    ridge = mountains(img, rng, H * 0.66, H * 0.2, hexc('#24324a'), hexc('#7d8ea6'), 0.25, 0.005)
    trees = [sprite(ir.Mesh(pine(s)), 60, 100, 2) for s in (5, 6, 7)]
    night = (hexc('#0c1a22'), 0.55)
    lake0, lake1 = int(H * 0.72), int(H * 0.83)
    top = np.where(ridge.any(0), ridge.argmax(0), H)
    # лес взбирается по склонам: мелкие тёмные ёлки ниже линии снега
    tiny = [t_[::4, ::4] for t_ in trees]
    for x in range(0, W, 5):
        t0 = top[x]
        if t0 >= lake0 - 20:
            continue
        for _ in range(2):
            y = t0 + (lake0 - t0) * rng.uniform(0.35, 1.0)
            paste(img, tiny[rng.integers(3)], x + rng.integers(-3, 3), y, 0.45, (hexc('#14202c'), 0.45))
    yy, xx2 = np.mgrid[0:H, 0:W]
    # деревня на склоне: домики с тёплыми окнами
    for hx in (1520, 1560, 1610, 1655, 1700, 1745, 1590, 1680):
        hy = int(top[hx] + (lake0 - top[hx]) * rng.uniform(0.45, 0.8))
        img[hy - 10:hy, hx - 8:hx + 8] = hexc('#121820')
        for k in range(8):
            img[hy - 10 - k, hx - 9 + k:hx + 9 - k] = hexc('#1e1616')
        lantern(img, hx - 2, hy - 5, 2.5, 0.8)
    fog(img, H * 0.655, H * 0.03, haze, 0.5, rng)
    # дальний берег: тёмный лес на кромке воды
    img[int(H * 0.69):lake0] = hexc('#0e1a20')
    for x in range(0, W, 12):
        t_ = trees[x % 3][::3, ::3]
        paste(img, t_, x + rng.integers(-4, 4), lake0 - rng.integers(0, 4), 0.5, night)
    # озеро: отражение берега и гор с рябью, лунная дорожка
    for y in range(lake0, lake1):
        src = 2 * lake0 - y - 1
        shift = int(3 * np.sin(y * 0.9) + 2 * np.sin(y * 0.37))
        row = np.roll(img[src], shift, axis=0)
        k = (y - lake0) / (lake1 - lake0)
        img[y] = row * (0.55 - 0.2 * k) + hexc('#0a1624') * (0.45 + 0.2 * k)
    xx = np.arange(W)
    for y in range(lake0, lake1, 3):
        path = np.exp(-((xx - W * 0.2) / (W * (0.02 + 0.05 * (y - lake0) / (lake1 - lake0)))) ** 2)
        wave = (rng.random(W) > 0.6) * path
        img[y] += hexc('#9fb8e0') * wave[:, None] * 0.35
    # ближний берег: земля, ряды ёлок, фонари на тропе
    g0 = lake1
    gh = H - g0
    grass = 0.8 + 0.12 * value_noise(gh, W, 6, 30, rng) + 0.1 * value_noise(gh, W, 2, 6, rng)
    t = np.linspace(0, 1, gh)[:, None, None]
    img[g0:] = (hexc('#16201a') * (1 - t) + hexc('#0b110d') * t) * grass[..., None]
    # тропа от нижнего края к воде: утоптанная земля, сужается вдаль
    for y in range(g0, H):
        k = (y - g0) / gh
        cx = W * 0.5 + np.sin(k * 3) * W * 0.04
        half = 20 + 140 * k
        xs = np.arange(W)
        a = np.clip((half - np.abs(xs - cx)) / 12, 0, 1) * 0.6
        dirt = hexc('#3a3022') * (0.8 + 0.3 * grass[y - g0])[:, None]
        img[y] = img[y] * (1 - a[:, None]) + dirt * a[:, None]
    camp = ((40 * R, 250 * R), (740 * R, 950 * R))           # поляны под лагерем: без ёлок

    def clear(x):
        return any(a <= x <= b for a, b in camp)
    small = [t_[::2, ::2] for t_ in trees]
    for x in range(0, W, 22):
        if 380 * R < x < 580 * R or clear(x):
            continue
        paste(img, small[x % 3], x + rng.integers(-8, 8), g0 + rng.integers(4, 14), 0.5, night)
    for x in range(0, W, 44):
        if 330 * R < x < 630 * R or clear(x):
            continue
        paste(img, trees[x % 3], x + rng.integers(-10, 10), H * 0.95 + rng.integers(0, 16), 0.6, (night[0], 0.4))
    for x, y in ((90, 455), (160, 470), (300, 468), (680, 470), (760, 458), (850, 474), (930, 462)):
        lantern(img, x * R, y * R, 3 * R)
    # валуны на берегу и у тропы, светлячки над травой
    for i, (bx, by, sc) in enumerate(((410, 478, 4), (556, 476, 3), (385, 535, 5), (585, 538, 4))):
        spr = hero_pixel.rock(i).rgba(sc)
        cx, cy, rx = bx * R, by * R, spr.shape[1] * 0.55
        ys, xs = slice(int(cy - 14), min(H, int(cy + 10))), slice(int(cx - rx), int(cx + rx))
        gy, gx = np.mgrid[ys, xs]
        img[ys, xs] *= 1 - 0.6 * np.exp(-(((gx - cx) / rx) ** 2 + ((gy - cy) / 8) ** 2))[..., None]
        paste(img, spr, cx, cy + 2, 0.8)
    for _ in range(40):
        fx, fy = rng.uniform(0, W), rng.uniform(g0 + 10, H - 10)
        lantern(img, fx, fy, rng.uniform(2, 3.5), 0.6, '#b8f070', '#eaffb0')
    # лагерь у краёв: палатки и костры на полянах, свет ложится на землю
    light = np.zeros((H, W))
    for fx, fy in ((200 * R, 522 * R), (800 * R, 517 * R)):
        light += np.exp(-(((xx2 - fx) / (90 * R)) ** 2 + ((yy - fy) / (40 * R)) ** 2))
    img += hexc('#ff8a30')[None, None, :] * light[..., None] * 0.35
    tents = [hero_pixel.tent().rgba(5), hero_pixel.tent('canvas2').rgba(5)]
    paste(img, tents[0], 120 * R, 524 * R, 0.8)
    paste(img, tents[1], 900 * R, 526 * R, 0.8)
    fire = hero_pixel.campfire().rgba(5)
    for fx, fy in ((200 * R, 522 * R), (800 * R, 517 * R)):
        lantern(img, fx, fy - 30, 8 * R, 0.8)
        paste(img, fire, fx, fy)
        for _ in range(7):                                       # искры над огнём
            sx, sy = fx + rng.integers(-30, 30), fy - rng.integers(110, 200)
            img[sy:sy + 4, sx:sx + 4] = hexc('#ffc060') * rng.uniform(0.6, 1.0)
    return np.clip(img, 0, 1)


# ---------------------------------------------------------------- панели

GLASS = hexc('#081014')       # тёмное стекло панелей: сквозь него видна сцена
FRAME = hexc('#34464e')       # тонкая рамка
TILE = hexc('#0c161a')


def icon(c, name, x, y, size=10):
    img = gui_art.read_png(PACK / (name + '.png')).astype(float) / 255
    n = int(size * c.r)
    k = img.shape[0] // n
    img = img[:n * k, :n * k].reshape(n, k, n, k, 4)
    a = img[..., 3:4].mean((1, 3))
    rgb = (img[..., :3] * img[..., 3:4]).mean((1, 3)) / np.maximum(a, 1e-6)
    X, Y = c.t(x), c.t(y)
    c.img[Y:Y + n, X:X + n] = c.img[Y:Y + n, X:X + n] * (1 - a) + rgb * a
    c.hgt[Y:Y + n, X:X + n] += a[..., 0] * 0.8


def glass(c, x0, y0, x1, y1, alpha=0.84, frame=FRAME, fill=GLASS, corners=False):
    """Полупрозрачная тёмная панель с тонкой рамкой и латунными уголками."""
    c.drop_shadow(x0, y0, x1, y1, depth=2, strength=0.4)
    c.blend(x0, y0, x1, y1, fill, alpha)
    c.outline(x0, y0, x1, y1, frame, 1)
    if corners:
        for x, y in ((x0, y0), (x1 - 3, y0), (x0, y1 - 3), (x1 - 3, y1 - 3)):
            gw.brass_plate(c, x, y, x + 3, y + 3)


def header(c, x, y, title, right=None, x1=None):
    """Заголовок раздела: латунная метка и золотая подпись; справа — плашка-акцент."""
    c.fill(x, y, x + 1.5, y + 8, gw.BRASS_LIGHT)
    c.shine(x, y, x + 1.5, y + 8, 1.0)
    c.text(x + 5, y + 0.5, title.upper(), GOLD, shadow=GLASS)
    if right and x1:
        w = gui_art.text_width(right) + 8
        c.outline(x1 - w, y - 1.5, x1, y + 9.5, GOLD * 0.8, 1)
        c.blend(x1 - w + 0.5, y - 1, x1 - 0.5, y + 9, hexc('#2a2210'), 0.8)
        c.text(x1 - w + 4, y + 0.5, right, GOLD, shadow=GLASS)


def tile(c, x0, y0, x1, y1, icon_name, label, value):
    """Плитка статистики: иконка и подпись сверху, крупное число снизу (как «Игры 343»)."""
    glass(c, x0, y0, x1, y1, alpha=0.7, frame=hexc('#26363c'), fill=TILE, corners=False)
    icon(c, icon_name, x0 + 2, y0 + 2, 8)
    c.text(x0 + 12, y0 + 2.5, label, DIM, shadow=GLASS)
    pixel_digits.draw(c, x0 + 5, y0 + 15, value, INK, 1.5, GLASS)


def bar(c, x0, y, x1, frac, color, h=3):
    c.fill(x0, y, x1, y + h, hexc('#0a0604'))
    c.outline(x0 - 0.5, y - 0.5, x1 + 0.5, y + h + 0.5, hexc('#3a2c1c'), 1)
    xm = x0 + (x1 - x0) * frac
    c.fill(x0, y, xm, y + h, color)
    c.cushion(x0, y, xm, y + h, 0.4, 1.0)
    c.shine(x0, y, xm, y + h, 0.4)


def pill(c, x0, y0, x1, label, value, icon_name):
    """Плашка забега: иконка, подпись мелко, число крупно."""
    glass(c, x0, y0, x1, y0 + 20, corners=False)
    icon(c, icon_name, x0 + 4, y0 + 5)
    c.text(x0 + 17, y0 + 6.5, label, DIM, shadow=GLASS)
    color = GOLD if icon_name == 'price_common' else INK
    c.text(x1 - 6 - 2 * gui_art.text_width(value), y0 + 3, value, color, shadow=GLASS, scale=2)


# Раскладка под масштаб интерфейса 3 на 1080p (видно 640x360 GUI px: x 160..800, y 90..450):
# слева статистика и реликвии, по центру окно (рюкзак и хранилище), справа уровень, герой и бой.
L0, L1 = 168, 384
R0, R1 = 576, 792
TOP, BOTTOM = 140, 385
TEAL = hexc('#3e7a86')
TS = 1.5                     # масштаб подписей
TABS = ('Рюкзак', 'Магазин', 'Герои', 'Сборки', 'Реликвии')


def tw(text, scale=TS):
    return gui_art.text_width(text) * scale


def title(c, x, y, text, right=None, x1=None):
    """Заголовок панели крупными золотыми буквами; справа — плашка-счётчик."""
    c.text(x, y, text.upper(), GOLD, shadow=GLASS, scale=TS)
    if right and x1:
        w = tw(right) + 10
        c.blend(x1 - w, y - 2.5, x1, y + 12.5, hexc('#2a2210'), 0.85)
        c.outline(x1 - w, y - 2.5, x1, y + 12.5, GOLD * 0.75, 1)
        c.text(x1 - w + 5, y, right, GOLD, shadow=GLASS, scale=TS)


def boxed(c, x0, y0, x1, y1, active=False):
    c.blend(x0, y0, x1, y1, hexc('#18343c') if active else hexc('#0c161c'), 0.92)
    c.outline(x0, y0, x1, y1, TEAL if active else FRAME, 1)


def menu_row(c, y0=114):
    """Вкладки отдельными кнопками (текущая подсвечена), рядом счётчики забега: иконка и число."""
    x = L0
    for t in TABS:
        w = tw(t) + 18
        boxed(c, x, y0, x + w, y0 + 20, t == 'Рюкзак')
        c.text(x + w / 2, y0 + 5, t, INK if t == 'Рюкзак' else DIM, shadow=GLASS, center=True, scale=TS)
        x += w + 4
    x += 8
    for name, value, color in (('clock', '7', INK), ('diamond_sword', '4/10', INK),
                               ('healing_potion', '3', INK), ('price_common', '12', GOLD)):
        w = tw(value) + 26
        boxed(c, x, y0, x + w, y0 + 20)
        icon(c, name, x + 5, y0 + 4, 12)
        c.text(x + 21, y0 + 5, value, color, shadow=GLASS, scale=TS)
        x += w + 4


STATS = (('iron_sword', 'Урон/с', '18,4'), ('shield', 'Защита', '12'), ('iron_chestplate', 'Блок', '5'),
         ('healing_potion', 'Лечение', '2,1'), ('swiftness_potion', 'Стамина', '9/12'), ('diamond', 'Крит', '15%'))


def stats(c):
    """Статистика одной панелью: сетка 2x3 с тонкими разделителями, иконка и подпись, под ними число."""
    glass(c, L0, TOP, L1, 272)
    title(c, L0 + 9, TOP + 7, 'Статистика')
    gx0, gy0, cw, ch = L0 + 5, TOP + 24, (L1 - L0 - 10) / 2, 35
    for i, (ic, label, value) in enumerate(STATS):
        col, row = i % 2, i // 2
        x, y = gx0 + col * cw, gy0 + row * ch
        icon(c, ic, x + 5, y + 4, 12)
        c.text(x + 21, y + 5, label, DIM, shadow=GLASS, scale=TS)
        pixel_digits.draw(c, x + 21, y + 18, value, INK, 1.5, GLASS)
    for row in (1, 2):
        c.fill(gx0 + 2, gy0 + row * ch - 1, L1 - 7, gy0 + row * ch - 0.5, FRAME * 0.8)
    c.fill(gx0 + cw - 0.5, gy0 + 3, gx0 + cw, gy0 + 3 * ch - 4, FRAME * 0.8)


def relics(c):
    glass(c, L0, 277, L1, BOTTOM)
    title(c, L0 + 9, 284, 'Реликвии', '2/5', L1 - 8)
    c.blend(L0 + 6, 302, L1 - 6, 324, hexc('#04090b'), 0.5)
    for i in range(5):
        x = L0 + 9 + i * 41
        cell(c, x, 304, rarity=('epic', 'uncommon', None, None, None)[i])
    icon(c, 'amethyst_shard', L0 + 10, 305, 16)
    icon(c, 'diamond', L0 + 51, 305, 16)
    for i, (name, frac, val) in enumerate((('Пасечник', 2 / 3, '2/3'), ('Кузнец', 0.5, '1/2'))):
        y = 332 + 26 * i
        c.text(L0 + 9, y, name, INK, shadow=GLASS, scale=TS)
        c.text(L1 - 9 - tw(val), y, val, INK, shadow=GLASS, scale=TS)
        bar(c, L0 + 9, y + 14, L1 - 9, frac, GOLD)


def hero_cards(c):
    """Справа: уровень с именем и классом, ниже место под героя, внизу «Следующий бой»."""
    glass(c, R0, TOP, R1, 190)
    c.text(R0 + 12, TOP + 8, 'Ур.', GOLD, shadow=GLASS, scale=TS)
    pixel_digits.draw(c, R0 + 13, TOP + 22, '3', INK, 2, GLASS)
    c.fill(R0 + 38, TOP + 7, R0 + 38.5, TOP + 40, FRAME)
    c.text(R0 + 46, TOP + 6, 'Бастион', INK, shadow=GLASS, scale=2.5)
    w = tw('Защитник') + 14
    c.blend(R0 + 46, TOP + 27, R0 + 46 + w, TOP + 41, hexc('#123844'), 0.95)
    c.outline(R0 + 46, TOP + 27, R0 + 46 + w, TOP + 41, TEAL, 1)
    c.text(R0 + 53, TOP + 30, 'Защитник', hexc('#bfe8f0'), shadow=GLASS, scale=TS)
    c.text(R1 - 10 - tw('40%'), TOP + 30, '40%', INK, shadow=GLASS, scale=TS)
    bar(c, R0 + 12, TOP + 45, R1 - 12, 0.4, GOLD)
    glass(c, R0, 330, R1, BOTTOM)
    title(c, R0 + 12, 337, 'Следующий бой')
    c.text(R0 + 26, 352, 'Эльма', INK, shadow=GLASS, scale=2.5)
    c.text(R1 - 12 - tw('ур. 3'), 356, 'ур. 3', GOLD, shadow=GLASS, scale=TS)
    c.text(R0 + 26, 372, '4 победы · 2 жизни', DIM, shadow=GLASS, scale=TS)


def hints(c):
    glass(c, L0, 391, R1, 409)
    c.text(480, 395, 'ЛКМ — взять и поставить   ·   ПКМ — повернуть   ·   на Продать — продать', DIM,
           shadow=GLASS, center=True, scale=TS)


def panels(c):
    menu_row(c)
    stats(c)
    relics(c)
    window(c)
    hero_cards(c)
    hints(c)


CELL = hexc('#26363c')
ITEMS = {('top', 0, 0): ('iron_sword', 'common'), ('top', 1, 0): ('shield', 'uncommon'),
         ('top', 3, 1): ('healing_potion', 'rare'), ('top', 4, 1): ('diamond', 'epic'),
         ('top', 6, 2): ('apple', 'common'), ('top', 2, 3): ('iron_chestplate', 'legendary'),
         ('top', 7, 4): ('swiftness_potion', 'rare'), ('inv', 0, 0): ('arrow_bundle', 'uncommon'),
         ('inv', 1, 0): ('amethyst_shard', 'epic'), ('bar', 0, 0): ('great_backpack', None)}
RARITY = {'common': hexc('#9aa4ad'), 'uncommon': hexc('#4cc05a'), 'rare': hexc('#4a90e0'),
          'epic': hexc('#a05ae0'), 'legendary': hexc('#f0b030')}


def cell(c, x, y, frame=CELL, glow=False, rarity=None):
    """Клетка: тёмное углубление со скруглёнными углами и светлым краем сверху; у предмета —
    подсветка редкости снизу и рамка её цвета; у выбранного слота хотбара — золотая черта."""
    c.blend(x + 0.5, y + 0.5, x + 17.5, y + 17.5, hexc('#04090b'), 0.75)
    c.inner_shadow(x + 0.5, y + 0.5, x + 17.5, y + 17.5, depth=3, strength=0.55)
    edge = RARITY[rarity] * 0.75 if rarity else frame
    if rarity:
        col = RARITY[rarity]
        c.blend(x + 1, y + 8, x + 17, y + 17, col, 0.12)
        c.blend(x + 1, y + 12, x + 17, y + 17, col, 0.18)
        c.fill(x + 2, y + 16, x + 16, y + 16.5, col * 0.9)
    c.fill(x + 1, y, x + 17, y + 0.5, edge)
    c.fill(x + 1, y + 17.5, x + 17, y + 18, edge * 0.8)
    c.fill(x, y + 1, x + 0.5, y + 17, edge)
    c.fill(x + 17.5, y + 1, x + 18, y + 17, edge * 0.8)
    c.fill(x + 1.5, y + 0.5, x + 16.5, y + 1, edge * 1.35)
    if glow:
        c.fill(x + 1, y + 16.5, x + 17, y + 17, GOLD * 0.8)


def window(c):
    """Окно сундука двумя панелями: «Рюкзак» (6x9) и «Хранилище» (3x9 и хотбар)."""
    x0, x1 = WX, WX + gw.W
    glass(c, x0, TOP, x1, WY + 125.5)
    title(c, x0 + 8, TOP + 7, 'Рюкзак', '7/54', x1 - 7)
    for r in range(6):
        for col in range(9):
            x, y = gw.top_frame(col, r)
            cell(c, x0 + x, WY + y, rarity=ITEMS.get(('top', col, r), (None, None))[1])
    glass(c, x0, WY + 126.5, x1, BOTTOM)
    c.text(x0 + 8, WY + 127, 'ХРАНИЛИЩЕ', GOLD, shadow=GLASS, scale=TS)
    for r in range(3):
        for col in range(9):
            x, y = gw.inv_frame(col, r)
            cell(c, x0 + x, WY + y, rarity=ITEMS.get(('inv', col, r), (None, None))[1])
    for col in range(9):
        x, y = gw.bar_frame(col)
        cell(c, x0 + x, WY + y + 1, hexc('#3e5660'), glow=col == 0)
    for (area, col, r), (name, _) in ITEMS.items():
        x, y = {'top': gw.top_frame, 'inv': gw.inv_frame, 'bar': lambda cc, rr: gw.bar_frame(cc)}[area](col, r)
        icon(c, name, x0 + x + 1, WY + y + 1 + (area == 'bar'), 16)


def showcase(img, rng):
    """Бастион прямо на сцене между карточкой уровня и «Следующим боем»: бюст в три четверти."""
    pic = hero_bust.bastion().rgba(3)
    cx, by = (R0 + R1) // 2 * R, 331 * R
    yy, xx = np.mgrid[by - 60:by, cx - 190:cx + 190]
    shade = np.exp(-(((xx - cx) / 170) ** 2 + ((yy - by) / 40) ** 2)) * 0.5
    img[by - 60:by, cx - 190:cx + 190] *= (1 - shade[..., None])
    paste(img, pic, cx, by)


def main():
    out = Path(sys.argv[1])
    rng = np.random.default_rng(31)
    c = gui_relief.RCanvas(SW, SH, R, rng)
    c.img = scene_backdrop(rng)
    panels(c)
    img = gui_relief.render(c)
    showcase(img, rng)
    gui_art.write_png(out, img)
    crop = img[90 * R:450 * R, 160 * R:800 * R]                # что видно при масштабе 3
    gui_art.write_png(out.with_name(out.stem + '_scale3.png'), crop)
    print(out, img.shape)


if __name__ == '__main__':
    main()
