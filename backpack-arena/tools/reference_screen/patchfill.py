"""Заполнение дыр кусками той же картинки (по образцу): дыра растёт внутрь слоями,
на каждом шаге для края подбирается самый похожий целый кусок из области-источника."""
import cv2
import numpy as np


def fill(img, hole, src_box, p=13, seed=1, forbid=None):
    """img — BGR uint8, hole — bool-маска, src_box = (x0, y0, x1, y1) где искать образцы."""
    rng = np.random.default_rng(seed)
    out = img.copy()
    hole = hole.copy()
    r = p // 2
    x0, y0, x1, y1 = src_box
    src = out[y0:y1, x0:x1]
    # годные образцы: кусок целиком вне дыры
    bad = hole if forbid is None else (hole | forbid)
    known = (~bad[y0:y1, x0:x1]).astype(np.uint8)
    valid = cv2.erode(known, np.ones((p, p), np.uint8))[r:-r or None, r:-r or None] > 0
    valid = valid[:src.shape[0] - p + 1, :src.shape[1] - p + 1]
    H, W = hole.shape
    while hole.any():
        known_all = (~hole).astype(np.float32)
        cnt = cv2.boxFilter(known_all, -1, (p, p), normalize=False)
        edge = hole & (cv2.dilate((~hole).astype(np.uint8), np.ones((3, 3), np.uint8)) > 0)
        ys, xs = np.nonzero(edge)
        sc = cnt[ys, xs] + rng.random(len(ys)) * 0.5
        order = np.argsort(-sc)
        done = np.zeros_like(hole)
        for k in order[:max(1, len(order) // 6)]:
            cy, cx = ys[k], xs[k]
            if done[cy, cx] or not hole[cy, cx]:
                continue
            cy = int(np.clip(cy, r, H - r - 1))
            cx = int(np.clip(cx, r, W - r - 1))
            tgt = out[cy - r:cy + r + 1, cx - r:cx + r + 1]
            m = (~hole[cy - r:cy + r + 1, cx - r:cx + r + 1]).astype(np.uint8)
            if m.sum() < 4:
                continue
            res = cv2.matchTemplate(out[y0:y1, x0:x1], tgt, cv2.TM_SQDIFF,
                                    mask=np.repeat(m[..., None], 3, 2))
            res = np.where(valid & np.isfinite(res), res, np.inf)
            j = np.argmin(res)
            sy, sx = np.unravel_index(j, res.shape)
            piece = out[y0 + sy:y0 + sy + p, x0 + sx:x0 + sx + p]
            hh = hole[cy - r:cy + r + 1, cx - r:cx + r + 1]
            tgt[hh] = piece[hh]
            hole[cy - r:cy + r + 1, cx - r:cx + r + 1] = False
            done[max(0, cy - r):cy + r + 1, max(0, cx - r):cx + r + 1] = True
    return out
