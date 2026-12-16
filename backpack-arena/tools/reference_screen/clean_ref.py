"""Убирает с макета обведённое: верхнюю полосу меню, логотип, значки справа сверху,
ряд снаряжения внизу и сами оранжевые пометки."""
import sys
import cv2
import numpy as np
import patchfill

src, out = sys.argv[1], sys.argv[2]
im = cv2.imread(src)
H, W = im.shape[:2]
yy, xx = np.mgrid[0:H, 0:W]
hsv = cv2.cvtColor(im, cv2.COLOR_BGR2HSV)
h, s, v = hsv[..., 0], hsv[..., 1], hsv[..., 2]

# оранжевые пометки (только в обведённых зонах, чтобы не задеть фонари и золото)
zone = (yy < 175) & ~((yy > 160) & (xx > 180) & (xx < 1200)) | ((yy > 775) & (xx > 925))
orange = zone & (h >= 4) & (h <= 19) & (s > 110) & (v > 120)
orange = cv2.dilate(orange.astype(np.uint8), np.ones((7, 7), np.uint8)) > 0

# верхняя полоса меню целиком
bar = yy < 66
# логотип: светлые буквы
logo = (xx > 40) & (xx < 420) & (yy > 75) & (yy < 135) & (v > 140) & (s < 90)
logo = cv2.dilate(logo.astype(np.uint8), np.ones((7, 7), np.uint8)) > 0
# ряд снаряжения: вся обведённая область
equip = (((xx - 1315) / 330.0) ** 2 + ((yy - 872) / 80.0) ** 2 <= 1) & (yy > 806)

badge = ((xx - 966) ** 2 + (yy - 865) ** 2) <= 30 ** 2
mask = (orange | bar | logo | equip | badge).astype(np.uint8) * 255
res = cv2.inpaint(im, mask, 9, cv2.INPAINT_TELEA)

# в нижней зоне вернуть фактуру мостовой: высокочастотная часть чистого куска плитки
sx0, sx1, sy0, sy1 = 1410, 1668, 742, 800
patch = im[sy0:sy1, sx0:sx1].astype(np.float32)
hp = patch - cv2.GaussianBlur(patch, (0, 0), 6)
ph, pw = hp.shape[:2]
reps = np.tile(np.concatenate([hp, hp[::-1]], 0), (H // (2 * ph) + 2, W // pw + 2, 1))
eq = (equip | badge | (orange & (yy > 775))).astype(np.float32)
eq = cv2.GaussianBlur(eq, (0, 0), 3)[..., None]
lake = np.clip((xx - 990) / 60.0, 0, 1)[..., None]       # у левого края там вода, фактуру не кладём


# полоса неба: сгладить вертикальные потёки по горизонтали
f = res.astype(np.float32)
sm = cv2.GaussianBlur(f, (0, 0), sigmaX=14, sigmaY=2)
wb = (np.clip((70 - yy) / 8.0, 0, 1) * np.clip((1530 - xx) / 30.0, 0, 1))[..., None]
f = f * (1 - wb) + sm * wb
# след от пометки над горой справа: размыть узкой полосой
sm2 = cv2.GaussianBlur(f, (0, 0), sigmaX=22, sigmaY=4)
ws = (np.clip(1 - np.abs(xx - 1392) / 45.0, 0, 1) * np.clip((105 - yy) / 15.0, 0, 1))[..., None]
f = f * (1 - ws) + sm2 * ws
# справа сверху деревья: продолжить их вверх зеркалом из-под полосы
mir = f[66:132][::-1].copy()
wm = (np.clip((xx[:66] - 1520) / 30.0, 0, 1) * np.clip((70 - yy[:66]) / 6.0, 0, 1))[..., None]
f[:66] = f[:66] * (1 - wm) + mir * wm
res = np.clip(f, 0, 255).astype(np.uint8)

# по образцу: дымка над горой, угол с деревом, мостовая на месте снаряжения
haze = (np.abs(xx - 1392) < 48) & (yy < 115)
chips = (xx < 1195) & (yy > 158)
res = patchfill.fill(res, haze, (1080, 0, 1672, 170), forbid=chips | orange)
corner = (xx > 1545) & (yy < 72)
res = patchfill.fill(res, corner, (1450, 0, 1672, 420), forbid=orange)
bottom = cv2.dilate((equip | badge | (orange & (yy > 775))).astype(np.uint8), np.ones((5, 5), np.uint8)) > 0
ui = (xx < 1410) & (yy < 808)
res = patchfill.fill(res, bottom, (880, 560, 1672, 941), forbid=ui)
cv2.imwrite(out, res)
print(out, res.shape)
