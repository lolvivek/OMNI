#!/usr/bin/env python3
"""Dev54 ability icons, same glossy emblem style as the
power icons (owner: aesthetic pixelated, clean, readable
what the move does at HUD size). One clear motif per move,
thick dark outline, saturated gradient bands, bright core,
sparkles. Original code-drawn, Codixel methods by hand.
Output: 64x64 gui/ability/<file>.png, same paths as before
so HUD/K/Workshop pick them up everywhere.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from PIL import Image
from make_pixel_sprites import Buf, hue_ramp
from make_power_icons import finish_icon, flame, star

OUT = os.path.join(os.path.dirname(__file__), "..",
                   "src/main/resources/assets/omni/textures"
                   "/gui/ability")
WHITE = (255, 250, 235, 255)


def R(hue, sat=0.85, light=(0.16, 0.72)):
    return hue_ramp(7, hue, sat=sat, light=light)


def bolt(b, x, y, s, ramp, base=0.72):
    b.poly([(x, y), (x + 11 * s, y), (x + 4 * s, y + 13 * s),
            (x + 12 * s, y + 13 * s), (x - 6 * s, y + 34 * s),
            (x - 1 * s, y + 19 * s), (x - 8 * s, y + 19 * s)],
           ramp, base=base)


def streaks(b, ramp, y0=22, n=3, x0=6, ln=18):
    for i in range(n):
        y = y0 + i * 10
        b.capsule(x0 + (i % 2) * 5, y, x0 + ln + (i % 2) * 5,
                  y, 2.2, 1.4, ramp, base=0.7)


def ring(b, cx, cy, r, ramp, base=0.65, w=3.4):
    for k in range(28):
        a = k / 28 * math.tau
        b.disc(cx + math.cos(a) * r, cy + math.sin(a) * r,
               w, ramp[2 + k % 4])


def fist(b, cx, cy, ramp, base=0.58, s=1.0):
    b.blob(cx, cy, 13 * s, 11 * s, ramp, base=base)
    for i in range(4):  # knuckles
        b.blob(cx - 9 * s + i * 6 * s, cy - 9 * s,
               3.6 * s, 4.2 * s, ramp, base=base + 0.1)
    b.blob(cx + 11 * s, cy + 3 * s, 5 * s, 6 * s, ramp,
           base=base - 0.04)  # thumb
    b.capsule(cx - 10 * s, cy + 8 * s, cx + 9 * s,
              cy + 8 * s, 2.4 * s, 2.4 * s, ramp, base=0.34)


def cracks(b, ramp, y=54):
    for i in range(5):
        x = 14 + i * 9
        b.capsule(x, y, x - 5 + (i % 3) * 5, y + 6, 1.3, 0.8,
                  ramp, base=0.2)


def spikes(b, ramp, base_y=56, hs=(18, 30, 22, 34, 16)):
    for i, h in enumerate(hs):
        x = 10 + i * 11
        b.poly([(x, base_y), (x + 5, base_y - h),
                (x + 10, base_y)], ramp, base=0.66)
        b.poly([(x + 5, base_y - h), (x + 10, base_y),
                (x + 5, base_y)], ramp, base=0.84)


def hand(b, cx, cy, ramp, s=1.0):
    b.blob(cx, cy, 10 * s, 11 * s, ramp, base=0.62)
    for i in range(4):
        fx = cx - 7.5 * s + i * 5 * s
        ln = (13 - abs(i - 1.5) * 2.4) * s
        b.capsule(fx, cy - 8 * s, fx + (i - 1.5) * 1.6,
                  cy - 8 * s - ln, 2.7 * s, 1.9 * s, ramp,
                  base=0.68)
    b.capsule(cx + 9 * s, cy + 2 * s, cx + 16 * s,
              cy - 5 * s, 3 * s, 2 * s, ramp, base=0.56)
    b.disc(cx, cy, 3.2 * s, ramp[1])


def cloud(b, ramp, cy=26):
    for cx, yy, rx, ry, base in ((22, cy + 4, 13, 10, 0.5),
                                 (34, cy - 3, 15, 12, 0.62),
                                 (46, cy + 4, 12, 9, 0.52),
                                 (34, cy + 7, 17, 9, 0.44)):
        b.blob(cx, yy, rx, ry, ramp, base=base)
    b.blob(27, cy - 6, 8, 5.4, ramp, base=0.8)


def sword(b, ramp, x0=18, y0=50, x1=50, y1=12, w=5):
    ux, uy = x1 - x0, y1 - y0
    ln = math.hypot(ux, uy); ux, uy = ux / ln, uy / ln
    nx, ny = -uy, ux
    b.poly([(x0 + nx * w, y0 + ny * w), (x1, y1),
            (x0 - nx * w, y0 - ny * w)], ramp, base=0.7)
    b.poly([(x1, y1), (x0 - nx * w, y0 - ny * w),
            (x0, y0)], ramp, base=0.9)
    b.capsule(x0 + nx * 9, y0 + ny * 9, x0 - nx * 9,
              y0 - ny * 9, 2.8, 2.8, ramp, base=0.4)
    b.capsule(x0, y0, x0 - ux * 9, y0 - uy * 9, 2.8, 2.8,
              ramp, base=0.32)
    b.disc(x0 - ux * 11, y0 - uy * 11, 3.6, ramp[5])


def missile(b, x, y, ramp, s=1.0, ang=-0.7):
    ux, uy = math.cos(ang), math.sin(ang)
    nx, ny = -uy, ux
    tip = (x + ux * 24 * s, y + uy * 24 * s)
    b.capsule(x, y, tip[0], tip[1], 4.6 * s, 2.2 * s, ramp,
              base=0.62)
    b.poly([tip, (x + nx * 6 * s, y + ny * 6 * s),
            (x - ux * 4 * s, y - uy * 4 * s)], ramp, base=0.5)
    b.poly([tip, (x - nx * 6 * s, y - ny * 6 * s),
            (x - ux * 4 * s, y - uy * 4 * s)], ramp, base=0.44)
    b.disc(x - ux * 5 * s, y - uy * 5 * s, 3.4 * s, ramp[5])


def snowflake(b, ramp, cx=32, cy=32, r=23):
    for i in range(6):
        a = i / 6 * math.tau - math.pi / 2
        ux, uy = math.cos(a), math.sin(a)
        b.capsule(cx, cy, cx + ux * r, cy + uy * r, 3.2, 1.5,
                  ramp, base=0.66)
        for t, ln in ((0.5, 8), (0.76, 6)):
            bx, by = cx + ux * r * t, cy + uy * r * t
            for s in (-1, 1):
                ba = a + s * 0.72
                b.capsule(bx, by, bx + math.cos(ba) * ln,
                          by + math.sin(ba) * ln, 2.0, 0.9,
                          ramp, base=0.74)
    b.disc(cx, cy, 5.4, ramp[5])
    b.disc(cx, cy, 2.4, WHITE)


# ---------------------------------------------------------- motifs
def m_fireball(b, p, s):
    streaks(b, s, 20, 3, 4, 16)
    b.disc(38, 32, 17, p[2]); b.disc(38, 32, 13.4, p[4])
    flame(b, 38, 46, 30, 11, s, base=0.7)
    b.disc(38, 36, 4.6, WHITE)


def m_dash_wing(b, p, s):
    streaks(b, s, 34, 3, 4, 20)
    for i in range(4):
        t = i / 3
        b.capsule(30, 36, 34 + t * 20, 12 + t * 16,
                  4.4 - t * 1.4, 1.8, p, base=0.66 - t * 0.1)
    flame(b, 28, 52, 26, 10, s, base=0.66)


def m_meteor(b, p, s):
    streaks(b, s, 12, 2, 30, 18)
    b.blob(26, 24, 13, 12, p, base=0.55)
    b.blob(22, 20, 6, 5, s, base=0.75)
    flame(b, 34, 30, 18, 8, s, base=0.7, lean=6)
    ring(b, 42, 52, 11, s, w=2.0)
    b.disc(42, 52, 3, s[5])


def m_eruption(b, p, s):
    b.poly([(6, 58), (24, 34), (40, 34), (58, 58)], p,
           base=0.5)
    flame(b, 32, 38, 30, 12, s, base=0.7)
    flame(b, 18, 46, 20, 8, p, base=0.6, lean=-4)
    flame(b, 46, 46, 20, 8, p, base=0.6, lean=4)
    b.capsule(24, 40, 20, 56, 2.4, 1.8, s, base=0.8)
    b.capsule(40, 40, 45, 56, 2.4, 1.8, s, base=0.8)


def m_nova(b, p, s):
    for i in range(8):
        a = i / 8 * math.tau
        b.poly([(32 + math.cos(a) * 10, 32 + math.sin(a) * 10),
                (32 + math.cos(a + 0.32) * 10,
                 32 + math.sin(a + 0.32) * 10),
                (32 + math.cos(a + 0.16) * 27,
                 32 + math.sin(a + 0.16) * 27)], p, base=0.6)
    flame(b, 32, 48, 34, 13, s, base=0.72)
    b.disc(32, 36, 5, WHITE)


def m_bolt_target(b, p, s):
    bolt(b, 30, 6, 1.25, s)
    ring(b, 32, 56, 12, p, w=2.6)
    b.disc(32, 56, 3, p[5])


def m_thunder_axe(b, p, s):
    b.capsule(20, 54, 42, 20, 3.4, 3.0, p, base=0.45)
    b.poly([(42, 8), (56, 18), (50, 34), (36, 26)], s,
           base=0.72)
    b.poly([(42, 8), (50, 34), (36, 26)], s, base=0.9)
    bolt(b, 12, 10, 0.8, s)


def m_chain(b, p, s):
    pts = [(12, 14), (30, 26), (20, 40), (40, 48), (52, 34)]
    for k in range(len(pts) - 1):
        b.capsule(*pts[k], *pts[k + 1], 3.0, 3.0, s, base=0.75)
    for x, y in pts:
        b.disc(x, y, 6.4, p[3]); b.disc(x, y, 3.4, s[5])


def m_storm_fly(b, p, s):
    cloud(b, p, 34)
    bolt(b, 30, 40, 0.62, s)
    b.poly([(32, 4), (40, 16), (35, 16), (35, 24),
            (29, 24), (29, 16), (24, 16)], s, base=0.85)


def m_tempest(b, p, s):
    cloud(b, p, 24)
    bolt(b, 14, 34, 0.78, s)
    bolt(b, 34, 32, 0.95, s)
    bolt(b, 48, 36, 0.66, s)


def m_blink(b, p, s):
    ring(b, 24, 32, 16, p, w=4.2)
    b.disc(24, 32, 7, s[3])
    b.poly([(40, 24), (56, 32), (40, 40), (44, 32)], s,
           base=0.85)
    streaks(b, p, 48, 2, 36, 16)


def m_veil(b, p, s):
    b.blob(32, 34, 17, 20, p, base=0.48)  # cloak hood
    b.blob(32, 28, 11, 10, p, base=0.3)
    b.capsule(20, 28, 44, 28, 2.6, 2.6, s, base=0.8)
    b.disc(32, 28, 4.2, s[5])
    b.capsule(18, 18, 48, 48, 3.4, 3.4, s, base=0.9)


def m_phase(b, p, s):
    streaks(b, p, 18, 3, 4, 18)
    b.poly([(24, 52), (52, 12), (56, 16), (34, 56)], s,
           base=0.8)
    b.poly([(14, 44), (38, 14), (42, 18), (22, 50)], p,
           base=0.62)


def m_rift(b, p, s):
    for i, r in enumerate((22, 16, 10)):
        ring(b, 32, 32, r, p if i % 2 else s, w=3.6)
    b.disc(32, 32, 5.4, s[5])
    for i in range(4):
        a = i / 4 * math.tau + 0.4
        b.capsule(32 + math.cos(a) * 26, 32 + math.sin(a) * 26,
                  32 + math.cos(a + 0.7) * 20,
                  32 + math.sin(a + 0.7) * 20, 2.4, 1.4, s,
                  base=0.7)


def m_grasp(b, p, s):
    hand(b, 32, 34, p, 1.05)
    for side in (-1, 1):
        pts = [(32 + side * 16, 56), (32 + side * 24, 42),
               (32 + side * 20, 26)]
        for k in range(2):
            b.capsule(*pts[k], *pts[k + 1], 3.2, 2.2, s,
                      base=0.66)
    b.disc(32, 34, 4, s[5])


def m_slam(b, p, s):
    fist(b, 32, 28, p, 0.58, 1.05)
    for i in range(3):
        b.capsule(18 + i * 14, 46, 14 + i * 16, 54, 2.6, 1.6,
                  s, base=0.8)
    cracks(b, p, 54)


def m_skin(b, p, s):
    b.poly([(32, 6), (52, 13), (52, 32), (32, 58),
            (12, 32), (12, 13)], p, base=0.55)
    b.poly([(32, 12), (46, 17), (46, 31), (32, 50),
            (18, 31), (18, 17)], p, base=0.72)
    b.poly([(32, 20), (38, 29), (32, 40), (26, 29)], s,
           base=0.85)
    b.disc(32, 29, 2.4, WHITE)


def m_wall(b, p, s):
    for row in range(4):
        y = 16 + row * 11
        off = 7 if row % 2 else 0
        for col in range(3):
            x = 8 + col * 17 + off
            if x + 15 > 60:
                continue
            b.rect(x, y, 15, 9, p[3 + (row + col) % 3])
    b.rect(8, 12, 48, 4, s[4])


def m_boulder(b, p, s):
    b.blob(28, 38, 17, 15, p, base=0.56)
    b.blob(22, 32, 8, 6, p, base=0.74)
    b.capsule(18, 44, 26, 50, 1.4, 1.4, p, base=0.2)
    for k in range(7):
        a = -2.4 + k / 6 * 1.9
        b.disc(36 + math.cos(a) * 20, 30 + math.sin(a) * 20,
               2.6, s[4])
    b.poly([(52, 16), (58, 24), (46, 26)], s, base=0.85)


def m_meteor_fist(b, p, s):
    streaks(b, s, 10, 2, 34, 18)
    flame(b, 26, 34, 24, 11, s, base=0.66, lean=-6)
    fist(b, 34, 40, p, 0.6, 1.0)
    cracks(b, p, 56)


def m_punch(b, p, s):
    fist(b, 28, 32, p, 0.6, 1.1)
    for i in range(3):
        a = -0.7 + i * 0.7
        b.capsule(46, 32, 46 + math.cos(a) * 13,
                  32 + math.sin(a) * 16, 2.8, 1.4, s, base=0.85)
    b.disc(46, 32, 4, s[5])


def m_shockwave(b, p, s):
    # highlighted figure centre + sculk rings rolling out
    for r in (26, 19, 12):
        pts = [(32 + math.cos(a) * r, 40 + math.sin(a) * r * 0.42)
               for a in [x / 20 * 6.283 for x in range(21)]]
        for k in range(20):
            b.capsule(*pts[k], *pts[k + 1], 1.9, 1.9, s,
                      base=0.92 - r / 60)
    b.blob(32, 24, 7, 8, p, base=0.55)
    b.rect(25, 30, 14, 16, p[3]); b.rect(25, 30, 14, 4, p[5])
    for x in (14, 50):
        b.disc(x, 18, 4.5, s[4]); b.disc(x, 18, 2, WHITE)


def m_carry_old(b, p, s):
    b.rect(16, 30, 32, 24, p[3])
    b.rect(16, 30, 32, 6, p[5])
    b.capsule(16, 42, 48, 42, 2.2, 2.2, p, base=0.3)
    b.capsule(32, 30, 32, 54, 2.2, 2.2, p, base=0.3)
    for x in (20, 44):
        b.poly([(x, 8), (x + 6, 18), (x + 2, 18), (x + 2, 26),
                (x - 2, 26), (x - 2, 18), (x - 6, 18)], s,
               base=0.85)


def m_dive(b, p, s):
    b.poly([(27, 6), (37, 6), (37, 24), (44, 24),
            (32, 42), (20, 24), (27, 24)], s, base=0.85)
    for i in range(4):
        x = 12 + i * 13
        b.capsule(x, 58, x + 4, 44 - (i % 2) * 5, 3.2, 1.8,
                  p, base=0.6)
        b.disc(x + 4, 43 - (i % 2) * 5, 3.4, s[4])
    b.rect(8, 56, 48, 5, p[2])


def m_roar(b, p, s):
    b.blob(24, 34, 15, 17, p, base=0.52)
    for side in (-1, 1):
        pts = [(24 + side * 8, 22), (24 + side * 15, 12),
               (24 + side * 19, 6)]
        for k in range(2):
            b.capsule(*pts[k], *pts[k + 1], 3.2, 1.8, s,
                      base=0.66)
    b.rect(16, 30, 5, 2.6, s[5]); b.rect(28, 30, 5, 2.6, s[5])
    b.blob(28, 44, 8, 5.4, p, base=0.36)
    for i, r in enumerate((9, 15, 21)):
        pts = [(40 + math.cos(a) * r * 0.55,
                34 + math.sin(a) * r)
               for a in [x / 8 * 1.7 - 0.85 for x in range(9)]]
        for k in range(8):
            b.capsule(*pts[k], *pts[k + 1], 2.2, 2.2, s,
                      base=0.85 - i * 0.12)


def m_sonic(b, p, s):
    b.disc(16, 32, 7, s[4]); b.disc(16, 32, 3.4, WHITE)
    for i, r in enumerate((11, 18, 25)):
        pts = [(20 + math.cos(a) * r * 0.62,
                32 + math.sin(a) * r)
               for a in [x / 10 * 1.9 - 0.95 for x in range(11)]]
        for k in range(10):
            b.capsule(*pts[k], *pts[k + 1], 2.0, 2.0, s,
                      base=0.88 - i * 0.14)


def m_shard(b, p, s):
    streaks(b, p, 18, 2, 4, 14)
    b.poly([(18, 48), (44, 10), (52, 18), (30, 54)], p,
           base=0.7)
    b.poly([(44, 10), (52, 18), (30, 54), (28, 34)], p,
           base=0.9)
    b.disc(40, 24, 2.6, WHITE)


def m_ice_dash(b, p, s):
    streaks(b, p, 16, 3, 4, 20)
    spikes(b, p, 56, (14, 24, 34, 24))
    b.poly([(38, 40), (54, 22), (57, 28), (44, 46)], s,
           base=0.85)


def m_prison(b, p, s):
    b.blob(32, 34, 10, 13, s, base=0.5)
    b.disc(32, 24, 6.4, s[4])
    for x in (12, 22, 32, 42, 52):
        b.capsule(x, 10, x, 56, 3.0, 3.0, p, base=0.72)
    b.rect(8, 8, 48, 5, p[5]); b.rect(8, 53, 48, 5, p[5])


def m_spikes(b, p, s):
    spikes(b, p)
    snowflake(b, s, 50, 14, 9)


def m_zero(b, p, s):
    ring(b, 32, 32, 25, s, w=3.0)
    snowflake(b, p, 32, 32, 20)


def m_whip(b, p, s):
    pts = [(14, 52), (24, 30), (40, 18), (54, 26), (48, 40)]
    for k in range(4):
        b.capsule(*pts[k], *pts[k + 1], 3.4 - k * 0.5,
                  3.0 - k * 0.5, p, base=0.62)
    b.blob(48, 42, 6, 5, s, base=0.72)
    b.blob(20, 38, 5, 4, s, base=0.66)
    b.capsule(10, 56, 16, 48, 3.6, 3.2, p, base=0.4)


def m_root_trap(b, p, s):
    ring(b, 32, 46, 17, s, w=3.0)
    for i in range(5):
        x = 14 + i * 9
        pts = [(x, 58), (x + 3, 44), (x + (6 if i % 2 else -2),
               32 - (i % 3) * 4)]
        for k in range(2):
            b.capsule(*pts[k], *pts[k + 1], 3.0, 1.8, p,
                      base=0.6)
        b.blob(pts[2][0], pts[2][1], 4, 3.4, s, base=0.7)


def m_bloom(b, p, s):
    for i in range(5):
        a = -math.pi / 2 + i / 5 * math.tau
        cx, cy = 32 + math.cos(a) * 13, 30 + math.sin(a) * 13
        b.blob(cx, cy, 10, 8.4, s, base=0.62, rot=a + 1.57)
    b.disc(32, 30, 6.6, p[4]); b.disc(32, 30, 3, WHITE)
    for x, y, r in ((12, 50, 5), (24, 56, 4), (46, 54, 5.4),
                    (54, 44, 3.6)):
        b.disc(x, y, r, p[3]); b.disc(x - 1, y - 1, r * 0.4,
                                     p[6])


def m_build(b, p, s):
    b.poly([(10, 30), (32, 12), (54, 30)], s, base=0.62)
    b.rect(16, 30, 32, 26, p[3])
    b.rect(16, 30, 32, 5, p[5])
    b.rect(27, 40, 10, 16, p[1])
    b.rect(20, 36, 6, 6, s[5]); b.rect(39, 36, 6, 6, s[5])


def m_tree(b, p, s):
    b.capsule(32, 58, 32, 34, 6.4, 4.6, p, base=0.5)
    for side in (-1, 1):
        b.capsule(32, 58, 32 + side * 13, 60, 3.4, 1.6, p,
                  base=0.44)
        b.capsule(32, 40, 32 + side * 15, 28, 3.6, 2.0, p,
                  base=0.55)
    for cx, cy, r, base in ((20, 22, 11, 0.55), (34, 14, 13, 0.66),
                            (46, 24, 10, 0.58), (32, 28, 11, 0.5)):
        b.blob(cx, cy, r, r * 0.84, s, base=base)
    for x, y in ((24, 18), (40, 12), (47, 27)):
        b.disc(x, y, 2.8, p[5])


def m_spear(b, p, s):
    b.capsule(14, 54, 42, 24, 3.0, 2.6, p, base=0.45)
    b.poly([(42, 24), (56, 6), (52, 28), (44, 32)], s,
           base=0.8)
    b.disc(42, 26, 3.6, s[5])
    streaks(b, p, 44, 2, 6, 14)


def m_chakrams(b, p, s):
    for cx, cy, r in ((24, 26, 14), (42, 42, 13)):
        ring(b, cx, cy, r, s, w=3.0)
        for i in range(4):
            a = i / 4 * math.tau + 0.4
            b.poly([(cx + math.cos(a) * (r + 7),
                     cy + math.sin(a) * (r + 7)),
                    (cx + math.cos(a + 0.4) * r,
                     cy + math.sin(a + 0.4) * r),
                    (cx + math.cos(a - 0.4) * r,
                     cy + math.sin(a - 0.4) * r)], p, base=0.7)
        b.disc(cx, cy, 3.4, WHITE)


def m_hands(b, p, s):
    hand(b, 24, 36, p, 0.92)
    hand(b, 44, 30, s, 0.8)


def m_crossbow(b, p, s):
    b.capsule(14, 40, 50, 40, 4.2, 3.6, p, base=0.5)
    pts = [(18 + math.sin(a) * 4, 40 + math.cos(a) * 20)
           for a in [x / 10 * 2.2 - 1.1 for x in range(11)]]
    # bow limbs vertical arc at front (right)
    pts = [(50 + math.sin(a) * 5, 40 + math.cos(a) * 21)
           for a in [x / 10 * 2.2 - 1.1 for x in range(11)]]
    for k in range(10):
        b.capsule(*pts[k], *pts[k + 1], 2.8, 2.8, p, base=0.62)
    b.capsule(pts[0][0], pts[0][1], 26, 40, 1.2, 1.2, s,
              base=0.8)
    b.capsule(26, 40, pts[-1][0], pts[-1][1], 1.2, 1.2, s,
              base=0.8)
    b.capsule(22, 40, 56, 40, 1.8, 1.8, s, base=0.9)
    b.poly([(56, 35), (63, 40), (56, 45)], s, base=0.95)
    b.capsule(18, 44, 24, 54, 3.2, 2.6, p, base=0.42)


def m_hammer(b, p, s):
    b.capsule(24, 56, 38, 28, 3.6, 3.2, p, base=0.45)
    b.poly([(22, 12), (52, 18), (48, 34), (20, 28)], s,
           base=0.68)
    b.poly([(22, 12), (36, 15), (34, 31), (20, 28)], s,
           base=0.88)
    cracks(b, p, 56)
    star(b, 54, 46, 4.4, s[5])


def m_repulsor(b, p, s):
    b.disc(22, 32, 11, p[3]); b.disc(22, 32, 7, s[4])
    b.disc(22, 32, 3.4, WHITE)
    b.capsule(30, 32, 60, 32, 5.2, 2.6, s, base=0.72)
    b.capsule(30, 32, 60, 32, 2.4, 1.2, s, base=0.95)
    for x in (42, 52):
        b.capsule(x, 26, x + 2.4, 32, 1.5, 1.5, s, base=0.8)
        b.capsule(x + 2.4, 32, x, 38, 1.5, 1.5, s, base=0.8)


def m_missiles(b, p, s):
    missile(b, 12, 48, p, 0.95)
    missile(b, 24, 56, s, 1.05)
    missile(b, 8, 32, p, 0.8)
    flame(b, 14, 60, 14, 6, s, base=0.8)


def m_twin(b, p, s):
    for y in (22, 42):
        b.disc(14, y, 7.6, p[3]); b.disc(14, y, 4, s[5])
        b.capsule(20, y, 58, y, 3.8, 1.8, s, base=0.78)
        b.capsule(20, y, 58, y, 1.7, 0.9, s, base=0.96)


def m_snare(b, p, s):
    ring(b, 32, 42, 18, p, w=3.6)
    spikes(b, p, 52, (16, 26, 18))
    snowflake(b, s, 48, 16, 10)


def m_glacier(b, p, s):
    spikes(b, p, 58, (26, 42, 32, 46, 24))
    snowflake(b, s, 14, 14, 9)
    b.disc(32, 30, 4, WHITE)


def m_gravity(b, p, s):
    for i, r in enumerate((23, 16, 9)):
        pts = [(32 + math.cos(a + i) * r,
                32 + math.sin(a + i) * r * 0.82)
               for a in [x / 14 * 4.6 for x in range(15)]]
        for k in range(14):
            b.capsule(*pts[k], *pts[k + 1], 3.0, 2.2,
                      p if i % 2 else s, base=0.7)
    b.disc(32, 32, 5, s[5])


def m_horizon(b, p, s):
    ring(b, 32, 32, 21, s, w=4.4)
    b.disc(32, 32, 15, p[0])
    b.disc(32, 32, 10, (8, 4, 18, 255))
    b.capsule(10, 40, 54, 24, 3.4, 2.2, s, base=0.85)


def m_solar(b, p, s):
    for i in range(8):
        a = i / 8 * math.tau
        b.poly([(32 + math.cos(a) * 13, 32 + math.sin(a) * 13),
                (32 + math.cos(a + 0.4) * 13,
                 32 + math.sin(a + 0.4) * 13),
                (32 + math.cos(a + 0.2) * 27,
                 32 + math.sin(a + 0.2) * 27)], p, base=0.66)
    b.disc(32, 32, 14, s[3]); b.disc(32, 32, 9.4, s[5])
    b.disc(32, 32, 4.4, WHITE)


def m_barrage(b, p, s):
    for x, y in ((16, 14), (32, 8), (48, 16)):
        missile(b, x, y, p, 0.82, ang=1.25)
    cracks(b, s, 54)
    flame(b, 32, 58, 18, 9, s, base=0.72)


def m_arc(b, p, s):
    pts = [(10, 50), (24, 30), (36, 42), (50, 16)]
    for k in range(3):
        b.capsule(*pts[k], *pts[k + 1], 3.6, 3.6, s, base=0.82)
    for x, y in pts:
        ring(b, x, y, 6.4, p, w=2.8)
        b.disc(x, y, 2.8, WHITE)


def m_thunder_stream(b, p, s):
    for y in (22, 42):
        b.disc(12, y, 7.6, p[3]); b.disc(12, y, 4, s[5])
        pts = [(18, y), (30, y - 6), (38, y + 5), (56, y - 2)]
        for k in range(3):
            b.capsule(*pts[k], *pts[k + 1], 3.4, 2.6, s,
                      base=0.85)


# file -> (motif, primary ramp, secondary ramp, glow rgb)
FIRE, GOLD = R(14, 0.92), R(44, 0.95, (0.3, 0.84))
STORM, BOLT = R(214, 0.78), R(48, 0.97, (0.34, 0.86))
VOID, PALE = R(268, 0.78, (0.14, 0.64)), R(282, 0.72, (0.42, 0.9))
STONE, AMBER = R(34, 0.46, (0.14, 0.68)), R(40, 0.92, (0.26, 0.82))
SCULK, SGLOW = R(192, 0.64, (0.1, 0.54)), R(172, 0.92, (0.3, 0.86))
ICE, ICE2 = R(202, 0.74, (0.24, 0.9)), R(196, 0.9, (0.34, 0.92))
LEAF, PINK = R(122, 0.74, (0.14, 0.64)), R(336, 0.8, (0.3, 0.84))
BARK = R(28, 0.55, (0.12, 0.52))
SOUL, SOUL2 = R(272, 0.68, (0.22, 0.9)), R(262, 0.74, (0.14, 0.56))
GUN, CYAN = R(216, 0.44, (0.14, 0.64)), R(196, 0.94, (0.3, 0.88))

ICONS = {
    "emberheart_0": (m_fireball, FIRE, GOLD, (255, 110, 30)),
    "emberheart_1": (m_dash_wing, FIRE, GOLD, (255, 110, 30)),
    "emberheart_2": (m_meteor, STONE, FIRE, (255, 140, 40)),
    "emberheart_3": (m_eruption, STONE, FIRE, (255, 110, 30)),
    "emberheart_4": (m_nova, FIRE, GOLD, (255, 90, 20)),
    "stormborn_0": (m_bolt_target, STORM, BOLT, (80, 160, 255)),
    "stormborn_1": (m_thunder_axe, STORM, BOLT, (80, 160, 255)),
    "stormborn_2": (m_chain, STORM, BOLT, (80, 160, 255)),
    "stormborn_3": (m_storm_fly, STORM, BOLT, (80, 160, 255)),
    "stormborn_4": (m_tempest, STORM, BOLT, (80, 160, 255)),
    "voidwalker_0": (m_blink, VOID, PALE, (150, 80, 255)),
    "voidwalker_1": (m_veil, VOID, PALE, (150, 80, 255)),
    "voidwalker_2": (m_phase, VOID, PALE, (150, 80, 255)),
    "voidwalker_3": (m_rift, VOID, PALE, (150, 80, 255)),
    "voidwalker_4": (m_grasp, VOID, PALE, (150, 80, 255)),
    "stonefist_0": (m_slam, STONE, AMBER, (255, 170, 60)),
    "stonefist_1": (m_skin, STONE, AMBER, (255, 170, 60)),
    "stonefist_2": (m_wall, STONE, AMBER, (255, 170, 60)),
    "stonefist_3": (m_boulder, STONE, AMBER, (255, 170, 60)),
    "stonefist_4": (m_meteor_fist, STONE, FIRE, (255, 140, 40)),
    "warden_0": (m_punch, SCULK, SGLOW, (40, 230, 200)),
    "warden_1": (m_shockwave, SCULK, SGLOW, (40, 230, 200)),
    "warden_2": (m_dive, SCULK, SGLOW, (40, 230, 200)),
    "warden_3": (m_roar, SCULK, SGLOW, (40, 230, 200)),
    "warden_4": (m_sonic, SCULK, SGLOW, (40, 230, 200)),
    "frost_0": (m_shard, ICE, ICE2, (90, 200, 255)),
    "frost_1": (m_ice_dash, ICE, ICE2, (90, 200, 255)),
    "frost_2": (m_prison, ICE, STORM, (90, 200, 255)),
    "frost_3": (m_spikes, ICE, ICE2, (90, 200, 255)),
    "frost_4": (m_zero, ICE, ICE2, (90, 200, 255)),
    "wood_0": (m_whip, LEAF, PINK, (90, 230, 120)),
    "wood_1": (m_root_trap, BARK, LEAF, (90, 230, 120)),
    "wood_2": (m_bloom, LEAF, PINK, (255, 110, 170)),
    "wood_3": (m_build, BARK, LEAF, (90, 230, 120)),
    "wood_4": (m_tree, BARK, LEAF, (90, 230, 120)),
    "spectral_0": (m_spear, SOUL2, SOUL, (180, 120, 255)),
    "spectral_1": (m_chakrams, SOUL2, SOUL, (180, 120, 255)),
    "spectral_2": (m_hands, SOUL, SOUL2, (180, 120, 255)),
    "spectral_3": (m_crossbow, SOUL2, SOUL, (180, 120, 255)),
    "spectral_4": (m_hammer, SOUL2, SOUL, (180, 120, 255)),
}
# suit universal + exclusives, tinted per suit
SUITS = {
    "suit22": (ICE, ICE2, (90, 200, 255)),
    "suit23": (VOID, PALE, (150, 80, 255)),
    "suit24": (FIRE, GOLD, (255, 150, 40)),
    "suit25": (STORM, BOLT, (90, 180, 255)),
}
for suit, (p, s, glow) in SUITS.items():
    ICONS[suit + "_repulsor"] = (m_repulsor, GUN, s, glow)
    ICONS[suit + "_missiles"] = (m_missiles, GUN, s, glow)
    ICONS[suit + "_twin"] = (m_twin, GUN, s, glow)
ICONS.update({
    "suit22_cryo_snare": (m_snare, ICE, ICE2, (90, 200, 255)),
    "suit22_glacial_cataclysm": (m_glacier, ICE, ICE2,
                                 (90, 200, 255)),
    "suit23_gravity_well": (m_gravity, VOID, PALE,
                            (150, 80, 255)),
    "suit23_event_horizon": (m_horizon, VOID, PALE,
                             (150, 80, 255)),
    "suit24_solar_flare": (m_solar, FIRE, GOLD, (255, 170, 40)),
    "suit24_sunfall_barrage": (m_barrage, GUN, GOLD,
                               (255, 150, 40)),
    "suit25_arc_chain": (m_arc, STORM, BOLT, (90, 180, 255)),
    "suit25_twin_thunder_stream": (m_thunder_stream, GUN,
                                   BOLT, (90, 180, 255)),
})

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, (fn, p, s, glow) in ICONS.items():
        b = Buf()
        fn(b, p, s)
        star(b, 56, 10, 3.8, s[5])
        img = finish_icon(b, p, glow)
        img.save(os.path.join(OUT, name + ".png"))
    print(len(ICONS), "ability icons")
