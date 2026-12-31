#!/usr/bin/env python3
"""Dev55 pixel awakening sprites: REAL Minecraft proportions.

Owner rejected dev53/54: "Animation are not humans and no
that is not wardon". Cause: organic blobs/capsules. Fix
(Codixel reference method): start from the real vanilla
model proportions and silhouettes, then pixelate/rig:

- Player = vanilla box model side profile: square head,
  box torso, STRAIGHT box arms/legs swinging from
  shoulder/hip (vanilla limbs do not bend at knee/elbow),
  hair cap, eye, shirt sleeves, pants, shoes.
  Units head8/torso12/leg12/arm12 scaled ~1.45.
- Warden = bulky box torso, big square head, branching
  sculk horns, long arms reaching near ground, short
  thick legs, dark chest cavity with rib arcs + glowing
  soul core, no eyes.
- Enderman tall/thin, stray = skeleton + hood + bow,
  iron golem = huge torso/arms, small head, long nose,
  vines. Non-mob powers = the boxy player using the power.
- MC skin texture: 2px pixel patches per part, flat face
  bands (front lighter), dark selective outline.
- Traverse 8 frames + signature 8 frames, 64x64, midway
  signature then continue, loop both directions (renderer).
All original code-drawn; no vanilla textures copied.
"""
import colorsys
import math
import os

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..",
                   "src/main/resources/assets/omni/textures"
                   "/gui/awakening_pixel")
W = H = 64
FRAMES = SIG_FRAMES = 8
GY = 61  # ground line (feet)


def hsl(h, s, l):
    r, g, b = colorsys.hls_to_rgb((h % 360) / 360.0, l, s)
    return (round(r * 255), round(g * 255), round(b * 255), 255)


def ramp(hue, sat, lo, hi, n=5):
    """Hue-shift ramp: dark cool, light warm (Codixel)."""
    out = []
    for i in range(n):
        t = i / (n - 1)
        dark_h = hue + ((240 - hue + 540) % 360 - 180) * 0.35
        lite_h = hue + ((55 - hue + 540) % 360 - 180) * 0.25
        h = dark_h * (1 - t) ** 2 + hue * 2 * t * (1 - t) \
            + lite_h * t * t
        s = sat * (0.75 + 0.25 * math.sin(math.pi * t))
        out.append(hsl(h, min(1, s), lo + (hi - lo) * t))
    return out


def hash2(x, y, seed):
    v = (x * 374761393 + y * 668265263 + seed * 974634) & 0xFFFFFFFF
    v = (v ^ (v >> 13)) * 1274126177 & 0xFFFFFFFF
    return ((v ^ (v >> 16)) % 100) / 100.0


class Buf:
    def __init__(self):
        self.px = [[None] * W for _ in range(H)]

    def set(self, x, y, col):
        x, y = int(round(x)), int(round(y))
        if 0 <= x < W and 0 <= y < H:
            self.px[y][x] = col

    def get(self, x, y):
        if 0 <= x < W and 0 <= y < H:
            return self.px[y][x]
        return None

    def rect(self, x, y, w, h, col):
        for yy in range(int(y), int(y + h)):
            for xx in range(int(x), int(x + w)):
                self.set(xx, yy, col)

    def disc(self, cx, cy, r, col):
        for y in range(int(cy - r), int(cy + r) + 1):
            for x in range(int(cx - r), int(cx + r) + 1):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                    self.set(x, y, col)

    def box(self, jx, jy, ang_deg, length, width, pal,
            seed=1, base=2, tex=0.16, end_pal=None,
            end_len=0):
        """Vanilla box limb: straight rectangle from joint,
        ang from straight-down, + = forward. Flat bands:
        front edge light, back edge dark, 2px MC texture
        patches. Returns end (hand/foot) centre."""
        a = math.radians(ang_deg)
        dx, dy = math.sin(a), math.cos(a)      # along limb
        px, py = math.cos(a), -math.sin(a)     # across, +front
        ex, ey = jx + dx * length, jy + dy * length
        R = length + width
        for y in range(int(jy - R), int(jy + R) + 1):
            for x in range(int(jx - R), int(jx + R) + 1):
                ox, oy = x - jx, y - jy
                v = ox * dx + oy * dy          # along 0..length
                u = ox * px + oy * py          # across
                if v < -0.5 or v > length or abs(u) > width / 2:
                    continue
                p = end_pal if (end_pal and
                                v > length - end_len) else pal
                idx = base
                if u > width * 0.28:
                    idx += 1                   # front face light
                elif u < -width * 0.28:
                    idx -= 1                   # back face dark
                hsh = hash2(int(u // 2), int(v // 2), seed)
                if hsh < tex:
                    idx -= 1
                elif hsh > 1 - tex * 0.7:
                    idx += 1
                idx = max(0, min(len(p) - 1, idx))
                self.set(x, y, p[idx])
        return ex, ey

    def cube(self, cx, cy, w, h, pal, seed=2, base=2,
             tex=0.14):
        """Axis-aligned box (head/torso front-on side view):
        front strip light, back strip dark, top lightest."""
        x0, y0 = cx - w / 2, cy - h / 2
        for y in range(int(y0), int(y0 + h)):
            for x in range(int(x0), int(x0 + w)):
                u = (x - x0) / w
                idx = base + (1 if u > 0.72 else
                              -1 if u < 0.24 else 0)
                if y - y0 < 2:
                    idx += 1
                hsh = hash2(int((x - x0) // 2),
                            int((y - y0) // 2), seed)
                if hsh < tex:
                    idx -= 1
                elif hsh > 1 - tex * 0.7:
                    idx += 1
                self.set(x, y, pal[max(0, min(len(pal) - 1,
                                              idx))])

    def line(self, x0, y0, x1, y1, col, wdt=1.6):
        n = max(2, int(math.hypot(x1 - x0, y1 - y0) * 2))
        for i in range(n + 1):
            t = i / n
            self.disc(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t,
                      wdt / 2, col)

    def poly(self, pts, pal, base=2):
        xs = [p[0] for p in pts]
        ys = [p[1] for p in pts]
        for y in range(int(min(ys)), int(max(ys)) + 1):
            for x in range(int(min(xs)), int(max(xs)) + 1):
                inside = False
                for i in range(len(pts)):
                    x1, y1 = pts[i]
                    x2, y2 = pts[(i + 1) % len(pts)]
                    if (y1 > y) != (y2 > y) and \
                            x < x1 + (y - y1) * (x2 - x1) / (y2 - y1):
                        inside = not inside
                if inside:
                    idx = base + (1 if y < min(ys) + 3 else 0)
                    self.set(x, y, pal[min(len(pal) - 1, idx)])


def finish(b, outline):
    """Dark selective outline around silhouette."""
    out = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    op = out.load()
    for y in range(H):
        for x in range(W):
            if b.px[y][x] is not None:
                continue
            if any(b.get(x + dx, y + dy) is not None
                   for dx, dy in ((1, 0), (-1, 0), (0, 1),
                                  (0, -1))):
                op[x, y] = outline
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ip = img.load()
    for y in range(H):
        for x in range(W):
            if b.px[y][x] is not None:
                ip[x, y] = b.px[y][x]
    out.alpha_composite(img)
    return out


def sparkles(b, col, f, pts):
    for i, (x, y) in enumerate(pts):
        if (i + f) % 2 == 0:
            for dx, dy in ((0, 0), (0, -1), (0, 1), (-1, 0),
                           (1, 0)):
                b.set(x + dx, y + dy, col)


def swing(f):
    """Vanilla walk: sin swing, bob down at passing."""
    ph = f / FRAMES * math.tau
    return math.sin(ph), 0.9 * (0.5 + 0.5 * math.cos(2 * ph))


# ------------------------------------------------------------ player
SKIN = ramp(28, 0.48, 0.30, 0.72)
HAIR = ramp(24, 0.55, 0.06, 0.32)


def player(b, f, shirt, pants, pose="walk", arm_near=None,
           arm_far=None, head_pal=None, hair=True, cx=30):
    """Vanilla player, side profile, box parts. Straight
    limbs swing from shoulder/hip like the real model.
    Dims: leg17 torso17 head12 arm16 (8/12/12/12 units)."""
    s, bob = swing(f)
    if pose in ("stand", "cast"):
        s, bob = 0.35, 0.4
    hip = (cx, GY - 17 + bob)
    sho = (cx + (3 if pose == "fly" else 1), hip[1] - 16)
    if pose == "fly":
        hip = (cx - 4, GY - 24 + bob)
        sho = (cx + 5, hip[1] - 9)
    if pose == "hover":
        hip = (cx, GY - 21 + bob)
        sho = (cx + 1, hip[1] - 16)
    leg_ang = s * 30
    arm_ang = -s * 26
    # far leg + far arm (darker)
    if pose == "fly":
        b.box(hip[0] - 2, hip[1], -78 + s * 10, 17, 5, pants,
              seed=11, base=1, end_pal=HAIR, end_len=3)
    elif pose == "hover":
        b.box(hip[0] - 2, hip[1], s * 8, 17, 5, pants,
              seed=11, base=1, end_pal=HAIR, end_len=3)
    else:
        b.box(hip[0] - 2, hip[1], -leg_ang, 17, 5, pants,
              seed=11, base=1, end_pal=HAIR, end_len=3)
    fa = arm_far if arm_far is not None else \
        (105 if pose == "fly" else arm_ang - 4)
    b.box(sho[0] - 3, sho[1] + 1, fa, 16, 5, shirt, seed=12,
          base=1, end_pal=SKIN, end_len=6)
    # torso box (slight lean when flying: draw as box limb
    # from hip toward shoulder)
    lean = math.degrees(math.atan2(sho[0] - hip[0],
                                   hip[1] - sho[1]))
    b.box(hip[0], hip[1] + 1, -lean, -17 if False else 17,
          8, shirt, seed=13, base=2) if False else None
    # torso as rotated box upward: use box() downward from
    # shoulder with flipped angle
    b.box(sho[0], sho[1], 180 - lean, 17, 8, shirt, seed=13,
          base=2)
    b.rect(hip[0] - 4, hip[1] - 3, 9, 3, pants[1])  # belt
    # near leg
    if pose == "fly":
        b.box(hip[0] + 2, hip[1], -88 - s * 10, 17, 5, pants,
              seed=14, base=2, end_pal=HAIR, end_len=3)
    elif pose == "hover":
        b.box(hip[0] + 2, hip[1], -s * 8, 17, 5, pants,
              seed=14, base=2, end_pal=HAIR, end_len=3)
    else:
        b.box(hip[0] + 2, hip[1], leg_ang, 17, 5, pants,
              seed=14, base=2, end_pal=HAIR, end_len=3)
    # head cube
    hx = sho[0] + (5 if pose == "fly" else 1)
    hy = sho[1] - 6
    b.cube(hx, hy, 12, 12, head_pal or SKIN, seed=15, base=2)
    if hair:
        b.rect(hx - 6, hy - 6, 12, 4, HAIR[2])       # hair top
        b.rect(hx - 6, hy - 6, 4, 10, HAIR[1])       # hair back
        b.rect(hx + 2, hy - 6, 4, 2, HAIR[3])
    # eye (white + pupil) + mouth, front of face
    b.rect(hx + 3, hy - 1, 3, 2, (245, 245, 245, 255))
    b.rect(hx + 5, hy - 1, 1, 2, (30, 24, 40, 255))
    b.rect(hx + 4, hy + 3, 2, 1, SKIN[0])
    # near arm
    na = arm_near if arm_near is not None else \
        (88 if pose == "fly" else -arm_ang)
    hand = b.box(sho[0] + 3, sho[1] + 1, na, 16, 5, shirt,
                 seed=16, base=2, end_pal=SKIN, end_len=6)
    return {"hip": hip, "sho": sho, "head": (hx, hy),
            "hand": hand, "bob": bob, "s": s}


# ------------------------------------------------------------ WARDEN
def warden(f, sig=None):
    """Real Warden: bulky box torso, big square head, sculk
    horns branching up, long arms to near ground, short
    thick legs, chest cavity + ribs + soul core, no eyes."""
    b = Buf()
    body = ramp(194, 0.48, 0.10, 0.52)
    horn = ramp(174, 0.85, 0.20, 0.72)
    bone = ramp(170, 0.35, 0.35, 0.78)
    s, bob = swing(f)
    s *= 0.55
    if sig is not None:
        s, bob = 0.3, (1.6 if sig < 3 else 0.2)
    hip = (28, GY - 14 + bob)
    # far leg / arm
    b.box(hip[0] - 5, hip[1], -s * 40, 14, 9, body, seed=21,
          base=1)
    sho = (30, hip[1] - 20)
    b.box(sho[0] - 8, sho[1] + 2, s * 26 - 6, 31, 9, body,
          seed=22, base=1)
    # torso: wide box, leaning slightly forward
    b.box(sho[0], sho[1], 180 - 6, 21, 19, body, seed=23,
          base=2)
    # belly / chest front plate lighter sculk
    b.rect(sho[0] + 3, sho[1] + 2, 5, 16, body[2])
    # chest cavity: dark hollow + rib arcs + soul core
    cx, cy = sho[0] + 4, sho[1] + 8
    b.rect(cx - 6, cy - 7, 13, 15, (4, 18, 22, 255))
    for i in range(3):
        ry = cy - 4 + i * 4
        for k in range(9):
            a = -1.1 + k / 8 * 2.2
            b.set(cx + math.sin(a) * 5.4, ry + math.cos(a) * 1.6,
                  bone[3])
            b.set(cx + math.sin(a) * 5.4,
                  ry + math.cos(a) * 1.6 + 1, bone[2])
    pulse = 2.6 + (0.7 if f % 2 else 0) + \
        (sig * 0.5 if sig is not None and sig < 3 else 0)
    b.disc(cx, cy, pulse + 1.4, horn[1])
    b.disc(cx, cy, pulse, horn[3])
    b.disc(cx, cy, 1.4, (235, 255, 250, 255))
    # near leg
    b.box(hip[0] + 5, hip[1], s * 40, 14, 9, body, seed=24,
          base=2)
    # head: big square, low + forward, jaw
    hx, hy = sho[0] + 7, sho[1] - 8
    b.cube(hx, hy, 17, 14, body, seed=25, base=2)
    b.rect(hx + 2, hy + 4, 6, 3, body[1])            # jaw
    b.rect(hx + 3, hy + 3, 5, 1, (3, 12, 15, 255))   # mouth
    for tx in range(3):                              # teeth
        b.set(hx + 4 + tx * 2, hy + 4, bone[4])
    # sculk speckle on head/body
    for i in range(14):
        x = 20 + (i * 37) % 26
        y = 12 + (i * 23) % 34
        if b.get(x, y) is not None:
            b.set(x, y, horn[2])
    # horns: branching antlers up-back, both sides
    for far, off, base in ((True, -5, 1), (False, 0, 3)):
        jx, jy = hx - 3 + off, hy - 6
        b.line(jx, jy, jx - 4, jy - 6, horn[base], 3.2)
        b.line(jx - 4, jy - 6, jx - 8, jy - 10, horn[base + 1],
               2.4)
        b.line(jx - 3, jy - 5, jx, jy - 9, horn[base + 1],
               2.0)
        b.line(jx - 6, jy - 8, jx - 11, jy - 9, horn[base],
               1.8)
        b.disc(jx - 8, jy - 10, 1.6, horn[4])
    # near arm: long, knuckles near ground, claws
    hand = b.box(sho[0] + 8, sho[1] + 2, -s * 26, 31, 9,
                 body, seed=26, base=2)
    for c in range(3):
        b.line(hand[0] - 3 + c * 3, hand[1],
               hand[0] - 2 + c * 3, hand[1] + 4, bone[3], 1.8)
    # redraw core over arm overlap
    b.disc(cx, cy, pulse, horn[3])
    b.disc(cx, cy, 1.4, (235, 255, 250, 255))
    if sig is not None and sig >= 3:  # sonic boom rings
        for i in range(3):
            r = 5 + (sig - 3) * 4.5 + i * 6
            if r > 25:
                continue
            for k in range(13):
                a = -0.8 + k / 12 * 1.6
                b.disc(hx + 9 + math.cos(a) * r * 0.6,
                       hy + 4 + math.sin(a) * r, 1.3,
                       horn[4 - i])
    sparkles(b, horn[4], f, [(7, 12), (58, 16), (10, 46)])
    return finish(b, (3, 14, 17, 255))


# ------------------------------------------------------------ PHOENIX
def pyreheart(f, sig=None):
    """PHOENIX SOVEREIGN: real bird - beak, crest, layered
    wing flap, long tail feathers, talons. Sig: fire breath
    / nova burst midway, then flies on."""
    b = Buf()
    fire = ramp(16, 0.9, 0.16, 0.66)
    gold = ramp(44, 0.92, 0.26, 0.80)
    ph = f / FRAMES * math.tau
    flap = math.sin(ph)
    cy = 30 + math.sin(ph * 2) * 1.6
    if sig is not None:
        cy = 28
        flap = -0.7 if sig < 3 else 0.8
    # tail feathers streaming back-down
    for i in range(5):
        t = i / 4
        sway = math.sin(ph - t * 2) * 3
        b.line(24, cy + 3, 5 + t * 4, cy + 12 + t * 12 + sway,
               fire[1 + i % 3], 3.4 - t)
        b.disc(5 + t * 4, cy + 12 + t * 12 + sway, 2.2, gold[3])
    # far wing
    for i in range(4):
        t = i / 3
        b.line(30, cy - 2, 14 - t * 6,
               cy - 16 - flap * 8 + t * 9, fire[1], 4 - t)
    # body: teardrop chest
    b.poly([(20, cy + 5), (26, cy - 6), (38, cy - 7),
            (46, cy - 1), (42, cy + 6), (28, cy + 8)],
           fire, base=2)
    b.poly([(34, cy - 6), (44, cy - 2), (40, cy + 5),
            (32, cy + 4)], gold, base=2)  # bright chest
    # head + crest + beak + eye
    hx, hy = 45, cy - 9
    b.cube(hx, hy, 10, 9, fire, seed=31, base=3)
    for i in range(3):
        b.line(hx - 3 + i * 2, hy - 4, hx - 7 + i * 3,
               hy - 12 - (2 - abs(i - 1)) * 2, gold[3], 2.2)
    b.poly([(hx + 5, hy - 2), (hx + 12, hy + 1),
            (hx + 5, hy + 3)], gold, base=3)  # beak
    b.rect(hx + 2, hy - 2, 2, 2, (30, 10, 5, 255))
    b.set(hx + 3, hy - 2, (255, 240, 200, 255))
    # near wing: layered feathers fanning
    wx, wy = 32, cy - 3
    for i in range(6):
        t = i / 5
        tx = wx - 6 - t * 20
        ty = wy - 20 - flap * 10 + t * 22
        b.line(wx, wy, tx, ty, gold[2] if i % 2 else fire[3],
               4.6 - t * 1.6)
        b.disc(tx, ty, 2.0, gold[4])
    b.disc(wx, wy, 4.2, fire[3])
    # talons tucked
    for off in (-3, 3):
        b.line(34 + off, cy + 7, 32 + off, cy + 12, gold[2], 2)
        b.line(32 + off, cy + 12, 36 + off, cy + 13, gold[3], 1.6)
    if sig is not None and sig >= 2:
        # fire breath cone from beak
        grow = min(1.0, (sig - 1) / 2)
        bx, by = hx + 12, hy + 1
        b.poly([(bx, by - 2), (64, by - 10 * grow),
                (64, by + 12 * grow), (bx, by + 3)],
               fire, base=2)
        b.poly([(bx, by - 1), (64, by - 4 * grow),
                (64, by + 5 * grow), (bx, by + 2)],
               gold, base=3)
        for i in range(7):
            b.rect(52 + (i * 11 + sig * 3) % 12,
                   int(by - 8 + (i * 7) % 16), 2, 2, gold[4])
    for i in range(4):
        b.rect(14 - i * 3 + (f + i) % 3, 46 + (i * 4 + f) % 8,
               2, 2, gold[3])
    sparkles(b, gold[4], f, [(12, 10), (58, 12)])
    return finish(b, (60, 14, 4, 255))


# ------------------------------------------------------------ TEMPEST
def tempest(f, sig=None):
    """LIVING TEMPEST: storm cloud being - swirling cloud
    body, glowing eyes in the cloud, lightning arms, rain
    streaks, bolt tail. Sig: calls mega-bolt down."""
    b = Buf()
    cloud = ramp(222, 0.42, 0.14, 0.62)
    bolt = ramp(48, 0.95, 0.34, 0.85)
    ph = f / FRAMES * math.tau
    cy = 26 + math.sin(ph * 2) * 2
    if sig is not None:
        cy = 24
    # rain streaks under cloud
    for i in range(9):
        x = 14 + i * 4.6 + ((f * 3 + i * 2) % 4)
        y = cy + 14 + ((f * 5 + i * 7) % 12)
        b.line(x, y, x - 2, y + 6, cloud[3], 1.4)
    # bolt tail / legs of lightning
    for off, ph2 in ((-9, 0), (7, 2.1)):
        x = 32 + off + math.sin(ph + ph2) * 2
        pts = [(x, cy + 10), (x + 4, cy + 18), (x, cy + 19),
               (x + 5, cy + 30)]
        for k in range(3):
            b.line(*pts[k], *pts[k + 1], bolt[3], 3)
    # cloud body: stacked puffs, flat dark base
    for (cx, cyy, r) in ((20, cy + 4, 9), (30, cy - 4, 12),
                         (42, cy + 2, 10), (32, cy + 6, 13),
                         (24, cy - 8, 8), (40, cy - 8, 8)):
        b.disc(cx, cyy, r, cloud[2])
    for (cx, cyy, r) in ((28, cy - 8, 8), (38, cy - 6, 7)):
        b.disc(cx, cyy, r, cloud[3])
    b.rect(16, cy + 8, 34, 5, cloud[1])      # dark flat base
    b.rect(20, cy + 12, 26, 3, cloud[0])
    # swirl arcs
    for i in range(3):
        a0 = ph + i * 2.1
        for k in range(6):
            a = a0 + k * 0.28
            b.set(32 + math.cos(a) * (9 + i * 3),
                  cy + math.sin(a) * (5 + i * 2), cloud[4])
    # glowing eyes + mouth in cloud (storm face)
    glow = bolt[4] if sig is None or sig < 3 else (255, 255, 230, 255)
    b.rect(36, cy - 3, 4, 3, glow)
    b.rect(45, cy - 3, 4, 3, glow)
    b.rect(39, cy + 3, 7, 2, cloud[0])
    # lightning arms crackling out sides
    for side in (-1, 1):
        x = 32 + side * 17
        y = cy + 2 + math.sin(ph + side) * 3
        pts = [(x, y), (x + side * 6, y + 5),
               (x + side * 3, y + 6), (x + side * 8, y + 13)]
        for k in range(3):
            if (f + k) % 2 or sig is not None:
                b.line(*pts[k], *pts[k + 1], bolt[3], 2.6)
    if sig is not None and sig >= 3:
        # mega bolt from cloud base into tile
        bx = 44
        pts = [(bx, cy + 12), (bx - 5, 40), (bx + 2, 41),
               (bx - 4, 61)]
        for k in range(3):
            b.line(*pts[k], *pts[k + 1], bolt[2], 6)
            b.line(*pts[k], *pts[k + 1], bolt[4], 3)
        for i in range(7):
            x = 34 + i * 3.6
            h = 4 + ((i * 5 + sig) % 7)
            b.poly([(x, 61), (x + 1.8, 61 - h), (x + 3.6, 61)],
                   cloud, base=3)
    sparkles(b, bolt[4], f, [(10, 12), (58, 16), (54, 48)])
    return finish(b, (10, 16, 44, 255))


# ------------------------------------------------------------ UMBRA
def umbra(f, sig=None):
    """VOID WALKER: shadow being - tall dark cloak body
    tapering to wisps (no legs), long thin arms, purple
    eyes, particle trail. Sig: teleport vanish/reappear."""
    b = Buf()
    body = ramp(262, 0.42, 0.06, 0.40)
    pale = ramp(278, 0.70, 0.42, 0.88)
    s, bob = swing(f)
    if sig is not None and sig in (2, 3):
        for i in range(30):
            x = 14 + (i * 37 + sig * 13) % 38
            y = 5 + (i * 23 + sig * 7) % 54
            b.rect(x, y, 2, 2, pale[2] if i % 3 else pale[3])
        return finish(b, (8, 4, 20, 255))
    xoff = 6 if sig == 4 else (3 if sig == 5 else 0)
    top = 8 + bob
    # cloak: tapered box body widening at shoulders,
    # dissolving into wisp points at bottom
    for y in range(int(top), 56):
        t = (y - top) / 48
        wdt = 7 + math.sin(min(1, t * 1.6) * math.pi * 0.5) * 5 \
            - t * t * 7
        sway = math.sin(f / FRAMES * math.tau - t * 3) * 2.4 * t
        cx = 31 + xoff + sway
        for x in range(int(cx - wdt), int(cx + wdt)):
            if y > 46 and hash2(x // 2, y // 2, 41) < (y - 46) / 14:
                continue  # dissolve
            u = (x - cx) / max(wdt, 1)
            idx = 2 + (1 if u > 0.55 else -1 if u < -0.55 else 0)
            if hash2(x // 2, y // 2, 42) < 0.14:
                idx -= 1
            b.set(x, y, body[max(0, min(4, idx))])
    # head merged into cloak top, purple eyes
    b.cube(33 + xoff, top + 5, 12, 12, body, seed=43, base=2)
    b.rect(36 + xoff, top + 4, 5, 2, pale[3])
    b.set(40 + xoff, top + 4, pale[4])
    b.rect(37 + xoff, top + 9, 4, 1, body[0])  # mouth slit
    # long thin arms with claws, swinging
    for far in (True, False):
        base = 1 if far else 2
        off = -6 if far else 7
        ang = (s * 24 if far else -s * 24)
        if sig is not None:
            ang = -38 if not far else 30
        hand = b.box(31 + xoff + off, top + 14, ang, 30, 4.4,
                     body, seed=44 + far, base=base)
        for c in range(3):
            b.line(hand[0] - 2 + c * 2, hand[1],
                   hand[0] - 3 + c * 2.4, hand[1] + 5,
                   pale[2], 1.4)
    if sig is not None:
        for i in range(22):
            x = 12 + xoff + (i * 29 + sig * 11) % 40
            y = 4 + (i * 31 + sig * 5) % 56
            b.rect(x, y, 2, 2, pale[2] if i % 3 else pale[3])
    sparkles(b, pale[2], f, [(9, 14), (57, 10), (12, 50)])
    return finish(b, (8, 4, 20, 255))


# ------------------------------------------------------------ TITAN

def winter(f, sig=None):
    """WINTER SOVEREIGN: ice being - floating crystal shard
    cluster body, crown shards, glowing core eye, orbiting
    snow shards. No humanoid. Sig: ice spike eruption."""
    b = Buf()
    ice = ramp(199, 0.75, 0.28, 0.90)
    deep = ramp(216, 0.65, 0.10, 0.45)
    ph = f / FRAMES * math.tau
    cy = 32 + math.sin(ph * 2) * 2
    if sig is not None:
        cy = 29
    # orbiting shards
    for i in range(6):
        a = ph + i * math.tau / 6
        x, y = 32 + math.cos(a) * 21, cy + math.sin(a) * 13
        b.poly([(x, y - 5), (x + 3, y + 3), (x - 3, y + 3)],
               ice, base=3)
    # lower shard skirt (tapered crystal points down)
    for i in range(5):
        t = i / 4
        x = 20 + t * 24
        ln = 14 - abs(t - 0.5) * 14 + math.sin(ph + i) * 1.5
        b.poly([(x - 4, cy + 6), (x + 4, cy + 6),
                (x, cy + 6 + ln)], deep if i % 2 else ice,
               base=2)
    # main crystal body: big faceted shard
    b.poly([(32, cy - 20), (45, cy - 4), (40, cy + 10),
            (24, cy + 10), (19, cy - 4)], ice, base=2)
    b.poly([(32, cy - 20), (45, cy - 4), (32, cy + 2)],
           ice, base=4)                       # lit facet
    b.poly([(19, cy - 4), (32, cy + 2), (24, cy + 10)],
           deep, base=2)                      # shade facet
    b.line(32, cy - 20, 32, cy + 10, ice[4], 1.6)
    # crown shards
    for i in range(5):
        t = i / 4
        x = 21 + t * 22
        h = 9 + (1 - abs(t - 0.5) * 2) * 8
        b.poly([(x - 3, cy - 13), (x + 3, cy - 13),
                (x + (t - 0.5) * 4, cy - 13 - h)], ice, base=3)
    # core eye
    pulse = 3.4 + (0.8 if f % 2 else 0) + \
        (sig * 0.4 if sig is not None and sig < 3 else 0)
    b.disc(32, cy - 2, pulse + 1.6, deep[2])
    b.disc(32, cy - 2, pulse, ice[4])
    b.disc(32, cy - 2, 1.5, (255, 255, 255, 255))
    # snow fall
    for i in range(12):
        x = 8 + (i * 17 + f * 2) % 50
        y = 6 + (i * 13 + f * 4) % 52
        b.set(x, y, ice[4])
        b.set(x + 1, y, ice[3])
    if sig is not None and sig >= 3:
        for i in range(8):
            x = 12 + i * 6
            h = 10 + ((i * 7 + sig * 2) % 16)
            b.poly([(x, 61), (x + 3, 61 - h), (x + 6, 61)],
                   ice, base=3)
            b.set(x + 3, 61 - h, (255, 255, 255, 255))
    sparkles(b, ice[4], f, [(10, 14), (56, 12)])
    return finish(b, (14, 40, 70, 255))


# ------------------------------------------------------------ HEARTWOOD

def soulforge(f, sig=None):
    """SOULFORGE SOVEREIGN: soul-forge spirit - floating
    soul flame wisp with crown, orbiting soul sword +
    spectral hand, anvil shard below. No humanoid.
    Sig: spectral hammer slam + shockwave."""
    b = Buf()
    soul = ramp(272, 0.62, 0.24, 0.90)
    deep = ramp(268, 0.65, 0.10, 0.48)
    ph = f / FRAMES * math.tau
    cy = 28 + math.sin(ph * 2) * 2.2
    if sig is not None:
        cy = 25
    # anvil shard floating below
    ay = 52 + math.sin(ph * 2 + 1) * 1.4
    b.poly([(20, ay), (44, ay), (40, ay + 5), (36, ay + 5),
            (36, ay + 9), (28, ay + 9), (28, ay + 5),
            (24, ay + 5)], deep, base=2)
    b.rect(20, ay - 2, 24, 3, soul[2])
    # soul flame body: teardrop wisp, inner bright core
    for y in range(int(cy - 16), int(cy + 18)):
        t = (y - (cy - 16)) / 34
        wdt = math.sin(min(1, t * 1.25) * math.pi * 0.72) * 11
        sway = math.sin(ph * 2 - t * 4) * 2.6 * t
        cx = 30 + sway
        for x in range(int(cx - wdt), int(cx + wdt)):
            if y > cy + 10 and hash2(x // 2, y // 2, 71) < \
                    (y - cy - 10) / 10:
                continue
            u = abs(x - cx) / max(wdt, 1)
            idx = 4 - int(u * 3)
            b.set(x, y, soul[max(1, min(4, idx))])
    b.disc(30, cy, 5.6, soul[4])
    b.disc(30, cy, 2.6, (250, 245, 255, 255))
    # eyes in flame
    b.rect(32, cy - 6, 3, 4, deep[0])
    b.set(34, cy - 6, soul[4])
    # crown of soul shards
    for i in range(5):
        t = i / 4
        x = 21 + t * 18
        h = 6 + (1 - abs(t - 0.5) * 2) * 6
        b.poly([(x - 2.6, cy - 14), (x + 2.6, cy - 14),
                (x, cy - 14 - h)], soul, base=3)
    # orbiting soul sword (angle rotates with frame)
    a = ph + 0.6
    sx, sy = 30 + math.cos(a) * 20, cy + math.sin(a) * 12
    tip = (sx + math.cos(a) * 13, sy + math.sin(a) * 13 - 6)
    b.line(sx, sy, tip[0], tip[1], soul[4], 3.4)
    b.line(sx, sy, sx - math.cos(a) * 5, sy - math.sin(a) * 5 + 3,
           deep[2], 3)
    b.disc(sx, sy, 2.6, soul[3])
    # spectral hand floating other side
    hx = 30 - math.cos(a) * 19
    hy = cy - math.sin(a) * 10 - 4
    if sig is not None and sig >= 3:
        hx, hy = 48, 40  # slam position
    b.disc(hx, hy, 5.6, soul[3])
    for i in range(4):
        fx = hx - 4 + i * 2.8
        b.line(fx, hy - 4, fx + (i - 1.5), hy - 11, soul[3], 2.4)
    b.line(hx + 5, hy + 1, hx + 9, hy - 3, soul[3], 2.4)
    b.disc(hx, hy, 2.2, deep[1])
    if sig is not None and sig >= 3:
        for i in range(3):
            r = 7 + (sig - 3) * 5 + i * 5
            for k in range(11):
                aa = k / 10 * math.pi
                b.disc(48 + math.cos(aa) * r,
                       60 - math.sin(aa) * r * 0.34, 1.5,
                       soul[4 - i])
    for i in range(6):
        b.rect(14 + (i * 19 + f * 2) % 38,
               44 - (i * 11 + f * 3) % 30, 2, 3, soul[3])
    sparkles(b, soul[4], f, [(10, 12), (58, 16)])
    return finish(b, (34, 14, 60, 255))


# ------------------------------------------------------------ ARCHEART
def archeart(f, sig=None):
    """HEART OF THE STORM: armored suit (armor is humanoid
    by nature) hovering, visor, chest core, boot thrusters,
    palm repulsor. Sig: repulsor beam."""
    b = Buf()
    gun = ramp(216, 0.34, 0.10, 0.60)
    cyan = ramp(196, 0.92, 0.26, 0.84)
    gold = ramp(44, 0.88, 0.26, 0.72)
    s, bob = swing(f)
    # thruster flames first (behind boots)
    flick = (f % 3) * 1.8
    for sx in (26, 35):
        ln = 9 + flick
        b.poly([(sx - 3, 54 + bob), (sx, 54 + bob + ln),
                (sx + 3, 54 + bob)], cyan, base=1)
        b.poly([(sx - 1.6, 54 + bob), (sx, 54 + bob + ln * 0.62),
                (sx + 1.6, 54 + bob)], cyan, base=3)
        b.disc(sx, 55 + bob, 1.8, (240, 253, 255, 255))
    j = player(b, f, gun, gun, pose="hover",
               arm_near=82, arm_far=-14,
               head_pal=gun, hair=False, cx=30)
    # armor plates: chest, pauldrons, gauntlet, boots
    sho, hip = j["sho"], j["hip"]
    b.rect(sho[0] - 5, sho[1] - 1, 13, 12, gun[3])
    b.rect(sho[0] - 5, sho[1] - 1, 13, 3, gold[3])
    b.disc(sho[0] + 4, sho[1] + 6, 4.2, cyan[1])
    b.disc(sho[0] + 4, sho[1] + 6, 3.0, cyan[3])
    b.disc(sho[0] + 4, sho[1] + 6, 1.4, (240, 253, 255, 255))
    b.disc(sho[0] + 4, sho[1] + 1, 5.4, gun[4])   # pauldron
    b.disc(sho[0] - 4, sho[1] + 1, 4.6, gun[2])
    # helmet visor + jaw + crest
    hx, hy = j["head"]
    b.rect(hx - 6, hy - 6, 12, 4, gun[4])
    b.rect(hx + 1, hy - 2, 6, 2, cyan[4])          # visor slit
    b.rect(hx + 1, hy + 3, 6, 3, gun[1])           # jaw
    b.line(hx - 2, hy - 6, hx - 6, hy - 11, gold[3], 2.2)
    # palm repulsor glow at near hand
    hand = j["hand"]
    b.disc(hand[0], hand[1], 3.0, cyan[3])
    b.disc(hand[0], hand[1], 1.4, (240, 253, 255, 255))
    if sig is not None and sig >= 2:
        grow = min(1.0, (sig - 1) / 2)
        x1 = hand[0] + 4 + grow * 12
        b.line(hand[0] + 2, hand[1], x1, hand[1], cyan[2], 7 * grow)
        b.line(hand[0] + 2, hand[1], x1, hand[1], cyan[4], 3.4 * grow)
        for i in range(5):
            b.rect(int(x1 - 4 + (i * 7) % 8),
                   int(hand[1] - 6 + (i * 5) % 12), 2, 2, cyan[4])
    sparkles(b, cyan[4], f, [(10, 14), (58, 48)])
    return finish(b, (12, 18, 30, 255))


# Dev56 owner: NO stonefist sprite (just a huge rock on
# the title + fragments on OK) and NO wood sprite (grows
# from the title, vines over the letters) - both title
# effects are drawn in PowerRevealHud, no sheet for them.
SPRITES = {
    "emberheart": pyreheart,    # PHOENIX SOVEREIGN
    "stormborn": tempest,       # LIVING TEMPEST
    "voidwalker": umbra,        # VOID WALKER
    "warden": warden,           # WARDEN OF THE DEEP DARK
    "frost": winter,            # WINTER SOVEREIGN
    "spectral": soulforge,      # SOULFORGE SOVEREIGN
    "archeart": archeart,       # HEART OF THE STORM
}


def sheets():
    return {name: [fn(f) for f in range(FRAMES)] +
            [fn(0, sig=s) for s in range(SIG_FRAMES)]
            for name, fn in SPRITES.items()}


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    for name, frames in sheets().items():
        sheet = Image.new("RGBA", (W * 16, H), (0, 0, 0, 0))
        for i, fr in enumerate(frames):
            sheet.alpha_composite(fr, (i * W, 0))
        sheet.save(os.path.join(OUT, name + ".png"))
        print(name, sheet.size)
