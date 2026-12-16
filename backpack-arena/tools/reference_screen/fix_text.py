"""Исправляет опечатки на макете буквами из самой картинки:
Риззак → Рюкзак, Станиина → Стамина, «/ Ищц» → 4/10, Эльфна → Эльма."""
import sys
import cv2
import numpy as np

path = sys.argv[1]
im = cv2.imread(path)
src = im.copy()
V = cv2.cvtColor(src, cv2.COLOR_BGR2HSV)[..., 2].astype(np.float32)


def glyph(x0, x1, y0, y1, pad=1):
    """Покрытие буквы 0..1 по яркости относительно фона рамки вокруг."""
    box = V[y0 - pad:y1 + 1 + pad, x0 - pad:x1 + 1 + pad]
    ring = np.concatenate([box[0], box[-1], box[:, 0], box[:, -1]])
    bg, top = np.median(ring), np.percentile(box, 97)
    return np.clip((box - bg) / max(top - bg, 1), 0, 1)


def resize(a, h, w):
    return np.clip(cv2.resize(a, (w, h), interpolation=cv2.INTER_AREA), 0, 1)


def word(parts, gap=2):
    """Склейка букв по базовой линии (нижний край)."""
    h = max(p.shape[0] for p, _ in parts)
    w = sum(p.shape[1] for p, _ in parts) + gap * (len(parts) - 1)
    out = np.zeros((h + 4, w))
    x = 0
    for p, drop in parts:            # drop — сколько строк уходит ниже базовой линии
        y = h - p.shape[0] + drop
        out[y:y + p.shape[0], x:x + p.shape[1]] = np.maximum(out[y:y + p.shape[0], x:x + p.shape[1]], p)
        x += p.shape[1] + gap
    return out


def replace(x0, y0, x1, y1, new, at_x, base_y, pad=1):
    """Стереть старое слово в рамке и положить новое: низ основных букв на base_y."""
    global im
    box = V[y0:y1, x0:x1]
    ring = np.concatenate([box[0], box[-1], box[:, 0], box[:, -1]])
    txt = np.zeros(V.shape, bool)
    txt[y0:y1, x0:x1] = box > np.median(ring) + 25
    color = src[txt].astype(np.float32)
    color = color[np.argsort(color.sum(1))[-max(1, len(color) // 4):]].mean(0)
    m = cv2.dilate(txt.astype(np.uint8), np.ones((5, 5), np.uint8))
    im = cv2.inpaint(im, m * 255, 4, cv2.INPAINT_TELEA)
    h, w = new.shape
    ty = base_y - (h - 4) + 2
    reg = im[ty:ty + h, at_x:at_x + w].astype(np.float32)
    a = new[..., None]
    im[ty:ty + h, at_x:at_x + w] = np.clip(reg * (1 - a) + color * a, 0, 255).astype(np.uint8)


def G(x0, x1, y0, y1, drop=0):
    return glyph(x0, x1, y0, y1), drop


def M_small(h, w, bold=0):
    """Строчная «м» = маленькая «М» из «Магазин»."""
    a = resize(glyph(351, 361, 177, 192), h, w)
    if bold:
        a = np.maximum(a, np.roll(a, 1, 1))
    return a


# --- Рюкзак: Р, ю (палка+перекладина+о), к, з, а, к
stem = glyph(237, 239, 181, 192)[:, :3]                   # левая палка «и» (с отступом рамки)
o = glyph(511, 519, 182, 192)
yu_h = max(stem.shape[0], o.shape[0])
yu = np.zeros((yu_h, stem.shape[1] + 2 + o.shape[1]))
yu[-stem.shape[0]:, :stem.shape[1]] = stem
yu[-o.shape[0]:, stem.shape[1] + 2:] = o
mid = yu_h // 2
yu[mid - 1:mid + 1, stem.shape[1] - 1:stem.shape[1] + 3] = 1.0
kk = glyph(281, 290, 181, 192)
tab = word([G(225, 234, 177, 192), (yu, 0), (kk, 0), G(248, 257, 181, 192), G(270, 278, 181, 192), (kk, 0)], gap=0)
replace(220, 172, 300, 198, tab, 224, 192)

# --- Стамина
st = word([G(263, 272, 472, 486), G(275, 283, 476, 486), G(285, 293, 476, 486),
           (M_small(13, 11), 0), G(307, 314, 476, 486), G(296, 304, 476, 486), G(335, 343, 476, 487)], gap=0)
replace(258, 468, 350, 492, st, 262, 486)

# --- 4/10 в плашке с кубком
d4 = resize(glyph(1341, 1353, 289, 305), 18, 12)
d0 = resize(glyph(1355, 1366, 289, 305), 18, 11)
d1 = resize(glyph(524, 532, 708, 724), 18, 9)
sl = resize(glyph(535, 544, 708, 724), 18, 10)
chip = word([(d4, 0), (sl, 0), (d1, 0), (d0, 0)], gap=0)
replace(919, 173, 984, 199, chip, 918, 192)

# --- Эльма
name = word([G(1102, 1118, 668, 694), G(1121, 1137, 676, 694), G(1141, 1155, 676, 694),
             (np.clip(M_small(21, 17, bold=1) * 1.35, 0, 1), 0), G(1199, 1214, 676, 694)], gap=1)
replace(1097, 664, 1220, 703, name, 1101, 694)

cv2.imwrite(path, im)
print('ok')
