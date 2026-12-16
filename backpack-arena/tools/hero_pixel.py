"""Пиксельные портреты героев бюстом (66x60 пикселей) для витрины на экране рюкзака.

Рисуем слоями масок материалов; у каждого материала палитра из 5 тонов. Объём даёт светотень:
край сверху-слева светлее, снизу-справа темнее, плюс свет «шара» (volume). Фигура обводится
тёмным контуром. Фон — карточка с рамками и гербом класса.
"""
import numpy as np

from gui_art import hexc

W, H = 66, 60
CX = 33.5

RAMPS = {
    'steel': ('#363f48', '#525e69', '#76828d', '#9ca7b1', '#c6cfd6'),
    'steel_hi': ('#4a5560', '#6c7883', '#949fa9', '#bcc6ce', '#e0e6ea'),
    'blue': ('#14233f', '#1f365e', '#2c4f88', '#3e68aa', '#5a86c4'),
    'gold': ('#5e3f12', '#8e6420', '#c4952e', '#e8bf52', '#fde596'),
    'skin': ('#82523a', '#b0764f', '#d4986c', '#e8b488', '#f6cfa6'),
    'beard': ('#2e1c10', '#47301c', '#62422a', '#7c5636', '#966c46'),
    'dark': ('#12161c', '#1a1e24', '#22282f', '#2c333b', '#363e47'),
    'white': ('#b8c2c8', '#d0d8de', '#e4eaee', '#f0f4f6', '#ffffff'),
    'iris': ('#1e3a5a', '#2a5078', '#3a6a98', '#4c82b0', '#6a9cc8'),
    'chain': ('#2e353c', '#46505a', '#626d78', '#808b96', '#a2acb5'),
    'cloth': ('#4a3c2a', '#6e5c42', '#968058', '#b8a074', '#d6c298'),
    'canvas2': ('#2a3446', '#3c4a62', '#52647e', '#6a7e98', '#8496b0'),
    'wood': ('#2a1a10', '#42291a', '#5e3c24', '#7a5232', '#946a44'),
    'stone': ('#2a2e32', '#40454a', '#585e64', '#727980', '#8c939a'),
    'flame': ('#8a1e0e', '#c83a12', '#ee6a1a', '#ffa42e', '#ffd260'),
    'core': ('#ffb040', '#ffcc60', '#ffe08a', '#fff0b8', '#fffbe8'),
    'moss': ('#14240f', '#1e3416', '#2a461e', '#3a5a28', '#4c7034'),
    'robe': ('#6a2412', '#a03c24', '#d0663a', '#f08e52', '#ffb882'),
    'hair_red': ('#3e100c', '#6a1e14', '#962c1c', '#bc3e2a', '#de6448'),
    'hat': ('#260a06', '#42140e', '#601c14', '#7e281c', '#9c3a2a'),
    'ice': ('#24507e', '#3e7cc0', '#6aaee8', '#9cd6fc', '#dcf4ff'),
    'suit': ('#7e6e48', '#ac9a6c', '#d0bc88', '#ecdcae', '#fff4d4'),
    'straw': ('#5e4216', '#94702e', '#bc944a', '#dab872', '#f0d69a'),
    'veil': ('#0e0e10', '#18181a', '#222226', '#2e2e32', '#3c3c42'),
    'hood': ('#101e0a', '#1c3014', '#28441c', '#365c26', '#4a7a32'),
    'tunic': ('#2a5018', '#42762a', '#62a03e', '#86cc5c', '#acec84'),
    'leaf': ('#1e3a5a', '#2a5078', '#3a6a98', '#4c82b0', '#6a9cc8'),
    'green_iris': ('#1a3a10', '#285a18', '#3a7e24', '#56a03a', '#7cc45a'),
    'lip': ('#5a1a14', '#7e2a20', '#a43c2e', '#c4584a', '#de7a6a'),
    'red': ('#4a1010', '#741a18', '#a02a22', '#c84030', '#e05a40'),
}
METAL = ('steel', 'steel_hi', 'chain')
RIM = hexc('#a8c8ff')            # лунный контровой свет справа
OUTLINE = hexc('#0e1216')


class Sprite:
    def __init__(self, w=W, h=H):
        self.w, self.h = w, h
        self.mat = np.full((h, w), '', dtype=object)
        self.tone = np.full((h, w), -1)              # -1 — автосветотень, иначе фиксированный тон
        yy, xx = np.mgrid[0:h, 0:w]
        self.x, self.y = xx + 0.5, yy + 0.5
        self.noise = np.random.default_rng(w * 1000 + h).random((h, w))
        self.rim = False

    def put(self, mask, mat, tone=-1):
        self.mat[mask] = mat
        self.tone[mask] = tone

    def shade(self, mask, tone):
        """Фиксированный тон там, где уже лежит материал (линии, гравировка, блики)."""
        m = mask & (self.mat != '')
        self.tone[m] = tone

    def ellipse(self, cx, cy, rx, ry):
        return ((self.x - cx) / rx) ** 2 + ((self.y - cy) / ry) ** 2 <= 1

    def rect(self, x0, y0, x1, y1):
        return (self.x >= x0) & (self.x < x1) & (self.y >= y0) & (self.y < y1)

    def px(self, x, y, mat, tone=2):
        self.mat[y, x] = mat
        self.tone[y, x] = tone

    def volume(self, mask, mat, cx, cy, r):
        """Объём шара: свет сверху-слева, тень снизу-справа внутри маски."""
        d = (self.x - cx) * 0.7 + (self.y - cy) * 0.7
        m = mask & (self.mat == mat) & (self.tone < 0)
        self.tone[m & (d < -r * 0.5)] = 4
        self.tone[m & (d >= -r * 0.5) & (d < -r * 0.1)] = 3
        self.tone[m & (d > r * 0.35)] = 1
        self.tone[m & (d > r * 0.75)] = 0

    def colors(self):
        h, w = self.h, self.w
        out = np.zeros((h, w, 3))
        alpha = self.mat != ''
        for y in range(h):
            for x in range(w):
                m = self.mat[y, x]
                if not m:
                    continue
                t = self.tone[y, x]
                if t < 0:
                    def same(dx, dy):
                        yy, xx = y + dy, x + dx
                        return 0 <= yy < h and 0 <= xx < w and self.mat[yy, xx] == m
                    t = 2
                    if not same(0, -1) or not same(-1, 0):
                        t = 3
                    if not same(0, 1) or not same(1, 0):
                        t = 1 if t == 2 else 2
                if m in METAL and self.tone[y, x] < 0:
                    n = self.noise[y, x]                # кованая сталь: редкие вмятины и блики
                    t = max(0, t - 1) if n < 0.08 else (min(4, t + 1) if n > 0.95 else t)
                out[y, x] = hexc(RAMPS[m][t])
        pad = np.pad(alpha, 1)
        near = pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]
        edge = near & ~alpha
        if self.rim:
            right = alpha & ~pad[1:-1, 2:]
            out[right] = out[right] * 0.55 + RIM * 0.45
        out[edge] = OUTLINE
        return out, alpha | edge

    def rgba(self, scale):
        rgb, alpha = self.colors()
        img = np.concatenate([rgb, alpha[..., None].astype(float)], -1)
        return img.repeat(scale, 0).repeat(scale, 1)


def _rivet(s, x, y, mat='steel_hi'):
    s.px(x, y, mat, 4)
    s.px(x, y + 1, mat, 1)


def bastion():
    s = Sprite()
    # плюмаж: изгиб вверх и назад, перья прядями
    plume = s.ellipse(41, 7.4, 11, 4.6) | s.ellipse(49, 11.6, 6, 5.6) | s.ellipse(53, 17.6, 3.6, 4.8)
    s.put(plume, 'blue')
    s.volume(plume, 'blue', 42, 8, 10)
    strand = ((s.x - s.y * 0.7) % 3.2) < 0.9
    s.shade(plume & strand, 1)
    s.shade(plume & ~strand & (((s.x - s.y * 0.7) % 3.2) < 1.6) & (s.y < 12), 4)

    # корпус и наплечники из двух пластин с золотой каймой и заклёпками
    body = s.rect(6, 46, 61, H) & s.ellipse(CX, 68, 30, 26)
    s.put(body, 'steel')
    s.volume(body, 'steel', CX, 52, 20)
    for cx in (15, 52):
        low = s.ellipse(cx, 53, 10.6, 5.2)
        top = s.ellipse(cx, 47.4, 11.2, 6.6)
        s.put(low, 'steel')
        s.volume(low, 'steel', cx - 3, 51, 8)
        s.put(top, 'steel_hi')
        s.volume(top, 'steel_hi', cx - 3, 45, 9)
        s.put(top & (s.y > 51.6) & (s.y < 53.4), 'gold', 3)
        s.put(top & (s.y > 52.6) & (s.y < 53.4), 'gold', 1)
        s.shade(top & ~s.ellipse(cx, 47.4, 9.4, 5.0) & (s.y < 51), 1)      # гравированный кант
        s.shade(top & ~s.ellipse(cx, 47.4, 8.6, 4.4) & s.ellipse(cx, 47.4, 9.4, 5.0) & (s.y < 50), 4)
        for dx in (-6, 0, 6):
            _rivet(s, int(cx + dx), 46 if dx == 0 else 47, 'steel_hi')
        s.shade(low & (s.y > 56.4) & (s.y < 57.4), 0)
    # табард: синее полотно со складками, золотая кайма, герб — ромб с крестом
    tab = s.rect(22, 46, 45, H)
    s.put(tab, 'blue')
    s.shade(tab & ((s.x.astype(int) == 28) | (s.x.astype(int) == 39)), 1)
    s.shade(tab & ((s.x.astype(int) == 29) | (s.x.astype(int) == 40)), 3)
    s.put(s.rect(22, 46, 24, H) | s.rect(43, 46, 45, H), 'gold')
    s.shade(s.rect(23, 46, 24, H) | s.rect(44, 46, 45, H), 1)
    diamond = np.abs(s.x - CX) + np.abs(s.y - 53.5) <= 5.6
    s.put(diamond, 'gold')
    s.put(np.abs(s.x - CX) + np.abs(s.y - 53.5) <= 3.8, 'blue', 0)
    s.put(s.rect(33, 50.5, 35, 57) | s.rect(30, 53, 38, 55), 'gold', 4)

    # кольчуга на шее между горжетом и наплечниками
    for x0 in (16, 45):
        mail = s.rect(x0, 39, x0 + 6, 46)
        s.put(mail, 'chain')
        s.shade(mail & ((s.x.astype(int) + s.y.astype(int)) % 2 == 0), 1)
        s.shade(mail & ((s.x.astype(int) + s.y.astype(int)) % 4 == 1), 3)
    # вышитая кайма табарда: золотые стежки
    for y in range(47, H, 2):
        s.px(25, y, 'gold', 3)
        s.px(42, y, 'gold', 3)
    # горжет из трёх колец
    gor = s.rect(19, 38, 48, 47) & s.ellipse(CX, 42, 14.4, 6.8)
    s.put(gor, 'steel')
    s.volume(gor, 'steel', CX - 4, 40, 10)
    for y in (41, 44):
        s.shade(gor & s.rect(0, y, W, y + 1), 0)
        s.shade(gor & s.rect(0, y + 1, W, y + 2), 4)

    # шлем: купол, нащёчники с отверстиями, гребень, обруч с гравировкой и заклёпками, царапины
    dome = s.ellipse(CX, 24, 17.4, 17.8) & (s.y < 41)
    s.put(dome, 'steel')
    s.put(s.rect(16, 24, 24, 41) | s.rect(43, 24, 51, 41), 'steel')
    s.volume(dome | s.rect(16, 24, 51, 41), 'steel', CX - 5, 18, 14)
    for x, y in ((19, 31), (21, 31), (19, 34), (21, 34), (20, 37), (46, 31), (48, 31), (46, 34), (48, 34), (47, 37)):
        s.px(x, y, 'dark', 0)
    s.put(s.rect(32, 6.5, 34, 17), 'steel_hi', 4)
    s.put(s.rect(34, 7, 35, 17), 'steel', 0)
    band = s.rect(16.5, 15.5, 51, 19) & dome
    s.put(band, 'gold')
    s.shade(band & ((s.x.astype(int) % 4) == 0), 1)
    s.shade(band & s.rect(0, 15.5, W, 16.5), 4)
    for x in (20, 47):
        s.px(x, 17, 'white', 3)
    for x in (26, 41):                                               # камни в обруче
        s.put(s.rect(x, 16, x + 2, 18), 'iris', 4)
        s.px(x + 1, 17, 'iris', 1)
    for x, y in ((17, 22), (50, 22)):                                # шарниры забрала
        s.px(x, y, 'gold', 4)
        s.px(x, y + 1, 'gold', 1)
    for x, y in ((23, 9), (24, 10), (25, 11), (44, 11), (45, 12)):
        s.px(x, y, 'steel', 0)
    for x, y in ((22, 8), (21, 10), (20, 12)):
        s.px(x, y, 'steel_hi', 4)

    # лицо: кожа с тенью от обруча, брови, глаза с радужкой, наносник, усы, борода прядями
    face = s.rect(24, 19, 43, 38) & ~(s.rect(24, 36, 26, 38) | s.rect(41, 36, 43, 38))
    s.put(face, 'skin')
    s.volume(face, 'skin', 30, 25, 9)
    s.shade(face & s.rect(0, 19, W, 21), 1)
    s.shade(face & s.rect(0, 21, 26, 34), 1)
    for x0 in (26, 36):
        s.put(s.rect(x0, 23, x0 + 5, 25), 'beard', 1)
        s.put(s.rect(x0 + 1, 25, x0 + 4, 26), 'dark', 2)            # веко
        s.px(x0 + 1, 26, 'white', 2)
        s.px(x0 + 2, 26, 'iris', 3)
        s.px(x0 + 3, 26, 'iris', 1)
        s.px(x0 + 1, 27, 'white', 1)
        s.px(x0 + 2, 27, 'iris', 1)
        s.px(x0 + 3, 27, 'dark', 0)
    s.put(s.rect(32, 19, 35, 31), 'steel_hi')
    s.shade(s.rect(32, 19, 33, 31), 4)
    s.shade(s.rect(34, 19, 35, 31), 1)
    s.px(32, 31, 'skin', 1)
    s.px(33, 31, 'skin', 1)
    s.px(34, 31, 'skin', 0)
    s.px(28, 30, 'skin', 4)
    s.px(39, 30, 'skin', 3)
    beard = (s.rect(24, 33, 44, 41) & s.ellipse(CX, 33, 10.4, 8.4)) | s.rect(26, 32, 42, 34)
    s.put(beard, 'beard')
    s.shade(beard & ((s.x.astype(int) + s.y.astype(int)) % 3 == 0), 3)
    s.shade(beard & ((s.x.astype(int) * 2 + s.y.astype(int)) % 5 == 0), 1)
    s.put(s.rect(26, 32, 42, 33), 'beard', 4)                        # усы, блик
    s.px(25, 33, 'beard', 2)
    s.px(42, 33, 'beard', 2)
    for x, y in ((25, 31), (27, 32), (40, 31), (42, 32), (24, 30), (43, 30)):   # щетина
        s.px(x, y, 'skin', 1)
    s.px(28, 26, 'white', 4)                                          # блики в глазах
    s.px(38, 26, 'white', 4)
    s.put(s.rect(30, 35, 38, 36), 'dark', 0)                          # рот
    s.put(s.rect(31, 36, 37, 37), 'skin', 1)
    s.rim = True
    return s


# ---------------------------------------------------------------- пиксельный реквизит для фона

def tent(cloth='cloth'):
    """Палатка спереди 44x32: полотно с тенью справа, тёплый свет во входе, откинутые полы,
    стойка с вымпелом, колышки."""
    s = Sprite(44, 32)
    body = (s.y >= 3) & (s.y < 30) & (np.abs(s.x - 22) <= (s.y - 3) * 0.78)
    s.put(body, cloth)
    s.shade(body & (s.x < 22) & (np.abs(s.x - 22) > (s.y - 3) * 0.5), 3)
    s.shade(body & (s.x > 23) & (np.abs(s.x - 22) > (s.y - 3) * 0.45), 1)
    s.shade(body & (s.x > 23) & (np.abs(s.x - 22) > (s.y - 3) * 0.66), 0)
    for y in (12, 20):                                                    # провисание ткани
        s.shade(body & s.rect(0, y, 44, y + 1) & ((s.x.astype(int) % 3) != 0), 1)
    door = (s.y >= 13) & (s.y < 30) & (np.abs(s.x - 22) <= (s.y - 13) * 0.42)
    s.put(door, 'core')
    s.shade(door & (s.y > 24), 2)
    s.shade(door & (s.y > 27), 1)
    flap = (s.y >= 13) & (s.y < 30) & (np.abs(s.x - 22) > (s.y - 13) * 0.42) & (np.abs(s.x - 22) <= (s.y - 13) * 0.42 + 1.5)
    s.put(flap, cloth, 4)
    s.put(s.rect(21.5, 0, 22.5, 4), 'wood', 2)
    s.put(s.rect(22.5, 0, 27, 1) | s.rect(22.5, 1, 25, 2), 'red')
    for x in (3, 40):
        s.put(s.rect(x, 29, x + 1, 31), 'wood', 1)
    return s


def campfire():
    """Костёр 26x22: кольцо камней, скрещённые поленья, языки пламени с горячей сердцевиной."""
    s = Sprite(26, 22)
    for x in (3, 7.5, 13, 18.5, 23):
        s.put(s.ellipse(x, 19, 2.6, 1.9), 'stone')
    for k in (0.38, -0.38):
        log = (np.abs((s.y - 16.5) - (s.x - 13) * k) < 1.3) & (np.abs(s.x - 13) < 9)
        s.put(log, 'wood')
        s.shade(log & ((s.x.astype(int) % 4) == 0), 1)
    s.put(s.ellipse(13, 13, 2.2, 1.2), 'wood', 0)
    flame = (s.ellipse(13, 11, 5.2, 7.5) | s.ellipse(9.5, 9.5, 1.8, 4.2) | s.ellipse(16.5, 8.5, 1.8, 4.6)
             | s.ellipse(13, 4.5, 1.4, 3.2)) & (s.y < 16)
    s.put(flame, 'flame')
    s.put(s.ellipse(13, 12, 3.6, 5.2) & (s.y < 16), 'flame', 3)
    s.put(s.ellipse(13, 13.2, 2.2, 3.2) & (s.y < 16), 'core', 3)
    s.put(s.ellipse(13, 14, 1.2, 1.8) & (s.y < 16), 'core', 4)
    return s


PORTRAITS = {'bastion': bastion}


def card(w, h):
    """Фон карточки: тёмный сланец, двойная рамка, ромбовидный узор и герб класса (щит) за героем."""
    yy, xx = np.mgrid[0:h, 0:w]
    ring = np.minimum.reduce([xx, yy, w - 1 - xx, h - 1 - yy])
    img = np.repeat(np.repeat(hexc('#18222c')[None, None, :], h, 0), w, 1)
    lattice = ((xx + yy) % 8 == 0) | ((xx - yy) % 8 == 0)
    img[lattice] *= 1.12
    img[(ring == 2) | (ring == 4)] = hexc('#2a3a46')
    img[ring == 3] = hexc('#0e151b')
    img[ring < 2] = hexc('#22303a')
    # герб: щит-капля с ободком
    u, v = (xx - w / 2 + 0.5) / (w * 0.28), (yy - h * 0.36) / (h * 0.42)
    shield = (np.abs(u) <= 1) & (v >= -1) & (v <= 1 - np.abs(u) ** 2 * 0.0) & (np.abs(u) <= 1 - np.clip(v, 0, 1) ** 1.6)
    inner = (np.abs(u) <= 0.84) & (v >= -0.86) & (np.abs(u) <= 0.84 - np.clip(v + 0.1, 0, 1) ** 1.6 * 0.95)
    img[shield & ~inner] = hexc('#34485a')
    img[inner] = img[inner] * 1.2 + hexc('#0c1c30') * 0.3
    spot = np.exp(-(((xx - w / 2) / (w * 0.45)) ** 2 + ((yy - h * 0.45) / (h * 0.5)) ** 2))
    return img * (0.7 + 0.5 * spot[..., None])


def render(name, scale):
    """Портрет в texel: карточка и пиксельный бюст, каждый пиксель — scale x scale."""
    rgb, alpha = PORTRAITS[name]().colors()
    bg = card(W, H)
    img = np.where(alpha[..., None], rgb, bg)
    return img.repeat(scale, 0).repeat(scale, 1)


def rock(seed):
    """Валун 26x16: плоское основание, неровная верхушка; освещённая левая грань и тёмная правая,
    светлая макушка, трещины, немного мха, камешки рядом."""
    rng = np.random.default_rng(seed + 7)
    s = Sprite(26, 16)
    cx, hw, ht = rng.uniform(11, 14), rng.uniform(9, 11), rng.uniform(9, 12)
    xs = np.arange(26) + 0.5
    u = np.clip(np.abs(xs - cx) / hw, 0, 1)
    bump = np.interp(xs, np.linspace(0, 26, 6), rng.uniform(-1.2, 1.2, 6))
    top = 15 - ht * (1 - u ** 2) ** 0.55 + bump * (1 - u)
    body = (s.y >= top[None, :]) & (s.y < 15.5) & (np.abs(s.x - cx) <= hw)
    s.put(body, 'stone')
    ridge = cx + (s.y - 15) * 0.25 + 1.5
    s.shade(body & (s.x < ridge), 3)
    s.shade(body & (s.x >= ridge), 1)
    s.shade(body & (s.x >= ridge + 4), 0)
    s.shade(body & (s.y < top[None, :] + 1.5) & (s.x < ridge), 4)
    s.shade(body & (s.y > 13.5), 1)
    crack = body & (np.abs((s.x - cx + 2) - (s.y - 9) * 0.6) < 0.5) & (s.y > 7) & (s.y < 12)
    s.shade(crack, 0)
    moss = body & (s.y < top[None, :] + 1.2) & (s.x < cx + 2) & (rng.random(body.shape) < 0.55)
    s.put(moss, 'moss', 3)
    for px_, py_ in ((1, 14), (2, 14), (24, 14), (23, 15)):
        s.px(px_, py_, 'stone', 2)
    return s


# ---------------------------------------------------------------- остальные герои

def _face(s, iris, brow, female=False, cy=29.0):
    """Лицо-овал по центру: светотень, брови, глаза с радужкой и бликом, нос, рот, румянец."""
    face = s.ellipse(CX, cy, 9.2, 10.6)
    s.put(face, 'skin')
    s.volume(face, 'skin', CX - 3, cy - 3, 8)
    ey = int(cy) - 1
    for x0 in (26, 36):
        s.put(s.rect(x0, ey - 3, x0 + 5, ey - 2 + (0 if female else 1)), brow, 1)
        s.put(s.rect(x0 + 1, ey - 1, x0 + 4, ey), 'dark', 1)
        s.px(x0 + 1, ey, 'white', 2)
        s.px(x0 + 2, ey, iris, 3)
        s.px(x0 + 3, ey, iris, 1)
        s.px(x0 + 1, ey + 1, 'white', 1)
        s.px(x0 + 2, ey + 1, iris, 1)
        s.px(x0 + 3, ey + 1, 'dark', 0)
        s.px(x0 + 2, ey, 'white', 4)
        if female:
            s.px(x0 + 4, ey - 1, 'dark', 1)                       # ресницы
    s.px(33, ey + 4, 'skin', 1)
    s.px(34, ey + 4, 'skin', 0)
    s.px(33, ey + 3, 'skin', 4)
    s.put(s.rect(31, ey + 7, 37, ey + 8), 'lip', 2 if female else 1)
    if female:
        s.put(s.rect(32, ey + 8, 36, ey + 9), 'lip', 3)
        for x in (27, 28, 39, 40):
            s.px(x, ey + 4, 'lip', 4)
    return face


def _shoulders(s, mat, cx=CX):
    body = s.rect(6, 45, 61, H) & s.ellipse(cx, 68, 30, 25)
    s.put(body, mat)
    s.volume(body, mat, cx - 6, 50, 20)
    return body


def elma():
    """Эльма: маг огня и льда — рыжие волосы, остроконечная шляпа с золотой лентой, мантия с воротом,
    посох с ледяным кристаллом, огненный шар над ладонью."""
    s = Sprite()
    hair = (s.ellipse(CX, 30, 14, 15) & (s.y > 18)) | s.rect(17, 28, 24, 52) | s.rect(43, 28, 50, 52)
    s.put(hair, 'hair_red')
    s.volume(hair, 'hair_red', CX - 6, 26, 12)
    s.shade(hair & ((s.x.astype(int) % 3) == 0) & (s.y > 30), 1)
    body = _shoulders(s, 'robe')
    s.shade(body & ((s.x.astype(int) - CX) ** 2 < 1) & (s.y > 50), 1)
    collar = (np.abs(s.x - CX) <= (s.y - 43) * 0.9) & (s.y >= 43) & (s.y < 56)
    s.put(collar & (np.abs(s.x - CX) > (s.y - 43) * 0.9 - 2.2), 'gold')
    s.put(collar & (np.abs(s.x - CX) <= (s.y - 43) * 0.9 - 2.2), 'robe', 0)
    s.put(s.ellipse(CX, 56, 2, 2), 'ice', 3)
    s.px(33, 55, 'ice', 4)
    s.put(s.rect(28, 38, 40, 45), 'skin', 1)                              # шея
    _face(s, 'leaf', 'hair_red', female=True)
    s.put(s.ellipse(CX, 20.5, 11, 3.6) & (s.y < 22), 'hair_red')        # чёлка
    s.shade(s.ellipse(CX, 20.5, 11, 3.6) & (s.y < 22) & ((s.x.astype(int) % 3) == 1), 3)
    # шляпа: широкие поля, конус с заломом вправо, золотая лента со звездой
    brim = s.ellipse(CX, 18, 21, 3.4)
    s.put(brim, 'hat')
    s.shade(brim & (s.y < 17), 3)
    cone = (s.y >= 0.5) & (s.y < 17) & (np.abs(s.x - (CX + (17 - s.y) * 0.32)) <= (s.y + 1) * 0.55)
    s.put(cone, 'hat')
    s.volume(cone, 'hat', CX - 2, 8, 7)
    band = cone & (s.y >= 13) & (s.y < 16)
    s.put(band, 'gold')
    s.put(s.rect(30, 13, 32, 16), 'ice', 4)
    s.px(30, 14, 'ice', 2)
    # посох слева с ледяным навершием
    s.put(s.rect(6, 16, 9, H), 'wood')
    s.shade(s.rect(6, 16, 7, H), 3)
    crystal = (np.abs(s.x - 7.5) <= (6 - np.abs(s.y - 10)) * 0.6) & (np.abs(s.y - 10) <= 6)
    s.put(crystal, 'ice')
    s.shade(crystal & (s.x < 7.5), 4)
    s.shade(crystal & (s.x > 8.5), 1)
    # огненный шар над ладонью справа
    s.put(s.ellipse(56, 51, 4, 3), 'skin')
    fire = s.ellipse(56, 43, 5, 5.5) | s.ellipse(56, 37, 2, 3.5)
    s.put(fire, 'flame')
    s.put(s.ellipse(56, 44, 3.2, 3.4), 'flame', 3)
    s.put(s.ellipse(56, 45, 1.8, 2), 'core', 4)
    s.rim = True
    return s


def bortnik():
    """Бортник: пасечник — соломенная шляпа с широкими полями и сеткой, борода, светлый комбинезон
    с кожаными лямками, пчела на плече и сота на груди."""
    s = Sprite()
    veil = (s.rect(12, 19, 23, 44) | s.rect(44, 19, 55, 44)) & (s.y < 44 - np.abs(s.x - CX) * 0.15)
    s.put(veil, 'veil')
    s.shade(veil & ((s.x.astype(int) % 2 == 0) | (s.y.astype(int) % 2 == 0)), 3)
    body = _shoulders(s, 'suit')
    for x0 in (22, 43):                                                   # лямки
        s.put(s.rect(x0, 45, x0 + 3, H), 'wood')
        s.px(x0 + 1, 52, 'gold', 4)
    comb = (np.abs(s.x - CX) <= 4) & (np.abs(s.y - 53) <= 3.5)          # сота-нашивка
    s.put(comb, 'gold')
    s.shade(comb & (((s.x.astype(int) + (s.y.astype(int) // 2) * 2) % 4) == 0), 1)
    s.put(s.rect(28, 38, 40, 45), 'skin', 1)
    _face(s, 'dark', 'beard', cy=29.5)
    beard = (s.rect(23, 32, 44, 44) & s.ellipse(CX, 33, 11, 11)) & (s.y > 32.5)
    s.put(beard, 'beard')
    s.shade(beard & ((s.x.astype(int) + s.y.astype(int)) % 3 == 0), 3)
    s.shade(beard & ((s.x.astype(int) * 2 + s.y.astype(int)) % 5 == 0), 1)
    s.put(s.rect(27, 33, 41, 34.5), 'beard', 4)
    s.put(s.rect(31, 36, 37, 37), 'dark', 0)
    # шляпа
    brim = s.ellipse(CX, 18.5, 23, 3.8)
    s.put(brim, 'straw')
    s.shade(brim & ((s.x.astype(int) + s.y.astype(int)) % 2 == 0), 3)
    crown = s.ellipse(CX, 13, 11, 8) & (s.y < 18)
    s.put(crown, 'straw')
    s.volume(crown, 'straw', CX - 4, 9, 8)
    s.shade(crown & ((s.x.astype(int) + s.y.astype(int)) % 3 == 0), 1)
    s.put(crown & (s.y >= 14.5) & (s.y < 17), 'wood')
    # пчела на правом плече: полосатое брюшко, крылья
    s.put(s.ellipse(51, 37.5, 2.4, 3.2) | s.ellipse(55, 38, 2.2, 2.8), 'ice', 4)   # крылья
    s.shade(s.ellipse(51, 37.5, 2.4, 3.2) | s.ellipse(55, 38, 2.2, 2.8), 3)
    bee = s.ellipse(54.5, 43, 3.6, 2.4)
    s.put(bee, 'gold')
    s.shade(bee & ((s.x.astype(int) % 3) == 1), 0)
    s.put(s.ellipse(50, 43, 1.9, 1.9), 'dark', 3)
    s.px(49, 42, 'white', 4)
    s.px(48, 40, 'dark', 2)
    s.px(47, 39, 'dark', 2)
    s.px(58, 43, 'dark', 1)
    s.rim = True
    return s


def silva():
    """Сильва: охотница — зелёный капюшон, тёмные пряди, зелёные глаза, туника с кожаным ремнём,
    колчан со стрелами за плечом, лук слева."""
    s = Sprite()
    # лук слева: дуга с тетивой
    bow = (np.abs((s.x - 7) - ((s.y - 34) / 26) ** 2 * 5) <= 1.2) & (np.abs(s.y - 34) <= 26)
    s.put(bow, 'wood')
    s.shade(bow & (s.x < 7), 3)
    s.put(s.rect(12, 8, 13, 60), 'white', 1)
    # колчан за правым плечом со стрелами
    quiver = s.rect(47, 24, 55, 46)
    s.put(quiver, 'wood')
    s.shade(quiver & ((s.y.astype(int) % 6) == 0), 1)
    for x, y in ((48, 16), (51, 14), (54, 17)):
        s.put(s.rect(x, y + 4, x + 1, 24), 'white', 1)
        s.put(s.rect(x - 1, y, x + 2, y + 4), 'red', 3)
    hood = (s.ellipse(CX, 27, 16, 19) & (s.y < 46)) | (s.rect(14, 30, 53, 48) & s.ellipse(CX, 40, 21, 14))
    s.put(hood, 'hood')
    s.volume(hood, 'hood', CX - 6, 20, 14)
    s.shade(hood & s.ellipse(CX, 7, 3, 2.5), 4)
    body = _shoulders(s, 'hood')
    tunic = (np.abs(s.x - CX) <= 9 - (s.y - 45) * 0.1) & (s.y >= 45)
    s.put(tunic, 'tunic')
    v = (np.abs(s.x - CX) <= (s.y - 44) * 0.6) & (s.y >= 44) & (s.y < 52)
    s.put(v, 'skin', 1)
    strap = np.abs((s.y - 45) - (s.x - 20) * 0.75) <= 1.4
    s.put(strap & (s.y >= 45) & body, 'wood')
    s.px(33, 57, 'gold', 4)
    s.put(s.rect(28, 38, 40, 45), 'skin', 1)
    s.put(s.ellipse(CX, 30, 11, 13) & (s.y < 33), 'beard', 1)            # тень и волосы в капюшоне
    s.put(s.ellipse(CX, 30, 11, 13) & (s.y >= 33), 'hood', 0)
    s.put(s.ellipse(CX, 24, 10, 6) & (s.y < 26), 'beard')
    s.shade(s.ellipse(CX, 24, 10, 6) & (s.y < 26) & ((s.x.astype(int) % 3) == 0), 3)
    _face(s, 'green_iris', 'beard', female=True, cy=30.5)
    s.put(s.ellipse(CX, 22.5, 9.5, 3) & (s.y < 24), 'beard')
    for x in (24, 25, 42, 43):
        s.put(s.rect(x, 26, x + 1, 38), 'beard', 2 if x in (24, 43) else 3)
    s.rim = True
    return s


PORTRAITS.update({'elma': elma, 'bortnik': bortnik, 'silva': silva})
