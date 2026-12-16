"""Крупный пиксельный бюст героя в три четверти (107x90 пикселей) для экрана рюкзака.

Каждая часть — объём с нормалями (эллипсоид, цилиндр), свет сверху-слева, блик на металле,
лунный контровой свет справа. Тон квантуется на 7 ступеней с упорядоченным дизерингом и берётся
из палитры материала; между материалами — тёмная граница, по силуэту — контур.
"""
import numpy as np

from gui_art import hexc

W, H = 112, 97
TOP = 7  # запас сверху под плюмаж: координаты рисунка сдвинуты вниз
LIGHT = np.array([-0.55, -0.65, 0.53])
LIGHT = LIGHT / np.linalg.norm(LIGHT)
RIM = hexc('#9cc0ff')
OUTLINE = hexc('#0a0d12')
BAYER = np.array([[0, 2], [3, 1]]) / 4.0

RAMPS = {
    'steel': ('#0e1218', '#202831', '#3a4550', '#626e7a', '#a4afba'),
    'blue': ('#0a1428', '#142650', '#20407a', '#3060a4', '#5486c8'),
    'gold': ('#4a2c08', '#8a5a16', '#c48e2a', '#eabb4a', '#fff0a0'),
    'skin': ('#4a2618', '#84482c', '#b8754e', '#d99a6c', '#f0bf92'),
    'beard': ('#1a1008', '#352010', '#55361e', '#755030', '#966c46'),
    'leather': ('#24140a', '#42281a', '#64402a', '#86583a', '#a8744e'),
    'iris': ('#14304e', '#24527e', '#3a74aa', '#5a96cc', '#8cbce8'),
    'white': ('#7a8288', '#a8b0b6', '#d4dade', '#eef2f4', '#ffffff'),
    'dark': ('#08090c', '#121519', '#1c2128', '#262d36', '#323b46'),
}
METAL = {'steel', 'gold'}


class Bust:
    def __init__(self):
        self.mat = np.full((H, W), '', dtype=object)
        self.shade = np.zeros((H, W))
        self.rim = np.zeros((H, W))
        yy, xx = np.mgrid[0:H, 0:W]
        self.x, self.y = xx + 0.5, yy + 0.5 - TOP

    def _light(self, n, metal):
        d = np.clip(n @ LIGHT, 0, 1)
        s = 0.12 + 0.82 * d
        if metal:
            s = s + 0.55 * d ** 14
        return s, np.clip(n[..., 0], 0, 1) ** 2

    def put(self, mask, mat, n):
        s, rim = self._light(n, mat in METAL)
        self.mat[mask] = mat
        self.shade[mask] = s[mask]
        self.rim[mask] = rim[mask]

    def ell(self, cx, cy, rx, ry, mat, clip=None, depth=1.0):
        """Эллипсоид: маска и нормали по полуосям; depth < 1 — площе."""
        u, v = (self.x - cx) / rx, (self.y - cy) / ry
        r2 = u * u + v * v
        mask = r2 <= 1
        if clip is not None:
            mask &= clip
        nz = np.sqrt(np.clip(1 - r2, 0, 1)) / depth
        n = np.stack([u, v, nz], -1)
        n /= np.linalg.norm(n, axis=-1, keepdims=True) + 1e-9
        self.put(mask, mat, n)
        return mask

    def cyl(self, mask, cx, rx, mat, tilt=0.0):
        """Вертикальный цилиндр: нормаль только по x (и наклон к свету tilt)."""
        u = np.clip((self.x - cx) / rx, -1, 1)
        n = np.stack([u, np.full_like(u, tilt), np.sqrt(1 - u * u)], -1)
        n /= np.linalg.norm(n, axis=-1, keepdims=True)
        self.put(mask, mat, n)
        return mask

    def flat(self, mask, mat, s):
        self.mat[mask] = mat
        self.shade[mask] = s
        self.rim[mask] = 0

    def tone(self, mask, delta):
        m = mask & (self.mat != '')
        self.shade[m] = self.shade[m] + delta

    def colors(self):
        alpha = self.mat != ''
        yy, xx = np.mgrid[0:H, 0:W]
        dither = BAYER[yy % 2, xx % 2]
        q = np.floor(np.clip(self.shade, 0, 1.2) * 10 + dither * 0.35) / 10
        out = np.zeros((H, W, 3))
        for m in set(self.mat[alpha]):
            ramp = np.array([hexc(c) for c in RAMPS[m]])
            sel = self.mat == m
            t = np.clip(q[sel], 0, 1) * (len(ramp) - 1)
            i = np.minimum(t.astype(int), len(ramp) - 2)
            f = (t - i)[:, None]
            col = ramp[i] * (1 - f) + ramp[i + 1] * f
            col = col + np.clip(q[sel] - 1, 0, 1)[:, None] * 0.6        # перелив блика
            out[sel] = col
        rim = (np.floor(self.rim * 3 + dither) / 3)[..., None] * 0.45
        out = out * (1 - rim) + RIM * rim
        # граница между материалами (снизу и справа от смены) — тёмная линия
        diff = np.zeros((H, W), bool)
        diff[:-1] |= (self.mat[:-1] != self.mat[1:]) & (self.mat[1:] != '')
        diff[:, :-1] |= (self.mat[:, :-1] != self.mat[:, 1:]) & (self.mat[:, 1:] != '')
        out[diff & alpha] *= 0.62
        pad = np.pad(alpha, 1)
        near = pad[:-2, 1:-1] | pad[2:, 1:-1] | pad[1:-1, :-2] | pad[1:-1, 2:]
        edge = near & ~alpha
        out[edge] = OUTLINE
        return np.clip(out, 0, 1), alpha | edge

    def rgba(self, scale):
        rgb, alpha = self.colors()
        img = np.concatenate([rgb, alpha[..., None].astype(float)], -1)
        return img.repeat(scale, 0).repeat(scale, 1)


def bastion():
    """Бастион в три четверти (голова повёрнута влево): тёмный шлем-купол с золотым обручем и
    камнями, крупное суровое лицо с тяжёлыми бровями, носом, скулами, густой бородой и усами;
    пышный синий плюмаж назад к плечу; тёмные латы, наплечники в две пластины, кожаный ремень,
    табард в золотой раме с объёмным крестом."""
    b = Bust()
    X, Y = b.x, b.y

    # плюмаж: веер отдельных перьев от гребня назад к плечу; сверху вниз каждое следующее
    # перо ложится поверх, у пера стержень, бородки ёлочкой и светлый кончик
    path = np.array([(55, 11), (61, 3), (71, 1), (82, 3), (92, 12), (98, 26), (99, 42), (96, 57)],
                    float)
    pts, tans = [], []
    for i in range(len(path) - 1):
        for t in np.linspace(0, 1, 3, endpoint=False):
            pts.append(path[i] * (1 - t) + path[i + 1] * t)
            d = path[i + 1] - path[i]
            tans.append(d / np.hypot(*d))
    under = np.zeros((H, W), bool)
    for (cx, cy), k in zip(pts, np.linspace(0, 1, len(pts))):
        r = 6 + 4 * np.sin(np.pi * min(1.0, k * 1.3))
        under |= b.ell(cx + 1, cy + 1, r, r * 0.85, 'blue')
    b.tone(under, -0.12)
    for (cx, cy), (tx, ty), k in reversed(list(zip(pts, tans, np.linspace(0, 1, len(pts))))):
        ln = 9 + 5 * np.sin(np.pi * min(1.0, k * 1.2))
        wd = 3.2 + 1.6 * np.sin(np.pi * min(1.0, k * 1.2))
        # перо смотрит наружу от изгиба: тангенс, повёрнутый к внешней стороне
        ox, oy = tx * 0.75 + ty * 0.65, ty * 0.75 - tx * 0.65
        nrm = np.hypot(ox, oy)
        ox, oy = ox / nrm, oy / nrm
        fx, fy = cx + ox * ln * 0.45, cy + oy * ln * 0.45
        along = ((X - fx) * ox + (Y - fy) * oy) / ln
        across = ((X - fx) * -oy + (Y - fy) * ox) / wd
        r2 = along ** 2 + across ** 2
        m = r2 <= 1
        nz = np.sqrt(np.clip(1 - across ** 2, 0, 1))
        n = np.stack([-oy * across * 0.9, ox * across * 0.9, nz], -1)
        n /= np.linalg.norm(n, axis=-1, keepdims=True) + 1e-9
        b.put(m, 'blue', n)
        b.tone(m & (np.sin(along * 9 + np.abs(across) * 4.5) > 0.6), -0.12)       # бородки
        b.tone(m & (np.abs(across) < 0.16) & (along > -0.8), 0.22)                  # стержень
        b.tone(m & (along > 0.55), 0.2)                                             # кончик
        b.tone(m & (r2 > 0.72) & (along < 0.3), -0.15)                              # кромка
    # латы: кираса, ремень, табард в золотой раме с объёмным крестом
    b.ell(54, 114, 56, 50, 'steel', clip=Y >= 60)
    strap = (np.abs((X - 25) - (Y - 60) * 0.55) < 3.2) & (Y >= 60)
    b.cyl(strap, 30, 30, 'leather')
    b.tone(strap & (np.abs((X - 25) - (Y - 60) * 0.55) > 2.3), -0.25)
    tab = (X >= 38) & (X < 72) & (Y >= 65)
    b.cyl(tab, 55, 24, 'blue', tilt=-0.15)
    frame = tab & ((X < 41.5) | (X >= 68.5) | (Y < 68.5))
    b.cyl(frame, 55, 24, 'gold', tilt=-0.3)
    b.tone(frame & ((X < 39) | (Y < 66)), 0.25)
    b.tone(frame & ((X >= 71)), -0.3)
    cross = ((X >= 52) & (X < 59) & (Y >= 71)) | ((X >= 44) & (X < 67) & (Y >= 76) & (Y < 83))
    cross &= tab & ~frame
    b.flat(cross, 'gold', 0.7)
    b.tone(cross & ~np.roll(cross, 1, axis=0), 0.35)
    b.tone(cross & ~np.roll(cross, 1, axis=1), 0.2)
    b.tone(cross & ~np.roll(cross, -1, axis=0), -0.35)
    b.tone(cross & ~np.roll(cross, -1, axis=1), -0.3)

    # наплечники: две пластины, золотой кант, заклёпки; левый ближе и крупнее
    for cx, cy, sc in ((20, 72, 1.0), (90, 75, 0.82)):
        b.ell(cx - 2, cy + 10, 21 * sc, 10 * sc, 'steel')
        top = b.ell(cx, cy, 22 * sc, 13.5 * sc, 'steel')
        inner = ((X - cx) / (19.5 * sc)) ** 2 + ((Y - cy) / (11.2 * sc)) ** 2 <= 1
        trim = top & ~inner & (Y > cy + 2)
        b.ell(cx, cy, 22 * sc, 13.5 * sc, 'gold', clip=trim)
        for dx, dy in ((-10, -1), (0, -9), (10, -3)):
            b.ell(cx + dx * sc, cy + dy * sc, 1.4, 1.4, 'steel')
            b.tone((np.abs(X - cx - dx * sc) < 1) & (np.abs(Y - cy - dy * sc) < 1), 0.5)
    gor = b.ell(54, 63, 20, 7, 'steel')
    b.tone(gor & (np.abs(Y - 63) < 0.6), -0.3)

    # шлем: купол; справа нащёчник до челюсти (голова повёрнута влево), слева тонкий край
    dome = ((X - 56) / 25) ** 2 + ((Y - 31) / 29) ** 2 <= 1
    b.ell(56, 31, 25, 29, 'steel', clip=dome & (Y < 60) & ~((X < 40) & (Y > 52)))
    b.tone(dome & (X > 64) & (Y > 40) & (Y < 58) & (np.abs(X - 66) < 0.6), -0.35)     # шов нащёчника
    for hx, hy in ((70, 46), (74, 47), (71, 51), (75, 52)):
        b.flat((np.abs(X - hx) < 1) & (np.abs(Y - hy) < 1), 'dark', 0.2)
    # лицо крупно в прорези шлема
    face = b.ell(46, 44, 15.5, 18, 'skin', clip=(Y > 27) & (X > 30) & (X < 65))
    # обруч по куполу: золото с заклёпками и синими камнями, тень на лоб
    brim_y = 26.5 + ((X - 56) / 25) ** 2 * 5
    band = (np.abs(Y - brim_y) < 2.8) & dome
    b.cyl(band, 56, 26, 'gold', tilt=-0.2)
    b.tone(band & (Y < brim_y - 1.4), 0.25)
    b.tone(band & (Y > brim_y + 1.4), -0.3)
    for gx in (37, 52, 62, 75):
        gy = 26.5 + ((gx - 56) / 25) ** 2 * 5
        b.ell(gx, gy, 1.2, 1.2, 'gold')
        b.tone((np.abs(X - gx) < 0.8) & (np.abs(Y - gy) < 0.8), 0.6)
    for gx in (44, 69):
        b.ell(gx, 26.5 + ((gx - 56) / 25) ** 2 * 5, 2.3, 2.0, 'blue')
    b.tone(face & (Y < brim_y + 4), -0.3)
    b.cyl((np.abs(X - 54) < 1.6) & (Y > 3) & (Y < 24), 54, 1.6, 'steel')                  # гребень

    # брови тяжёлые, к переносице ниже
    for x0, x1, y0, y1 in ((33, 43, 33.5, 36), (49, 59, 36, 33.5)):
        t = np.clip((X - x0) / (x1 - x0), 0, 1)
        b.flat((X >= x0) & (X < x1) & (np.abs(Y - (y0 + (y1 - y0) * t)) < 1.5), 'beard', 0.3)
    # глаза: веко, белок, радужка, зрачок, блик; тень под глазом
    for ex, w in ((35, 7), (50, 7)):
        eye = (X >= ex) & (X < ex + w) & (Y >= 37.5) & (Y < 40)
        b.flat(eye, 'white', 0.62)
        b.flat((X >= ex + 2) & (X < ex + 5) & (Y >= 37.5) & (Y < 40), 'iris', 0.55)
        b.flat((X >= ex + 3) & (X < ex + 4) & (Y >= 38) & (Y < 40), 'dark', 0.15)
        b.flat((X >= ex + 2) & (X < ex + 3) & (Y >= 37.5) & (Y < 38.5), 'white', 1.0)
        b.flat((X >= ex - 0.5) & (X < ex + w + 0.5) & (Y >= 36.5) & (Y < 37.5), 'dark', 0.25)
        b.tone(face & (X >= ex) & (X < ex + w) & (Y >= 40) & (Y < 41.5), -0.22)
    # нос: светлая спинка, тень справа, кончик и ноздри
    b.tone(face & (X >= 44) & (X < 46) & (Y >= 38) & (Y < 47), 0.22)
    b.tone(face & (X >= 46.5) & (X < 49) & (Y >= 39) & (Y < 48), -0.3)
    b.tone(face & (X >= 43) & (X < 48) & (Y >= 46) & (Y < 48), 0.1)
    for nx in (43, 48):
        b.flat((np.abs(X - nx - 0.5) < 0.6) & (np.abs(Y - 48) < 0.6), 'beard', 0.15)
    # скулы и складки у носа
    b.tone(face & (((X - 37) / 4) ** 2 + ((Y - 44) / 3) ** 2 <= 1), 0.12)
    b.tone(face & (np.abs((X - 40) + (Y - 46) * 0.5) < 0.7) & (Y > 44) & (Y < 50), -0.25)
    b.tone(face & (np.abs((X - 52) - (Y - 46) * 0.5) < 0.7) & (Y > 44) & (Y < 50), -0.25)
    # бакенбарды, борода, усы, рот
    side = ((X > 30) & (X < 34.5) & (Y > 40) & (Y < 54)) | ((X > 58) & (X < 63) & (Y > 40) & (Y < 54))
    beard = b.ell(46.5, 55, 16.5, 10, 'beard', clip=(Y > 49) & (X > 30) & (X < 64)) | side
    b.cyl(side & face, 46, 17, 'beard')
    b.tone(beard & (np.sin(X * 1.7 + Y * 0.5) > 0.45), 0.14)
    b.tone(beard & (np.sin(X * 1.2 - Y * 1.1) > 0.75), -0.18)
    must = b.ell(46, 50.5, 10.5, 2.8, 'beard')
    b.tone(must & (Y < 50), 0.18)
    b.flat((X >= 42) & (X < 51) & (np.abs(Y - 53) < 0.6), 'dark', 0.15)
    b.flat((X >= 43) & (X < 50) & (np.abs(Y - 54) < 0.6), 'skin', 0.45)
    return b


BUSTS = {'bastion': bastion}
