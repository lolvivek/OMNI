#!/usr/bin/env python3
"""Dev54 power icons, Codixel method + owner reference style.

Style only from the owner's element-emblem image (nothing
copied): glossy elemental emblem, thick dark outline,
saturated gradient bands (hue-shift ramps, band shading
with thin dither), bright core highlight, inner glow rim,
sparkle accents, silhouette readable at HUD size.
Original emblem per power, drawn in our own PIL code with
the same primitives as make_pixel_sprites.py.
Output: 64x64 gui/power/<id>.png (used by K screen logo
and HUD), nearest-neighbor in game.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from PIL import Image
from make_pixel_sprites import Buf, hue_ramp, sparkles, W, H

OUT = os.path.join(os.path.dirname(__file__), "..",
                   "src/main/resources/assets/omni/textures"
                   "/gui/power")
DARK = (14, 7, 28, 255)  # thick outline, near-black violet
SPARKS = []  # drawn after outline, no dark blob


def finish_icon(buf, ramp, glow):
    """Cleanup, inner glow rim, thick dark outline, soft
    accent halo behind. Gloss highlight is drawn by the
    emblem itself (pale core)."""
    px = buf.px
    for y in range(H):  # stray cleanup
        for x in range(W):
            if px[y][x] is None:
                continue
            nb = sum(1 for dx, dy in ((1, 0), (-1, 0), (0, 1),
                                      (0, -1))
                     if buf.get(x + dx, y + dy) is not None)
            if nb == 0:
                px[y][x] = None
    # inner glow: edge pixels facing top-left lighten
    rim = []
    for y in range(H):
        for x in range(W):
            c = px[y][x]
            if c is None or c not in ramp:
                continue
            if buf.get(x - 1, y) is None or buf.get(x, y - 1) is None:
                i = ramp.index(c)
                if i < len(ramp) - 1:
                    rim.append((x, y, ramp[i + 1]))
    for x, y, c in rim:
        px[y][x] = c
    solid = [[px[y][x] is not None for x in range(W)]
             for y in range(H)]

    def dilate(mask, r):
        out = [[False] * W for _ in range(H)]
        for y in range(H):
            for x in range(W):
                if not mask[y][x]:
                    continue
                for dy in range(-r, r + 1):
                    for dx in range(-r, r + 1):
                        if dx * dx + dy * dy <= r * r + r:
                            xx, yy = x + dx, y + dy
                            if 0 <= xx < W and 0 <= yy < H:
                                out[yy][xx] = True
        return out

    halo = dilate(solid, 4)
    outline = dilate(solid, 2)
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ip = img.load()
    for y in range(H):
        for x in range(W):
            if halo[y][x] and not outline[y][x]:
                ip[x, y] = glow + (70,)
    for y in range(H):
        for x in range(W):
            if outline[y][x] and not solid[y][x]:
                ip[x, y] = DARK
    for y in range(H):
        for x in range(W):
            if solid[y][x]:
                ip[x, y] = px[y][x]
    # sparkles last: pale four-point stars, thin dark edge
    global SPARKS
    for cx, cy, r, col in SPARKS:
        for dy in range(-int(r) - 1, int(r) + 2):
            for dx in range(-int(r) - 1, int(r) + 2):
                d = abs(dx) / max(r, 1) + abs(dy) / max(r, 1)
                # star metric: narrow waist
                m = max(abs(dx), abs(dy)) + 1.6 * min(
                    abs(dx), abs(dy))
                xx, yy = int(cx + dx), int(cy + dy)
                if not (0 <= xx < W and 0 <= yy < H):
                    continue
                if m <= r:
                    ip[xx, yy] = col
                elif m <= r + 1.4 and ip[xx, yy][3] == 0:
                    ip[xx, yy] = DARK
    SPARKS = []
    return img


def star(b, cx, cy, r, col):
    """Four-point sparkle accent (post-outline pass)."""
    SPARKS.append((cx, cy, r, col))


def flame(b, cx, base_y, h, w, ramp, base=0.55, lean=0.0):
    """Teardrop flame tongue with wavy sides."""
    pts_l, pts_r = [], []
    for k in range(9):
        t = k / 8
        y = base_y - t * h
        sway = math.sin(t * 4.2) * w * 0.16 + lean * t * t
        half = w * math.sin(math.pi * (0.10 + 0.52 * t)) \
            * (1 - t * 0.88)
        pts_l.append((cx + sway - half, y))
        pts_r.append((cx + sway + half, y))
    b.poly(pts_l + pts_r[::-1], ramp, base=base)


def emberheart():
    b = Buf()
    fire = hue_ramp(7, 14, sat=0.92, light=(0.18, 0.66))
    gold = hue_ramp(6, 44, sat=0.95, light=(0.3, 0.82))
    flame(b, 25, 54, 34, 13, fire, base=0.42, lean=-4)
    flame(b, 40, 54, 38, 13, fire, base=0.48, lean=5)
    flame(b, 32, 56, 47, 16, fire, base=0.58)
    flame(b, 32, 54, 30, 10, gold, base=0.66)
    flame(b, 32, 52, 17, 6, gold, base=0.85)
    b.disc(32, 46, 3.4, (255, 250, 230, 255))
    star(b, 52, 14, 5, gold[5])
    star(b, 12, 24, 3.6, gold[4])
    return finish_icon(b, fire, (255, 110, 30))


def stormborn():
    b = Buf()
    cloud = hue_ramp(7, 212, sat=0.72, light=(0.18, 0.72))
    bolt = hue_ramp(6, 48, sat=0.97, light=(0.34, 0.84))
    for cx, cy, rx, ry, base in ((22, 30, 13, 10, 0.5),
                                 (34, 22, 15, 12, 0.62),
                                 (46, 30, 12, 9, 0.52),
                                 (34, 33, 17, 9, 0.44)):
        b.blob(cx, cy, rx, ry, cloud, base=base)
    b.blob(27, 20, 8, 5.4, cloud, base=0.78)  # gloss top
    b.poly([(36, 34), (46, 34), (39, 45), (47, 45),
            (30, 62), (35, 48), (28, 48)], bolt, base=0.72)
    b.poly([(37, 36), (42, 36), (37, 44), (41, 44),
            (34, 55), (37, 47), (33, 47)], bolt, base=0.92)
    star(b, 54, 12, 4.6, bolt[5])
    star(b, 10, 44, 3.4, cloud[6])
    return finish_icon(b, cloud, (60, 150, 255))


def voidwalker():
    b = Buf()
    void = hue_ramp(7, 268, sat=0.78, light=(0.14, 0.62))
    pale = hue_ramp(6, 282, sat=0.7, light=(0.42, 0.9))
    # crescent moon: outer disc minus offset disc (drawn as
    # two arcs of capsules so the bite stays transparent)
    for k in range(25):
        a = -2.25 + k / 24 * 4.5
        x = 30 + math.cos(a) * 19
        y = 32 + math.sin(a) * 21
        r = 7.5 - abs(k - 12) / 12 * 3.4
        b.disc(x, y, r, void[2 + (k % 3)])
    for k in range(17):  # lit inner edge
        a = -2.0 + k / 16 * 4.0
        x = 31 + math.cos(a) * 14.5
        y = 32 + math.sin(a) * 16.5
        b.disc(x, y, 2.6, pale[3])
    b.disc(24, 18, 3.2, pale[5])  # gloss
    star(b, 48, 18, 7, pale[5])
    star(b, 52, 44, 4.6, pale[4])
    b.disc(44, 34, 2.4, pale[5])
    return finish_icon(b, void, (150, 80, 255))


def stonefist():
    b = Buf()
    stone = hue_ramp(7, 34, sat=0.42, light=(0.14, 0.66))
    amber = hue_ramp(6, 40, sat=0.92, light=(0.26, 0.8))
    # mountain fist: three rock peaks, broad base
    b.poly([(6, 56), (18, 26), (26, 40), (34, 14),
            (43, 36), (50, 24), (58, 56)], stone, base=0.52)
    b.poly([(34, 14), (43, 36), (38, 56), (30, 56),
            (26, 40)], stone, base=0.66)  # lit face
    b.poly([(18, 26), (26, 40), (22, 56), (10, 56)],
           stone, base=0.4)
    for pts in (((24, 38), (28, 46), (25, 53)),
                ((44, 40), (41, 47), (45, 54))):
        for k in range(len(pts) - 1):
            b.capsule(*pts[k], *pts[k + 1], 1.1, 1.1, stone,
                      base=0.14)
    b.poly([(32, 34), (37, 42), (32, 52), (27, 42)],
           amber, base=0.78)  # amber core gem
    b.poly([(32, 37), (34.6, 42), (32, 48), (29.4, 42)],
           amber, base=0.95)
    b.disc(32, 42, 1.8, (255, 248, 225, 255))
    star(b, 54, 12, 4.4, amber[5])
    star(b, 10, 16, 3.4, amber[4])
    return finish_icon(b, stone, (255, 170, 60))


def warden():
    b = Buf()
    sculk = hue_ramp(7, 192, sat=0.62, light=(0.10, 0.52))
    glow = hue_ramp(6, 172, sat=0.9, light=(0.3, 0.85))
    # horn arcs sweeping up-out from a dark head mass
    for side in (-1, 1):
        pts = [(32 + side * (6 + k * 2.3),
                27 - k * 4.4 + (k * k) * 0.30)
               for k in range(7)]
        for k in range(6):
            b.capsule(*pts[k], *pts[k + 1], 3.6 - k * 0.42,
                      3.2 - k * 0.42, glow, base=0.55 + k * 0.04)
    b.blob(32, 34, 17, 19, sculk, base=0.5)
    b.blob(32, 27, 13, 10, sculk, base=0.6)
    # glowing chest core diamond, centred
    b.poly([(32, 32), (38.5, 41), (32, 52), (25.5, 41)],
           glow, base=0.8)
    b.poly([(32, 36), (35.4, 41), (32, 47.4), (28.6, 41)],
           glow, base=0.96)
    b.disc(32, 41, 2.0, (240, 255, 250, 255))
    b.rect(22, 24, 5, 2.6, glow[5])  # eye slits
    b.rect(37, 24, 5, 2.6, glow[5])
    star(b, 56, 40, 3.8, glow[5])
    return finish_icon(b, sculk, (40, 230, 200))


def frost():
    b = Buf()
    ice = hue_ramp(7, 202, sat=0.72, light=(0.24, 0.88))
    # six-arm snowflake crystal, branches + centre gem
    for i in range(6):
        a = i / 6 * math.tau - math.pi / 2
        ux, uy = math.cos(a), math.sin(a)
        tip = (32 + ux * 24, 32 + uy * 24)
        b.capsule(32, 32, tip[0], tip[1], 3.4, 1.6, ice,
                  base=0.62)
        for t, ln in ((0.45, 9), (0.72, 7)):
            bx, by = 32 + ux * 24 * t, 32 + uy * 24 * t
            for s in (-1, 1):
                ba = a + s * 0.72
                b.capsule(bx, by, bx + math.cos(ba) * ln,
                          by + math.sin(ba) * ln, 2.2, 1.0,
                          ice, base=0.7)
        b.poly([(tip[0] + ux * 4, tip[1] + uy * 4),
                (tip[0] - uy * 3.4, tip[1] + ux * 3.4),
                (tip[0] + uy * 3.4, tip[1] - ux * 3.4)],
               ice, base=0.8)
    b.poly([(32, 22), (39, 32), (32, 42), (25, 32)], ice,
           base=0.82)
    b.poly([(32, 26.4), (35.6, 32), (32, 37.6), (28.4, 32)],
           ice, base=0.96)
    b.disc(32, 32, 2.2, (255, 255, 255, 255))
    star(b, 54, 10, 4.2, ice[6])
    star(b, 10, 54, 3.6, ice[5])
    return finish_icon(b, ice, (90, 200, 255))


def wood():
    b = Buf()
    leaf = hue_ramp(7, 122, sat=0.72, light=(0.14, 0.62))
    pink = hue_ramp(6, 336, sat=0.78, light=(0.3, 0.82))
    # five-petal flower over two leaves, glowing heart
    for side in (-1, 1):
        b.poly([(32, 48), (32 + side * 22, 40),
                (32 + side * 24, 54), (32 + side * 8, 58)],
               leaf, base=0.5)
        b.capsule(32, 50, 32 + side * 19, 47, 1.3, 1.3,
                  leaf, base=0.72)
    for i in range(5):
        a = -math.pi / 2 + i / 5 * math.tau
        cx, cy = 32 + math.cos(a) * 13.5, 30 + math.sin(a) * 13.5
        b.blob(cx, cy, 10.5, 8.6, pink, base=0.6,
               rot=a + math.pi / 2)
        b.blob(cx, cy, 6.4, 5.0, pink, base=0.78,
               rot=a + math.pi / 2)
    b.disc(32, 30, 7.6, leaf[2])
    b.disc(32, 30, 5.6, pink[4])
    b.disc(32, 30, 3.0, (255, 246, 220, 255))
    star(b, 54, 12, 4.4, pink[5])
    star(b, 10, 18, 3.4, leaf[6])
    return finish_icon(b, pink, (255, 110, 170))


def spectral():
    b = Buf()
    blade = hue_ramp(7, 272, sat=0.66, light=(0.22, 0.9))
    deep = hue_ramp(6, 262, sat=0.72, light=(0.12, 0.52))
    # soul sword point-up through a crescent, wisps at base
    for k in range(19):
        a = 0.5 + k / 18 * 3.6
        x = 32 + math.cos(a) * 19
        y = 36 + math.sin(a) * 17
        b.disc(x, y, 5.6 - abs(k - 9) / 9 * 2.2, deep[2 + k % 3])
    b.poly([(25.5, 40), (32, 5), (38.5, 40), (32, 45)],
           blade, base=0.66)
    b.poly([(32, 5), (38.5, 40), (32, 45)], blade, base=0.86)
    b.capsule(32, 14, 32, 40, 1.2, 1.2, deep, base=0.4)
    b.capsule(21, 44, 43, 44, 3.0, 3.0, deep, base=0.6)
    b.disc(21, 44, 3.4, blade[4])
    b.disc(43, 44, 3.4, blade[4])
    b.capsule(32, 46, 32, 55, 2.8, 2.8, deep, base=0.45)
    b.disc(32, 57, 4.0, blade[4])
    b.disc(32, 57, 1.9, (250, 245, 255, 255))
    for x, y in ((14, 50), (50, 50)):
        b.blob(x, y, 4.4, 5.0, blade, base=0.7)
        b.capsule(x - 2, y + 4, x - 3, y + 9, 1.7, 0.6,
                  deep, base=0.55)
        b.capsule(x + 2, y + 4, x + 3.4, y + 8.4, 1.7, 0.6,
                  deep, base=0.5)
    star(b, 52, 14, 4.6, blade[6])
    star(b, 12, 22, 3.6, blade[5])
    return finish_icon(b, blade, (180, 120, 255))


def archeart():
    b = Buf()
    gun = hue_ramp(7, 216, sat=0.42, light=(0.14, 0.62))
    cyan = hue_ramp(6, 196, sat=0.94, light=(0.3, 0.86))
    gold = hue_ramp(6, 44, sat=0.9, light=(0.26, 0.78))
    # wing plates fanning from a glowing core ring
    for side in (-1, 1):
        for i in range(3):
            y0 = 22 + i * 9
            b.poly([(32 + side * 7, y0),
                    (32 + side * (27 - i * 2), y0 - 11 + i * 8),
                    (32 + side * (25 - i * 2), y0 + 1 + i * 5),
                    (32 + side * 8, y0 + 6)],
                   gun if i % 2 else gold, base=0.58 - i * 0.06)
    for k in range(28):  # core ring
        a = k / 28 * math.tau
        b.disc(32 + math.cos(a) * 14.5, 34 + math.sin(a) * 14.5,
               4.4, gun[3 + k % 3])
    b.disc(32, 34, 11.5, cyan[1])
    b.disc(32, 34, 9.2, cyan[3])
    b.poly([(32, 26), (38, 34), (32, 42), (26, 34)], cyan,
           base=0.9)
    b.disc(32, 34, 3.0, (245, 255, 255, 255))
    b.poly([(32, 6), (36.4, 15), (32, 20), (27.6, 15)], gold,
           base=0.78)  # crest gem
    star(b, 55, 50, 4.0, cyan[5])
    star(b, 9, 50, 3.4, gold[5])
    return finish_icon(b, gun, (60, 210, 255))


ICONS = {
    "emberheart": emberheart, "stormborn": stormborn,
    "voidwalker": voidwalker, "stonefist": stonefist,
    "warden": warden, "frost": frost, "wood": wood,
    "spectral": spectral, "archeart": archeart,
}

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, fn in ICONS.items():
        img = fn()
        img.save(os.path.join(OUT, name + ".png"))
        print(name, img.size)
